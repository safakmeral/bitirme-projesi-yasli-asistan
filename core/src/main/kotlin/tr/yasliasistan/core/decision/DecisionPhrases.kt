package tr.yasliasistan.core.decision

import tr.yasliasistan.core.risk.Risk
import tr.yasliasistan.core.risk.RiskAssessor
import tr.yasliasistan.core.risk.RiskClassifier

/**
 * Sentences of the decision engine. `:core` has no Android resources: the app implements this
 * with strings.xml. Intended Turkish wording is in each comment (NFG-05: short, one question).
 */
interface DecisionPhrases {
    /** "%1$s uygulamasını açıyorum." (low risk: tell and do, FG-71). */
    fun openingApp(label: String): String

    /** "%1$s uygulamasını açayım mı?" (readback question, FG-07). */
    fun confirmOpenApp(label: String): String

    /** "Hangisini açayım? WhatsApp mı, WhatsApp Business mı?" (FG-101: options read by name). */
    fun chooseApp(labels: List<String>): String

    /** "Birden çok uygulama buldum. Adını tam söyler misiniz?" (too many options to read out). */
    fun tooManyMatches(): String

    /** "Bunu henüz yapamıyorum." */
    fun cannotDoYet(): String

    /** "Tamam, yapmıyorum." (the user rejected the offered options). */
    fun cancelled(): String

    /**
     * Bank / payment app asked for (G-24; FG-78, KD-02): nothing is done, the reason is said.
     * The app overrides this with strings.xml; the default keeps test fakes short.
     */
    fun bankBlocked(label: String): String =
        "$label bir banka ya da ödeme uygulaması. Güvenliğiniz için bu uygulamalarda hiçbir işlem yapmıyorum."
}

/**
 * The risk of decision actions: the rule-based classifier of PLAN G-25 (single entry point, FG-70).
 * Opening an app or a settings screen, changing the volume and showing our permission screen are
 * Low (FG-71); calling and messaging are Medium (Table 3, FG-72); see [RiskClassifier].
 */
object DefaultRiskAssessor : RiskAssessor {
    override fun assess(action: Action): Risk = RiskClassifier.DEFAULT.assess(action)
}
