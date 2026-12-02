package tr.yasliasistan.speech.asr

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import tr.yasliasistan.core.asr.AsrCommandSet
import tr.yasliasistan.core.asr.AsrCsv
import tr.yasliasistan.core.asr.AsrResult
import tr.yasliasistan.core.asr.AsrSetup
import tr.yasliasistan.core.asr.AsrSummary
import tr.yasliasistan.core.asr.AsrTiming
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * A2-5b: the system ON-DEVICE recognizer with the LIVE microphone (debug test APK only, never in
 * the app). The system recognizer could not be fed from files on the A15 (tour 1), so the
 * 40 commands are read aloud by the person holding the phone, one prompt at a time, plus a few
 * turns where they stay silent (hallucination check).
 *
 * Only `createOnDeviceSpeechRecognizer` is used (NFG-16/17). No audio is stored by us; only the
 * recognized text of the made-up commands and timings are written to
 * `Android/data/tr.yasliasistan.speech.test/files/asr-olcum/<run>/` (same files as AsrBenchmarkTest),
 * which tools/asr-canli-olcum.ps1 pulls and then deletes from the phone.
 *
 * Skipped unless started with `-e canli 1`. Arguments: `run`, `limit` (1-40), `from` (first
 * command number, 1-based), `silent` (silent turns, default 5), `prepMs` (pause before each prompt).
 */
@RunWith(AndroidJUnit4::class)
class SystemLiveMicTest {

    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val main = Handler(Looper.getMainLooper())

    @Test
    fun measureLive() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("canlı ölçüm yalnız '-e canli 1' ile çalışır", args.getString("canli") == "1")
        assumeTrue("API 31+ gerekli", Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        val run = args.getString("run").orEmpty().ifEmpty { SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date()) }
        val from = (args.getString("from")?.toIntOrNull() ?: 1).coerceIn(1, AsrCommandSet.COMMANDS.size)
        val limit = (args.getString("limit")?.toIntOrNull() ?: AsrCommandSet.COMMANDS.size).coerceIn(0, AsrCommandSet.COMMANDS.size)
        val silent = (args.getString("silent")?.toIntOrNull() ?: 5).coerceIn(0, 10)
        val prepMs = (args.getString("prepMs")?.toLongOrNull() ?: 1_500L).coerceIn(500L, 10_000L)
        val outDir = File(context.getExternalFilesDir("asr-olcum"), run).apply { mkdirs() }

        val turns = AsrCommandSet.COMMANDS.drop(from - 1).take(limit).map {
            Turn(it.id, it.text, "canli-mikrofon")
        } + (1..silent).map { Turn("s" + it.toString().padStart(2, '0'), "", "canli-sessiz") }

        val setup = AsrSetup("system", "android-ondevice", "canli-mikrofon")
        val rows = mutableListOf<AsrResult>()
        val notes = mutableListOf<String>()
        ActivityScenario.launch(LivePromptActivity::class.java).use { scenario ->
            fun show(msg: String, color: Int) = scenario.onActivity { it.show(msg, color) }
            show("Ölçüm başlıyor.\nHer yeşil ekranda yazanı normal sesle okuyun.", Color.DKGRAY)
            SystemClock.sleep(3_000)
            turns.forEachIndexed { i, t ->
                val head = "${i + 1}/${turns.size}  ${t.id}"
                val sayText = if (t.reference.isEmpty()) "SESSİZ KALIN\n(hiçbir şey söylemeyin)" else "\"${t.reference}\""
                show("$head\nHazırlanın...\n\n$sayText", Color.DKGRAY)
                SystemClock.sleep(prepMs)
                val outcome = listen { show("$head\nŞİMDİ SÖYLEYİN\n\n$sayText", if (t.reference.isEmpty()) Color.rgb(90, 60, 0) else Color.rgb(0, 110, 40)) }
                show("$head\nTamam", Color.DKGRAY)
                val error = if (outcome.error == "no_match") "" else outcome.error
                val timing = AsrTiming(audioMs = outcome.speechMs, processMs = outcome.afterEndMs, vad = "canli")
                rows += AsrResult(run, setup, tr.yasliasistan.core.asr.AsrClip(t.id, "canli", t.condition, t.reference), timing, outcome.text, error)
                // Logged text is a made-up test command; debug test APK only.
                Log.i(TAG, "${t.id} ready=${outcome.readyMs} ms after_end=${outcome.afterEndMs} ms err=${outcome.error}")
                if (outcome.error == "error_$ERROR_INSUFFICIENT_PERMISSIONS") {
                    notes += "mikrofon izni yok (pm grant ... RECORD_AUDIO); ölçüm durdu"
                    write(outDir, rows, notes, run, from, limit, silent)
                    return@use
                }
                write(outDir, rows, notes, run, from, limit, silent)
            }
            show("Bitti. Teşekkürler.", Color.DKGRAY)
            SystemClock.sleep(1_000)
        }
        write(outDir, rows, notes, run, from, limit, silent)
        Log.i(TAG, "done run=$run rows=${rows.size}")
        assertTrue("hiç tur ölçülemedi: ${notes.joinToString()}", rows.isNotEmpty())
    }

    private class Turn(val id: String, val reference: String, val condition: String)

    private class Outcome(
        val text: String,
        val error: String,
        /** Start of listening to ready-for-speech (mic open). */
        val readyMs: Long,
        /** Recognizer's end-of-speech to final text (0 if no end-of-speech event). */
        val afterEndMs: Long,
        /** Recognizer's beginning- to end-of-speech, as an estimate of the spoken length. */
        val speechMs: Long,
    )

    /** One live turn: opens the mic through the on-device recognizer and waits for the final text. */
    private fun listen(onReady: () -> Unit): Outcome {
        val done = CountDownLatch(1)
        var text = ""
        var error = ""
        var readyAt = 0L
        var beginAt = 0L
        var endAt = 0L
        var finishedAt = 0L
        var recognizer: SpeechRecognizer? = null
        val startedAt = SystemClock.elapsedRealtime()
        main.post {
            val rec = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            recognizer = rec
            rec.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    readyAt = SystemClock.elapsedRealtime()
                    onReady()
                }
                override fun onBeginningOfSpeech() { beginAt = SystemClock.elapsedRealtime() }
                override fun onEndOfSpeech() { endAt = SystemClock.elapsedRealtime() }
                override fun onResults(results: Bundle?) {
                    text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    finishedAt = SystemClock.elapsedRealtime()
                    done.countDown()
                }
                override fun onError(code: Int) {
                    error = if (code == SpeechRecognizer.ERROR_NO_MATCH || code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) "no_match" else "error_$code"
                    finishedAt = SystemClock.elapsedRealtime()
                    done.countDown()
                }
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit // raw audio is never kept
                override fun onPartialResults(partialResults: Bundle?) = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })
            rec.startListening(intent())
        }
        val answered = done.await(TIMEOUT_S, TimeUnit.SECONDS)
        val destroyed = CountDownLatch(1)
        main.post {
            recognizer?.cancel()
            recognizer?.destroy()
            destroyed.countDown()
        }
        destroyed.await(5, TimeUnit.SECONDS)
        if (!answered) return Outcome("", "timeout", 0, 0, 0)
        val ready = if (readyAt > 0) readyAt - startedAt else 0
        val afterEnd = if (endAt in 1..finishedAt) finishedAt - endAt else 0
        val speech = if (beginAt in 1..endAt) endAt - beginAt else 0
        return Outcome(text, error, ready, afterEnd, speech)
    }

    private fun intent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
    }

    private fun write(dir: File, rows: List<AsrResult>, notes: List<String>, run: String, from: Int, limit: Int, silent: Int) {
        File(dir, "sonuclar.csv").writeText(AsrCsv.format(rows))
        val summary = AsrSummary.summarize(rows)
        File(dir, "ozet.csv").writeText(AsrSummary.csv(summary))
        File(dir, "ozet.md").writeText(AsrSummary.markdown(summary))
        val info = listOf(
            "cihaz=${Build.MANUFACTURER} ${Build.MODEL} android=${Build.VERSION.RELEASE} sdk=${Build.VERSION.SDK_INT}",
            "kip=canli-mikrofon (A2-5b) calistirma=$run baslangic=$from komut=$limit sessiz=$silent",
            "sure sutunu: tanıyıcının konuşma sonu olayından son metne kadar (ms); ses suresi: konuşma başı-sonu olayları arası (tahmin)",
        ) + notes.map { "sorun: $it" }
        File(dir, "bilgi.txt").writeText(info.joinToString("\n", postfix = "\n"))
    }

    private companion object {
        const val TAG = "G13Canli"
        const val TIMEOUT_S = 15L
        const val ERROR_INSUFFICIENT_PERMISSIONS = 9
    }
}
