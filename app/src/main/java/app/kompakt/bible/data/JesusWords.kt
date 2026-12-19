package app.kompakt.bible.data


/**
 * Where Jesus speaks, for translations that don't mark it themselves (the BSB doesn't; the KJV and WEB do). Taken from
 * the WEB's marks (assets/jesus_words.txt, see scripts/prepare_assets.py): whole verses, or which quotations of a verse.
 * Verse numbers line up across translations; where a translation has no quotation marks, only whole verses show.
 */
object JesusWords {
    /** [quotes] null is the whole verse; else which quotations, of [count] in the WEB. */
    class Mark(val quotes: Set<Int>?, val count: Int)

    var assets: Assets? = null
    private val all: Map<String, Map<Int, Mark>> by lazy {
        runCatching { parse(assets!!("jesus_words.txt").toString(Charsets.UTF_8)) }.getOrDefault(emptyMap())
    }

    fun parse(text: String): Map<String, Map<Int, Mark>> = text.lineSequence().filter { '\t' in it }.associate { line ->
        val (key, rest) = line.split('\t')
        key to rest.split(' ').associate { item ->
            if (':' !in item) item.toInt() to Mark(null, 0)
            else {
                val (v, q) = item.split(':')
                val (list, count) = q.split('/')
                v.toInt() to Mark(list.split(',').map { it.toInt() }.toSet(), count.toInt())
            }
        }
    }

    /**
     * John 1 where it has 52 verses (Hungarian and others): verse 38 is two there, and "What do you want?" begins 39.
     * By the WEB's numbers the disciples' words would be marked as his.
     */
    private val JOHN_1_OF_52 = parse("JHN 1\t39:0/2 40:0/1 43:0/1 44:0/1 48:0/1 49:1/2 51:0/1 52:0/1").getValue("JHN 1")

    private fun marks(code: String, c: Chapter) = if (code == "JHN" && c.number == 1 && c.lastVerse == 52) JOHN_1_OF_52 else all["$code ${c.number}"]

    /** [book] with Jesus' words marked, unless it marks them itself. */
    fun mark(book: BookText): BookText {
        if (Canon.book(book.code)?.testament != Canon.Testament.New) return book
        if (book.chapters.any { c -> c.blocks.any { b -> b is Block.Para && b.spans.any { it is Span.Text && it.jesus } } }) return book
        // Told by the mark that opens one sitting low and the other, high, only ever closing: a Bible that sets speech off
        // with dashes and keeps „…” for a quotation inside it (the Polish Słowo Życia) is left as it was.
        fun has(ch: Char) = book.chapters.any { c -> c.blocks.any { b -> b is Block.Para && b.spans.any { it is Span.Text && ch in it.text } } }
        val low = has('„') && has('“') && !has('”')
        return BookText(book.code, book.name, book.longName, book.chapters.map { c ->
            marks(book.code, c)?.let { mark(c, it, low) } ?: c
        })
    }

    /** [low]: quotations open with „ and close with “, as in Hungarian, German and Czech; else “…”. */
    private fun opens(ch: Char, low: Boolean) = ch == if (low) '„' else '“'
    private fun closes(ch: Char, low: Boolean) = ch == if (low) '“' else '”'

    fun mark(c: Chapter, marks: Map<Int, Mark>, low: Boolean = false): Chapter {
        // First, how many quotations each verse has here.
        val counts = HashMap<Int, Int>()
        walk(c, low) { verse, _, _, opened -> if (opened) counts[verse] = (counts[verse] ?: 0) + 1 }
        // Then each character: is it his?
        val blocks = ArrayList<Block>(c.blocks.size)
        var verse = 0
        var inQuote = false
        var seg = -1
        var next = 0
        for (b in c.blocks) {
            if (b !is Block.Para) { blocks += b; continue }
            val spans = ArrayList<Span>(b.spans.size)
            for (s in b.spans) when (s) {
                is Span.Verse -> { verse = s.number; next = 0; seg = -1; if (inQuote) { seg = 0; next = 1 }; spans += s }
                is Span.Text -> {
                    val run = StringBuilder()
                    var runMine = false
                    fun flush() { if (run.isNotEmpty()) { spans += s.copy(text = run.toString(), jesus = runMine); run.setLength(0) } }
                    for (ch in s.text) {
                        if (opens(ch, low) && !inQuote) { inQuote = true; seg = next++ }
                        val m = marks[verse]
                        // A whole verse in the WEB may have narration here ("So Jesus told them,"): where this translation
                        // has quotation marks, only the quotation counts.
                        val mine = m != null && (if (m.quotes == null) inQuote || (counts[verse] ?: 0) == 0
                            else inQuote && (m.count != counts[verse] || seg in m.quotes))
                        if (mine != runMine) { flush(); runMine = mine }
                        run.append(ch)
                        if (closes(ch, low)) inQuote = false
                    }
                    flush()
                }
                else -> spans += s
            }
            blocks += Block.Para(b.kind, spans)
        }
        return Chapter(c.number, blocks, c.notes)
    }

    /** Goes through the chapter's quotation marks; a quotation carried into a verse counts as opening there. */
    private fun walk(c: Chapter, low: Boolean, on: (verse: Int, seg: Int, ch: Char, opened: Boolean) -> Unit) {
        var verse = 0
        var inQuote = false
        for (b in c.blocks) if (b is Block.Para) for (s in b.spans) when (s) {
            is Span.Verse -> { verse = s.number; if (inQuote) on(verse, 0, ' ', true) }
            is Span.Text -> for (ch in s.text) {
                if (opens(ch, low) && !inQuote) { inQuote = true; on(verse, 0, ch, true) }
                if (closes(ch, low)) inQuote = false
            }
            else -> Unit
        }
    }
}
