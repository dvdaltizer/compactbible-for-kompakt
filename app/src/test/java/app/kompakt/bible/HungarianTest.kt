package app.kompakt.bible

import app.kompakt.bible.data.Bibles
import app.kompakt.bible.data.Block
import app.kompakt.bible.data.Canon
import app.kompakt.bible.data.Daily
import app.kompakt.bible.data.JesusWords
import app.kompakt.bible.data.Ref
import app.kompakt.bible.data.Span
import app.kompakt.bible.data.Usfm
import app.kompakt.bible.ui.referenceInOwnWords
import kotlinx.coroutines.runBlocking
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

/** The Károli Bible, which comes in the app and goes on the phone when asked for, and what a Bible in its numbering needs. */
class HungarianTest {
    companion object {
        private lateinit var dir: File
        private lateinit var bibles: Bibles
        private val karoli get() = bibles.bible("hunkar")!!

        @BeforeClass @JvmStatic fun add() {
            dir = createTempDirectory("hungarian").toFile()
            bibles = Bibles(File(dir, "bibles"), File(dir, "online"), { File("src/main/assets/$it").readBytes() })
            // No connection is asked for: it's unpacked from the app.
            runBlocking { bibles.install("hunkar"); bibles.install("engbsb") }
        }
        @AfterClass @JvmStatic fun clear() { dir.deleteRecursively() }
    }

    @Test fun everyBibleInTheAppIsInTheList() {
        val inApp = File("src/main/assets/bibles").list()!!.map { it.removeSuffix(".zip") }.toSet()
        assertEquals(inApp, bibles.catalog.filter { it.bundled || it.packed }.map { it.id }.toSet())
        // Only asked for: a new phone doesn't get it unasked.
        assertFalse(bibles.catalog.first { it.id == "hunkar" }.bundled)
        assertEquals(listOf("hunkar", "hun"), bibles.catalog.filter { it.language == "Hungarian" }.map { it.id })
    }

    @Test fun theWholeBibleIsThere() {
        assertEquals(Canon.protestant.map { it.code }, karoli.books.map { it.code })
        assertEquals(Canon.protestant.map { it.chapters }, karoli.books.map { it.chapters })
        var verses = 0
        for (b in karoli.books) for (n in 1..b.chapters) {
            val v = karoli.chapter(b.code, n)!!.verses
            assertEquals("${b.code} $n", (1..v.size).toList(), v.keys.toList())
            verses += v.size
            for (t in v.values) assertTrue("${b.code} $n: $t", t.none { it in "õûÕÛ&[]@`<>\\" } && "  " !in t)
        }
        assertEquals(31171, verses)
        assertEquals("Kezdetben teremté Isten az eget és a földet.", karoli.text(Ref("GEN", 1, 1)))
        assertEquals("Mert úgy szerette Isten e világot, hogy az ő egyszülött Fiát adta, hogy valaki hiszen ő benne, el ne vesszen, hanem örök élete legyen.",
            karoli.text(Ref("JHN", 3, 16)))
        // The verses one copy of the text had lost.
        assertTrue(karoli.text(Ref("JHN", 21, 1)).startsWith("Ezek után ismét megjelentette magát Jézus"))
        assertTrue(karoli.text(Ref("ACT", 12, 6)).startsWith("Mikor pedig Heródes"))
        assertEquals("Tudja az Isten öröktől fogva minden ő cselekedeteit.", karoli.text(Ref("ACT", 15, 18)))
    }

    @Test fun itsBookNamesCanBeTyped() {
        for (b in karoli.books) {
            assertEquals(b.name, Ref(b.code, 1, 0, 0), (Canon.parse("${b.name} 1") ?: referenceInOwnWords("${b.name} 1", karoli.books))?.copy(end = 0))
        }
        assertEquals(Ref("JHN", 3, 16, 16), referenceInOwnWords("János 3,16", karoli.books))
    }

    @Test fun aPsalmsVerseIsTheSameVerseWhereTheTitleIsCounted() {
        val bsb = bibles.bible("engbsb")!!
        // "Create in me a clean heart", "God is our refuge": two title verses before the one, one before the other.
        assertEquals(Ref("PSA", 51, 12), karoli.here(Ref("PSA", 51, 10)))
        assertTrue(karoli.text(karoli.here(Ref("PSA", 51, 10))).startsWith("Tiszta szívet teremts bennem"))
        assertEquals(Ref("PSA", 46, 2), karoli.here(Ref("PSA", 46, 1)))
        assertTrue(karoli.text(karoli.here(Ref("PSA", 46, 1))).startsWith("Isten a mi oltalmunk"))
        assertEquals(Ref("PSA", 34, 18, 20), karoli.here(Ref("PSA", 34, 17, 19)))
        // Where the title shares verse 1, and outside the Psalms, and in a Bible numbered as the English: as it was.
        for (r in listOf(Ref("PSA", 23, 1, 3), Ref("PSA", 119, 105), Ref("JHN", 3, 16), Ref("PSA", 51))) assertEquals(r, karoli.here(r))
        assertEquals(Ref("PSA", 51, 10), bsb.here(Ref("PSA", 51, 10)))
        // Each Psalm in the list has that many verses in the English Bibles, and one or two more here.
        for ((n, count) in Canon.TITLED_PSALMS) {
            assertEquals("Psalm $n", count, bsb.verseCount("PSA", n))
            assertEquals("Psalm $n", karoli.verseCount("PSA", n), count + karoli.here(Ref("PSA", n, 1)).verse - 1)
        }
        for (n in 1..150) if (n !in Canon.TITLED_PSALMS) assertEquals("Psalm $n", bsb.verseCount("PSA", n), karoli.verseCount("PSA", n))
        // The other verses of the day its numbering moves.
        for ((ref, begins) in listOf(Ref("2CO", 13, 14) to "Az Úr Jézus Krisztusnak kegyelme", Ref("ECC", 12, 13) to "A dolognak summája",
            Ref("ISA", 64, 8) to "Most pedig, Uram, Atyánk vagy Te", Ref("PRO", 12, 25) to "A férfiúnak elméjében való gyötrelem"))
            assertTrue(ref.key, karoli.text(karoli.here(ref)).startsWith(begins))
        assertEquals(Ref("2CO", 13, 14), bsb.here(Ref("2CO", 13, 14)))
        for (v in Daily.VERSES) assertTrue(v, karoli.text(karoli.here(Canon.parse(v)!!)).isNotEmpty())
    }

    /** The shape of the open Hungarian New Testament's John 1, in stand-in words: 52 verses, "What do you want?" in 39. */
    @Test fun inAJohnOf52VersesTheDisciplesWordsArentMarkedAsHis() {
        val words = mapOf(38 to "Megfordult, és ezt mondta:", 39 to "„Mit?“ Azok: „Rabbi, hol?“", 40 to "Nekik: „Jöjjetek.“ Elmentek.",
            42 to "András: „Megtaláltuk!“", 43 to "Reátekintve: „Te Simon vagy.“", 44 to "Neki: „Kövess!“", 46 to "Filep: „Megtaláltuk.“",
            47 to "„Jó?“ Filep: „Jöjj!“", 48 to "Róla: „Íme.“", 49 to "Nátánael: „Honnan?“ Jézus: „Láttalak.“", 50 to "„Rabbi!“", 51 to "Jézus: „Hiszel?“", 52 to "Neki: „Bizony.“")
        JesusWords.assets = { File("src/main/assets/$it").readBytes() }
        val john = JesusWords.mark(Usfm.parse("\\id JHN\n\\h János\n\\c 1\n\\p\n" + (1..52).joinToString("\n") { "\\v $it ${words[it] ?: "szó."}" }))
        assertEquals("„Mit?“ „Jöjjetek.“ „Te Simon vagy.“ „Kövess!“ „Íme.“ „Láttalak.“ „Hiszel?“ „Bizony.“",
            john.chapters[0].blocks.filterIsInstance<Block.Para>().flatMap { it.spans }.filterIsInstance<Span.Text>().filter { it.jesus }.joinToString(" ") { it.text.trim() })
    }

    @Test fun quotationsThatOpenLowAreReadAsSuch() {
        fun his(usfm: String, marks: String) = JesusWords.mark(Usfm.parse("\\id JHN\n\\h JÁNOS\n\\toc2 János\n\\c 1\n\\p\n$usfm").chapters[0], JesusWords.parse(marks)["JHN 1"]!!, low = '„' in usfm && '“' in usfm)
            .blocks.filterIsInstance<Block.Para>().flatMap { it.spans }.filterIsInstance<Span.Text>().filter { it.jesus }.joinToString("|") { it.text }
        assertEquals("„Mit kerestek?“", his("\\v 38 Jézus megkérdezte: „Mit kerestek?“ Ők ezt mondták: „Rabbi, hol laksz?“", "JHN 1\t38:0/2"))
        assertEquals("„Jöjjetek, és lássátok meg!“", his("\\v 39 Ezt mondta nekik: „Jöjjetek, és lássátok meg!“ Elmentek tehát.", "JHN 1\t39"))
        // Speech set off with dashes, and „…” for what he quotes: the whole verse stays his.
        assertEquals("Powiedziano: „Nie zabijaj!” A Ja wam mówię.", his("\\v 43 Powiedziano: „Nie zabijaj!” A Ja wam mówię.", "JHN 1\t43"))
        assertEquals("“Follow Me.”", his("\\v 43 He said, “Follow Me.” And he went.", "JHN 1\t43:0/1"))
        assertEquals("János", Usfm.parse("\\id JHN\n\\h JÁNOS\n\\toc1 János evangéliuma\n\\toc2 János\n\\c 1\n\\p\n\\v 1 x").name)
    }
}
