package app.kompakt.bible.read

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.kompakt.bible.data.Block
import app.kompakt.bible.data.Chapter
import app.kompakt.bible.data.HeadingKind
import app.kompakt.bible.data.ParaKind
import app.kompakt.bible.data.Span
import androidx.compose.ui.graphics.Color

/**
 * How the text is set: the reader's font, size and line spacing, and whether the Bible reads right to left (Hebrew,
 * Arabic, Persian).
 */
data class TextLook(val family: FontFamily, val size: Float, val spacing: Float, val jesusBold: Boolean = false, val rtl: Boolean = false)

/**
 * A chapter laid out at one width, block by block, for the reader's scrolling list: where each heading and paragraph
 * sits, and where each verse's words are, for tapping, marks and reading along.
 */
class ChapterLayout(
    val blocks: List<Laid>,
    /** Each verse's pieces: (block, start, end) in that block's text. A verse of poetry runs over several blocks. */
    val verses: Map<Int, List<Piece>>,
) {
    class Laid(val layout: TextLayoutResult, val top: Float, val heading: Boolean) {
        val bottom get() = top + layout.size.height
    }
    data class Piece(val block: Int, val start: Int, val end: Int)
    /** A line of text: where it sits, and how far down the chapter. */
    class Line(val block: Int, val line: Int, val top: Float, val bottom: Float, val left: Float, val right: Float, val baseline: Float)

    /** How tall block [i] is in the list: down to where the next one starts, gap included. */
    fun height(i: Int): Float = if (i + 1 < blocks.size) blocks[i + 1].top - blocks[i].top else blocks[i].layout.size.height.toFloat()

    /** Where [verse] starts: its block, and how far down that block. */
    fun place(verse: Int): Pair<Int, Int> {
        val p = verses[verse]?.firstOrNull() ?: return 0 to 0
        val b = blocks[p.block]
        return p.block to b.layout.getLineTop(b.layout.getLineForOffset(p.start)).toInt()
    }

    /** The verse at the top of the screen, [y] down the chapter: the first that starts there or below. */
    fun verseAt(y: Float): Int {
        val starts = verses.keys.map { it to yOf(it) }
        return starts.filter { it.second >= y - 1f }.minByOrNull { it.first }?.first ?: verses.keys.maxOrNull() ?: 1
    }

    /** How far down the chapter [verse] starts. */
    fun top(verse: Int): Float = if (verses.containsKey(verse)) yOf(verse) else 0f

    /**
     * The chapter cut into pages [height] tall, as a book's are: each starts on a whole line, and a heading never sits
     * alone at a page's foot. The chapter's end (its credit and the next chapter's button) needs [endHeight] after the
     * last line: on the last page if it fits there, else on a page of its own.
     */
    fun pages(height: Float, endHeight: Float, anchor: Float = -1f): Pages {
        class L(val block: Int, val top: Float, val bottom: Float)
        val lines = blocks.flatMapIndexed { i, b -> (0 until b.layout.lineCount).map { l -> L(i, b.top + b.layout.getLineTop(l), b.top + b.layout.getLineBottom(l)) } }
        val tops = mutableListOf<Float>()
        val bottoms = mutableListOf<Float>()
        var k = 0
        // Cut again at another height (the whole screen), a page still starts on the line that was at the top: the
        // pages before it are filled backwards from there.
        val a = if (anchor > 0f) lines.indexOfFirst { it.top >= anchor - 0.5f } else -1
        if (a > 0) {
            val before = mutableListOf<Pair<Float, Float>>()
            var end = a
            while (end > 0) {
                // The chapter's first page starts at its very top, above its number.
                fun topOf(i: Int) = if (i == 0) 0f else lines[i].top
                var start = end - 1
                while (start > 0 && lines[end - 1].bottom - topOf(start - 1) <= height) start--
                before += topOf(start) to lines[end - 1].bottom
                end = start
            }
            for ((t, b) in before.asReversed()) { tops += t; bottoms += b }
            k = a
        }
        while (k < lines.size) {
            val top = if (tops.isEmpty() && k == 0) 0f else lines[k].top
            var j = k
            while (j < lines.size && lines[j].bottom - top <= height) j++
            if (j == k) j = k + 1
            while (j < lines.size && j - 1 > k && blocks[lines[j - 1].block].heading) j--
            tops += top; bottoms += lines[j - 1].bottom
            k = j
        }
        if (tops.isEmpty()) { tops += 0f; bottoms += 0f }
        return Pages(tops.toFloatArray(), bottoms.toFloatArray(), bottoms.last() - tops.last() + endHeight > height)
    }

    /** Pages' tops and bottoms down the chapter; [endOwn]: the chapter's end has a page after them to itself. */
    class Pages(val tops: FloatArray, val bottoms: FloatArray, val endOwn: Boolean) {
        val count get() = tops.size + if (endOwn) 1 else 0
        /** The page that holds the line at [y]. */
        fun of(y: Float): Int = tops.indexOfLast { it <= y + 0.5f }.coerceAtLeast(0)
    }

    /** The verse a page is saved by: the first that starts on it, else the one running over it from the page before. */
    fun verseOn(top: Float, bottom: Float): Int {
        val starts = verses.keys.associateWith { yOf(it) }
        return starts.filter { it.value >= top - 1f && it.value < bottom }.keys.minOrNull()
            ?: starts.filter { it.value < top }.keys.maxOrNull() ?: verses.keys.minOrNull() ?: 1
    }

    private fun yOf(v: Int): Float {
        val p = verses[v]!!.first()
        val b = blocks[p.block]
        return b.top + b.layout.getLineTop(b.layout.getLineForOffset(p.start))
    }

    private val lineCache = HashMap<Int, List<Line>>()

    /**
     * The lines of [verse], each from its first letter to its last. Measured from the letters themselves: a line's own
     * edges include indents and the space a wrapped line ends in, which left marks running on past the words.
     */
    fun lines(verse: Int): List<Line> = lineCache.getOrPut(verse) {
        val out = mutableListOf<Line>()
        for (p in verses[verse] ?: emptyList()) {
            val b = blocks[p.block]
            val l = b.layout
            val text = l.layoutInput.text.text
            for (i in l.getLineForOffset(p.start)..l.getLineForOffset(maxOf(p.start, p.end - 1))) {
                var from = maxOf(p.start, l.getLineStart(i))
                var to = minOf(p.end, l.getLineEnd(i), text.length)
                while (from < to && text[from].isWhitespace()) from++
                while (to > from && text[to - 1].isWhitespace()) to--
                if (from >= to) continue
                // The first letter is at the line's right in a right-to-left Bible: the edges are whichever sits furthest out.
                val first = l.getBoundingBox(from)
                val last = l.getBoundingBox(to - 1)
                out += Line(p.block, i, b.top + l.getLineTop(i), b.top + l.getLineBottom(i), minOf(first.left, last.left), maxOf(first.right, last.right),
                    b.top + l.getLineBaseline(i))
            }
        }
        out
    }

    /** What's at [at] (x in the text column, y down the chapter): a footnote's index, or a verse. */
    sealed interface Hit { data class Note(val index: Int) : Hit; data class Verse(val number: Int) : Hit }

    fun hit(at: Offset): Hit? {
        val i = blocks.indexOfFirst { at.y >= it.top && at.y < it.bottom }
        if (i < 0) return null
        val b = blocks[i]
        val local = Offset(at.x, at.y - b.top)
        val off = b.layout.getOffsetForPosition(local)
        b.layout.layoutInput.text.getStringAnnotations(NOTE, maxOf(0, off - 2), off + 2).firstOrNull()?.let {
            return Hit.Note(it.item.toInt())
        }
        for ((v, pieces) in verses) for (p in pieces) if (p.block == i && off >= p.start && off <= p.end) return Hit.Verse(v)
        return null
    }

    companion object {
        const val NOTE = "note"

        fun noteMark(i: Int): String {
            var n = i
            val sb = StringBuilder()
            do { sb.insert(0, 'a' + n % 26); n = n / 26 - 1 } while (n >= 0)
            return sb.toString()
        }

        /**
         * Lays [chapter] out [width] px wide (the text column). [number] is shown big at the top, as a printed Bible
         * starts its chapters.
         */
        fun make(measurer: TextMeasurer, density: Density, chapter: Chapter, number: String, look: TextLook, width: Int): ChapterLayout {
            val size = look.size
            val lineH = size * look.spacing
            // Every block's direction is the Bible's own. Left unset, it was the app's (left to right), and a Hebrew verse's
            // words came out in the wrong order around the verse numbers, with its full stop at the wrong end.
            val base = TextStyle(fontFamily = look.family, fontSize = size.sp, lineHeight = lineH.sp, color = Color.Black,
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                textDirection = if (look.rtl) TextDirection.Rtl else TextDirection.Ltr)
            val linePx = with(density) { lineH.sp.toPx() }

            class Pending(val text: AnnotatedString, val style: TextStyle, val gap: Float, val heading: Boolean, val ranges: List<Triple<Int, Int, Int>>)
            val pending = mutableListOf<Pending>()
            // The chapter's number, big and bold.
            pending += Pending(AnnotatedString(number), base.copy(fontSize = (size * 2.2f).sp, lineHeight = (size * 2.6f).sp,
                fontWeight = FontWeight.Bold), 0f, true, emptyList())

            var verse = 0
            var gapNext = 0f
            var lastKind: ParaKind? = null
            for (block in chapter.blocks) when (block) {
                is Block.Heading -> {
                    val (style, gap) = when (block.kind) {
                        HeadingKind.Section -> base.copy(fontWeight = FontWeight.Bold) to linePx * 0.8f
                        HeadingKind.Major -> base.copy(fontWeight = FontWeight.Bold, fontSize = (size * 1.1f).sp, textAlign = TextAlign.Center) to linePx
                        HeadingKind.Title -> base.copy(fontStyle = FontStyle.Italic, fontSize = (size * 0.9f).sp) to linePx * 0.3f
                        HeadingKind.Parallel -> base.copy(fontStyle = FontStyle.Italic, fontSize = (size * 0.8f).sp) to 0f
                        HeadingKind.Speaker -> base.copy(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic, fontSize = (size * 0.9f).sp) to linePx * 0.4f
                    }
                    pending += Pending(AnnotatedString(block.text), style, maxOf(gap, gapNext), true, emptyList())
                    gapNext = 0f
                    lastKind = null
                }
                is Block.Para -> {
                    if (block.kind == ParaKind.Blank) { gapNext = linePx * 0.5f; continue }
                    val ranges = mutableListOf<Triple<Int, Int, Int>>()
                    var segStart = 0
                    // Whether the text so far ends in a space (cheaper than reading the whole text back each verse).
                    var endsSpace = false
                    val text = buildAnnotatedString {
                        for (s in block.spans) when (s) {
                            is Span.Verse -> {
                                if (verse > 0 && length > segStart) ranges += Triple(verse, segStart, length)
                                verse = s.number
                                segStart = length
                                // A space before the number, unless it starts the line.
                                if (length > 0 && !endsSpace) append(' ')
                                withStyle(SpanStyle(fontSize = 0.6.em, fontWeight = FontWeight.Bold, baselineShift = BaselineShift(0.4f))) { append(s.label) }
                                // A narrow space that doesn't break, so a number never ends a line apart from its verse.
                                append('\u202F')
                                endsSpace = false
                            }
                            is Span.Text -> {
                                val t = if (s.lord) s.text.uppercase() else s.text
                                var style = when {
                                    s.lord -> SpanStyle(fontSize = 0.82.em, letterSpacing = 0.04.em)
                                    s.added || s.selah -> SpanStyle(fontStyle = FontStyle.Italic)
                                    else -> null
                                }
                                if (s.jesus && look.jesusBold) style = (style ?: SpanStyle()).merge(SpanStyle(fontWeight = FontWeight.Bold))
                                if (style != null) withStyle(style!!) { append(t) } else append(t)
                                if (t.isNotEmpty()) endsSpace = t.last() == ' '
                            }
                            is Span.Note -> {
                                pushStringAnnotation(NOTE, s.index.toString())
                                withStyle(SpanStyle(fontSize = 0.6.em, fontStyle = FontStyle.Italic, baselineShift = BaselineShift(0.4f))) {
                                    append(noteMark(s.index))
                                }
                                pop()
                                endsSpace = false
                            }
                        }
                    }
                    if (verse > 0 && text.length > segStart) ranges += Triple(verse, segStart, text.length)
                    val poetry = block.kind in setOf(ParaKind.Poetry1, ParaKind.Poetry2, ParaKind.Poetry3, ParaKind.List1, ParaKind.List2)
                    val (first, rest) = when (block.kind) {
                        ParaKind.Prose -> 1.2f to 0f
                        ParaKind.Poetry1, ParaKind.List1 -> 0.6f to 2f
                        ParaKind.Poetry2, ParaKind.List2 -> 1.8f to 3f
                        ParaKind.Poetry3 -> 2.6f to 3.6f
                        ParaKind.Indent -> 1.2f to 1.2f
                        else -> 0f to 0f
                    }
                    val align = when (block.kind) { ParaKind.Center -> TextAlign.Center; ParaKind.Right -> TextAlign.End; else -> TextAlign.Start }
                    val lastPoetry = lastKind?.let { it in setOf(ParaKind.Poetry1, ParaKind.Poetry2, ParaKind.Poetry3, ParaKind.List1, ParaKind.List2) } == true
                    val gap = when {
                        lastKind == null -> gapNext
                        poetry && lastPoetry -> gapNext
                        else -> maxOf(gapNext, linePx * 0.35f)
                    }
                    pending += Pending(text, base.copy(textIndent = TextIndent(first.em, rest.em), textAlign = align), gap, false, ranges)
                    gapNext = 0f
                    lastKind = block.kind
                }
            }

            // Measure, stacking each block under the last.
            val laid = mutableListOf<Laid>()
            val verses = sortedMapOf<Int, MutableList<Piece>>()
            var y = 0f
            for ((i, p) in pending.withIndex()) {
                if (laid.isNotEmpty()) y += p.gap
                val layout = measurer.measure(p.text, p.style, constraints = Constraints.fixedWidth(width.coerceAtLeast(1)))
                laid += Laid(layout, y, p.heading)
                for ((v, s, e) in p.ranges) verses.getOrPut(v) { mutableListOf() } += Piece(i, s, e)
                y += layout.size.height
            }

            return ChapterLayout(laid, verses)
        }
    }
}
