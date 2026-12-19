package app.kompakt.bible

import android.database.sqlite.SQLiteDatabase
import app.kompakt.bible.data.Bibles
import app.kompakt.bible.data.Block
import app.kompakt.bible.data.Import
import app.kompakt.bible.data.Usfm
import app.kompakt.bible.ui.SqliteTables
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory

/**
 * A Bible brought in from a reader's own file, in each form it's read in. Every sample is made up here in the form's
 * own markup, with a few verses of stand-in words: no one's Bible is in the tests.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ImportTest {
    private val dir = createTempDirectory("import").toFile().apply { deleteOnExit() }
    private val bibles = Bibles(File(dir, "bibles"), File(dir, "online"), { File("src/main/assets/$it").readBytes() })
    private val database: (File) -> Import.Tables? = { f -> runCatching { SqliteTables(f) }.getOrNull() }

    private fun file(name: String, text: String) = File(dir, name).apply { writeText(text) }
    private fun read(f: File, kjv: List<Triple<String, Int, Int>>? = null) = Import.read(f, f.name, database) { kjv }
    private fun Import.Draft.book(code: String) = Usfm.parse(books.first { it.first == code }.second, code)

    @Test fun zefania() {
        val d = read(file("testowa.xml", """<?xml version="1.0" encoding="utf-8"?>
            <XMLBIBLE biblename="Biblia Testowa">
              <INFORMATION><title>Biblia Testowa</title><identifier>BT</identifier><rights>Wolno kopiować</rights></INFORMATION>
              <BIBLEBOOK bnumber="1" bname="Księga Rodzaju" bsname="Rdz">
                <CHAPTER cnumber="1">
                  <CAPTION vref="1">Stworzenie</CAPTION>
                  <VERS vnumber="1">Na początku <STYLE css="x">Bóg</STYLE> stworzył <NOTE>przypis</NOTE>niebo<gr str="1"> i ziemię</gr>.</VERS>
                  <VERS vnumber="2">Ziemia zaś była bezładem.</VERS>
                </CHAPTER>
              </BIBLEBOOK>
              <BIBLEBOOK bnumber="40" bname="Mateusza"><CHAPTER cnumber="5"><VERS vnumber="3">Błogosławieni ubodzy.</VERS></CHAPTER></BIBLEBOOK>
              <BIBLEBOOK bnumber="99" bname="Inna"><CHAPTER cnumber="1"><VERS vnumber="1">x</VERS></CHAPTER></BIBLEBOOK>
            </XMLBIBLE>"""))
        assertEquals("Biblia Testowa", d.name)
        assertEquals("BT", d.abbr)
        assertEquals("Wolno kopiować.", d.about)
        assertEquals(listOf("GEN", "MAT"), d.books.map { it.first })
        assertEquals(1, d.skipped)
        val gen = d.book("GEN")
        assertEquals("Księga Rodzaju", gen.name)
        assertEquals("Na początku Bóg stworzył niebo i ziemię.", gen.chapters[0].verses[1])
        assertEquals("Ziemia zaś była bezładem.", gen.chapters[0].verses[2])
        assertEquals("Stworzenie", gen.chapters[0].blocks.filterIsInstance<Block.Heading>().single().text)
        assertEquals("Błogosławieni ubodzy.", d.book("MAT").chapters.single { it.number == 5 }.verses[3])
    }

    /** A verse wrapped round its words, and a verse marked where it starts and ends with a paragraph crossing it. */
    @Test fun osisBothWays() {
        val d = read(file("sample.osis.xml", """<?xml version="1.0" encoding="UTF-8"?>
            <osis><osisText osisIDWork="SMP" xml:lang="en">
              <header><work osisWork="SMP"><title>Sample Version</title><rights>Free to share</rights></work></header>
              <div type="bookGroup">
                <div type="book" osisID="Gen"><title type="main" short="Genesis">THE FIRST BOOK OF MOSES, CALLED GENESIS</title>
                  <chapter osisID="Gen.1"><title type="chapter">CHAPTER 1.</title>
                    <p><verse osisID="Gen.1.1">In the beginning <divineName>God</divineName> made<note type="study">a note</note> the sky.</verse>
                    <verse osisID="Gen.1.2">And the earth was empty.</verse></p>
                    <p><verse osisID="Gen.1.3">And God said, Let there be light.</verse></p>
                  </chapter>
                </div>
                <div type="book" osisID="Ps">
                  <chapter sID="Ps.3" osisID="Ps.3"/>
                  <title type="psalm" canonical="true">A Psalm of the sample.</title>
                  <lg><l><verse sID="Ps.3.1" osisID="Ps.3.1"/>Lord, how many</l> <l>are my foes!<verse eID="Ps.3.1"/></l></lg>
                  <div type="section"><title>Help</title><p><verse sID="Ps.3.2" osisID="Ps.3.2"/>Many say of me</p></div>
                  <p>there is no help.<verse eID="Ps.3.2"/></p>
                  <chapter eID="Ps.3"/>
                </div>
                <div type="book" osisID="Odes"><chapter osisID="Odes.1"><verse osisID="Odes.1.1">x</verse></chapter></div>
              </div>
            </osisText></osis>"""))
        assertEquals("Sample Version", d.name)
        assertEquals("SMP", d.abbr)
        assertEquals("Free to share.", d.about)
        assertEquals(listOf("GEN", "PSA"), d.books.map { it.first })
        assertEquals(1, d.skipped)
        val gen = d.book("GEN")
        assertEquals("Genesis", gen.name)
        assertEquals("In the beginning God made the sky.", gen.chapters[0].verses[1])
        // Its two paragraphs are kept; "CHAPTER 1." isn't a heading.
        assertEquals(2, gen.chapters[0].blocks.filterIsInstance<Block.Para>().size)
        assertTrue(gen.chapters[0].blocks.none { it is Block.Heading })
        val ps = d.book("PSA").chapters.single()
        assertEquals(3, ps.number)
        assertEquals("Lord, how many are my foes!", ps.verses[1])
        // The verse carries on past the end of the section it started in.
        assertEquals("Many say of me there is no help.", ps.verses[2])
        assertEquals(listOf("A Psalm of the sample.", "Help"), ps.blocks.filterIsInstance<Block.Heading>().map { it.text })
    }

    private fun zip(name: String, vararg entries: Pair<String, String>) = File(dir, name).apply {
        ZipOutputStream(outputStream()).use { z -> for ((n, t) in entries) { z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
    }

    /** USFM comes in as it is, and from there it's a translation like any other: read, searched, removed. */
    @Test fun usfmZipBecomesATranslation() = runBlocking {
        val f = zip("moja_biblia.zip",
            "41-MATmb.usfm" to "\\id MAT\n\\h Mateusza\n\\c 5\n\\s Błogosławieństwa\n\\p\n\\v 3 \\w Błogosławieni|strong=\"G3107\"\\w* ubodzy w duchu.\n\\q1\n\\v 4 Błogosławieni, którzy się smucą.\n",
            "02-GENmb.usfm" to "\\id GEN\n\\h Rodzaju\n\\c 1\n\\p\n\\v 1 Na początku Bóg stworzył niebo i ziemię.\n",
            "00-FRTmb.usfm" to "\\id FRT\n\\mt1 Front\n",
            "copr.htm" to "<html><head><title>Moja</title></head><body><ul class='tnav'><li><a href='x'>^</a></li><li>&lt;</li></ul><h1>Moja Biblia</h1><p>Wolno kopiować &copy; nikt &amp; &lt;nikt&gt;</p></body></html>")
        val t = bibles.importFile(f, f.name, database)
        // Named by the title on its licence page, as eBible.org's zips have one; else by the file.
        assertEquals("Moja Biblia", t.name)
        assertEquals("MB", t.abbr)
        assertEquals("Parts of the Bible", t.contents)
        assertTrue(t.id.startsWith(Bibles.OWN))
        assertTrue(t.id in bibles.installed.value)
        assertEquals(t.id, bibles.own.value.single().id)
        val bible = bibles.bible(t.id)!!
        assertEquals(listOf("GEN", "MAT"), bible.books.map { it.code })
        assertEquals("Mateusza", bible.name("MAT"))
        assertEquals("Błogosławieni ubodzy w duchu.", bible.chapter("MAT", 5)?.verses?.get(3))
        // Polish letters fold for search: "blogoslawieni" finds "Błogosławieni" only if ł folds, so the plain word is tried.
        assertEquals(2, bible.search("którzy błogosławieni").second + bible.search("ubodzy").second)
        assertEquals("Moja Biblia Wolno kopiować © nikt & <nikt>", bible.copyright())
        // Its reader can call it what they like.
        bibles.renameOwn(t.id, "  Biblia   Moja ", "bm-2026")
        assertEquals("Biblia Moja" to "bm-202", bibles.translation(t.id)!!.let { it.name to it.abbr })
        // Brought in again under the same name, it takes the first one's place.
        bibles.importFile(f, f.name, database)
        assertEquals(1, bibles.own.value.size)
        assertEquals("Moja Biblia", bibles.own.value.single().name)
        // A new store (the app opened again) still has it.
        assertEquals("MB", Bibles(File(dir, "bibles"), File(dir, "online"), { File("src/main/assets/$it").readBytes() }).translation(t.id)?.abbr)
        bibles.remove(t.id)
        assertFalse(t.id in bibles.installed.value)
        assertTrue(bibles.own.value.isEmpty())
        assertNull(bibles.translation(t.id))
    }

    @Test fun anEbookIsTurnedAwayInPlainWords() {
        val epub = zip("biblia.epub", "mimetype" to "application/epub+zip", "OEBPS/content.opf" to "<package/>", "OEBPS/gen.xhtml" to "<p>In the beginning</p>")
        val renamed = zip("biblia.zip", "mimetype" to "application/epub+zip", "OEBPS/content.opf" to "<package/>")
        for (f in listOf(epub, renamed, file("biblia.pdf", "%PDF-1.7 ..."))) {
            val e = runCatching { read(f) }.exceptionOrNull()
            assertTrue(f.name, e is Import.Unreadable && "ebook" in e.message.orEmpty() && "MyBible" in e.message.orEmpty())
        }
        assertTrue(runCatching { read(file("notes.txt", "shopping list")) }.exceptionOrNull() is Import.Unreadable)
        assertTrue(runCatching { read(file("broken.xml", "<XMLBIBLE><BIBLEBOOK bnumber=\"1\"><CHAPTER")) }.exceptionOrNull() is Import.Unreadable)
        assertTrue(runCatching { read(file("locked.ontx", "xxxx")) }.exceptionOrNull()?.message.orEmpty().contains("locked"))
    }

    /** theWord: a line a verse in the King James Version's order, then the file's own details. */
    @Test fun theWord() {
        val kjv = listOf(Triple("GEN", 1, 2), Triple("GEN", 2, 1), Triple("MAT", 1, 2))
        val nt = file("probna.nt", "﻿The book of the <FI>generation<Fi> of Jesus<WG2424>.<RF>a note<Rf><CM>\nAbraham begat Isaac.\n\nabout=A sample\nshort.title=PRB\ndescription=Biblia Próbna\n")
        val d = read(nt, kjv)
        assertEquals("Biblia Próbna", d.name)
        assertEquals("PRB", d.abbr)
        assertEquals(listOf("MAT"), d.books.map { it.first })
        val mat = d.book("MAT").chapters.single()
        assertEquals("The book of the generation of Jesus.", mat.verses[1])
        // "<CM>" ended a paragraph after verse 1, so verse 2 starts the next.
        assertEquals(2, mat.blocks.filterIsInstance<Block.Para>().size)
        val whole = read(file("probna.ont", "a\nb\nc\nd\ne\n"), kjv)
        assertEquals(listOf("GEN", "MAT"), whole.books.map { it.first })
        assertEquals("c", whole.book("GEN").chapters[1].verses[1])
        assertTrue(runCatching { read(file("short.ont", "a\nb\n"), kjv) }.exceptionOrNull() is Import.Unreadable)
        assertTrue(runCatching { read(file("nokjv.ont", "a\nb\nc\nd\ne\n"), null) }.exceptionOrNull()?.message.orEmpty().contains("King James"))
    }

    @Test fun marksAreTakenOutOfVerses() {
        assertEquals("In the beginning God", Import.cleanMyBible("<pb/>In the <S>7225</S>beginning<n>a note</n> <i>God</i><f>[1]</f>").trim())
        assertEquals("In the beginning God created", Import.cleanMySword("In the beginning<WH7225> God<RF q=a>a note<Rf> created<CM>"))
        assertEquals("Title gone, words stay", Import.cleanMySword("<TS>A title<Ts>Title gone, <FR>words<Fr> stay"))
        assertEquals("God said café ł", Import.unRtf("{\\cf6 God} said caf\\'e9 \\u322?"))
        assertTrue(Import.endsParagraph("words<CM>"))
        assertTrue(Import.endsParagraph("words\\par"))
        assertFalse(Import.endsParagraph("words"))
        assertEquals("BT", Import.shortName("Biblia Tysiąclecia"))
        assertEquals("GDAŃS", Import.shortName("Gdańska"))
    }

    private fun db(name: String, vararg sql: String) = File(dir, name).also { f ->
        f.delete()
        SQLiteDatabase.openOrCreateDatabase(f, null).use { d -> for (s in sql) d.execSQL(s) }
    }

    /** MyBible: a table of verses with its books numbered in tens. */
    @Test fun myBible() = runBlocking {
        val f = db("PROBA.SQLite3",
            "CREATE TABLE info (name TEXT, value TEXT)",
            "INSERT INTO info VALUES ('description', 'Biblia Próbna'), ('detailed_info', '<p>Próbny moduł</p>'), ('language', 'pl')",
            "CREATE TABLE books (book_color TEXT, book_number NUMERIC, short_name TEXT, long_name TEXT)",
            "INSERT INTO books VALUES ('#ccc', 10, 'Rdz', 'Księga Rodzaju'), ('#ccc', 470, 'Mt', 'Ewangelia Mateusza'), ('#ccc', 999, 'X', 'Inna')",
            "CREATE TABLE verses (book_number NUMERIC, chapter NUMERIC, verse NUMERIC, text TEXT)",
            "INSERT INTO verses VALUES (470, 5, 3, '<J>Błogosławieni</J> ubodzy<S>4434</S> w duchu.'), (10, 1, 1, 'Na początku<f>[1]</f> Bóg stworzył niebo.<pb/>'), " +
                "(10, 1, 2, 'Ziemia była pusta.'), (10, 1, 3, 'I rzekł Bóg.'), (999, 1, 1, 'x')")
        val t = bibles.importFile(f, f.name, database)
        assertEquals("Biblia Próbna", t.name)
        assertEquals("BP", t.abbr)
        val bible = bibles.bible(t.id)!!
        assertEquals(listOf("Księga Rodzaju", "Ewangelia Mateusza"), bible.books.map { it.name })
        assertEquals("Na początku Bóg stworzył niebo.", bible.chapter("GEN", 1)?.verses?.get(1))
        assertEquals("Błogosławieni ubodzy w duchu.", bible.chapter("MAT", 5)?.verses?.get(3))
        // The paragraph break after verse 1 is kept: verses 2 and 3 share the next paragraph.
        assertEquals(2, bible.chapter("GEN", 1)!!.blocks.filterIsInstance<Block.Para>().size)
        assertEquals("Próbny moduł", bible.copyright())
    }

    /** MySword and e-Sword: a table called Bible, books numbered 1 to 66; e-Sword's verses are rich text. */
    @Test fun mySwordAndESword() = runBlocking {
        val f = db("probna.bbl.mybible",
            "CREATE TABLE Details (Description TEXT, Abbreviation TEXT, Comments TEXT, Version TEXT)",
            "INSERT INTO Details VALUES ('Sample Sword Bible', 'SSB', 'A sample', '1')",
            "CREATE TABLE Bible (Book INT, Chapter INT, Verse INT, Scripture TEXT)",
            "INSERT INTO Bible VALUES (43, 3, 16, 'For God<WG2316> so loved<RF>a note<Rf> the world.'), (43, 3, 17, 'Not to condemn.'), (1, 1, 1, '{\\cf6 In the beginning}\\par')")
        val t = bibles.importFile(f, f.name, database)
        assertEquals("Sample Sword Bible", t.name)
        assertEquals("SSB", t.abbr)
        val bible = bibles.bible(t.id)!!
        assertEquals("For God so loved the world.", bible.chapter("JHN", 3)?.verses?.get(16))
        assertEquals("In the beginning", bible.chapter("GEN", 1)?.verses?.get(1))
        // No paragraphs marked in John 3: each verse on a line of its own.
        assertEquals(2, bible.chapter("JHN", 3)!!.blocks.filterIsInstance<Block.Para>().size)
        assertNotNull(bibles.translation(t.id))
        // A database that isn't a Bible says so.
        val other = db("contacts.db", "CREATE TABLE people (name TEXT)")
        assertTrue(runCatching { bibles.importFile(other, other.name, database) }.exceptionOrNull()?.message.orEmpty().contains("isn't a Bible"))
    }
}
