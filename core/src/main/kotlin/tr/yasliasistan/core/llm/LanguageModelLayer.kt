package tr.yasliasistan.core.llm

import tr.yasliasistan.core.Defaults
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.action.StepPlanner
import tr.yasliasistan.core.action.StepProblem
import tr.yasliasistan.core.action.TaskOutcome
import tr.yasliasistan.core.action.TaskRunner
import tr.yasliasistan.core.action.TaskStep
import tr.yasliasistan.core.cloud.CloudClient
import tr.yasliasistan.core.cloud.CloudFailure
import tr.yasliasistan.core.cloud.CloudOutcome
import tr.yasliasistan.core.decision.Action
import tr.yasliasistan.core.decision.Command
import tr.yasliasistan.core.decision.Decision
import tr.yasliasistan.core.decision.DecisionLayer
import tr.yasliasistan.core.decision.InstalledApp
import tr.yasliasistan.core.decision.PendingQuestion
import tr.yasliasistan.core.dialog.ConfirmationParser
import tr.yasliasistan.core.log.SafeLog
import tr.yasliasistan.core.masking.AuditResult
import tr.yasliasistan.core.masking.AuditedRequest
import tr.yasliasistan.core.masking.CommandMaskResult
import tr.yasliasistan.core.masking.InputSource
import tr.yasliasistan.core.masking.MaskedScreen
import tr.yasliasistan.core.masking.MaskingSession
import tr.yasliasistan.core.masking.ScreenMaskResult
import tr.yasliasistan.core.masking.ScreenScope
import tr.yasliasistan.core.risk.Risk
import tr.yasliasistan.core.risk.RiskReason
import tr.yasliasistan.core.risk.StepConfirmRequest
import tr.yasliasistan.core.risk.StepConfirmer
import tr.yasliasistan.core.screen.ElementRole
import tr.yasliasistan.core.screen.ScreenSnapshot

/** Sentences of the language-model layer; the app implements them with strings.xml. */
interface LlmPhrases {
    /** "Bu iş için internet yardımı gerekiyor, izin vermediniz." (FG-103) */
    fun noConsent(): String

    /** "Bu iş için internet yardımı gerekiyor ama bu telefonda henüz kurulmadı. Bildiğim işlerle devam edebilirim." */
    fun notConfigured(): String

    /** "İnternet yardımı şu an dolu, bildiğim işlerle devam edebilirim." (NFG-25) */
    fun quotaExhausted(): String

    /** "İnternete şu an ulaşamadım. Hiçbir şey yapmadım; biraz sonra yeniden deneyebilirsiniz." (NFG-32) */
    fun unavailable(): String

    /** "İnternet yardımının erişim kodu kabul edilmedi. Hiçbir şey yapmadım." */
    fun unauthorized(): String

    /** "Ekranda ya da sözünüzde gizli bilgi var, bunu internete soramam." (FG-79) */
    fun privateData(): String

    /** "Cevabı anlayamadım, hiçbir şey yapmadım." (NFG-31) */
    fun notUnderstood(): String

    /** "Bu işi henüz kendim yapamıyorum." (no plan executor connected) */
    fun planNotRunnable(): String

    /**
     * G-28 (FG-82): the model was not sure of its plan, so it is not done before an explicit "evet":
     * "Tam emin olamadım. [readback] Evet mi, hayır mı?" No percentage is said.
     */
    fun unsurePlan(readback: String): String

    /** The unsure plan was not confirmed: "Peki, hiçbir şey yapmadım." */
    fun planDeclined(): String

    /** G-38 (FG-07): readback of a confident plan before it starts: "[readback] Evet derseniz başlarım." */
    fun confirmPlan(readback: String): String

    /** G-38: the plan reached its end: "Bitti." */
    fun planDone(): String

    /** G-38: the task ended part-way ("Dur", an unconfirmed new plan): "Durdum." */
    fun planStopped(): String

    /** G-38 (FG-27): step budget or re-plan limit used up; the user takes over. */
    fun planBudgetExceeded(): String
}

/** G-38: runs one plan's steps as a "Sen yap" task (risk gate, G-22 checks). Blocking, worker thread. */
fun interface PlanExecutor {
    /** [budget]: screen actions this part of the task may still do (FG-27). */
    fun run(steps: List<TaskStep>, budget: Int): TaskOutcome

    companion object {
        fun of(runner: TaskRunner) = PlanExecutor { steps, budget -> runner.run(steps, budget) }
    }
}

/**
 * The third decision layer (FG-40, FG-41): language model through the proxy, used only when rules
 * and recipes could not answer (DecisionEngine order, NFG-24). It replaces
 * [tr.yasliasistan.core.decision.LanguageModelOff].
 *
 * One call per command: mask command (G-31) → mask screen (G-32) → final audit → [CloudClient]
 * → strict parse (G-35) → unmask and validate on the device. The answer is a plan, one
 * clarification question, or "cannot do" in the same call (FG-100: no separate call to clarify).
 * The answer to the question makes one more call that may not ask again (FG-06).
 *
 * G-38 (with an [executor]): a plan becomes [Action.RunPlan], which the coordinator reads back and
 * asks about first (FG-07; an unsure plan says so, FG-82). After the yes the host calls [run]: the
 * steps go through the task runner (risk gate G-26, step checks G-22, G-27/G-28 guards); when a step
 * does not match, or the plan ends before the task is done, the model is asked again with the fresh
 * masked screen, inside the step budget and at most [maxReplans] times. An unsure new plan is asked
 * about through [confirmer] first. Without an [executor] plans go to [onPlan] (older behaviour).
 *
 * Every failure ends with a spoken sentence and no action (NFG-32). Runs on the worker thread.
 */
class LanguageModelLayer(
    private val client: CloudClient,
    private val phrases: LlmPhrases,
    private val newMasking: () -> MaskingSession,
    private val screen: () -> ScreenSnapshot?,
    private val scope: () -> ScreenScope,
    private val installedApps: () -> List<InstalledApp>,
    private val inputSource: () -> InputSource = { InputSource.SPEECH },
    private val onPlan: (PlannedTask) -> Decision = { Decision.Say(phrases.planNotRunnable()) },
    private val executor: PlanExecutor? = null,
    /** Asks before an unsure new plan in the middle of a task; the default can not ask, so it is not run. */
    private val confirmer: StepConfirmer = StepConfirmer.DENY,
    private val stepBudget: Int = Defaults.STEP_BUDGET,
    private val maxReplans: Int = Defaults.LLM_MAX_REPLANS,
) : DecisionLayer {

    private enum class Mode { FIRST, ANSWER, REPLAN }

    private sealed interface Called {
        class Ended(val text: String) : Called
        /** [screen] is the snapshot the plan's element ids belong to (never logged). */
        class Reply(val reply: DecodedReply, val screen: ScreenSnapshot) : Called
    }

    override fun decide(command: Command): Decision = ask(command.raw, Mode.FIRST)

    private fun ask(text: String, mode: Mode): Decision = when (val c = call(text, mode)) {
        is Called.Ended -> Decision.Say(c.text)
        is Called.Reply -> toDecision(c.reply, text, mode)
    }

    /** One model call; the masking session is cleared before anything is executed. */
    private fun call(text: String, mode: Mode): Called {
        client.precheck()?.let { return Called.Ended(sentence(it)) }
        val masking = newMasking()
        try {
            val prepared = prepare(masking, text) ?: return Called.Ended(phrases.privateData())
            val extras = PromptExtras(prepared.apps, followUp = mode != Mode.FIRST, replan = mode == Mode.REPLAN)
            val answer = when (val outcome = client.generate(prepared.request, extras)) {
                is CloudOutcome.Failed -> return Called.Ended(sentence(outcome.failure))
                is CloudOutcome.Answer -> outcome.result
            }
            SafeLog.content(TAG) { "model mode=$mode screen=${prepared.sentScreen?.packageName} ${prepared.sentScreen?.elements?.filter { it.label.isNotEmpty() }?.joinToString(";") { "${it.id}:${it.label}" }} answer=$answer" }
            val reply = when (val parsed = ModelReplyParser.parse(answer)) {
                is ParseResult.Rejected -> return Called.Ended(rejected(parsed.error))
                is ParseResult.Ok -> parsed.reply
            }
            return Called.Reply(
                ReplyDecoder(masking, prepared.snapshot, prepared.sentScreen, prepared.apps).decode(reply),
                prepared.snapshot,
            )
        } finally {
            masking.clear() // forget every real value of this call
        }
    }

    private class Prepared(
        val request: AuditedRequest,
        val snapshot: ScreenSnapshot,
        val sentScreen: MaskedScreen?,
        val apps: List<InstalledApp>,
    )

    /** Masks and audits; null when anything must not leave the phone (nothing is sent then). */
    private fun prepare(masking: MaskingSession, text: String): Prepared? {
        val command = when (val m = masking.maskCommand(text, inputSource())) {
            is CommandMaskResult.Blocked -> return null
            is CommandMaskResult.Masked -> m.text
        }
        val currentScope = scope()
        val snapshot = screen()
        val masked = snapshot?.let {
            when (val s = masking.maskScreen(it, currentScope)) {
                is ScreenMaskResult.Blocked -> return null
                is ScreenMaskResult.Masked -> s.screen
            }
        }
        val request = when (val a = masking.audit(command, masked)) {
            is AuditResult.Blocked -> return null
            is AuditResult.Passed -> a.request
        }
        val apps = installedApps().filter { it.packageName in currentScope.allowedPackages }
        return Prepared(request, snapshot ?: ScreenSnapshot.EMPTY, masked, apps)
    }

    private fun toDecision(reply: DecodedReply, text: String, mode: Mode): Decision = when (reply) {
        is DecodedReply.Plan -> planned(reply.task, text)
        is DecodedReply.CannotDo -> Decision.Say(reply.reason)
        is DecodedReply.Rejected -> Decision.Say(rejected(reply.error))
        is DecodedReply.Question ->
            if (mode != Mode.FIRST) {
                Decision.Say(rejected(ReplyError.NOT_EXACTLY_ONE)) // a second question is never asked (FG-06)
            } else {
                Decision.Ask(reply.text, FollowUp(text, reply.text), candidates = 0)
            }
    }

    private fun planned(task: PlannedTask, command: String): Decision {
        if (executor == null) return if (task.confident) onPlan(task) else confirmFirst(task)
        // FG-07 / FG-82: read back and wait for the yes (the coordinator asks: RunPlan is Medium).
        val readback = if (task.confident) phrases.confirmPlan(task.readback) else phrases.unsurePlan(task.readback)
        return Decision.Act(Action.RunPlan(task, command), certain = task.confident, readback = readback, announcement = task.readback)
    }

    /**
     * G-38: runs a confirmed plan to its end. Blocking: call on the task's worker thread, once per
     * task (one "Dur" ends it). Returns the one sentence to say when it is over.
     */
    fun run(plan: Action.RunPlan): String {
        val runner = executor ?: return phrases.planNotRunnable()
        var task = plan.plan
        var left = stepBudget
        var replans = maxReplans
        var previous: PlannedTask? = null
        var planScreen: ScreenSnapshot? = null
        while (true) {
            val before = previous
            val shown = planScreen
            if (before != null && shown != null && goalReached(task, before, shown)) return phrases.planDone()
            val outcome = runner.run(task.steps.map(::toTaskStep), left)
            left -= charged(task, outcome)
            SafeLog.event(TAG, "plan part: steps=${task.steps.size} outcome=${outcome.javaClass.simpleName} " +
                "problem=${(outcome as? TaskOutcome.NeedsUser)?.problem} done=${outcome.stepsDone}")
            SafeLog.content(TAG) { "plan steps: " + task.steps.joinToString { it.action.toString() } }
            when (outcome) {
                is TaskOutcome.Completed -> if (task.steps.any { it.action == ScreenAction.Done }) return phrases.planDone()
                is TaskOutcome.NeedsUser -> if (!replannable(outcome)) return outcome.message
                is TaskOutcome.Stopped -> return phrases.planStopped()
                else -> return outcome.message ?: phrases.planStopped()
            }
            if (left <= 0 || replans <= 0) return phrases.planBudgetExceeded() // FG-27
            replans--
            SafeLog.event(TAG, "replan after ${outcome.javaClass.simpleName}")
            previous = task.takeIf { outcome is TaskOutcome.Completed }
            task = when (val next = replan(plan.command)) {
                is Called.Ended -> return next.text
                is Called.Reply -> next.reply.also { planScreen = next.screen }.let { reply ->
                    when (reply) {
                        is DecodedReply.Plan -> reply.task.takeIf { it.confident || confirmUnsure(it) }
                            ?: return phrases.planStopped()
                        is DecodedReply.CannotDo -> return reply.reason
                        is DecodedReply.Question -> return rejected(ReplyError.NOT_EXACTLY_ONE) // no question mid-task (FG-06)
                        is DecodedReply.Rejected -> return rejected(reply.error)
                    }
                }
            }
        }
    }

    /**
     * U-4 (root cause of "Bağlantılar'a dokundu, sonra 'Ekran değişti' deyip durdu"): a plan's later
     * steps name elements of the screen the plan was made on. Once one of its own steps opened a new
     * page ([TaskOutcome.stepsDone] > 0), those steps are stale and the task runner reports
     * SCREEN_CHANGED; that is the plan's own progress, so a new plan is made on the fresh screen. A
     * change before any step of this part was done is still the user's (NFG-07): the task ends.
     */
    private fun replannable(outcome: TaskOutcome.NeedsUser): Boolean =
        outcome.problem in REPLANNABLE || (outcome.problem == StepProblem.SCREEN_CHANGED && outcome.stepsDone > 0)

    /**
     * G-38 device finding ("Karanlık modu kapat" kept tapping "Aydınlık" until the re-plan limit):
     * the goal is visibly reached, so a new plan is not run, when its first step taps an option that
     *  - is a radio button already selected (tapping it again changes nothing), or
     *  - is checkable (radio/switch row) and was just tapped by the previous, completed part:
     *    tapping it again would at best do nothing and at worst switch it back.
     * Ordinary buttons ("İleri" on every page of a wizard) are never treated this way.
     */
    private fun goalReached(task: PlannedTask, previous: PlannedTask, screen: ScreenSnapshot): Boolean {
        val tap = task.steps.firstOrNull()?.action as? ScreenAction.Tap ?: return false
        val element = screen.elements.firstOrNull { it.id == tap.target.id && it.label == tap.target.label } ?: return false
        if (!element.checkable) return false
        val alreadySelected = element.role == ElementRole.RADIO && element.checked
        val repeated = previous.steps.any { step ->
            val t = (step.action as? ScreenAction.Tap)?.target
            t != null && t.label != null && t.label == tap.target.label && t.role == tap.target.role
        }
        if (!alreadySelected && !repeated) return false
        SafeLog.event(TAG, "goal reached: new plan would tap a checkable option again (selected=$alreadySelected repeat=$repeated)")
        return true
    }

    /** The same command, masked again, with the fresh screen (FG-24 "ekranı yeniden oku"). */
    private fun replan(command: String): Called = call(command, Mode.REPLAN)

    /** FG-82 mid-task: an unsure new plan runs only after the user's explicit yes. */
    private fun confirmUnsure(task: PlannedTask): Boolean =
        confirmer.confirm(StepConfirmRequest(Risk.MEDIUM, setOf(RiskReason.UNCERTAIN), phrases.unsurePlan(task.readback), null))

    /** Screen actions a part of the task used, as the task runner counts them (at least one). */
    private fun charged(task: PlannedTask, outcome: TaskOutcome): Int {
        val used = if (outcome is TaskOutcome.Completed) {
            task.steps.count { it.action !is ScreenAction.Wait && it.action !is ScreenAction.HandOver && it.action != ScreenAction.Done }
        } else {
            outcome.stepsDone + 1
        }
        return maxOf(1, used)
    }

    /**
     * Element ids come from the screen the plan was made on; no blind search scrolls. The step's
     * result page is derived from the action (G-22); the model's free-text expectation is not trusted.
     */
    private fun toTaskStep(step: PlannedStep) = TaskStep(StepPlanner.fixed(step.action), explore = null)

    /**
     * G-28 (FG-82): a low-confidence plan never turns into actions by itself; only an explicit yes
     * (V-12 "evet / onaylıyorum") hands it on. "Hayır" or a soft "tamam" ends it with nothing done;
     * any other reply is a new command. The answer never yields another question (FG-06).
     */
    private fun confirmFirst(task: PlannedTask): Decision = Decision.Ask(
        phrases.unsurePlan(task.readback),
        PendingQuestion { answer ->
            when (ConfirmationParser.parse(answer.raw)) {
                ConfirmationParser.Answer.YES -> onPlan(task)
                ConfirmationParser.Answer.NO, ConfirmationParser.Answer.SOFT_YES -> Decision.Say(phrases.planDeclined())
                ConfirmationParser.Answer.UNCLEAR -> null
            }
        },
        candidates = 0,
    )

    /** The user's answer goes back with the original command and the question, masked again. */
    private inner class FollowUp(private val original: String, private val question: String) : PendingQuestion {
        override fun answer(command: Command): Decision =
            ask("$original\nSoru: $question\nCevap: ${command.raw}", Mode.ANSWER)
    }

    private fun rejected(error: ReplyError): String {
        SafeLog.event(TAG, "answer rejected: $error")
        return phrases.notUnderstood()
    }

    private fun sentence(failure: CloudFailure): String = when (failure) {
        CloudFailure.NO_CONSENT -> phrases.noConsent()
        CloudFailure.NOT_CONFIGURED -> phrases.notConfigured()
        CloudFailure.QUOTA_EXHAUSTED -> phrases.quotaExhausted()
        CloudFailure.UNAUTHORIZED -> phrases.unauthorized()
        CloudFailure.BAD_RESPONSE -> phrases.notUnderstood()
        CloudFailure.RATE_LIMITED, CloudFailure.UNAVAILABLE, CloudFailure.NETWORK, CloudFailure.TIMEOUT,
        CloudFailure.REQUEST_REJECTED -> phrases.unavailable()
    }

    private companion object {
        const val TAG = "LanguageModel"

        /**
         * G-38: mismatches that a new plan on the fresh screen may fix. A screen the user changed
         * (NFG-07: the user has the last word) or an unknown pop-up (G-28) ends the task instead.
         */
        val REPLANNABLE = setOf(StepProblem.NOT_FOUND, StepProblem.NO_REACTION, StepProblem.UNEXPECTED_PAGE)
    }
}
