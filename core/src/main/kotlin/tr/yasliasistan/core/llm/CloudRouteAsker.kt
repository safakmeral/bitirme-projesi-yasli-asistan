package tr.yasliasistan.core.llm

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import tr.yasliasistan.core.action.ScreenAction
import tr.yasliasistan.core.cloud.CloudClient
import tr.yasliasistan.core.cloud.CloudOutcome
import tr.yasliasistan.core.guide.DeviceInfo
import tr.yasliasistan.core.guide.GuideRecipes
import tr.yasliasistan.core.guide.RouteAsker
import tr.yasliasistan.core.guide.RouteGoal
import tr.yasliasistan.core.guide.ScreenStepAsker
import tr.yasliasistan.core.log.SafeLog
import tr.yasliasistan.core.masking.AuditResult
import tr.yasliasistan.core.masking.CommandMaskResult
import tr.yasliasistan.core.masking.InputSource
import tr.yasliasistan.core.masking.MaskingSession
import tr.yasliasistan.core.masking.ScreenMaskResult
import tr.yasliasistan.core.masking.ScreenScope
import tr.yasliasistan.core.masking.UnmaskResult
import tr.yasliasistan.core.screen.ScreenSnapshot

/**
 * U-4 route questions through the same proxy, masking and audit as the planning layer (G-31..G-35):
 * - [route]: the goal text and the fixed device line only, no screen (one call per new route);
 * - [next]: the masked Settings screen with one question; the answer must name an element that was
 *   sent, and the label returned is read from the live screen, not taken from the model.
 *
 * Without consent or without a proxy ([CloudClient.precheck]) nothing is masked, read or sent
 * (FG-103). Every failure gives null: the guide goes on offline. Labels are never logged.
 */
class CloudRouteAsker(
    private val client: CloudClient,
    private val newMasking: () -> MaskingSession,
) : RouteAsker, ScreenStepAsker {

    override fun route(goal: RouteGoal, device: DeviceInfo): List<String>? {
        if (client.precheck() != null) return null
        val masking = newMasking()
        try {
            val command = when (val m = masking.maskCommand(goal.goalText, InputSource.TYPED)) {
                is CommandMaskResult.Blocked -> return null
                is CommandMaskResult.Masked -> m.text
            }
            val request = when (val a = masking.audit(command, null)) {
                is AuditResult.Blocked -> return null
                is AuditResult.Passed -> a.request
            }
            val answer = when (val o = client.generate(request, PromptExtras(routeDevice = device.describe()))) {
                is CloudOutcome.Failed -> return null
                is CloudOutcome.Answer -> o.result
            }
            return labels(answer)?.map { label ->
                when (val u = masking.unmask(label)) {
                    is UnmaskResult.Restored -> u.text
                    is UnmaskResult.Rejected -> return null
                }
            }.also { SafeLog.event(TAG, "route labels=${it?.size ?: -1}") }
        } finally {
            masking.clear()
        }
    }

    override fun next(goal: RouteGoal, screen: ScreenSnapshot): String? {
        if (client.precheck() != null) return null
        val masking = newMasking()
        try {
            val command = when (val m = masking.maskCommand(goal.goalText, InputSource.TYPED)) {
                is CommandMaskResult.Blocked -> return null
                is CommandMaskResult.Masked -> m.text
            }
            val masked = when (val s = masking.maskScreen(screen, SCOPE)) {
                is ScreenMaskResult.Blocked -> return null // a code, secret or other private screen is never sent
                is ScreenMaskResult.Masked -> s.screen
            }
            val request = when (val a = masking.audit(command, masked)) {
                is AuditResult.Blocked -> return null
                is AuditResult.Passed -> a.request
            }
            val answer = when (val o = client.generate(request, PromptExtras(routeStep = true))) {
                is CloudOutcome.Failed -> return null
                is CloudOutcome.Answer -> o.result
            }
            val reply = when (val p = ModelReplyParser.parse(answer)) {
                is ParseResult.Rejected -> return null
                is ParseResult.Ok -> p.reply
            }
            val plan = ReplyDecoder(masking, screen, masked, emptyList()).decode(reply) as? DecodedReply.Plan ?: return null
            val tap = plan.task.steps.firstOrNull()?.action as? ScreenAction.Tap ?: return null
            val element = screen.element(tap.target.id) ?: return null
            if (element.secret || element.packageName != GuideRecipes.SETTINGS_PACKAGE) return null
            return element.label?.substringBefore(',')?.trim()?.takeIf { it.isNotEmpty() }
        } finally {
            masking.clear()
        }
    }

    private companion object {
        const val TAG = "Route"
        val SCOPE = ScreenScope(allowedPackages = setOf(GuideRecipes.SETTINGS_PACKAGE))

        /** The route answer: the "metin" of each tap step; "cannot do" or anything else = null. */
        fun labels(answer: JsonObject): List<String>? {
            val cannot = answer[ResponseSchema.CANNOT]
            if (cannot is JsonPrimitive && cannot.isString && cannot.content.isNotBlank()) return null
            val steps = answer[ResponseSchema.STEPS] as? JsonArray ?: return null
            val out = steps.mapNotNull { s ->
                val o = s as? JsonObject ?: return null
                val kind = (o[ResponseSchema.KIND] as? JsonPrimitive)?.content
                if (kind != "tap") return@mapNotNull null
                (o[ResponseSchema.TEXT] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
            }
            return out.takeIf { it.isNotEmpty() }
        }
    }
}
