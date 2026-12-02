package tr.yasliasistan.speech.whisper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SilenceGateTest {

    private val rate = 16_000
    private val gate = SilenceGate()

    /** [ms] of a 220 Hz tone whose RMS is [dbfs]. */
    private fun tone(dbfs: Double, ms: Int): FloatArray {
        val amplitude = Math.pow(10.0, dbfs / 20.0) * Math.sqrt(2.0)
        return FloatArray(rate * ms / 1000) { i -> (amplitude * sin(2 * PI * 220 * i / rate)).toFloat() }
    }

    private fun silence(ms: Int) = FloatArray(rate * ms / 1000)

    private fun join(vararg parts: FloatArray): FloatArray {
        val out = FloatArray(parts.sumOf { it.size })
        var pos = 0
        for (p in parts) {
            p.copyInto(out, pos)
            pos += p.size
        }
        return out
    }

    @Test
    fun digitalSilenceIsRejected() {
        assertFalse(gate.hasSpeech(silence(3_000)))
        assertEquals(0, gate.speechMs(silence(3_000)))
    }

    @Test
    fun quietRoomLikeTour2SilenceIsRejected() {
        // Tur 2 silence clips peaked at -59 dBFS.
        assertFalse(gate.hasSpeech(join(tone(-80.0, 1_000), tone(-59.0, 300), tone(-80.0, 1_700))))
    }

    @Test
    fun shortCommandPasses() {
        // "Dur": ~270 ms of voice around -30 dBFS inside a 1 s clip.
        assertTrue(gate.hasSpeech(join(silence(400), tone(-30.0, 270), silence(400))))
    }

    @Test
    fun normalCommandPasses() {
        assertTrue(gate.hasSpeech(join(silence(300), tone(-25.0, 1_200), silence(300))))
    }

    @Test
    fun clickShorterThanMinimumIsRejected() {
        // A 30 ms tap spread over two frames: onset reached, but far below 150 ms of speech.
        assertFalse(gate.hasSpeech(join(silence(1_000), tone(-20.0, 30), silence(1_000))))
    }

    @Test
    fun hangoverBridgesShortPauseBetweenWords() {
        val clip = join(silence(300), tone(-30.0, 90), silence(90), tone(-30.0, 90), silence(600))
        // 90 + 90 (bridged pause) + 90 = 270 ms; the trailing silence is not speech.
        assertEquals(270, gate.speechMs(clip))
    }

    @Test
    fun steadyNoiseWithoutVoiceIsRejected() {
        // A fan at -40 dBFS for the whole clip: above the absolute minimum, but never above its own quiet level.
        assertFalse(gate.hasSpeech(tone(-40.0, 3_000)))
    }

    @Test
    fun voiceOverSteadyNoisePasses() {
        assertTrue(gate.hasSpeech(join(tone(-40.0, 1_000), tone(-22.0, 600), tone(-40.0, 1_000))))
    }

    @Test
    fun knownSubtitleLinesAreHallucinations() {
        listOf(
            "Altyazı M.K.",
            "Bu dizinin betimlemesi TRT tarafından Sesli Betimleme Derneğine yaptırılmıştır.",
            "Bu videonun bir şey var.",
            "İzlediğiniz için teşekkürler.",
            "[Müzik]",
            "(Alkış)",
            "♪",
        ).forEach { assertTrue(it, WhisperHallucinations.isHallucination(it)) }
        assertEquals("", WhisperHallucinations.clean("Altyazı M.K."))
    }

    @Test
    fun realCommandsAreKept() {
        listOf(
            "Ayarları aç",
            "Kızıma mesaj yaz, akşam yemeğe geliyorum de",
            "Bu videoyu kızıma gönder",
            "Teşekkürler",
            "Ayşe'yi (kızımı) ara",
            "Sen yap",
            "Dur",
        ).forEach { assertFalse(it, WhisperHallucinations.isHallucination(it)) }
        assertEquals("Sen yap", WhisperHallucinations.clean("Sen yap"))
    }
}
