package app.kompakt.bible.data

/**
 * The books of the Bible by their USFM codes, with English names and the short forms people type. Translations
 * bring their own names (other languages, Catholic books); these are for English and for reading references.
 */
object Canon {
    /**
     * The books' names as Hebrew Bibles print them, without vowel points, as people type them. eBible.org's Modern
     * Hebrew Bible names its New Testament books by sounding out the English ("ג'ון" for John, "אפרים" for Ephesians),
     * so a Hebrew Bible's own names give way to these.
     */
    val HEBREW_NAMES = mapOf(
        "GEN" to "בראשית", "EXO" to "שמות", "LEV" to "ויקרא", "NUM" to "במדבר", "DEU" to "דברים", "JOS" to "יהושע",
        "JDG" to "שופטים", "RUT" to "רות", "1SA" to "שמואל א", "2SA" to "שמואל ב", "1KI" to "מלכים א", "2KI" to "מלכים ב",
        "1CH" to "דברי הימים א", "2CH" to "דברי הימים ב", "EZR" to "עזרא", "NEH" to "נחמיה", "EST" to "אסתר", "JOB" to "איוב",
        "PSA" to "תהלים", "PRO" to "משלי", "ECC" to "קהלת", "SNG" to "שיר השירים", "ISA" to "ישעיהו", "JER" to "ירמיהו",
        "LAM" to "איכה", "EZK" to "יחזקאל", "DAN" to "דניאל", "HOS" to "הושע", "JOL" to "יואל", "AMO" to "עמוס",
        "OBA" to "עובדיה", "JON" to "יונה", "MIC" to "מיכה", "NAM" to "נחום", "HAB" to "חבקוק", "ZEP" to "צפניה",
        "HAG" to "חגי", "ZEC" to "זכריה", "MAL" to "מלאכי",
        "MAT" to "מתי", "MRK" to "מרקוס", "LUK" to "לוקס", "JHN" to "יוחנן", "ACT" to "מעשי השליחים", "ROM" to "הרומים",
        "1CO" to "קורינתים א", "2CO" to "קורינתים ב", "GAL" to "הגלטים", "EPH" to "האפסים", "PHP" to "הפיליפים",
        "COL" to "הקולוסים", "1TH" to "תסלוניקים א", "2TH" to "תסלוניקים ב", "1TI" to "טימותיאוס א", "2TI" to "טימותיאוס ב",
        "TIT" to "טיטוס", "PHM" to "פילימון", "HEB" to "העברים", "JAS" to "יעקב", "1PE" to "פטרוס א", "2PE" to "פטרוס ב",
        "1JN" to "יוחנן א", "2JN" to "יוחנן ב", "3JN" to "יוחנן ג", "JUD" to "יהודה", "REV" to "ההתגלות",
    )

    class Book(val code: String, val name: String, val chapters: Int, val testament: Testament, vararg val aliases: String)

    enum class Testament { Old, New, Deutero }

    val books: List<Book> = listOf(
        Book("GEN", "Genesis", 50, Testament.Old, "gen", "ge", "gn"),
        Book("EXO", "Exodus", 40, Testament.Old, "exod", "exo", "ex"),
        Book("LEV", "Leviticus", 27, Testament.Old, "lev", "le", "lv"),
        Book("NUM", "Numbers", 36, Testament.Old, "num", "nu", "nm", "nb"),
        Book("DEU", "Deuteronomy", 34, Testament.Old, "deut", "deu", "de", "dt"),
        Book("JOS", "Joshua", 24, Testament.Old, "josh", "jos", "jsh"),
        Book("JDG", "Judges", 21, Testament.Old, "judg", "jdg", "jg", "jdgs"),
        Book("RUT", "Ruth", 4, Testament.Old, "rut", "ru", "rth"),
        Book("1SA", "1 Samuel", 31, Testament.Old, "1sam", "1sa", "1sm", "1s", "isamuel", "firstsamuel"),
        Book("2SA", "2 Samuel", 24, Testament.Old, "2sam", "2sa", "2sm", "2s", "iisamuel", "secondsamuel"),
        Book("1KI", "1 Kings", 22, Testament.Old, "1kgs", "1ki", "1k", "1kin", "ikings", "firstkings"),
        Book("2KI", "2 Kings", 25, Testament.Old, "2kgs", "2ki", "2k", "2kin", "iikings", "secondkings"),
        Book("1CH", "1 Chronicles", 29, Testament.Old, "1chr", "1ch", "1chron", "ichronicles", "firstchronicles"),
        Book("2CH", "2 Chronicles", 36, Testament.Old, "2chr", "2ch", "2chron", "iichronicles", "secondchronicles"),
        Book("EZR", "Ezra", 10, Testament.Old, "ezr", "ezra"),
        Book("NEH", "Nehemiah", 13, Testament.Old, "neh", "ne"),
        Book("EST", "Esther", 10, Testament.Old, "esth", "est", "es"),
        Book("JOB", "Job", 42, Testament.Old, "job", "jb"),
        Book("PSA", "Psalms", 150, Testament.Old, "ps", "psa", "psalm", "pss", "psm"),
        Book("PRO", "Proverbs", 31, Testament.Old, "prov", "pro", "pr", "prv"),
        Book("ECC", "Ecclesiastes", 12, Testament.Old, "eccl", "ecc", "ec", "qoh"),
        Book("SNG", "Song of Songs", 8, Testament.Old, "song", "sos", "songofsolomon", "canticles", "sng", "ss"),
        Book("ISA", "Isaiah", 66, Testament.Old, "isa", "is"),
        Book("JER", "Jeremiah", 52, Testament.Old, "jer", "je", "jr"),
        Book("LAM", "Lamentations", 5, Testament.Old, "lam", "la"),
        Book("EZK", "Ezekiel", 48, Testament.Old, "ezek", "eze", "ezk"),
        Book("DAN", "Daniel", 12, Testament.Old, "dan", "da", "dn"),
        Book("HOS", "Hosea", 14, Testament.Old, "hos", "ho"),
        Book("JOL", "Joel", 3, Testament.Old, "joel", "jl", "jol"),
        Book("AMO", "Amos", 9, Testament.Old, "amos", "am", "amo"),
        Book("OBA", "Obadiah", 1, Testament.Old, "obad", "ob", "oba"),
        Book("JON", "Jonah", 4, Testament.Old, "jonah", "jon", "jnh"),
        Book("MIC", "Micah", 7, Testament.Old, "mic", "mc"),
        Book("NAM", "Nahum", 3, Testament.Old, "nah", "na", "nam"),
        Book("HAB", "Habakkuk", 3, Testament.Old, "hab", "hb"),
        Book("ZEP", "Zephaniah", 3, Testament.Old, "zeph", "zep", "zp"),
        Book("HAG", "Haggai", 2, Testament.Old, "hag", "hg"),
        Book("ZEC", "Zechariah", 14, Testament.Old, "zech", "zec", "zc"),
        Book("MAL", "Malachi", 4, Testament.Old, "mal", "ml"),
        Book("MAT", "Matthew", 28, Testament.New, "matt", "mat", "mt"),
        Book("MRK", "Mark", 16, Testament.New, "mark", "mrk", "mk", "mr"),
        Book("LUK", "Luke", 24, Testament.New, "luke", "luk", "lk"),
        Book("JHN", "John", 21, Testament.New, "john", "jhn", "jn", "joh"),
        Book("ACT", "Acts", 28, Testament.New, "acts", "act", "ac"),
        Book("ROM", "Romans", 16, Testament.New, "rom", "ro", "rm"),
        Book("1CO", "1 Corinthians", 16, Testament.New, "1cor", "1co", "icorinthians", "firstcorinthians"),
        Book("2CO", "2 Corinthians", 13, Testament.New, "2cor", "2co", "iicorinthians", "secondcorinthians"),
        Book("GAL", "Galatians", 6, Testament.New, "gal", "ga"),
        Book("EPH", "Ephesians", 6, Testament.New, "eph", "ephes"),
        Book("PHP", "Philippians", 4, Testament.New, "phil", "php", "pp"),
        Book("COL", "Colossians", 4, Testament.New, "col", "co"),
        Book("1TH", "1 Thessalonians", 5, Testament.New, "1thess", "1th", "1thes", "ithessalonians", "firstthessalonians"),
        Book("2TH", "2 Thessalonians", 3, Testament.New, "2thess", "2th", "2thes", "iithessalonians", "secondthessalonians"),
        Book("1TI", "1 Timothy", 6, Testament.New, "1tim", "1ti", "itimothy", "firsttimothy"),
        Book("2TI", "2 Timothy", 4, Testament.New, "2tim", "2ti", "iitimothy", "secondtimothy"),
        Book("TIT", "Titus", 3, Testament.New, "tit", "ti"),
        Book("PHM", "Philemon", 1, Testament.New, "philem", "phm", "phlm", "pm"),
        Book("HEB", "Hebrews", 13, Testament.New, "heb"),
        Book("JAS", "James", 5, Testament.New, "jas", "jm", "jam"),
        Book("1PE", "1 Peter", 5, Testament.New, "1pet", "1pe", "1pt", "1p", "ipeter", "firstpeter"),
        Book("2PE", "2 Peter", 3, Testament.New, "2pet", "2pe", "2pt", "2p", "iipeter", "secondpeter"),
        Book("1JN", "1 John", 5, Testament.New, "1john", "1jn", "1jo", "ijohn", "firstjohn"),
        Book("2JN", "2 John", 1, Testament.New, "2john", "2jn", "2jo", "iijohn", "secondjohn"),
        Book("3JN", "3 John", 1, Testament.New, "3john", "3jn", "3jo", "iiijohn", "thirdjohn"),
        Book("JUD", "Jude", 1, Testament.New, "jude", "jud", "jd"),
        Book("REV", "Revelation", 22, Testament.New, "rev", "re", "revelations", "apocalypse"),
        // Books in Catholic and Orthodox Bibles, and the Septuagint.
        Book("TOB", "Tobit", 14, Testament.Deutero, "tob", "tb"),
        Book("JDT", "Judith", 16, Testament.Deutero, "jdt", "jdth"),
        Book("ESG", "Esther (Greek)", 10, Testament.Deutero, "esg", "addesth"),
        Book("WIS", "Wisdom", 19, Testament.Deutero, "wis", "wisdomofsolomon"),
        Book("SIR", "Sirach", 51, Testament.Deutero, "sir", "ecclesiasticus", "ecclus"),
        Book("BAR", "Baruch", 6, Testament.Deutero, "bar"),
        Book("LJE", "Letter of Jeremiah", 1, Testament.Deutero, "lje", "epjer"),
        Book("S3Y", "Song of the Three", 1, Testament.Deutero, "s3y", "prazar"),
        Book("SUS", "Susanna", 1, Testament.Deutero, "sus"),
        Book("BEL", "Bel and the Dragon", 1, Testament.Deutero, "bel"),
        Book("1MA", "1 Maccabees", 16, Testament.Deutero, "1macc", "1ma", "imaccabees"),
        Book("2MA", "2 Maccabees", 15, Testament.Deutero, "2macc", "2ma", "iimaccabees"),
        Book("3MA", "3 Maccabees", 7, Testament.Deutero, "3macc", "3ma"),
        Book("4MA", "4 Maccabees", 18, Testament.Deutero, "4macc", "4ma"),
        Book("1ES", "1 Esdras", 9, Testament.Deutero, "1esd", "1es"),
        Book("2ES", "2 Esdras", 16, Testament.Deutero, "2esd", "2es"),
        Book("MAN", "Prayer of Manasseh", 1, Testament.Deutero, "man", "prman"),
        Book("PS2", "Psalm 151", 1, Testament.Deutero, "ps151"),
        Book("DAG", "Daniel (Greek)", 14, Testament.Deutero, "dag"),
    )

    /**
     * The Psalms whose title is a verse of its own (two in 51, 52, 54 and 60) in the Bibles numbered as the Hebrew is:
     * the Hungarian, German, French and Czech ones here. Each with how many verses it has in the English numbering.
     */
    val TITLED_PSALMS = mapOf(3 to 8, 4 to 8, 5 to 12, 6 to 10, 7 to 17, 8 to 9, 9 to 20, 12 to 8, 18 to 50, 19 to 14, 20 to 9, 21 to 13,
        22 to 31, 30 to 12, 31 to 24, 34 to 22, 36 to 12, 38 to 22, 39 to 13, 40 to 17, 41 to 13, 42 to 11, 44 to 26, 45 to 17, 46 to 11,
        47 to 9, 48 to 14, 49 to 20, 51 to 19, 52 to 9, 53 to 6, 54 to 7, 55 to 23, 56 to 13, 57 to 11, 58 to 11, 59 to 17, 60 to 12,
        61 to 8, 62 to 12, 63 to 11, 64 to 10, 65 to 13, 67 to 7, 68 to 35, 69 to 36, 70 to 5, 75 to 10, 76 to 12, 77 to 20, 80 to 19,
        81 to 16, 83 to 18, 84 to 12, 85 to 13, 88 to 18, 89 to 52, 92 to 15, 102 to 28, 108 to 13, 140 to 13, 142 to 7)

    /** Chapters a verse of the day comes from that the Károli Bible begins a verse or two sooner or later than the English ones. */
    val KAROLI_FURTHER = mapOf("ECC 12" to 2, "ISA 64" to -1, "PRO 12" to -1)

    private val byCode = books.associateBy { it.code }
    fun book(code: String): Book? = byCode[code]
    fun name(code: String) = byCode[code]?.name ?: code
    /** Protestant canon order: 0..65; others after. */
    fun order(code: String) = books.indexOfFirst { it.code == code }.let { if (it < 0) 999 else it }
    val protestant = books.take(66)

    /** "Psalm 23", not "Psalms 23": one Psalm is named in the singular. */
    fun single(name: String, code: String) = if (code == "PSA" && name == "Psalms") "Psalm" else name

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9]"), "")

    /** Finds the book [text] names: "1 Cor", "jn", "Song of Solomon", "Psalm". */
    fun findBook(text: String): Book? {
        val n = norm(text)
        if (n.isEmpty()) return null
        books.firstOrNull { norm(it.name) == n || n in it.aliases || it.code.lowercase() == n }?.let { return it }
        // Prefixes of a full name ("phili" is Philippians before Philemon, as the Bible orders them).
        books.firstOrNull { norm(it.name).startsWith(n) && n.length >= 2 }?.let { return it }
        return books.firstOrNull { b -> b.aliases.any { it.startsWith(n) } && n.length >= 2 }
    }

    /**
     * Reads a reference as people type it: "John 3:16", "jn 3 16", "1 Cor 13", "Luke 11:1-9", "Ps 23". Null when it
     * isn't one.
     */
    fun parse(text: String): Ref? {
        val m = Regex("""^\s*([1-3]?\s*[A-Za-z][A-Za-z .]*?)\s*(\d+)?(?:\s*[:. ]\s*(\d+)(?:\s*[-–—]\s*(\d+))?)?\s*$""").find(text) ?: return null
        val book = findBook(m.groupValues[1]) ?: return null
        val chapter = m.groupValues[2].toIntOrNull() ?: 1
        if (chapter < 1 || chapter > book.chapters) return null
        val verse = m.groupValues[3].toIntOrNull() ?: 0
        val end = m.groupValues[4].toIntOrNull()?.takeIf { it >= verse } ?: verse
        return Ref(book.code, chapter, verse, end)
    }
}

/** A place in the Bible: [verse] 0 is the whole chapter; [end] is the last verse of a range. */
@kotlinx.serialization.Serializable
data class Ref(val book: String, val chapter: Int, val verse: Int = 0, val end: Int = verse) {
    fun label(name: String = Canon.name(book)): String {
        val n = Canon.single(name, book)
        return when {
            verse <= 0 -> "$n $chapter"
            end > verse -> "$n $chapter:$verse–$end"
            else -> "$n $chapter:$verse"
        }
    }
    val key get() = "$book.$chapter.$verse"
}

/**
 * "Luke 11:1–4, 9" for chosen verses of one chapter: runs become ranges. Verses from more than one chapter are
 * joined with "; ".
 */
fun referenceLabel(bookName: String, chapter: Int, verses: List<Int>): String {
    val name = if (bookName == "Psalms") "Psalm" else bookName
    val sorted = verses.distinct().sorted()
    if (sorted.isEmpty()) return "$name $chapter"
    val parts = mutableListOf<String>()
    var start = sorted[0]
    var prev = start
    for (v in sorted.drop(1) + Int.MAX_VALUE) {
        if (v == prev + 1) { prev = v; continue }
        parts += if (prev > start) "$start–$prev" else "$start"
        start = v; prev = v
    }
    return "$name $chapter:${parts.joinToString(", ")}"
}
