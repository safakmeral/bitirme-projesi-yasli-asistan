package tr.yasliasistan.speech.whisper

import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Last check before audio reaches Whisper (tur 2 measurement): every model "hears" subtitle credits
 * in silence ("Altyazı M.K.", "...TRT tarafından..."), so a clip without enough voiced audio is not
 * decoded at all.
 *
 * The clip is cut into 30 ms frames. A frame is voiced when its RMS level is above an absolute
 * minimum and [Config.marginDb] above the clip's quiet level (10th percentile), so steady room
 * noise does not count. Speech starts after [Config.onsetFrames] voiced frames in a row; a pause of
 * up to [Config.hangoverFrames] quiet frames between voiced ones still counts as speech (between
 * words), a trailing pause does not. The clip passes when speech lasts at least [Config.minSpeechMs].
 *
 * Pure Kotlin, no Android types: unit-tested on the JVM.
 */
class SilenceGate(private val config: Config = Config()) {

    data class Config(
        /** Frames quieter than this (dBFS) are never speech. Tur 2 silence: max -59; commands: max >= -29. */
        val minSpeechDbfs: Double = -48.0,
        /** How far above the clip's quiet level a frame must be. */
        val marginDb: Double = 8.0,
        val onsetFrames: Int = 2,
        /** Longest pause (frames) bridged inside speech (30 ms x 5 = 150 ms). */
        val hangoverFrames: Int = 5,
        /** Shortest speech worth decoding; "Dur" (shortest command) has ~270 ms of voice. */
        val minSpeechMs: Int = 150,
        val sampleRate: Int = WavAudio.WHISPER_RATE,
    )

    private val frameSamples = config.sampleRate * FRAME_MS / 1000

    /** Speech time (ms) the gate finds in [samples] (16 kHz mono floats in [-1, 1]). */
    fun speechMs(samples: FloatArray): Int {
        val levels = frameLevels(samples)
        if (levels.isEmpty()) return 0
        val quiet = levels.sorted()[levels.size / 10]
        val threshold = max(config.minSpeechDbfs, quiet + config.marginDb)
        var speechFrames = 0
        var voicedRun = 0
        var gap = 0
        var inSpeech = false
        for (level in levels) {
            if (level >= threshold) {
                voicedRun++
                if (inSpeech) {
                    speechFrames += gap + 1 // a short pause between words counts as speech
                } else if (voicedRun >= config.onsetFrames) {
                    inSpeech = true
                    speechFrames += voicedRun // the onset frames were speech too
                }
                gap = 0
            } else {
                voicedRun = 0
                if (inSpeech && ++gap > config.hangoverFrames) {
                    inSpeech = false
                    gap = 0
                }
            }
        }
        return speechFrames * FRAME_MS
    }

    /** True when [samples] holds enough speech to be worth decoding. */
    fun hasSpeech(samples: FloatArray): Boolean = speechMs(samples) >= config.minSpeechMs

    private fun frameLevels(samples: FloatArray): DoubleArray {
        val count = samples.size / frameSamples
        return DoubleArray(count) { f ->
            var sum = 0.0
            val from = f * frameSamples
            for (i in from until from + frameSamples) {
                val s = samples[i].toDouble()
                sum += s * s
            }
            val rms = sqrt(sum / frameSamples)
            if (rms * 32768.0 < 1.0) EnergyVad.SILENCE_DBFS else max(EnergyVad.SILENCE_DBFS, 20.0 * log10(rms))
        }
    }

    companion object {
        const val FRAME_MS = 30
    }
}

/**
 * Removes texts Whisper is known to invent on silence or noise (subtitle/credit lines from its
 * training videos). Only phrases no spoken phone command would contain are listed, so a real
 * command is never dropped. Pure logic, unit-tested.
 */
object WhisperHallucinations {

    private val turkish = java.util.Locale.forLanguageTag("tr-TR")

    // Lower-case Turkish fragments seen in tur 2 (tiny/base/small) and widely reported for Whisper.
    private val phrases = listOf(
        "altyazı",
        "alt yazı",
        "m.k.",
        "betimleme",
        "trt tarafından",
        "abone ol",
        "izlediğiniz için",
        "bu videonun bir şey var",
        "amara.org",
        "subtitles by",
        "www.",
    )

    // Text that is only a bracketed sound tag: "[Müzik]", "(Alkış)", "*müzik*", "♪".
    private val soundTag = Regex("^\\s*[\\[(*♪](.*[\\])*♪])?\\s*\\.?\\s*$")

    /** True when [text] is a known made-up line, not something the user said. */
    fun isHallucination(text: String): Boolean {
        val t = text.trim()
        if (t.isEmpty()) return false
        if (soundTag.matches(t)) return true
        val lower = t.lowercase(turkish)
        return phrases.any { lower.contains(it) }
    }

    /** [text] unless it is a known hallucination, then "". */
    fun clean(text: String): String = if (isHallucination(text)) "" else text
}
