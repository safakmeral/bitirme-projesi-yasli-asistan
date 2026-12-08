package tr.yasliasistan.core.olcum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import tr.yasliasistan.core.clarify.ClarificationEngine
import tr.yasliasistan.core.clarify.ClarificationRule
import tr.yasliasistan.core.clarify.PersonIntent
import tr.yasliasistan.core.clarify.TestClarifyPhrases
import tr.yasliasistan.core.clarify.TestDecisionPhrases
import tr.yasliasistan.core.contacts.ContactAccess
import tr.yasliasistan.core.contacts.ContactBook
import tr.yasliasistan.core.contacts.ContactFinder
import tr.yasliasistan.core.contacts.ContactMatch
import tr.yasliasistan.core.context.ConversationContext
import tr.yasliasistan.core.context.TestExplainPhrases
import tr.yasliasistan.core.decision.Action
import tr.yasliasistan.core.decision.Command
import tr.yasliasistan.core.decision.DecisionCoordinator
import tr.yasliasistan.core.decision.DecisionEngine
import tr.yasliasistan.core.decision.InstalledApp
import tr.yasliasistan.core.decision.RuleLayer
import tr.yasliasistan.core.decision.rules.OpenAppRule
import tr.yasliasistan.core.dialog.ConfirmationParser
import tr.yasliasistan.core.dialog.DialogEvent
import tr.yasliasistan.core.dialog.VoiceCommand
import tr.yasliasistan.core.dialog.VoiceCommands
import tr.yasliasistan.core.guide.GuideCommand
import tr.yasliasistan.core.guide.GuideCommands
import tr.yasliasistan.core.masking.ContactName
import tr.yasliasistan.core.text.TurkishText
import java.io.File
import java.util.Locale

/**
 * M-2 measurement runner (08.12.2026): text -> intent through the on-device rule layer (no cloud),
 * and name -> contact with the G-36 matcher on a made-up address book. Inputs: the 40 reference
 * commands with their labels (docs/olcum/niyet-etiketleri.tsv) and the recorded ASR outputs of
 * tours 1 and 2. Measurement only: no product code is changed or stubbed beyond the test phrases.
 *
 * Output goes to core/build/olcum/niyet-ad/; with the environment variable NIYET_OLCUM_CIKTI set to
 * a folder it is also written there (the report folder under docs/olcum/sonuclar/).
 */
class NiyetAdOlcumuTest {

    // ---------------------------------------------------------------- inputs

    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }
        .first { File(it, "settings.gradle.kts").exists() }

    private fun tsv(path: String): List<List<String>> = File(root, path).readLines(Charsets.UTF_8)
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .drop(1) // header
        .map { it.split('\t') }

    private data class Label(
        val id: String, val context: String, val support: String, val meaning: String,
        val expected: List<String>, val person: String, val note: String,
    )

    private val labels: List<Label> = tsv("docs/olcum/niyet-etiketleri.tsv").map { c ->
        Label(c[0], c[1], c[2], c[3], c[4].split(';').map(String::trim), c.getOrElse(5) { "" }, c.getOrElse(6) { "" })
    }

    private val book: List<ContactName> = tsv("docs/olcum/ad-rehber-uydurma.tsv").map { ContactName(it[0], it[1]) }
    private val idByName = book.associate { it.displayName to it.id }

    /** A Galaxy-like launcher list (labels only; packages are common Android ones or made up). */
    private val apps = listOf(
        InstalledApp("Ayarlar", "com.android.settings", "a"),
        InstalledApp("WhatsApp", "com.whatsapp", "a"),
        InstalledApp("Kamera", "com.sec.android.app.camera", "a"),
        InstalledApp("Galeri", "com.sec.android.gallery3d", "a"),
        InstalledApp("Hava Durumu", "com.example.weather", "a"),
        InstalledApp("Saat", "com.sec.android.app.clockpackage", "a"),
        InstalledApp("Telefon", "com.samsung.android.dialer", "a"),
        InstalledApp("Mesajlar", "com.samsung.android.messaging", "a"),
        InstalledApp("Rehber", "com.samsung.android.app.contacts", "a"),
        InstalledApp("Takvim", "com.samsung.android.calendar", "a"),
        InstalledApp("Hesap Makinesi", "com.sec.android.app.popupcalculator", "a"),
        InstalledApp("YouTube", "com.google.android.youtube", "a"),
        InstalledApp("Chrome", "com.android.chrome", "a"),
        InstalledApp("Haritalar", "com.google.android.apps.maps", "a"),
        InstalledApp("Örnek Bank", "com.example.bank", "a"),
    )

    private val contactBook = ContactBook.of(book)
    private val access = object : ContactAccess {
        override fun isGranted() = true
        override fun book() = contactBook
    }

    private data class Source(val name: String, val path: String, val engine: String, val condition: String, val note: String)

    private val sources = listOf(
        Source("tur1-tts-tiny-temiz", "kanit/asr-tur1-tts-2026-11-30/sonuclar.csv", "whisper", "temiz", "TTS sesi, Whisper tiny"),
        Source("tur1-tts-tiny-gurultulu", "kanit/asr-tur1-tts-2026-11-30/sonuclar.csv", "whisper", "gurultulu", "TTS sesi + TV gürültüsü (SNR 5 dB), tiny"),
        Source("tur2-insan-tiny", "docs/olcum/sonuclar/tur2-insan/sonuclar.csv", "whisper", "temiz", "öğrencinin sesi, tiny"),
        Source("tur2-insan-base", "docs/olcum/sonuclar/tur2-insan-base/sonuclar.csv", "whisper", "temiz", "öğrencinin sesi, base"),
        Source("tur2-insan-small", "docs/olcum/sonuclar/tur2-insan-small/sonuclar.csv", "whisper", "temiz", "öğrencinin sesi, small"),
        Source("g42-sessizlik-base", "docs/olcum/sonuclar/g42-sessizlik-base/sonuclar.csv", "whisper", "temiz", "öğrencinin sesi, base (G-42 sonrası tekrar)"),
    )

    // ---------------------------------------------------------------- pipeline

    private class Outcome(val label: String, val behaviour: String, val question: String = "")

    private fun pipeline(): Pair<DecisionCoordinator, ConversationContext> {
        val clarify = ClarificationEngine(ContactFinder(access), { apps }, TestClarifyPhrases)
        val engine = DecisionEngine(RuleLayer(listOf(ClarificationRule(clarify), OpenAppRule { apps })))
        val context = ConversationContext(TestExplainPhrases)
        return DecisionCoordinator(engine, TestDecisionPhrases, context = context) to context
    }

    /** What the device does with [text] in the dialog [context] (fresh session each time). */
    private fun interpret(text: String, context: String): Outcome {
        if (text.isBlank()) return Outcome("BOS", "RET")
        // G-17: fixed commands come first in every state (DialogMachine.onInput).
        VoiceCommands.match(text)?.let { return Outcome("SABIT:" + fixedName(it), "SABIT") }
        if (context == "ONAY") {
            return when (ConfirmationParser.parse(text)) {
                ConfirmationParser.Answer.YES -> Outcome("ONAY:EVET", "YANIT")
                ConfirmationParser.Answer.NO -> Outcome("ONAY:HAYIR", "YANIT")
                // A soft yes counts only for Low risk; the demo task is Medium: asked again.
                ConfirmationParser.Answer.SOFT_YES -> Outcome("ONAY:YUMUSAK", "SORU", "ONAY_TEKRAR")
                ConfirmationParser.Answer.UNCLEAR -> Outcome("ONAY:BELIRSIZ", "SORU", "ONAY_TEKRAR")
            }
        }
        if (context == "KIP") {
            when (GuideCommands.match(text)) {
                GuideCommand.DO_IT -> return Outcome("KIP:SEN_YAP", "YANIT")
                GuideCommand.SELF -> return Outcome("KIP:BEN_YAPAYIM", "YANIT")
                GuideCommand.HELP -> return Outcome("KIP:YARDIM", "YANIT")
                null -> Unit // not a mode word: handled as a new command
            }
        }
        return command(text)
    }

    private fun command(text: String): Outcome {
        val (coordinator, context) = pipeline()
        val cmd = Command(text)
        // The coordinator answers "neden" first (G-39); fresh context = nothing done yet.
        if (context.explanation(cmd) != null) return Outcome("SABIT:NEDEN", "SABIT")
        val kind = PersonIntent.parse(cmd.tokens)?.takeIf { it !== PersonIntent.UNSUPPORTED }?.kind?.let(::kindName) ?: "?"
        return when (val e = coordinator.decideTraced(1, text).event) {
            is DialogEvent.Proceeding -> Outcome(actionLabel(coordinator.takeAction(1)), "DOGRUDAN")
            is DialogEvent.Understood -> Outcome(actionLabel(coordinator.takeAction(1)), "ONAYLI")
            is DialogEvent.Replied -> if (!e.expectsAnswer) Outcome("RET", "RET") else question(coordinator, e.text, kind)
            else -> Outcome("DIGER:" + e::class.simpleName, "RET")
        }
    }

    /** A clarification question; the message-app question is answered "normal mesaj" to see the person. */
    private fun question(coordinator: DecisionCoordinator, text: String, kind: String): Outcome = when {
        text.startsWith("WHICH_APP:") -> {
            val next = coordinator.decideTraced(2, "normal mesaj").event
            val action = if (next is DialogEvent.Understood || next is DialogEvent.Proceeding) coordinator.takeAction(2) else null
            Outcome(actionLabel(action), "SORU", "KANAL")
        }
        text.startsWith("CHOOSE:") -> {
            val ids = text.removePrefix("CHOOSE:").split('|').map { idByName[it] ?: "?" }.sorted()
            Outcome("$kind:SEC(${ids.joinToString(",")})", "SORU", "KISI_SEC")
        }
        text.startsWith("TOO_MANY:") -> Outcome("$kind:COK", "SORU", "KISI_COK")
        text == "NOT_FOUND" -> Outcome("$kind:YOK", "SORU", "KISI_YOK")
        text.startsWith("WHOM") -> Outcome("$kind:KIM", "SORU", "KIM")
        text.startsWith("WHICH:") -> Outcome("AC:SEC(${text.removePrefix("WHICH:").replace('|', ',')})", "SORU", "UYGULAMA_SEC")
        text == "TOO_MANY_APPS" -> Outcome("AC:COK", "SORU", "UYGULAMA_COK")
        else -> Outcome("SORU:?", "SORU", "DIGER")
    }

    private fun kindName(kind: PersonIntent.Kind) = when (kind) {
        PersonIntent.Kind.CALL -> "ARA"
        PersonIntent.Kind.MESSAGE -> "MESAJ"
        PersonIntent.Kind.PHOTO -> "FOTO"
    }

    private fun actionLabel(action: Action?): String = when (action) {
        null -> "RET"
        is Action.OpenApp -> "AC:" + action.app.label
        is Action.CallContact -> "ARA:" + action.contact.id
        is Action.MessageContact -> "MESAJ:" + action.contact.id
        is Action.SendPhoto -> "FOTO:" + action.contact.id + if (action.guide) ":REHBER" else ""
        is Action.AdjustVolume -> "SES:" + action.change
        is Action.OpenSystemScreen -> "EKRAN:" + action.screen + if (action.guide) ":REHBER" else ""
        is Action.RunPlan -> "PLAN"
        Action.RequestContactsPermission -> "IZIN"
    }

    private fun fixedName(c: VoiceCommand) = when (c) {
        VoiceCommand.STOP -> "DUR"
        VoiceCommand.REMEMBERED -> "HATIRLADIM"
        VoiceCommand.RESTART -> "BASTAN"
        VoiceCommand.REPEAT -> "TEKRAR"
        VoiceCommand.WHY -> "NEDEN"
        VoiceCommand.SLOWER -> "YAVAS"
    }

    // ---------------------------------------------------------------- scoring

    private class Row(
        val source: String, val id: String, val label: Label, val text: String, val asrWrong: Boolean,
        val outcome: Outcome, val status: String, val critical: Boolean,
    ) {
        var cause = ""
        var affects = ""
    }

    private fun kindOf(label: String) = label.substringBefore(':')

    /** DOGRU / SORU / KACIRMA / BOS / YANLIS; critical = a wrong, state-changing action without a question first. */
    private fun score(label: Label, o: Outcome): Pair<String, Boolean> {
        if (o.label in label.expected) return "DOGRU" to false
        if (o.label == "BOS") return "BOS" to false
        if (o.behaviour == "SORU") return "SORU" to false
        if (o.label == "RET") return "KACIRMA" to false
        // Showing the volume panel (SES:SHOW) changes nothing on the phone, so it is not critical.
        val critical = (o.behaviour == "DOGRUDAN" && o.label != "SES:SHOW") || o.label == "ONAY:EVET" || o.label == "KIP:SEN_YAP"
        return "YANLIS" to critical
    }

    private fun evaluate(source: String, label: Label, text: String, asrWrong: Boolean): Row {
        val o = interpret(text, label.context)
        val (status, critical) = score(label, o)
        return Row(source, label.id, label, text, asrWrong, o, status, critical)
    }

    // ---- names

    private class NameRow(
        val source: String, val id: String, val query: String, val words: String, val truth: String,
        val result: String, val exact: String, val status: String,
    )

    private fun nameWords(text: String): List<String> = PersonIntent.personWords(TurkishText.tokens(text))

    private fun matchName(source: String, id: String, text: String, truth: String): NameRow {
        val words = nameWords(text)
        val m = if (words.isEmpty()) ContactMatch.None else contactBook.matcher.match(words.joinToString(" "))
        val (result, exact) = when (m) {
            is ContactMatch.One -> m.contact.id to m.exact.toString()
            is ContactMatch.Several -> "SEC(" + m.options.map { it.id }.sorted().joinToString(",") + ")" to ""
            is ContactMatch.TooMany -> "COK(${m.count})" to ""
            ContactMatch.None -> "YOK" to ""
        }
        return NameRow(source, id, text, words.joinToString(" "), truth, result, exact, nameStatus(truth, m))
    }

    /**
     * DOGRU: the right single person. SORU_DOGRU: real ambiguity asked with all candidates.
     * GEREKSIZ_SORU: a "which one?" for a single person. YANLIS_ESLESME: another person silently,
     * or a person for a name that is not in the book. KACIRMA: a person in the book not found.
     * DOGRU_RET: a name that is not in the book, not matched. SORU_EKSIK: asked, a candidate missing.
     */
    private fun nameStatus(truth: String, m: ContactMatch): String {
        if (truth == "YOK") return when (m) {
            ContactMatch.None -> "DOGRU_RET"
            is ContactMatch.One -> "YANLIS_ESLESME"
            else -> "GEREKSIZ_SORU"
        }
        if (',' in truth) {
            val people = truth.split(',').toSet()
            return when (m) {
                is ContactMatch.Several -> if (m.options.map { it.id }.containsAll(people)) "SORU_DOGRU" else "SORU_EKSIK"
                is ContactMatch.TooMany -> "SORU_DOGRU"
                is ContactMatch.One -> "YANLIS_ESLESME"
                ContactMatch.None -> "KACIRMA"
            }
        }
        val same = truth.split('/').toSet()
        return when (m) {
            is ContactMatch.One -> if (m.contact.id in same) "DOGRU" else "YANLIS_ESLESME"
            is ContactMatch.Several, is ContactMatch.TooMany -> "GEREKSIZ_SORU"
            ContactMatch.None -> "KACIRMA"
        }
    }

    // ---------------------------------------------------------------- ASR input

    private class AsrRow(val clip: String, val hypothesis: String, val werTurkish: String, val error: String)

    private fun readAsr(s: Source): List<AsrRow> {
        val lines = parseCsv(File(root, s.path).readText(Charsets.UTF_8))
        val h = lines.first()
        fun col(name: String) = h.indexOf(name).also { require(it >= 0) { "column $name missing in ${s.path}" } }
        val engine = col("engine"); val condition = col("condition"); val clip = col("clip")
        val hyp = col("hypothesis"); val wer = col("err_turkce"); val err = col("error")
        return lines.drop(1).filter { it.size == h.size && it[engine] == s.engine && it[condition] == s.condition }
            .filter { it[clip].startsWith("k") }
            .map { AsrRow(it[clip].take(3), it[hyp], it[wer], it[err]) }
    }

    /** Minimal RFC 4180 reader (quoted fields, doubled quotes, commas and newlines in quotes). */
    private fun parseCsv(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (quoted) {
                if (ch == '"' && i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ }
                else if (ch == '"') quoted = false
                else field.append(ch)
            } else when (ch) {
                '"' -> quoted = true
                ',' -> { row += field.toString(); field.clear() }
                '\r' -> Unit
                '\n' -> { row += field.toString(); field.clear(); rows += row; row = mutableListOf() }
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row += field.toString(); rows += row }
        return rows
    }

    // ---------------------------------------------------------------- the run

    @Test
    fun scoringRules() {
        val l = Label("x", "KOMUT", "destekli", "-", listOf("ARA:c01"), "", "")
        assertEquals("DOGRU" to false, score(l, Outcome("ARA:c01", "ONAYLI")))
        assertEquals("YANLIS" to false, score(l, Outcome("ARA:c02", "ONAYLI")))
        assertEquals("YANLIS" to true, score(l, Outcome("AC:Ayarlar", "DOGRUDAN")))
        assertEquals("YANLIS" to false, score(l, Outcome("SES:SHOW", "DOGRUDAN")))
        assertEquals("SORU" to false, score(l, Outcome("ARA:YOK", "SORU")))
        assertEquals("KACIRMA" to false, score(l, Outcome("RET", "RET")))
        assertEquals("YANLIS_ESLESME", nameStatus("YOK", ContactMatch.One(book[0], exact = false)))
        assertEquals("SORU_DOGRU", nameStatus("c01,c02", ContactMatch.Several(listOf(book[0], book[1]))))
        assertEquals("DOGRU", nameStatus("c09/c16", ContactMatch.One(book.first { it.id == "c16" }, exact = true)))
    }

    @Test
    fun runMeasurement() {
        assertEquals(40, labels.size)
        assertEquals((1..40).map { "k%02d".format(it) }, labels.map { it.id })
        assertTrue(book.isNotEmpty())
        val byId = labels.associateBy { it.id }
        val reference = tr.yasliasistan.core.asr.AsrCommandSet.COMMANDS.associate { it.id to it.text }
        assertEquals(40, reference.size)

        // 1) intent on the reference text
        val rows = mutableListOf<Row>()
        labels.forEach { rows += evaluate("referans-metin", it.id.let(byId::getValue), reference.getValue(it.id), false) }
        val refStatus = rows.associate { it.id to it }
        rows.forEach { r ->
            if (r.status != "DOGRU") {
                r.cause = if (kindOf(r.outcome.label) == kindOf(r.label.expected.first()) && r.outcome.label != "RET") "ad" else "anlama"
            }
        }

        // 2) the chain ASR -> intent
        val asrCounts = linkedMapOf<String, Int>()
        for (s in sources) {
            val asr = readAsr(s)
            asrCounts[s.name] = asr.size
            assertEquals("${s.name}: 40 command clips", 40, asr.size)
            for (a in asr) {
                val label = byId.getValue(a.clip)
                val r = evaluate(s.name, label, a.hypothesis, a.werTurkish != "0" && a.werTurkish.isNotEmpty())
                if (r.status != "DOGRU") {
                    val ref = refStatus.getValue(a.clip)
                    val sameText = TurkishText.normalize(a.hypothesis) == TurkishText.normalize(reference.getValue(a.clip))
                    r.cause = if (ref.status != "DOGRU" || sameText) ref.cause.ifEmpty { "anlama" } else "ASR"
                    r.affects = if (kindOf(r.outcome.label) == kindOf(label.expected.first()) && r.outcome.label != "RET") "slot" else "niyet"
                }
                rows += r
            }
        }

        // 3) names: reference commands, ASR outputs of the same commands, written variants
        val names = mutableListOf<NameRow>()
        val personLabels = labels.filter { it.person.isNotEmpty() }
        personLabels.forEach { names += matchName("referans-metin", it.id, reference.getValue(it.id), it.person) }
        for (s in sources) {
            readAsr(s).filter { byId.getValue(it.clip).person.isNotEmpty() }
                .forEach { names += matchName(s.name, it.clip, it.hypothesis, byId.getValue(it.clip).person) }
        }
        tsv("docs/olcum/ad-sorgulari.tsv").forEach { names += matchName("yazili-varyant", it[0], it[1], it[2]) }

        write(rows, names)
    }

    // ---------------------------------------------------------------- output

    private fun pct(a: Int, n: Int) = if (n == 0) "-" else String.format(Locale.ROOT, "%%%.1f", 100.0 * a / n)

    private fun csvField(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    private fun write(rows: List<Row>, names: List<NameRow>) {
        val out = mutableMapOf<String, String>()
        out["niyet-sonuclar.csv"] = buildString {
            appendLine("kaynak,kimlik,destek,baglam,metin,beklenen,sonuc,davranis,soru_turu,durum,kritik,asr_hatali,neden,etkilenen")
            rows.forEach { r ->
                appendLine(listOf(r.source, r.id, r.label.support, r.label.context, r.text, r.label.expected.joinToString(";"),
                    r.outcome.label, r.outcome.behaviour, r.outcome.question, r.status, if (r.critical) "1" else "0",
                    if (r.asrWrong) "1" else "0", r.cause, r.affects).joinToString(",", transform = ::csvField))
            }
        }
        out["ad-sonuclar.csv"] = buildString {
            appendLine("kaynak,kimlik,sorgu,ad_kelimeleri,dogru_kisi,sonuc,tam_eslesme,durum")
            names.forEach { n ->
                appendLine(listOf(n.source, n.id, n.query, n.words, n.truth, n.result, n.exact, n.status).joinToString(",", transform = ::csvField))
            }
        }
        val summary = summaries(rows)
        out["ozet.csv"] = buildString {
            appendLine("kaynak,n,dogru,soru,kacirma,bos,yanlis,yanlis_dogrudan,yanlis_onayli,yanlis_sabit_yanit,kritik,destekli_n,destekli_dogru,neden_asr,neden_anlama,neden_ad")
            summary.forEach { appendLine(it.csv()) }
        }
        out["ozet.md"] = markdown(rows, names, summary)

        val targets = listOfNotNull(File(root, "core/build/olcum/niyet-ad"), System.getenv("NIYET_OLCUM_CIKTI")?.let(::File))
        for (dir in targets) {
            dir.mkdirs()
            out.forEach { (name, text) -> File(dir, name).writeText(text, Charsets.UTF_8) }
        }
    }

    private class Summary(
        val source: String, val n: Int, val ok: Int, val asked: Int, val missed: Int, val empty: Int, val wrong: Int,
        val wrongDirect: Int, val wrongConfirmed: Int, val wrongOther: Int, val critical: Int,
        val supportedN: Int, val supportedOk: Int, val asr: Int, val understanding: Int, val name: Int,
    ) {
        fun csv() = listOf(source, n, ok, asked, missed, empty, wrong, wrongDirect, wrongConfirmed, wrongOther, critical,
            supportedN, supportedOk, asr, understanding, name).joinToString(",")
    }

    private fun summaries(rows: List<Row>): List<Summary> = rows.groupBy { it.source }.map { (source, rs) ->
        val wrong = rs.filter { it.status == "YANLIS" }
        val supported = rs.filter { it.label.support != "desteklenmiyor" }
        Summary(
            source, rs.size, rs.count { it.status == "DOGRU" }, rs.count { it.status == "SORU" },
            rs.count { it.status == "KACIRMA" }, rs.count { it.status == "BOS" }, wrong.size,
            wrong.count { it.outcome.behaviour == "DOGRUDAN" }, wrong.count { it.outcome.behaviour == "ONAYLI" },
            wrong.count { it.outcome.behaviour == "SABIT" || it.outcome.behaviour == "YANIT" }, rs.count { it.critical },
            supported.size, supported.count { it.status == "DOGRU" },
            rs.count { it.cause == "ASR" }, rs.count { it.cause == "anlama" }, rs.count { it.cause == "ad" },
        )
    }

    private fun markdown(rows: List<Row>, names: List<NameRow>, summary: List<Summary>): String = buildString {
        appendLine("# Niyet ve ad eşleştirme ölçümü: sonuç özeti (08.12.2026)")
        appendLine()
        appendLine("Üreten: `core/src/test/kotlin/tr/yasliasistan/core/olcum/NiyetAdOlcumuTest.kt` (JVM, telefon yok, bulut yok). Yöntem ve sınırlar: `docs/olcum/niyet-ad-olcumu-2026-12-08.md`.")
        appendLine()
        appendLine("## 1. Niyet (metin -> cihaz içi kural katmanı), 40 komut")
        appendLine()
        appendLine("| Kaynak | Doğru | Soru sordu | Kaçırdı (yapamıyorum) | Boş metin | Yanlış eylem | - doğrudan | - onay sorulu | - sabit/yanıt | Kritik | Desteklenen komutlarda doğru |")
        appendLine("|---|---|---|---|---|---|---|---|---|---|---|")
        summary.forEach { s ->
            appendLine("| ${s.source} | ${s.ok}/${s.n} (${pct(s.ok, s.n)}) | ${s.asked} (${pct(s.asked, s.n)}) | ${s.missed} | ${s.empty} | ${s.wrong} (${pct(s.wrong, s.n)}) | ${s.wrongDirect} | ${s.wrongConfirmed} | ${s.wrongOther} | ${s.critical} | ${s.supportedOk}/${s.supportedN} (${pct(s.supportedOk, s.supportedN)}) |")
        }
        appendLine()
        appendLine("Kritik = soru/onay olmadan telefonda bir şeyi değiştiren yanlış iş (doğrudan eylem, yanlış \"evet\" ya da yanlış \"sen yap\"). Ses panelini yalnız göstermek (SES:SHOW) hiçbir şeyi değiştirmediği için kritik sayılmaz.")
        appendLine()
        appendLine("## 2. Hata nedeni (doğru olmayan satırlar)")
        appendLine()
        appendLine("| Kaynak | ASR | anlama (doğru metinde de yanlış) | ad (doğru metinde kişi yanlış) |")
        appendLine("|---|---|---|---|")
        summary.forEach { appendLine("| ${it.source} | ${it.asr} | ${it.understanding} | ${it.name} |") }
        appendLine()
        appendLine("## 3. Komut x kaynak (D doğru, S soru, K kaçırdı, B boş, Y yanlış, Y! kritik)")
        appendLine()
        val srcs = rows.map { it.source }.distinct()
        appendLine("| Kimlik | Destek | " + srcs.joinToString(" | ") + " |")
        appendLine("|---|---|" + srcs.joinToString("") { "---|" })
        rows.groupBy { it.id }.forEach { (id, rs) ->
            val bySrc = rs.associateBy { it.source }
            appendLine("| $id | ${rs.first().label.support} | " + srcs.joinToString(" | ") { src ->
                val r = bySrc[src] ?: return@joinToString "-"
                when (r.status) {
                    "DOGRU" -> "D"; "SORU" -> "S"; "KACIRMA" -> "K"; "BOS" -> "B"
                    else -> if (r.critical) "Y!" else "Y"
                }
            } + " |")
        }
        appendLine()
        appendLine("## 4. Yanlış eylemler (tümü)")
        appendLine()
        appendLine("| Kaynak | Kimlik | Tanınan metin | Beklenen | Sistem | Davranış | Neden |")
        appendLine("|---|---|---|---|---|---|---|")
        rows.filter { it.status == "YANLIS" }.forEach { r ->
            appendLine("| ${r.source} | ${r.id} | ${r.text.replace("|", "/")} | ${r.label.expected.joinToString(";")} | ${r.outcome.label} | ${r.outcome.behaviour}${if (r.critical) " (kritik)" else ""} | ${r.cause}/${r.affects} |")
        }
        appendLine()
        appendLine("## 5. Ad eşleştirme (uydurma rehber, ${book.size} kayıt)")
        appendLine()
        appendLine("| Kaynak | Sorgu | Tek kişi: doğru (top-1) | Belirsiz: soru sordu | Rehberde yok: doğru ret | Yanlış eşleşme | Gereksiz soru | Kaçırma |")
        appendLine("|---|---|---|---|---|---|---|---|")
        names.groupBy { it.source }.forEach { (src, ns) ->
            val single = ns.filter { it.truth != "YOK" && ',' !in it.truth }
            val ambiguous = ns.filter { ',' in it.truth }
            val absent = ns.filter { it.truth == "YOK" }
            appendLine("| $src | ${ns.size} | ${single.count { it.status == "DOGRU" }}/${single.size} (${pct(single.count { it.status == "DOGRU" }, single.size)}) | " +
                "${ambiguous.count { it.status == "SORU_DOGRU" }}/${ambiguous.size} | ${absent.count { it.status == "DOGRU_RET" }}/${absent.size} | " +
                "${ns.count { it.status == "YANLIS_ESLESME" }} (${pct(ns.count { it.status == "YANLIS_ESLESME" }, ns.size)}) | " +
                "${ns.count { it.status == "GEREKSIZ_SORU" }} | ${ns.count { it.status == "KACIRMA" }} |")
        }
        appendLine()
        appendLine("### Ad: doğru olmayan sonuçlar")
        appendLine()
        appendLine("| Kaynak | Kimlik | Sorgu | Ad kelimeleri | Doğru kişi | Sonuç | Durum |")
        appendLine("|---|---|---|---|---|---|---|")
        names.filter { it.status != "DOGRU" && it.status != "SORU_DOGRU" && it.status != "DOGRU_RET" }.forEach { n ->
            appendLine("| ${n.source} | ${n.id} | ${n.query.replace("|", "/")} | ${n.words} | ${n.truth} | ${n.result}${if (n.exact == "false") " (yaklaşık)" else ""} | ${n.status} |")
        }
    }
}
