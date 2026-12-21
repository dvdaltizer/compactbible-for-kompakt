package app.kompakt.bible

import app.kompakt.bible.data.Bible
import app.kompakt.bible.data.Block
import app.kompakt.bible.data.Canon
import app.kompakt.bible.data.Daily
import app.kompakt.bible.data.ParaKind
import app.kompakt.bible.data.Plan
import app.kompakt.bible.data.Reading
import app.kompakt.bible.data.Ref
import app.kompakt.bible.data.Span
import app.kompakt.bible.data.Usfm
import app.kompakt.bible.data.referenceLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipFile

class DataTest {
    private fun book(id: String, prefix: String): String {
        val zip = ZipFile(File("src/main/assets/bibles/$id.zip"))
        val e = zip.entries().toList().first { it.name.contains(prefix) && it.name.endsWith(".usfm") }
        return zip.getInputStream(e).readBytes().toString(Charsets.UTF_8)
    }

    @Test fun references() {
        assertEquals(Ref("JHN", 3, 16), Canon.parse("John 3:16"))
        assertEquals(Ref("JHN", 3, 16), Canon.parse("jn 3 16"))
        assertEquals(Ref("1CO", 13, 4, 7), Canon.parse("1 Cor 13:4-7"))
        assertEquals(Ref("PSA", 23, 0), Canon.parse("Ps 23"))
        assertEquals(Ref("SNG", 2, 1), Canon.parse("Song of Solomon 2:1"))
        assertEquals(Ref("PHP", 4, 6, 7), Canon.parse("Philippians 4:6–7"))
        assertEquals(null, Canon.parse("love one another"))
        assertEquals("Luke 11:1–4, 9", referenceLabel("Luke", 11, listOf(9, 1, 2, 3, 4)))
        assertEquals("Luke 11:2", referenceLabel("Luke", 11, listOf(2)))
    }

    @Test fun everyVerseOfTheDayIsReal() {
        for (v in Daily.VERSES) assertNotNull("can't read $v", Canon.parse(v))
        assertTrue(Daily.VERSES.size >= 366)
    }

    @Test fun theDaysVerseStandsOnItsOwn() {
        // Matthew 11:28-30 ends a speech it doesn't begin; Jeremiah 29:11 does both.
        assertEquals("“Come to Me, all you who are weary. For My yoke is easy and My burden is light.”",
            Daily.tidy("Come to Me, all you who are weary. For My yoke is easy and My burden is light.”"))
        assertEquals("“For I know the plans I have for you,” declares the LORD, “plans to prosper you.”",
            Daily.tidy("For I know the plans I have for you,” declares the LORD, “plans to prosper you."))
        assertEquals("Your loving devotion endures forever—do not abandon the works of Your hands.",
            Daily.tidy("Your loving devotion endures forever— do not abandon the works of Your hands."))
        // Left alone: a whole quotation, apostrophes, a dash spaced on both sides, a speech over two paragraphs.
        for (whole in listOf("He said, “Go,” and they went.", "the LORD’s hand", "grace — and peace", "“First this. “Then that.”"))
            assertEquals(whole, Daily.tidy(whole))
    }

    @Test fun readingAlongGivesEveryVerseItsTime() {
        // The BSB's verse start times (assets/bsb_audio_times.txt, from bsb-align, set right by scripts/fix_audio_times.py):
        // no verse is given so little of the time its words take that the bar beside it flashes past.
        val bsb = ZipFile(File("src/main/assets/bibles/engbsb.zip")).use { zip ->
            zip.entries().toList().filter { it.name.endsWith(".usfm") }
                .map { Usfm.parse(zip.getInputStream(it).readBytes().toString(Charsets.UTF_8)) }.associateBy { it.code }
        }
        val times = mutableMapOf<String, List<Pair<Int, Double>>>()
        for (line in File("src/main/assets/bsb_audio_times.txt").readLines()) {
            if ('\t' !in line) continue
            val (key, rest) = line.split('\t')
            val starts = rest.split(' ').map { it.substringBefore(':').toInt() to it.substringAfter(':').toDouble() }
            times[key] = starts
            assertTrue("$key goes backwards", starts.zipWithNext().all { (a, b) -> b.second > a.second })
            val (code, number) = key.split(' ')
            val verses = bsb[code]?.chapters?.firstOrNull { it.number == number.toInt() }?.verses ?: continue
            val letters = starts.map { (v, _) -> maxOf(verses[v]?.length ?: 0, 1) }
            val known = starts.size - 1
            if (known < 3) continue
            // The chapter's usual pace, from verse 2 (verse 1's time holds the title read before it) to the last verse.
            val pace = (starts[known].second - starts[1].second) / letters.subList(1, known).sum()
            for (i in 0 until known) if (letters[i] >= 25) {
                val given = starts[i + 1].second - starts[i].second
                assertTrue("$key:${starts[i].first} is given ${"%.1f".format(given)} s for ${letters[i]} letters", given >= 0.25 * letters[i] * pace)
            }
        }
        assertEquals(1189, times.size)
        // The verse that showed it: 1 John 1:7, 145 letters, was given 0.4 seconds.
        val john = times.getValue("1JN 1").toMap()
        assertTrue(john.getValue(8) - john.getValue(7) > 8.0)
    }

    @Test fun everyVerseOfTheDayStandsOnItsOwnInTheBsb() {
        val books = mutableMapOf<String, app.kompakt.bible.data.BookText>()
        var mended = 0
        for (v in Daily.VERSES) {
            val ref = Canon.parse(v)!!
            val c = books.getOrPut(ref.book) { Usfm.parse(book("engbsb", ref.book)) }.chapters.first { it.number == ref.chapter }
            val raw = Bible.text(c, ref)
            val t = Daily.tidy(raw)
            if (t != raw) mended++
            assertEquals("$v is whole after one tidy", t, Daily.tidy(t))
            // Every closing mark has an opening one before it, and the last one opened is closed.
            var open = false
            for (ch in t) when (ch) {
                '“' -> open = true
                '”' -> { assertTrue("$v closes a quotation it never opened: $t", open); open = false }
            }
            assertTrue("$v leaves a quotation open: $t", !open)
            assertTrue("$v keeps a space after a dash: $t", (2 until t.length).none { t[it] == ' ' && t[it - 1] == '—' && t[it - 2] != ' ' })
        }
        println("Verses of the day mended in the BSB: $mended of ${Daily.VERSES.size}")
    }

    @Test fun lukeElevenInTheBsb() {
        val b = Usfm.parse(book("engbsb", "LUK"))
        assertEquals("LUK", b.code)
        assertEquals("Luke", b.name)
        assertEquals(24, b.chapters.size)
        val c = b.chapters[10]
        assertEquals(11, c.number)
        assertEquals("One day in a place where Jesus had just finished praying, one of His disciples requested, “Lord, teach us to pray, just as John taught his disciples.”", c.verses[1])
        assertTrue(c.verses[2]!!.startsWith("So Jesus told them, “When you pray, say: ‘Father, hallowed be Your name. Your kingdom come."))
        // Headings, poetry and footnotes.
        assertTrue(c.blocks.any { it is Block.Heading && it.text == "The Lord’s Prayer" })
        assertTrue(c.blocks.any { it is Block.Para && it.kind == ParaKind.Poetry1 })
        assertTrue(c.notes.first().text.startsWith("BYZ and TR Our Father in heaven"))
        assertEquals(2, c.notes.first().verse)
        // No markup leaks into the words.
        for ((_, t) in c.verses) assertTrue(t, !t.contains('\\') && !t.contains('|'))
    }

    @Test fun kjvKeepsJesusWordsAndItalics() {
        val b = Usfm.parse(book("eng-kjv2006", "JHN"))
        val c = b.chapters[2]
        assertTrue(c.verses[16]!!.startsWith("For God so loved the world, that he gave his only begotten Son"))
        val spans = c.blocks.filterIsInstance<Block.Para>().flatMap { it.spans }.filterIsInstance<Span.Text>()
        assertTrue(spans.any { it.jesus })
        assertTrue(spans.any { it.added })
    }

    @Test fun psalmsInTheWeb() {
        val b = Usfm.parse(book("engwebp", "PSA"))
        assertEquals(150, b.chapters.size)
        assertEquals(176, b.chapters[118].lastVerse)
        assertTrue(b.chapters[22].verses[1]!!.contains("The LORD is my shepherd"))
    }

    @Test fun everyBookOfEveryBundledBibleParses() {
        for (id in listOf("engbsb", "eng-kjv2006", "engwebp")) {
            val zip = ZipFile(File("src/main/assets/bibles/$id.zip"))
            var verses = 0
            var books = 0
            for (e in zip.entries()) if (e.name.endsWith(".usfm")) {
                val b = Usfm.parse(zip.getInputStream(e).readBytes().toString(Charsets.UTF_8))
                if (b.chapters.isEmpty()) continue
                books++
                assertEquals("$id ${b.code} chapters", Canon.book(b.code)!!.chapters, b.chapters.size)
                for (c in b.chapters) for ((v, t) in c.verses) {
                    verses++
                    assertTrue("$id ${b.code} ${c.number}:$v has markup: $t", !t.contains('\\') && !t.contains('|'))
                }
            }
            assertEquals(66, books)
            assertTrue("$id has $verses verses", verses in 31000..31200)
        }
    }

    @Test fun marksJesusWordsInTheBsb() {
        val marks = app.kompakt.bible.data.JesusWords.parse(File("src/main/assets/jesus_words.txt").readText())
        val c = app.kompakt.bible.data.JesusWords.mark(Usfm.parse(book("engbsb", "JHN")).chapters[2], marks["JHN 3"]!!)
        val texts = c.blocks.filterIsInstance<Block.Para>().flatMap { it.spans }.filterIsInstance<Span.Text>()
        val his = texts.filter { it.jesus }.joinToString("") { it.text }
        val not = texts.filter { !it.jesus }.joinToString("") { it.text }
        assertTrue(his, his.contains("For God so loved the world"))
        assertTrue(his, his.contains("Truly, truly, I tell you"))
        assertTrue(not, not.contains("Jesus replied"))
        assertTrue(not, not.contains("Nicodemus"))
        val luke = app.kompakt.bible.data.JesusWords.mark(Usfm.parse(book("engbsb", "LUK")).chapters[10], marks["LUK 11"]!!)
        val lukeTexts = luke.blocks.filterIsInstance<Block.Para>().flatMap { it.spans }.filterIsInstance<Span.Text>()
        assertTrue(lukeTexts.filter { !it.jesus }.joinToString("") { it.text }.contains("So Jesus told them,"))
        assertTrue(lukeTexts.filter { it.jesus }.joinToString("") { it.text }.contains("When you pray, say:"))
    }

    @Test fun netBibleIsOptionalAndLosesItsNotes() {
        val catalog = File("src/main/assets/catalog.json").readText()
        assertTrue(catalog.contains("\"engnet\""))
        assertTrue(catalog.contains("Quotations designated (NET)"))
        assertEquals("\\v 1 In the beginning. \\v 2 Next.", app.kompakt.bible.data.Bibles.withoutNotes("\\v 1 In the beginning.\\f + \\fr 1:1 \\ft Study Note\\f* \\v 2 Next."))
        assertEquals("Luke 11:1-4 (NET)", app.kompakt.bible.read.passage("w", "Luke 11:1–4", "NET").substringAfter("\n\n"))
    }

    @Test fun plansCoverEveryChapterOnce() {
        val year = Plan.byId("year")!!
        val all = (1..365).flatMap { d -> year.day(d).flatMap { r -> (r.from..r.to).map { r.book to it } } }
        assertEquals(1189, all.size)
        assertEquals(1189, all.toSet().size)
        assertEquals("Genesis 1–3", year.day(1).single().label())
        val psalms = Plan.byId("psalms")!!
        assertEquals(listOf("Psalms 1–5"), psalms.day(1).map { it.label() })
        val both = Plan.byId("year2")!!
        assertEquals(1189, (1..365).sumOf { d -> both.day(d).sumOf { it.to - it.from + 1 } })
        assertEquals(2, both.day(2).size)
    }

    /** The plans added in 1.1.8: what each covers, and days checked against the plans as published. */
    @Test fun chronologicalAndLongerPlans() {
        fun read(plan: Plan) = (1..plan.days).flatMap { plan.chapters(it) }
        val every = Canon.protestant.flatMap { b -> (1..b.chapters).map { b.code to it } }

        // Chronological, as The Bible Recap reads it: every chapter once, in 365 days.
        val chrono = Plan.byId("chronological")!!
        assertEquals(365, chrono.days)
        assertEquals(every.toSet(), read(chrono).toSet())
        assertEquals(1189, read(chrono).size)
        assertEquals("Genesis 1–3", chrono.line(1))
        assertEquals("Job 1–5", chrono.line(4))
        assertEquals("Genesis 12–15", chrono.line(16))
        assertEquals("Numbers 14–15, Psalm 90", chrono.line(60))
        assertEquals("Deuteronomy 32–34, Psalm 91", chrono.line(81))
        assertEquals("1 Samuel 21–24", chrono.line(104))
        assertEquals("Psalms 6, 8–10, 14, 16, 19, 21", chrono.line(112))
        assertEquals("2 Samuel 5, 1 Chronicles 11–12", chrono.line(121))
        assertEquals("Psalm 119", chrono.line(150))
        assertEquals("Luke 1, John 1", chrono.line(274))
        assertEquals("Revelation 19–22", chrono.line(365))
        assertEquals(emptyList<Reading>(), chrono.day(366))

        // Two and three years: every chapter once, both Testaments all the way through, a chapter or two a day.
        for ((id, days) in listOf("twoyears" to 730, "threeyears" to 1095)) {
            val plan = Plan.byId(id)!!
            assertEquals(days, plan.days)
            assertEquals(every, read(plan).sortedBy { (b, c) -> Canon.order(b) * 1000 + c })
            assertTrue(id, (1..days).all { plan.chapters(it).size in 1..2 })
            // The New Testament is in its last month as much as its first, the Old in its first as much as its last.
            assertTrue(id, (1..30).any { d -> plan.day(d).any { Canon.order(it.book) >= 39 } })
            assertTrue(id, (days - 29..days).any { d -> plan.day(d).any { Canon.order(it.book) < 39 } })
            assertEquals("Genesis 1", plan.day(1).first().label())
            assertEquals("Revelation 22", plan.day(days).last().label())
        }

        // M'Cheyne (1842): the New Testament and Psalms twice, everything else once, four readings on most days.
        val mcheyne = Plan.byId("mcheyne")!!
        assertEquals(365, mcheyne.days)
        val times = read(mcheyne).groupingBy { it }.eachCount()
        for ((book, ch) in every) assertEquals("$book $ch", if (book == "PSA" || Canon.order(book) >= 39) 2 else 1, times[book to ch])
        assertEquals("Genesis 1, Matthew 1, Ezra 1, Acts 1", mcheyne.line(1))
        assertEquals("Leviticus 2–3, John 21, Proverbs 18, Colossians 1", mcheyne.line(90))
        assertEquals("Ruth 1, Acts 26, Jeremiah 36, 45, Psalm 9", mcheyne.line(220))
        assertEquals("2 Chronicles 36, Revelation 22, Malachi 4, John 21", mcheyne.line(365))
    }

    /** The Navigators' plan (1.1.13): four readings a day for 300 days, split by verse, and every verse of the BSB once. */
    @Test fun navigatorsPlanReadsEveryVerseOnce() {
        val plan = Plan.byId("navigators")!!
        assertEquals(300, plan.days)
        assertTrue(plan.splits)
        assertTrue(Plan.list.filter { it.id !in setOf("navigators", "nt300") }.none { it.splits })
        // Days off the printed chart: month 1 day 1, month 9 day 1, month 10 day 12, month 11 day 23, month 12 days 12 and 25.
        assertEquals("Matthew 1:1–17, Acts 1:1–11, Psalm 1, Genesis 1–2", plan.line(1))
        assertEquals("Luke 20:27–40, Hebrews 1:1–9, Proverbs 18, Isaiah 1–2", plan.line(201))
        assertEquals("John 4:15–26, James 5:13–20, Ecclesiastes 9, Jeremiah 30–31", plan.line(237))
        assertEquals("John 13:12–17, Jude 1:1–7, Job 21:1–21, Daniel 7–8", plan.line(273))
        assertEquals("John 17:20–26, Revelation 9, Job 33:12–33, Obadiah 1", plan.line(287))
        assertEquals("John 21:15–25, Revelation 22, Job 42, Malachi 1–4", plan.line(300))
        assertTrue((1..300).all { d -> plan.day(d).size == 4 && plan.chapters(d).let { it.size == it.toSet().size } })
        assertCutWhole(plan, Canon.protestant.map { it.code })
    }

    /** New Testament in 300 Days: every verse once, in days cut at headings. */
    @Test fun newTestamentIn300DaysReadsEveryVerseOnce() {
        val plan = Plan.byId("nt300")!!
        assertEquals(300, plan.days)
        assertTrue(plan.splits)
        assertTrue(plan.day(300).isNotEmpty())
        assertEquals(emptyList<Reading>(), plan.day(301))
        assertCutWhole(plan, Canon.protestant.map { it.code }.drop(39))
        assertEquals("Matthew 1", plan.line(1))
        assertEquals("Matthew 5:21–48", plan.line(5))
        assertEquals("Acts 12", plan.line(150))
        assertEquals("Revelation 22", plan.line(300))
    }

    /**
     * [plan] reads every chapter of [codes] and no other, each once; a chapter's parts follow on from each other and the
     * last runs to the chapter's end; and cut to their verses in the three Bibles the app comes with, they are the whole
     * chapter and no more.
     */
    private fun assertCutWhole(plan: Plan, codes: List<String>) {
        val parts = (1..plan.days).flatMap { plan.passages(it) }.groupBy { it.book to it.chapter }
        assertEquals(codes.flatMap { code -> (1..Canon.book(code)!!.chapters).map { code to it } }.toSet(), parts.keys)
        for ((at, ps) in parts) {
            if (!ps.first().part) { assertEquals("$at", 1, ps.size); continue }
            assertEquals("$at", 1, ps.first().first)
            for ((a, b) in ps.zipWithNext()) { assertEquals("$at", a.last + 1, b.first); assertFalse("$at", a.toEnd) }
            assertTrue("$at", ps.last().toEnd)
        }
        // Cut to its verses in the three Bibles the app comes with, a chapter's parts are the whole chapter and no more.
        for (zip in listOf("engbsb", "eng-kjv2006", "engwebp")) java.util.zip.ZipFile(File("src/main/assets/bibles/$zip.zip")).use { z ->
            val books = z.entries().asSequence().filter { !it.isDirectory }.mapNotNull { e ->
                runCatching { app.kompakt.bible.data.Usfm.parse(z.getInputStream(e).readBytes().decodeToString()) }.getOrNull()
            }.associateBy { it.code }
            for ((at, ps) in parts) {
                val whole = books.getValue(at.first).chapters.first { it.number == at.second }
                val cut = ps.map { whole.part(it) }
                assertEquals("$zip $at", whole.verses, cut.fold(emptyMap<Int, String>()) { all, c -> assertTrue("$zip $at", all.keys.none { it in c.verses }); all + c.verses })
                if (ps.first().part) for ((p, c) in ps.zip(cut)) assertTrue("$zip $at $p", c.verses.keys.all { it >= p.first && (p.toEnd || it <= p.last) })
            }
        }
    }

    /** A plan's few verses keep the heading over them, and leave the one over the verses after. */
    @Test fun aChapterIsCutToAPlansVerses() {
        val ch = app.kompakt.bible.data.Usfm.parse("\\id PSA\n\\c 18\n\\s1 First\n\\d A Psalm of David.\n\\q1 \\v 1 One.\n\\s1 Second\n\\q1 \\v 2 Two.\n\\q1 \\v 3 Three.\n\\p \\v 4 Four. \\v 5 Five.").chapters.single()
        fun heads(c: app.kompakt.bible.data.Chapter) = c.blocks.filterIsInstance<app.kompakt.bible.data.Block.Heading>().map { it.text }
        val a = ch.part(app.kompakt.bible.data.Passage("PSA", 18, 1, 1, toEnd = false))
        assertEquals(setOf(1), a.verses.keys); assertEquals(listOf("First", "A Psalm of David."), heads(a))
        val b = ch.part(app.kompakt.bible.data.Passage("PSA", 18, 2, 4, toEnd = false))
        assertEquals(listOf(2, 3, 4), b.verses.keys.toList()); assertEquals(listOf("Second"), heads(b))
        // To the end, whatever number the last verse has here.
        val c = ch.part(app.kompakt.bible.data.Passage("PSA", 18, 4, 4))
        assertEquals(listOf(4, 5), c.verses.keys.toList()); assertEquals(emptyList<String>(), heads(c))
        // None of its verses here: the whole chapter, not an empty page.
        assertEquals(ch, ch.part(app.kompakt.bible.data.Passage("PSA", 18, 8, 9)))
        assertEquals(ch, ch.part(app.kompakt.bible.data.Passage("PSA", 18)))
        assertEquals(":8–9", app.kompakt.bible.data.Passage("PSA", 18, 8, 9).verses)
        assertEquals(listOf(Reading("MAT", 1, 1, 1, 17), Reading("PSA", 1, 1)), Plan.readings("MAT1:1-17 PSA1"))
    }

    @Test fun aPlansDayIsWrittenAsALine() {
        assertEquals(listOf(Reading("2SA", 5, 5), Reading("1CH", 11, 12), Reading("PSA", 20, 20)), Plan.readings("2SA5 1CH11-12 PSA20"))
        assertEquals(listOf(Reading("PSA", 6, 6), Reading("PSA", 8, 10), Reading("PSA", 14, 14)), Plan.readings("PSA6,8-10,14"))
        assertEquals("Psalm 23", Plan.lineOf(listOf(Reading("PSA", 23, 23))))
        assertEquals("Psalms 1–5", Plan.lineOf(listOf(Reading("PSA", 1, 5))))
        // Woven: each run keeps its own order, and both are spread over the whole.
        val woven = Plan.weave(List(6) { "GEN" to it + 1 }, List(2) { "MAT" to it + 1 })
        assertEquals(listOf("GEN" to 1, "GEN" to 2, "GEN" to 3, "MAT" to 1, "GEN" to 4, "GEN" to 5, "GEN" to 6, "MAT" to 2), woven)
    }

    /**
     * Daily Light, the reading the phone's other languages have: a morning and an evening for every day of the year,
     * leap day too, and every verse it names is in the King James Version, whose words it quotes (Bagster, 1875).
     */
    @Test fun dailyLightNamesOnlyRealVersesEveryMorningAndEvening() {
        val light = Json.decodeFromString<Map<String, Map<String, List<Daily.Passage>>>>(File("src/main/assets/daily_light.json").readText())
        assertEquals(366, light.size)
        assertTrue(light.containsKey("02-29"))
        val books = mutableMapOf<String, app.kompakt.bible.data.BookText>()
        var verses = 0
        for ((day, halves) in light) {
            assertEquals(day, setOf("am", "pm"), halves.keys)
            for ((half, passages) in halves) {
                assertTrue("$day $half", passages.size >= 3)
                for (p in passages) {
                    val chapter = books.getOrPut(p.b) { Usfm.parse(book("eng-kjv2006", "-${p.b}")) }.chapters.firstOrNull { it.number == p.c }
                    assertNotNull("$day $half ${p.b} ${p.c}", chapter)
                    for (v in p.v) { assertTrue("$day $half ${p.b} ${p.c}:$v", v in chapter!!.verses.keys); verses++ }
                }
            }
        }
        assertTrue(verses > 7000)
        // A passage that goes back ("Psalm 119:9, 50, 11") is shown in pieces that each run forward, as it's quoted.
        assertEquals(listOf(listOf(9, 50), listOf(11, 16)), Daily.pieces(Daily.Passage("PSA", 119, listOf(9, 50, 11, 16))).map { it.v })
        assertEquals(listOf(listOf(1, 2, 3)), Daily.pieces(Daily.Passage("PSA", 23, listOf(1, 2, 3))).map { it.v })
    }

    /** Spurgeon's italics are marked with underscores in his text: they're shown as italics, the marks gone. */
    @Test fun spurgeonsItalicsLoseTheirUnderscores() {
        val t = app.kompakt.bible.ui.italics("Let us daily praise God for _common mercies_, as we call them.")
        assertEquals("Let us daily praise God for common mercies, as we call them.", t.text)
        assertEquals(1, t.spanStyles.size)
        assertEquals("common mercies", t.text.substring(t.spanStyles[0].start, t.spanStyles[0].end))
        assertEquals("a_b", app.kompakt.bible.ui.italics("a_b").text)
    }

    /**
     * A Hebrew Bible shows the standard Hebrew names for all 66 books. eBible.org's Modern Hebrew Bible sounds out the
     * English for its New Testament ("ג'ון" for John, "אפרים", Ephraim, for Ephesians): those give way, and a long name
     * of its own ("The holy gospel according to John") stays unless it was the same bad name.
     */
    @Test fun hebrewBiblesGetTheStandardBookNames() {
        val canon = Canon.books.filter { it.testament != Canon.Testament.Deutero }.map { it.code }
        assertEquals(66, canon.size)
        assertEquals(canon.toSet(), Canon.HEBREW_NAMES.keys)
        assertTrue(Canon.HEBREW_NAMES.values.all { n -> n.all { it == ' ' || it in '\u05D0'..'\u05EA' } })
        val dir = kotlin.io.path.createTempDirectory("heb").toFile()
        File(dir, app.kompakt.bible.data.Bibles.INDEX).writeText(listOf(
            "JHN\tג'ון\tהבְּשׂוֹרָה הַקְּדוֹשָׁה עַל־פִּי יוֹחָנָן\t21\t73-JHNheb.usfm",
            "1TH\t1 סלוניס\t1 סלוניס\t5\t82-1THheb.usfm",
            "GEN\tבְּרֵאשִׁית\tבְּרֵאשִׁית\t50\t02-GENheb.usfm").joinToString("\n"))
        val hebrew = app.kompakt.bible.data.LocalBible("heb", dir, Canon.HEBREW_NAMES)
        assertEquals("יוחנן", hebrew.name("JHN"))
        assertEquals("הבְּשׂוֹרָה הַקְּדוֹשָׁה עַל־פִּי יוֹחָנָן", hebrew.info("JHN")!!.longName)
        assertEquals("תסלוניקים א", hebrew.info("1TH")!!.longName)
        assertEquals("בראשית", hebrew.name("GEN"))
        // Any other Bible keeps its own names.
        assertEquals("ג'ון", app.kompakt.bible.data.LocalBible("x", dir).name("JHN"))
        dir.deleteRecursively()
    }

    /** Each of the phone's other languages has its own free whole Bible to read Daily Light in, in that language. */
    @Test fun everyOtherLanguageHasAWholeBibleForDailyLight() {
        val catalog = Json.parseToJsonElement(File("src/main/assets/catalog.json").readText()).let { it as kotlinx.serialization.json.JsonArray }
            .map { it as kotlinx.serialization.json.JsonObject }.associateBy { it["id"].toString().trim('"') }
        fun kotlinx.serialization.json.JsonObject.str(k: String) = this[k].toString().trim('"')
        val codes = mapOf("pl" to "pol", "de" to "deu", "fr" to "fra", "es" to "spa", "it" to "ita", "pt" to "por", "nl" to "nld", "cs" to "ces")
        assertEquals(codes.keys, Daily.LIGHT_BIBLES.keys)
        for ((lang, id) in Daily.LIGHT_BIBLES) {
            val t = catalog[id]
            assertNotNull("$lang: $id", t)
            assertEquals(lang, codes[lang], t!!.str("code"))
            assertTrue("$lang: $id is whole", t.str("ot").toInt() >= 39 && t.str("nt").toInt() >= 27)
        }
    }

    /** A plan's day is read through chapter by chapter, across its books, and stops at its last: the reader's "Mark as read" is there. */
    @Test fun aPlansDayIsReadInOrderToItsLastChapter() {
        val year = Plan.byId("year")!!
        assertEquals(listOf("GEN" to 1, "GEN" to 2, "GEN" to 3), year.chapters(1))
        // Old and New together: the Old Testament's chapters, then the New's, as the day's page lists them.
        val both = Plan.byId("year2")!!
        val day = both.chapters(2)
        assertEquals(both.day(2).sumOf { it.to - it.from + 1 }, day.size)
        assertEquals(both.day(2).first().let { it.book to it.from }, day.first())
        assertEquals(both.day(2).last().let { it.book to it.to }, day.last())
        // Every day of every plan has somewhere to end, and no chapter comes twice in a day.
        for (plan in Plan.list) for (d in 1..plan.days) {
            val c = plan.chapters(d)
            assertTrue("${plan.id} day $d", c.isNotEmpty())
            assertEquals("${plan.id} day $d", c.size, c.toSet().size)
        }
        assertEquals(emptyList<Pair<String, Int>>(), year.chapters(366))
    }

    /** 1.0.10 took ChatGPT out; a phone that used it keeps nothing of its sign-in, and nothing else is touched. */
    @Test fun whatChatGptLeftIsCleared() {
        val root = java.nio.file.Files.createTempDirectory("leftovers").toFile()
        try {
            val files = java.io.File(root, "files").apply { mkdirs() }
            val cache = java.io.File(root, "cache").apply { mkdirs() }
            java.io.File(files, "chatgpt-auth.json").writeText("s1:abc:def")
            java.io.File(files, "bibles").mkdirs()
            java.io.File(files, "bibles/keep.txt").writeText("In the beginning")
            java.io.File(root, "app_webview/Default").mkdirs()
            java.io.File(root, "app_webview/Default/Cookies").writeText("cookie")
            java.io.File(cache, "WebView/x").mkdirs()
            java.io.File(root, "shared_prefs").mkdirs()
            java.io.File(root, "shared_prefs/settings.xml").writeText("<map/>")
            app.kompakt.bible.data.Leftovers.clear(files, root, cache)
            assertTrue(!java.io.File(files, "chatgpt-auth.json").exists())
            assertTrue(!java.io.File(root, "app_webview").exists())
            assertTrue(!java.io.File(cache, "WebView").exists())
            assertTrue(java.io.File(files, "bibles/keep.txt").exists())
            assertTrue(java.io.File(root, "shared_prefs/settings.xml").exists())
            // A second time, with nothing left, is no trouble.
            app.kompakt.bible.data.Leftovers.clear(files, root, cache)
        } finally { root.deleteRecursively() }
    }
}
