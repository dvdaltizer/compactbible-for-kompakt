package app.kompakt.bible.data

import app.kompakt.bible.R
import app.kompakt.bible.Words
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.TreeMap
import java.util.zip.ZipFile
import javax.xml.parsers.SAXParserFactory

/**
 * A Bible brought in from a file its reader already has, in one of the forms Bible apps pass Bibles around in:
 *
 *  - USFM, the form the app's own translations are in: a zip of books (as eBible.org, Door43 and Paratext give them),
 *    or one book's file. Brought in as it is, so it keeps its paragraphs, poetry, headings and footnotes.
 *  - OSIS and Zefania, the two XML forms (CrossWire, zefania-sharp).
 *  - MyBible (.SQLite3), MySword (.bbl.mybible) and e-Sword (.bblx): databases with a row for every verse.
 *  - theWord (.ont, .ot, .nt): a line for every verse, in the King James Version's numbering.
 *
 * Whatever it was, it's written out as USFM books, and from there it's a translation like any other: read, searched,
 * highlighted, kept whole on the phone. Not ebooks (EPUB, Kindle, PDF): an ebook is pages of words, with nothing a
 * program can rely on to say where a verse starts, so nothing that goes by verse would find its place.
 *
 * Plain Kotlin but for the databases, which are read through [Tables] so the phone's own SQLite can do it.
 */
object Import {
    /** A Bible read from a file: its name, a short name, what the file says about itself, and its books as USFM. */
    class Draft(val name: String, val abbr: String, val about: String, val books: List<Pair<String, String>>,
                /** Books in the file that weren't recognised, and so were left out. */
                val skipped: Int = 0)

    /** The file can't be brought in; the message says why in plain words. */
    class Unreadable(message: String) : IOException(message)

    val KINDS: String get() = Words.of(R.string.import_kinds)
    private val NOT_EBOOKS: String get() = Words.of(R.string.import_is_ebook, KINDS)

    /** A database file opened for reading: its tables' names, and each row a query gives, as words. */
    interface Tables : java.io.Closeable {
        fun names(): Set<String>
        fun rows(sql: String, each: (List<String?>) -> Unit)
    }

    /**
     * Reads [file], which was called [fileName] where it came from. [database] opens a database file (null if it
     * isn't one); [kjvVerses] gives the King James Version's verses in each chapter, in Bible order, for the files
     * that go by its numbering (null when it isn't on the phone).
     */
    fun read(file: File, fileName: String, database: (File) -> Tables?, kjvVerses: () -> List<Triple<String, Int, Int>>?): Draft {
        val head = file.inputStream().use { s -> ByteArray(8192).let { b -> val n = s.read(b); if (n <= 0) ByteArray(0) else b.copyOf(n) } }
        val text = head.toString(Charsets.UTF_8)
        val lower = fileName.lowercase()
        val plain = fileName.substringBeforeLast('.').removeSuffix(".bbl").replace('_', ' ').trim().ifEmpty { Words.of(R.string.import_default_name) }
        return when {
            head.size >= 15 && head.copyOf(15).toString(Charsets.ISO_8859_1) == "SQLite format 3" ->
                (database(file) ?: throw Unreadable(Words.of(R.string.import_couldnt_open_this_file))).use { fromDatabase(it, plain) }
            head.size >= 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() -> fromZip(file, lower, plain)
            lower.endsWith(".ontx") || lower.endsWith(".otx") || lower.endsWith(".ntx") ->
                throw Unreadable(Words.of(R.string.import_theword_locked))
            lower.endsWith(".ont") || lower.endsWith(".ot") || lower.endsWith(".nt") ->
                fromTheWord(file.readLines(), newTestamentOnly = lower.endsWith(".nt"), oldOnly = lower.endsWith(".ot"), plain,
                    kjvVerses() ?: throw Unreadable(Words.of(R.string.import_needs_kjv)))
            "<XMLBIBLE" in text || "<xmlbible" in text -> file.inputStream().use { fromZefania(it, plain) }
            "<osis" in text -> file.inputStream().use { fromOsis(it, plain) }
            Regex("""\\id\s+[A-Z0-9]{3}""").containsMatchIn(text) -> fromUsfm(listOf(file.readText()), plain)
            lower.endsWith(".epub") || lower.endsWith(".mobi") || lower.endsWith(".azw") || lower.endsWith(".azw3") || lower.endsWith(".pdf") || text.startsWith("%PDF") ->
                throw Unreadable(NOT_EBOOKS)
            else -> throw Unreadable(Words.of(R.string.import_cant_read_kind, KINDS))
        }.also { if (it.books.isEmpty()) throw Unreadable(Words.of(R.string.import_no_books_in_file)) }
    }

    // ---- USFM ------------------------------------------------------------------------------------------------------

    private fun fromZip(file: File, lower: String, plain: String): Draft {
        val books = ArrayList<String>()
        var about = ""
        var title = ""
        ZipFile(file).use { zip ->
            val names = zip.entries().asSequence().map { it.name }.toList()
            if (lower.endsWith(".epub") || "mimetype" in names && names.any { it.endsWith(".opf") }) throw Unreadable(NOT_EBOOKS)
            for (e in zip.entries()) {
                val n = e.name.substringAfterLast('/')
                if (e.isDirectory || e.size > 20_000_000) continue
                fun text() = zip.getInputStream(e).use { it.readBytes() }.toString(Charsets.UTF_8).removePrefix("\uFEFF")
                when {
                    n.endsWith(".usfm", true) || n.endsWith(".sfm", true) -> books += text()
                    n == "copr.htm" -> text().let { page ->
                        about = Bibles.plainPage(page)
                        // eBible.org's page is headed with the Bible's own title.
                        title = Regex("<h1[^>]*>(.*?)</h1>", RegexOption.DOT_MATCHES_ALL).find(page)?.groupValues?.get(1)?.let { plainText(it) }.orEmpty()
                    }
                    // One Bible in one XML file, zipped, as Zefania and OSIS Bibles often come.
                    n.endsWith(".xml", true) && books.isEmpty() -> {
                        val t = text()
                        if ("<XMLBIBLE" in t.take(4000)) return fromZefania(t.byteInputStream(), plain)
                        if ("<osis" in t.take(4000)) return fromOsis(t.byteInputStream(), plain)
                    }
                }
            }
        }
        if (books.isEmpty()) throw Unreadable(Words.of(R.string.import_zip_no_bible, KINDS))
        return fromUsfm(books, title.take(60).ifBlank { plain }, about)
    }

    /** USFM books as they are, each under the code its \id line gives; front and back matter is left out. */
    internal fun fromUsfm(texts: List<String>, plain: String, about: String = ""): Draft {
        val id = Regex("""\\id\s+([A-Za-z0-9]{3})""")
        val books = LinkedHashMap<String, String>()
        var skipped = 0
        for (t in texts) {
            val code = id.find(t.take(400))?.groupValues?.get(1)?.uppercase()
            if (code == null || Canon.book(code) == null) { if (code != null && code !in MATTER) skipped++; continue }
            books[code] = Bibles.withoutStrongs(t.removePrefix("\uFEFF"))
        }
        return Draft(plain, shortName(plain), about, books.entries.sortedBy { Canon.order(it.key) }.map { it.key to it.value }, skipped)
    }

    private val MATTER = setOf("FRT", "BAK", "OTH", "INT", "CNC", "GLO", "TDX", "NDX", "XXA", "XXB", "XXC", "XXD", "XXE", "XXF", "XXG")

    // ---- Verses, row by row ----------------------------------------------------------------------------------------

    /** Verses gathered one at a time, then written out as USFM books in Bible order. */
    internal class Rows {
        private class Verse(val text: String, val newParagraph: Boolean, val heading: String, val psalmTitle: Boolean)
        private class Book(var name: String) { val chapters = TreeMap<Int, TreeMap<Int, Verse>>() }
        private val books = HashMap<String, Book>()
        private var marked = false
        var skipped = 0

        fun name(code: String, name: String) { if (name.isNotBlank()) books.getOrPut(code) { Book("") }.name = name.trim() }

        /**
         * [newParagraph]: the file says a paragraph starts here. [heading]: a section heading that stands above it, or
         * with [psalmTitle] a psalm's own title ("A Psalm of David"), which is Scripture and set as one.
         */
        fun verse(code: String, chapter: Int, verse: Int, text: String, newParagraph: Boolean = false, heading: String = "", psalmTitle: Boolean = false) {
            val t = text.replace('\\', ' ').collapse().trim()
            if (t.isEmpty() || chapter <= 0 || verse <= 0) return
            if (newParagraph && verse > 1) marked = true
            val into = books.getOrPut(code) { Book("") }.chapters.getOrPut(chapter) { TreeMap() }
            // The same verse twice (a verse told in two parts): one after the other.
            into[verse] = into[verse]?.let { Verse(it.text + " " + t, it.newParagraph, it.heading, it.psalmTitle) }
                ?: Verse(t, newParagraph, heading.replace('\\', ' ').collapse().trim(), psalmTitle)
        }

        /**
         * Where the file marks its paragraphs, they're kept. Where it marks none, each verse starts on a line of its
         * own, as Bibles without paragraphs are printed: a whole chapter as one block would be hard to read.
         */
        fun usfm(): List<Pair<String, String>> = books.entries.filter { it.value.chapters.isNotEmpty() }.sortedBy { Canon.order(it.key) }.map { (code, b) ->
            val name = b.name.ifEmpty { Canon.name(code) }
            val sb = StringBuilder("\\id $code\n\\h $name\n\\toc1 $name\n\\toc2 $name\n")
            for ((c, verses) in b.chapters) {
                sb.append("\\c ").append(c).append('\n')
                var first = true
                for ((v, x) in verses) {
                    if (x.heading.isNotEmpty()) sb.append(if (x.psalmTitle) "\\d " else "\\s ").append(x.heading).append('\n')
                    if (first || !marked || x.newParagraph || x.heading.isNotEmpty()) sb.append("\\p\n")
                    sb.append("\\v ").append(v).append(' ').append(x.text).append('\n')
                    first = false
                }
            }
            code to sb.toString()
        }
    }

    private fun draft(rows: Rows, name: String, abbr: String, about: String) =
        Draft(name.collapse().trim(), abbr.collapse().trim().ifEmpty { shortName(name) }.take(8), about.collapse().trim(), rows.usfm(), rows.skipped)

    /** A short name made from a long one: "Biblia Tysiąclecia" → "BT"; one word is cut short ("Gdańska" → "GDAŃS"). */
    internal fun shortName(name: String): String {
        val words = name.split(' ', '-', '.').filter { w -> w.any { it.isLetterOrDigit() } }
        val made = if (words.size >= 2) words.joinToString("") { w -> w.first { it.isLetterOrDigit() }.uppercase() } else name.filter { it.isLetterOrDigit() }.uppercase()
        return made.take(5).ifEmpty { Words.of(R.string.import_default_short_name) }
    }

    private fun plainText(html: String) = Html.decode(html.replace(Regex("<[^>]+>"), " ")).collapse().trim()

    private fun protestant(number: Int): String? = Canon.protestant.getOrNull(number - 1)?.code

    // ---- Zefania XML -----------------------------------------------------------------------------------------------

    /** Zefania numbers the books 1 to 66 in the usual order, and these after them. */
    private val ZEFANIA_MORE = mapOf(67 to "JDT", 68 to "WIS", 69 to "TOB", 70 to "SIR", 71 to "BAR", 72 to "1MA", 73 to "2MA")

    internal fun fromZefania(input: InputStream, plain: String): Draft {
        val rows = Rows()
        var title = ""; var short = ""; val about = StringBuilder()
        var book: String? = null; var chapter = 0; var verse = 0
        val text = StringBuilder(); val info = StringBuilder(); var heading = ""
        var inInfo = false; var skip = 0; var inVerse = false; var inCaption = false
        parse(input, object : DefaultHandler() {
            override fun startElement(uri: String?, local: String?, q: String, a: Attributes) {
                when (q.uppercase()) {
                    "XMLBIBLE" -> title = a.getValue("biblename").orEmpty()
                    "INFORMATION" -> inInfo = true
                    "BIBLEBOOK" -> {
                        val n = a.getValue("bnumber")?.trim()?.toIntOrNull() ?: 0
                        book = protestant(n) ?: ZEFANIA_MORE[n]
                        if (book == null) rows.skipped++ else rows.name(book!!, a.getValue("bname").orEmpty())
                    }
                    "CHAPTER" -> chapter = a.getValue("cnumber")?.trim()?.toIntOrNull() ?: 0
                    "CAPTION" -> { inCaption = true; text.setLength(0) }
                    "VERS" -> { verse = a.getValue("vnumber")?.trim()?.toIntOrNull() ?: 0; inVerse = true; text.setLength(0) }
                    "NOTE", "XREF" -> skip++
                    "BR" -> text.append(' ')
                }
                if (inInfo) info.setLength(0)
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inInfo) info.append(ch, start, length)
                else if ((inVerse || inCaption) && skip == 0) text.append(ch, start, length)
            }
            override fun endElement(uri: String?, local: String?, q: String) {
                when (q.uppercase()) {
                    "INFORMATION" -> inInfo = false
                    "NOTE", "XREF" -> if (skip > 0) skip--
                    "CAPTION" -> { inCaption = false; heading = text.toString() }
                    "VERS" -> {
                        book?.let { rows.verse(it, chapter, verse, text.toString(), heading = heading) }
                        heading = ""; inVerse = false
                    }
                    else -> if (inInfo) {
                        val v = info.toString().collapse().trim()
                        when (q.lowercase()) {
                            "title" -> if (v.isNotEmpty()) title = v
                            "identifier" -> short = v
                            "description", "rights", "publisher", "creator" -> if (v.isNotEmpty()) about.append(v).append(". ")
                        }
                    }
                }
            }
        })
        return draft(rows, title.ifBlank { plain }, short, about.toString())
    }

    // ---- OSIS XML --------------------------------------------------------------------------------------------------

    private val OSIS = mapOf(
        "Gen" to "GEN", "Exod" to "EXO", "Lev" to "LEV", "Num" to "NUM", "Deut" to "DEU", "Josh" to "JOS", "Judg" to "JDG", "Ruth" to "RUT",
        "1Sam" to "1SA", "2Sam" to "2SA", "1Kgs" to "1KI", "2Kgs" to "2KI", "1Chr" to "1CH", "2Chr" to "2CH", "Ezra" to "EZR", "Neh" to "NEH",
        "Esth" to "EST", "Job" to "JOB", "Ps" to "PSA", "Prov" to "PRO", "Eccl" to "ECC", "Song" to "SNG", "Isa" to "ISA", "Jer" to "JER",
        "Lam" to "LAM", "Ezek" to "EZK", "Dan" to "DAN", "Hos" to "HOS", "Joel" to "JOL", "Amos" to "AMO", "Obad" to "OBA", "Jonah" to "JON",
        "Mic" to "MIC", "Nah" to "NAM", "Hab" to "HAB", "Zeph" to "ZEP", "Hag" to "HAG", "Zech" to "ZEC", "Mal" to "MAL", "Matt" to "MAT",
        "Mark" to "MRK", "Luke" to "LUK", "John" to "JHN", "Acts" to "ACT", "Rom" to "ROM", "1Cor" to "1CO", "2Cor" to "2CO", "Gal" to "GAL",
        "Eph" to "EPH", "Phil" to "PHP", "Col" to "COL", "1Thess" to "1TH", "2Thess" to "2TH", "1Tim" to "1TI", "2Tim" to "2TI", "Titus" to "TIT",
        "Phlm" to "PHM", "Heb" to "HEB", "Jas" to "JAS", "1Pet" to "1PE", "2Pet" to "2PE", "1John" to "1JN", "2John" to "2JN", "3John" to "3JN",
        "Jude" to "JUD", "Rev" to "REV", "Tob" to "TOB", "Jdt" to "JDT", "Wis" to "WIS", "Sir" to "SIR", "Bar" to "BAR", "1Macc" to "1MA", "2Macc" to "2MA",
    )

    /**
     * OSIS says where a verse is in two ways, and both are read: a verse wrapped around its words, or a mark where
     * it starts (sID) and another where it ends (eID), which lets paragraphs and quotations cross verses.
     */
    internal fun fromOsis(input: InputStream, plain: String): Draft {
        val rows = Rows()
        var title = ""; var short = ""; val about = StringBuilder()
        var inHeader = false; var headerText: StringBuilder? = null
        var code: String? = null; var chapter = 0; var verse = 0
        var inVerse = false; var wrapped = false; var skip = 0; var paragraph = false
        var titleDepth = 0; var titleType = ""; var titleShort = ""; var heading = ""; var psalmTitle = false
        val text = StringBuilder(); val head = StringBuilder()
        fun end() {
            if (inVerse) code?.let { rows.verse(it, chapter, verse, text.toString(), paragraph, heading, psalmTitle) }
            if (inVerse) { paragraph = false; heading = ""; psalmTitle = false }
            inVerse = false; text.setLength(0)
        }
        parse(input, object : DefaultHandler() {
            override fun startElement(uri: String?, local: String?, q: String, a: Attributes) {
                when (q) {
                    "osisText" -> short = a.getValue("osisIDWork").orEmpty()
                    "header" -> inHeader = true
                    "div" -> if (a.getValue("type") == "book") {
                        end()
                        val id = a.getValue("osisID").orEmpty()
                        code = OSIS[id]
                        if (code == null) rows.skipped++
                        chapter = 0
                    }
                    "chapter" -> (a.getValue("osisID") ?: a.getValue("sID"))?.let { id ->
                        if (a.getValue("eID") == null) { end(); chapter = id.substringAfterLast('.').toIntOrNull() ?: (chapter + 1) }
                    }
                    "verse" -> if (a.getValue("eID") != null && a.getValue("sID") == null) end() else {
                        end()
                        // "Gen.1.1 Gen.1.2": verses told as one go under the first.
                        val id = (a.getValue("osisID") ?: a.getValue("sID")).orEmpty().substringBefore(' ').split('.')
                        id.getOrNull(1)?.toIntOrNull()?.let { chapter = it }
                        verse = id.getOrNull(2)?.substringBefore('-')?.toIntOrNull() ?: 0
                        wrapped = a.getValue("sID") == null
                        inVerse = verse > 0
                    }
                    "note" -> skip++
                    "p", "lg" -> if (!inVerse) paragraph = true
                    "l", "lb" -> if (inVerse) text.append(' ')
                    "title" -> if (!inHeader) {
                        // A psalm's own title is Scripture and stays with its words; other titles are headings.
                        if (titleDepth == 0 && !(inVerse && a.getValue("type") == "psalm")) {
                            titleDepth = 1; head.setLength(0); titleType = a.getValue("type").orEmpty(); titleShort = a.getValue("short").orEmpty()
                        } else if (titleDepth > 0) titleDepth++
                    }
                    // A quotation mark given as a milestone's own mark.
                    "q" -> a.getValue("marker")?.takeIf { it.isNotEmpty() && (a.getValue("sID") != null || a.getValue("eID") != null) }?.let { if (inVerse && skip == 0) text.append(it) }
                }
                if (inHeader && (q == "title" || q == "rights" || q == "description" || q == "publisher")) headerText = StringBuilder()
            }
            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inHeader) headerText?.append(ch, start, length)
                else if (titleDepth > 0) head.append(ch, start, length)
                else if (inVerse && skip == 0) text.append(ch, start, length)
            }
            override fun endElement(uri: String?, local: String?, q: String) {
                when (q) {
                    "header" -> inHeader = false
                    "note" -> if (skip > 0) skip--
                    "verse" -> if (wrapped) end()
                    "title" -> if (!inHeader && titleDepth > 0 && --titleDepth == 0) {
                        val t = head.toString().collapse().trim()
                        // A book's title names the book, if it's short enough to be a name ("THE FIRST BOOK OF MOSES,
                        // CALLED GENESIS" isn't; its short form is). A title inside a chapter is a section heading,
                        // but not one that only says which chapter it is.
                        if (chapter == 0) code?.let { c -> (titleShort.ifEmpty { t }).takeIf { it.length <= 28 }?.let { rows.name(c, it) } }
                        else if (!inVerse && titleType != "chapter" && titleType != "main" && titleType != "runningHead") { heading = t; psalmTitle = titleType == "psalm" }
                    }
                }
                if (inHeader) headerText?.let { sb ->
                    val v = sb.toString().collapse().trim()
                    if (q == "title" && title.isEmpty()) title = v else if (q != "title" && v.isNotEmpty()) about.append(v).append(". ")
                    headerText = null
                }
            }
            override fun endDocument() = end()
        })
        return draft(rows, title.ifBlank { plain }, short, about.toString())
    }

    private fun parse(input: InputStream, handler: DefaultHandler) {
        val factory = SAXParserFactory.newInstance()
        // Nothing outside the file is fetched for it. Parsers that don't know these switches fetch nothing anyway.
        for (f in listOf("http://xml.org/sax/features/external-general-entities", "http://xml.org/sax/features/external-parameter-entities",
            "http://apache.org/xml/features/nonvalidating/load-external-dtd")) runCatching { factory.setFeature(f, false) }
        try {
            factory.newSAXParser().parse(InputSource(input), handler)
        } catch (e: org.xml.sax.SAXException) {
            throw Unreadable(Words.of(R.string.import_damaged))
        }
    }

    // ---- MyBible, MySword and e-Sword: databases ------------------------------------------------------------------

    /** MyBible numbers its books in tens, with gaps where other canons' books go. */
    private val MYBIBLE = mapOf(
        10 to "GEN", 20 to "EXO", 30 to "LEV", 40 to "NUM", 50 to "DEU", 60 to "JOS", 70 to "JDG", 80 to "RUT", 90 to "1SA", 100 to "2SA",
        110 to "1KI", 120 to "2KI", 130 to "1CH", 140 to "2CH", 150 to "EZR", 160 to "NEH", 170 to "TOB", 180 to "JDT", 190 to "EST", 220 to "JOB",
        230 to "PSA", 240 to "PRO", 250 to "ECC", 260 to "SNG", 270 to "WIS", 280 to "SIR", 290 to "ISA", 300 to "JER", 310 to "LAM", 320 to "BAR",
        330 to "EZK", 340 to "DAN", 350 to "HOS", 360 to "JOL", 370 to "AMO", 380 to "OBA", 390 to "JON", 400 to "MIC", 410 to "NAM", 420 to "HAB",
        430 to "ZEP", 440 to "HAG", 450 to "ZEC", 460 to "MAL", 462 to "1MA", 464 to "2MA", 470 to "MAT", 480 to "MRK", 490 to "LUK", 500 to "JHN",
        510 to "ACT", 520 to "ROM", 530 to "1CO", 540 to "2CO", 550 to "GAL", 560 to "EPH", 570 to "PHP", 580 to "COL", 590 to "1TH", 600 to "2TH",
        610 to "1TI", 620 to "2TI", 630 to "TIT", 640 to "PHM", 650 to "HEB", 660 to "JAS", 670 to "1PE", 680 to "2PE", 690 to "1JN", 700 to "2JN",
        710 to "3JN", 720 to "JUD", 730 to "REV",
    )

    internal fun fromDatabase(db: Tables, plain: String): Draft {
        val names = db.names().associateBy { it.lowercase() }
        val rows = Rows()
        return when {
            "verses" in names -> {
                val info = HashMap<String, String>()
                if ("info" in names) runCatching { db.rows("SELECT name, value FROM info") { r -> info[r[0].orEmpty().lowercase()] = r.getOrNull(1).orEmpty() } }
                val unknown = HashSet<String>()
                for (table in listOf("books", "books_all")) if (table in names) runCatching {
                    db.rows("SELECT book_number, long_name FROM ${names[table]}") { r -> MYBIBLE[r[0]?.toIntOrNull()]?.let { rows.name(it, r.getOrNull(1).orEmpty()) } }
                }
                var paragraph = false
                var last = ""
                db.rows("SELECT book_number, chapter, verse, text FROM ${names["verses"]} ORDER BY book_number, chapter, verse") { r ->
                    val code = MYBIBLE[r[0]?.toIntOrNull()]
                    if (code == null) unknown += r[0].orEmpty()
                    else {
                        val t = r.getOrNull(3).orEmpty().trim()
                        // A break after a chapter's last verse says nothing about the next chapter's first.
                        "$code.${r[1]}".let { if (it != last) { last = it; paragraph = false } }
                        // "<pb/>" is a paragraph break, written before the verse that starts one or after the one that ends one.
                        rows.verse(code, r[1]?.toIntOrNull() ?: 0, r[2]?.toIntOrNull() ?: 0, cleanMyBible(t), newParagraph = paragraph || t.startsWith("<pb/>"))
                        paragraph = t.endsWith("<pb/>")
                    }
                }
                rows.skipped = unknown.size
                draft(rows, info["description"].orEmpty().ifBlank { plain }, "", plainText(info["detailed_info"].orEmpty()).take(1500))
            }
            "bible" in names -> {
                var title = ""; var short = ""; var about = ""
                if ("details" in names) runCatching {
                    db.rows("SELECT Description, Abbreviation, Comments FROM ${names["details"]}") { r ->
                        title = r[0].orEmpty(); short = r.getOrNull(1).orEmpty(); about = plainText(unRtf(r.getOrNull(2).orEmpty())).take(1500)
                    }
                }
                var paragraph = false
                var last = ""
                var unknown = 0
                db.rows("SELECT Book, Chapter, Verse, Scripture FROM ${names["bible"]} ORDER BY Book, Chapter, Verse") { r ->
                    val code = protestant(r[0]?.toIntOrNull() ?: 0)
                    if (code == null) unknown++
                    else {
                        val t = r.getOrNull(3).orEmpty()
                        "$code.${r[1]}".let { if (it != last) { last = it; paragraph = false } }
                        rows.verse(code, r[1]?.toIntOrNull() ?: 0, r[2]?.toIntOrNull() ?: 0, cleanMySword(t), newParagraph = paragraph)
                        paragraph = endsParagraph(t)
                    }
                }
                rows.skipped = if (unknown > 0) 1 else 0
                draft(rows, title.ifBlank { plain }, short, about)
            }
            else -> throw Unreadable(Words.of(R.string.import_database_unknown))
        }
    }

    private val MYBIBLE_DROP = Regex("<(S|m|f|n|h)>.*?</\\1>", RegexOption.DOT_MATCHES_ALL)
    private val ANY_TAG = Regex("<[^>]{0,200}>")

    /** A MyBible verse without its marks: Strong's numbers, notes and headings go whole; words in other marks stay. */
    internal fun cleanMyBible(t: String): String = t.replace(MYBIBLE_DROP, "").replace("<pb/>", " ").replace("<br/>", " ").replace(ANY_TAG, "")

    private val MYSWORD_DROP = Regex("<RF[^>]*>.*?<Rf>|<TS[0-9]*>.*?<Ts>|<RX[^>]*>.*?<Rx>", RegexOption.DOT_MATCHES_ALL)

    /** A MySword, e-Sword or theWord verse without its marks: footnotes and titles go whole; words in other marks stay. */
    internal fun cleanMySword(t: String): String = unRtf(t).replace(MYSWORD_DROP, "").replace(ANY_TAG, "").replace("¶", " ")

    /** Whether a paragraph ends with this verse ("<CM>" in MySword and theWord, "\par" in e-Sword). */
    internal fun endsParagraph(t: String): Boolean = t.trimEnd().let { it.endsWith("<CM>") || it.endsWith("\\par") || it.endsWith("\\par}") }

    private val RTF_UNICODE = Regex("""\\u(-?\d+)\??""")
    private val RTF_BYTE = Regex("""\\'([0-9a-fA-F]{2})""")
    private val RTF_WORD = Regex("""\\[a-zA-Z]+-?\d* ?""")

    /** e-Sword keeps verses as rich text: its commands are taken out and its escaped letters put back. */
    internal fun unRtf(t: String): String {
        if ('\\' !in t) return t
        return t.replace(RTF_UNICODE) { m -> m.groupValues[1].toInt().let { if (it < 0) it + 65536 else it }.toChar().toString() }
            .replace(RTF_BYTE) { m -> byteArrayOf(m.groupValues[1].toInt(16).toByte()).toString(charset("windows-1252")) }
            .replace(RTF_WORD, "").replace("{", "").replace("}", "")
    }

    // ---- theWord -----------------------------------------------------------------------------------------------------

    /** A line for every verse of the King James Version, in order ([kjv]); the file's own details follow the verses. */
    internal fun fromTheWord(lines: List<String>, newTestamentOnly: Boolean, oldOnly: Boolean, plain: String, kjv: List<Triple<String, Int, Int>>): Draft {
        val chapters = kjv.filter { (code, _, _) ->
            val t = Canon.book(code)?.testament
            if (newTestamentOnly) t == Canon.Testament.New else if (oldOnly) t == Canon.Testament.Old else t != Canon.Testament.Deutero
        }
        val total = chapters.sumOf { it.third }
        if (lines.size < total) throw Unreadable(Words.many(R.plurals.import_theword_cut_short, lines.size, lines.size, total))
        val rows = Rows()
        var i = 0
        var paragraph = false
        for ((code, chapter, verses) in chapters) for (v in 1..verses) {
            if (v == 1) paragraph = false
            val t = lines[i++].removePrefix("\uFEFF")
            rows.verse(code, chapter, v, cleanMySword(t), newParagraph = paragraph)
            paragraph = endsParagraph(t)
        }
        val details = lines.drop(total).mapNotNull { l -> l.substringBefore('=', "").trim().lowercase().takeIf { it.isNotEmpty() }?.let { it to l.substringAfter('=').trim() } }.toMap()
        return draft(rows, (details["description"] ?: details["title"]).orEmpty().ifBlank { plain }, details["short.title"].orEmpty(),
            plainText(details["about"].orEmpty()).take(1500))
    }
}
