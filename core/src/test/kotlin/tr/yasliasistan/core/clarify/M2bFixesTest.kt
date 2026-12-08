package tr.yasliasistan.core.clarify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.decision.Action
import tr.yasliasistan.core.decision.Command
import tr.yasliasistan.core.decision.Decision
import tr.yasliasistan.core.decision.VolumeChange
import tr.yasliasistan.core.dialog.DialogEvent
import tr.yasliasistan.core.dialog.VoiceCommand
import tr.yasliasistan.core.dialog.VoiceCommands
import tr.yasliasistan.core.guide.GuideCommand
import tr.yasliasistan.core.guide.GuideCommands

/** M-2b: fixes of the errors found in the M-2 intent measurement (k31/k32, spoken "Dur", "sesi kız"). */
class M2bFixesTest {

    // --- 1. k31 / k32: mode answers while a task runs ---

    @Test
    fun k31AndK32AreSelfMode() {
        assertEquals(GuideCommand.SELF, GuideCommands.match("Bu nasıl yapılır, bana göster"))
        assertEquals(GuideCommand.SELF, GuideCommands.match("Ben yapayım, sen bana yol göster"))
        assertEquals(GuideCommand.SELF, GuideCommands.match("bana yol göster"))
        // Existing meanings unchanged.
        assertEquals(GuideCommand.DO_IT, GuideCommands.match("Sen yap"))
        assertEquals(GuideCommand.SELF, GuideCommands.match("bana göster"))
        // Never "sen yap" by accident, never inside a longer command.
        assertNull(GuideCommands.match("Bu nasıl yapılır, bana göster ve Ayşe'yi ara"))
        assertNull(GuideCommands.match("Kızıma yol göster"))
    }

    // --- 2. Spoken "Dur": recognizer sound-alikes only as the whole one-word utterance ---

    @Test
    fun loneSoundAlikesOfDurStop() {
        listOf("Buz.", "Duz.", "Düz.", "buz", "DÜZ").forEach {
            assertEquals("\"$it\"", VoiceCommand.STOP, VoiceCommands.match(it))
        }
    }

    @Test
    fun soundAlikesInsideASentenceDoNotStop() {
        listOf(
            "düz yazı yaz", "ekranı düz tut", "buz gibi", "lütfen düz", "düz düz", "buzdolabı", "düzelt", "Durum",
        ).forEach { assertNull("\"$it\"", VoiceCommands.match(it)) }
    }

    // --- 3. "Sesi kız" / "Sesi biz": one question instead of the volume panel ---

    @Test
    fun volumeWithMisheardVerbAsksDirection() {
        listOf("Sesi kız", "Sesi biz", "sesi kız lütfen").forEach { text ->
            val r = Harness().engine.clarify(Command(text))
            val d = (r as ClarificationEngine.Result.Resolved).decision
            assertTrue("$text -> $d", d is Decision.Ask)
            d as Decision.Ask
            assertEquals("Sesi açayım mı, kısayım mı?", d.text)
            assertEquals(2, d.candidates)
        }
    }

    @Test
    fun answerToDirectionQuestion() {
        val ask = (Harness().engine.clarify(Command("Sesi kız")) as ClarificationEngine.Result.Resolved).decision as Decision.Ask
        assertEquals(Action.AdjustVolume(VolumeChange.UP), (ask.pending.answer(Command("aç")) as Decision.Act).action)
        assertEquals(Action.AdjustVolume(VolumeChange.DOWN), (ask.pending.answer(Command("kıs")) as Decision.Act).action)
        assertEquals(Action.AdjustVolume(VolumeChange.DOWN), (ask.pending.answer(Command("sesi kısın")) as Decision.Act).action)
        assertEquals(Decision.Say(TestClarifyPhrases.cancelled()), ask.pending.answer(Command("hayır")))
        // Still unclear about the volume: the panel, never a second question (FG-06).
        assertEquals(Action.AdjustVolume(VolumeChange.SHOW), (ask.pending.answer(Command("sesi kız")) as Decision.Act).action)
        // Something else: a new command.
        assertNull(ask.pending.answer(Command("Ayşe'yi ara")))
    }

    @Test
    fun plainVolumeStillShowsPanelWithoutQuestion() {
        val c = Harness().coordinator
        assertEquals(DialogEvent.Proceeding(1, "VOLUME:null"), c.decide(1, "ses ayarı"))
        assertEquals(DialogEvent.Proceeding(2, "VOLUME:null"), c.decide(2, "zil sesi"))
        assertEquals(DialogEvent.Proceeding(3, "VOLUME:true"), c.decide(3, "sesi aç"))
        assertEquals(DialogEvent.Proceeding(4, "VOLUME:false"), c.decide(4, "telefonun sesini biraz kısar mısın"))
    }

    @Test
    fun directionQuestionGoesThroughCoordinatorAndAnswerActs() {
        val c = Harness().coordinator
        val first = c.decide(1, "Sesi biz")
        assertTrue("$first", first is DialogEvent.Replied && first.expectsAnswer)
        assertEquals(DialogEvent.Proceeding(2, "VOLUME:false"), c.decide(2, "kıs"))
        assertEquals(Action.AdjustVolume(VolumeChange.DOWN), c.takeAction(2))
    }
}
