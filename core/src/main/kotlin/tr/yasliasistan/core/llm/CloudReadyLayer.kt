package tr.yasliasistan.core.llm

import tr.yasliasistan.core.cloud.CloudClient
import tr.yasliasistan.core.cloud.CloudFailure
import tr.yasliasistan.core.decision.Command
import tr.yasliasistan.core.decision.Decision
import tr.yasliasistan.core.decision.DecisionLayer

/**
 * G-38b: the language-model layer takes part only when the cloud is set up and the user agreed
 * (KVKK consent gate). Without a proxy address/code or without consent it answers nothing, exactly
 * like [tr.yasliasistan.core.decision.LanguageModelOff]: the engine says its usual "cannot do",
 * nothing is masked, read or sent. Other client states (quota pause etc.) go to [layer], which says why.
 */
class CloudReadyLayer(
    private val client: CloudClient,
    private val layer: DecisionLayer,
) : DecisionLayer {
    override fun decide(command: Command): Decision? =
        if (client.precheck() in NOT_READY) null else layer.decide(command)

    private companion object {
        val NOT_READY = setOf(CloudFailure.NOT_CONFIGURED, CloudFailure.NO_CONSENT)
    }
}
