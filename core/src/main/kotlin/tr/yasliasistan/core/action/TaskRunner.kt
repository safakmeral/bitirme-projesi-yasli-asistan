package tr.yasliasistan.core.action

import tr.yasliasistan.core.Defaults
import tr.yasliasistan.core.metrics.ScreenMetrics
import tr.yasliasistan.core.risk.RiskAssessment
import tr.yasliasistan.core.risk.RiskClassifier
import tr.yasliasistan.core.risk.RiskReason
import tr.yasliasistan.core.risk.StepConfirmRequest
import tr.yasliasistan.core.risk.StepConfirmer
import tr.yasliasistan.core.screen.ScreenAlert
import tr.yasliasistan.core.screen.ScreenAlerts
import tr.yasliasistan.core.screen.ScreenSnapshot
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Runs a "Sen yap" task step by step on top of [ActionExecutor] (PLAN G-22, G-23).
 *
 * For each step: plan on the latest screen; if the element is not visible, scroll in the step's
 * direction to look for it (capped, FG-28); a "devret" step gives the task to the user (FG-26);
 * every screen action counts against the step budget (V-17, FG-27). After an action the screen is
 * compared with what the step expected (FG-24): on a match the step is narrated in one line
 * (FG-22) and remembered for "baştan anlat"; otherwise the task stops with one question and the
 * screen read again. A step that led to an unexpected page is undone with "geri" and is not
 * remembered (FG-25). "Dur" ([ActionExecutor.stop]) ends the task at once (FG-23).
 * G-26: before each screen action the [RiskClassifier] rates it on the live screen and the
 * risk gate decides: do, ask ([StepConfirmer]), hand a sensitive field to the user, or refuse.
 * G-27: a verification-code or scam screen stops the task with a warning; nothing is done there.
 * G-28: a pop-up or overlay of an app the task does not know stops it ([UnexpectedWindows], FG-80).
 *
 * Blocking: call [run] from the executor's worker thread. Only codes reach [metrics].
 */
class TaskRunner(
    private val executor: ActionExecutor,
    private val screen: ScreenSource,
    private val texts: StepTexts,
    private val clock: () -> Long,
    private val narrator: Narrator = Narrator.NONE,
    private val metrics: ScreenMetrics = ScreenMetrics.NONE,
    private val budget: Int = Defaults.STEP_BUDGET,
    private val maxExploreScrolls: Int = Defaults.EXPLORE_MAX_SCROLLS,
    /** G-25: every planned step (rule, recipe, language model) is rated here first (FG-47, FG-74). */
    private val risk: RiskClassifier = RiskClassifier.DEFAULT,
    /** G-26: asks before Medium/High steps; the default can not ask, so such steps are never done. */
    private val confirmer: StepConfirmer = StepConfirmer.DENY,
    /** UD-3: the confirmed target must still be the planned element after the answer. */
    private val targetCheck: TargetCheck = TargetCheck(),
) {
    // Narration lines of the verified steps of the current task (memory only).
    private val told = CopyOnWriteArrayList<String>()

    /** Lines of the steps done so far, first step first. */
    fun narratedSteps(): List<String> = told.toList()

    /** "Baştan anlat" (FG-12): says the finished steps again from the first one. */
    fun retell() = told.forEach(narrator::say)

    /**
     * [limit]: screen actions this run may do; G-38 passes what is left of the task's budget when a
     * language-model task continues with a new plan. Never more than the configured budget.
     */
    fun run(steps: List<TaskStep>, limit: Int = budget): TaskOutcome {
        told.clear()
        return Run(minOf(limit, budget)).go(steps)
    }

    private sealed interface Planned {
        class Act(val action: ScreenAction, val screen: ScreenSnapshot) : Planned
        class End(val outcome: TaskOutcome) : Planned
    }

    private inner class Run(val budget: Int) {
        var actions = 0
        var done = 0
        lateinit var windows: UnexpectedWindows

        fun go(steps: List<TaskStep>): TaskOutcome {
            if (executor.stopped) return TaskOutcome.Stopped(0)
            var current = screen.snapshot() ?: return refused(RefusalReason.NO_ACTIVE_TASK)
            windows = UnexpectedWindows(current)
            for (step in steps) {
                if (executor.stopped) return TaskOutcome.Stopped(done)
                alerted(current)?.let { return it } // G-27: not even a search scroll on a code or scam screen
                windows.expect(step.inPackage)
                if (windows.foundOn(current)) return ask(StepProblem.UNEXPECTED_WINDOW, current) // G-28, FG-80
                if (step.inPackage != null && current.frontPackage() != step.inPackage) {
                    return ask(StepProblem.SCREEN_CHANGED, current)
                }
                val planned = when (val p = plan(step, current)) {
                    is Planned.End -> return p.outcome
                    is Planned.Act -> p
                }
                val action = planned.action
                when (action) {
                    ScreenAction.Done -> return TaskOutcome.Completed(done, planned.screen)
                    is ScreenAction.HandOver ->
                        return TaskOutcome.HandedOver(action.reason, done, texts.handOver(action.reason), planned.screen)
                    is ScreenAction.Wait -> {
                        if (!executor.execute(action).ok) return TaskOutcome.Stopped(done)
                        current = screen.snapshot() ?: return refused(RefusalReason.NO_ACTIVE_TASK)
                        continue
                    }
                    else -> Unit
                }
                if (actions >= budget) return overBudget(planned.screen)
                if (action is ScreenAction.OpenApp) windows.expect(action.app.packageName)
                gate(action, planned.screen)?.let { return it }
                if (executor.stopped) return TaskOutcome.Stopped(done)
                current = when (val r = act(step, action, planned.screen)) {
                    is Acted.Next -> r.screen
                    is Acted.End -> return r.outcome
                }
            }
            return TaskOutcome.Completed(done, current)
        }

        /**
         * G-26 risk gate before a screen action (null = go on). Bank apps are refused (G-24);
         * password / payment / identity fields go to the user with the reason said first (FG-77,
         * NFG-06); Low is told and done (FG-71, the line comes after the step); Medium and High wait
         * for the user's explicit yes, and anything else means nothing is done (FG-72, FG-73, NFG-07).
         */
        private fun gate(action: ScreenAction, planned: ScreenSnapshot): TaskOutcome? {
            var now = planned
            var assessment = risk.assess(action, now)
            repeat(MAX_ASKS) {
                blocked(assessment, now)?.let { return it }
                if (!assessment.level.needsConfirmation) return null
                val target = targetBounds(action, now)
                val request = StepConfirmRequest(assessment.level, assessment.reasons, texts.willDo(action.kind, nameOf(action, now)), target)
                if (!confirmer.confirm(request)) {
                    if (executor.stopped) return TaskOutcome.Stopped(done)
                    return TaskOutcome.Declined(done, texts.declined(), fresh() ?: now)
                }
                if (executor.stopped) return TaskOutcome.Stopped(done)
                // UD-3 (TOCTOU): the answer may take seconds; rate the step again on the screen of now.
                val after = fresh() ?: return refused(RefusalReason.NO_ACTIVE_TASK)
                if (windows.foundOn(after)) return ask(StepProblem.UNEXPECTED_WINDOW, after)
                if (targetMoved(action, after)) return ask(StepProblem.SCREEN_CHANGED, after)
                val again = risk.assess(action, after)
                blocked(again, after)?.let { return it }
                if (again.level <= assessment.level) return null
                now = after
                assessment = again // the risk rose while asking (a code, payment or delete warning): ask again
            }
            return TaskOutcome.Declined(done, texts.declined(), fresh() ?: now)
        }

        /**
         * Bank app (G-24), verification-code or scam screen (G-27) or sensitive field (FG-77, NFG-06):
         * never done, whatever the answer.
         */
        private fun blocked(assessment: RiskAssessment, now: ScreenSnapshot): TaskOutcome? {
            risk.refusalOf(assessment)?.let { return refused(it) }
            if (!risk.handsOverToUser(assessment)) return null
            val message = if (RiskReason.SECRET_FIELD in assessment.reasons) {
                texts.handOver(HandOverReason.SECRET_FIELD)
            } else {
                texts.sensitiveField()
            }
            return TaskOutcome.HandedOver(HandOverReason.SECRET_FIELD, done, message, now)
        }

        /** G-27 (FG-79, FG-81): a code or scam screen stops the task with the warning; nothing is done. */
        private fun alerted(now: ScreenSnapshot): TaskOutcome? = when (ScreenAlerts.detect(now)) {
            ScreenAlert.VERIFICATION_CODE -> refused(RefusalReason.VERIFICATION_CODE_SCREEN)
            ScreenAlert.SCAM -> refused(RefusalReason.SCAM_SCREEN)
            null -> null
        }

        private fun targetBounds(action: ScreenAction, now: ScreenSnapshot) =
            (action as? ScreenAction.Targeted)?.target?.let { now.element(it.id)?.bounds }

        /** The confirmed element is no longer the planned one (moved, relabelled, gone). */
        private fun targetMoved(action: ScreenAction, now: ScreenSnapshot): Boolean {
            val ref = (action as? ScreenAction.Targeted)?.target ?: return false
            return targetCheck.check(ref, now) !is TargetMatch.Same
        }

        /** The step's action on [now]; when the element is not visible, scroll to find it (G-23). */
        private fun plan(step: TaskStep, now: ScreenSnapshot): Planned {
            step.planner.plan(now)?.let { return Planned.Act(it, now) }
            val direction = step.explore ?: return notFound(step, now)
            narrator.say(texts.searching(direction))
            var latest = now
            repeat(maxExploreScrolls) {
                if (actions >= budget) return Planned.End(overBudget(latest))
                actions++
                val scroll = ScreenAction.Scroll(null, direction, ScrollLength.MEDIUM)
                val r = executor.execute(scroll, step.inPackage ?: latest.frontPackage())
                when (r.code) {
                    ExecutionCode.SUCCESS -> Unit
                    ExecutionCode.STOPPED -> return Planned.End(TaskOutcome.Stopped(done))
                    // Nothing to scroll: the executor already counted the miss.
                    ExecutionCode.ELEMENT_NOT_FOUND -> return Planned.End(ask(StepProblem.NOT_FOUND, fresh() ?: latest, step.name))
                    ExecutionCode.REFUSED -> return Planned.End(refused(r.refusal ?: RefusalReason.PACKAGE_NOT_ALLOWED))
                    else -> return Planned.End(ask(StepProblem.SCREEN_CHANGED, fresh() ?: latest))
                }
                latest = r.screen ?: fresh() ?: return Planned.End(refused(RefusalReason.NO_ACTIVE_TASK))
                alerted(latest)?.let { return Planned.End(it) }
                if (windows.foundOn(latest)) return Planned.End(ask(StepProblem.UNEXPECTED_WINDOW, latest))
                if (!r.screenChanged) return notFound(step, latest) // end of the list
                step.planner.plan(latest)?.let { return Planned.Act(it, latest) }
            }
            return notFound(step, latest)
        }

        private fun notFound(step: TaskStep, now: ScreenSnapshot): Planned {
            metrics.elementNotFound() // NFG-30 rate
            return Planned.End(ask(StepProblem.NOT_FOUND, now, step.name))
        }

        private fun act(step: TaskStep, action: ScreenAction, before: ScreenSnapshot): Acted {
            val start = clock()
            actions++
            val result = executor.execute(action, step.inPackage ?: before.frontPackage())
            fun failedStep() = metrics.stepFinished(clock() - start, success = false)
            when (result.code) {
                ExecutionCode.SUCCESS -> Unit
                ExecutionCode.STOPPED -> return Acted.End(TaskOutcome.Stopped(done))
                ExecutionCode.SCREEN_CHANGED -> {
                    failedStep()
                    return Acted.End(ask(StepProblem.SCREEN_CHANGED, fresh() ?: before))
                }
                ExecutionCode.ELEMENT_NOT_FOUND -> {
                    failedStep()
                    val now = fresh() ?: before
                    // The element vanished because another app came to the front (the user moved on).
                    if (now.frontPackage() != (step.inPackage ?: before.frontPackage())) {
                        return Acted.End(ask(StepProblem.SCREEN_CHANGED, now))
                    }
                    return Acted.End(ask(StepProblem.NOT_FOUND, now, nameOf(action, before) ?: step.name))
                }
                ExecutionCode.REFUSED -> {
                    failedStep()
                    return Acted.End(refused(result.refusal ?: RefusalReason.PACKAGE_NOT_ALLOWED))
                }
                else -> {
                    failedStep()
                    return Acted.End(TaskOutcome.Failed(done, texts.failed()))
                }
            }
            val after = result.screen ?: fresh() ?: return Acted.End(refused(RefusalReason.NO_ACTIVE_TASK))
            val derived = StepExpectation.derive(action, before)
            // A step's own expectation still has to stay in the derived app unless it names one.
            val expect = step.expect?.let { if (it.packageName == null) it.copy(packageName = derived.packageName) else it } ?: derived
            val verdict = if (step.verify) StepVerifier.verify(expect, before, after, result.screenChanged) else StepVerdict.MATCH
            tr.yasliasistan.core.log.SafeLog.content("TaskRunner") {
                "verdict=$verdict expect=${expect.packageName} beforeFront=${before.frontPackage()} afterFront=${after.frontPackage()} " +
                    "changed=${result.screenChanged} windows=${after.windows}"
            }
            return when (verdict) {
                StepVerdict.MATCH -> {
                    done++
                    metrics.stepFinished(clock() - start, success = true)
                    val line = narration(action, before)
                    told += line
                    narrator.say(line)
                    // G-28 (FG-80): the page is right, but a pop-up of an unknown app came with it.
                    windows.expect(after.frontPackage())
                    if (windows.foundOn(after)) Acted.End(ask(StepProblem.UNEXPECTED_WINDOW, after)) else Acted.Next(after)
                }
                StepVerdict.NO_REACTION -> {
                    failedStep()
                    Acted.End(ask(StepProblem.NO_REACTION, after))
                }
                StepVerdict.UNEXPECTED_PAGE -> {
                    failedStep()
                    metrics.wrongStep()
                    Acted.End(undo(action, before))
                }
            }
        }

        /** FG-25: "geri" back to the page the step started on; the step is not remembered. */
        private fun undo(action: ScreenAction, before: ScreenSnapshot): TaskOutcome {
            val canUndo = action !is ScreenAction.OpenApp && action != ScreenAction.Home
            var undone = false
            var now: ScreenSnapshot? = null
            if (canUndo) {
                val back = executor.execute(ScreenAction.Back)
                if (back.code == ExecutionCode.STOPPED) return TaskOutcome.Stopped(done)
                now = back.screen ?: fresh()
                undone = back.ok && back.screenChanged && now?.frontPackage() == before.frontPackage()
            }
            return TaskOutcome.NeedsUser(StepProblem.UNEXPECTED_PAGE, undone, done, texts.unexpectedPage(undone), now ?: fresh())
        }

        private fun ask(problem: StepProblem, now: ScreenSnapshot?, name: String? = null): TaskOutcome {
            tr.yasliasistan.core.log.SafeLog.event("TaskRunner", "ask $problem done=$done actions=$actions")
            val message = when (problem) {
                StepProblem.SCREEN_CHANGED -> texts.screenChanged()
                StepProblem.NOT_FOUND -> texts.notFound(name)
                StepProblem.NO_REACTION -> texts.noReaction()
                StepProblem.UNEXPECTED_PAGE -> texts.unexpectedPage(undone = false)
                StepProblem.UNEXPECTED_WINDOW -> texts.notPartOfTask()
            }
            return TaskOutcome.NeedsUser(problem, undone = false, stepsDone = done, message = message, screen = now)
        }

        private fun overBudget(now: ScreenSnapshot) = TaskOutcome.BudgetExceeded(done, texts.budgetExceeded(), now)

        private fun refused(reason: RefusalReason) = TaskOutcome.Refused(reason, done, texts.refused(reason))
    }

    private companion object {
        /** UD-3: a step whose risk rises while asking is asked once more at most, then it is "no". */
        const val MAX_ASKS = 2
    }

    private sealed interface Acted {
        class Next(val screen: ScreenSnapshot) : Acted
        class End(val outcome: TaskOutcome) : Acted
    }

    /** FG-24 "ekranı yeniden oku": a fresh screen after stopping (null when no task is open). */
    private fun fresh(): ScreenSnapshot? = screen.snapshot()

    private fun narration(action: ScreenAction, before: ScreenSnapshot): String = when (action) {
        is ScreenAction.Tap -> texts.tapped(nameOf(action, before))
        is ScreenAction.LongPress -> texts.longPressed(nameOf(action, before))
        is ScreenAction.TypeText -> texts.typed(nameOf(action, before))
        is ScreenAction.Scroll -> texts.scrolled(action.direction)
        ScreenAction.Back -> texts.wentBack()
        ScreenAction.Home -> texts.wentHome()
        is ScreenAction.OpenApp -> texts.opened(action.app.label)
        is ScreenAction.Wait, is ScreenAction.HandOver, ScreenAction.Done -> error("not narrated")
    }

    /** Speakable name of the action's target as the user saw it when the step was planned. */
    private fun nameOf(action: ScreenAction, before: ScreenSnapshot): String? {
        val ref = (action as? ScreenAction.Targeted)?.target ?: return null
        val element = before.element(ref.id)?.takeIf { it.role == ref.role && it.label == ref.label }
        return SpokenName.of(element)
    }
}
