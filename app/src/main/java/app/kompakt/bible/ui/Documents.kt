package app.kompakt.bible.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import com.mudita.mmd.components.text.TextMMD

/** Who made the app and where to write: the same in every language, and the same as the store and the documents say. */
const val MADE_BY = "Slow Pixels (David Altizer)"
const val SUPPORT_EMAIL = "david@slowpixels.com"

/**
 * The documents About shows in full, shipped inside the app so they read with no connection. They are in English only; their row in About ([label]) and their screen's title
 * ([title], which has to fit the header) are in the phone's language. The privacy policy and the terms are the very
 * files the store and slowpixels.com have (`docs/inkapps`, held equal by DocumentsTest).
 */
enum class Document(@StringRes val label: Int, @StringRes val title: Int, val asset: String) {
    Privacy(R.string.doc_privacy, R.string.doc_privacy_title, "docs/privacy-policy.md"),
    Terms(R.string.doc_terms, R.string.doc_terms_title, "docs/terms-of-use.md"),
    Licences(R.string.doc_licences, R.string.doc_licences_title, "licenses/NOTICES.txt"),
}

/**
 * One of the [Document]s, a page at a time. It's running text, so it has no scroll bar and gets the full width; swipes
 * and a screen reader turn its pages.
 */
@Composable
fun DocumentScreen(nav: Nav, name: String) {
    val doc = Document.entries.firstOrNull { it.name == name } ?: return Page(Words.of(R.string.about_title), nav) {}
    val context = LocalContext.current
    val blocks = remember(doc) {
        Doc.parse(runCatching { context.assets.open(doc.asset).bufferedReader().use { it.readText() } }.getOrDefault(""))
    }
    // The documents are in English only. In any other language their first line says so.
    val english = LocalConfiguration.current.locales[0].language == "en"
    val onlyEnglish = Words.of(R.string.doc_in_english)
    Page(Words.of(doc.title), nav, scrollBar = false) {
        if (!english) item("english") { DocBlock(Doc.Block.Note(onlyEnglish)) }
        for ((i, b) in blocks.withIndex()) item("b$i") { DocBlock(b) }
    }
}

@Composable
private fun DocBlock(b: Doc.Block) {
    val reading = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 25.sp, color = Color.Black)
    @Composable fun styled(text: String) = buildAnnotatedString {
        for ((piece, bold) in Doc.spans(text)) if (bold) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(piece) } else append(piece)
    }
    val sides = Modifier.fillMaxWidth().padding(start = Space.Margin, end = Space.Margin)
    when (b) {
        is Doc.Block.Heading -> TextMMD(b.text, style = reading, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = sides.padding(top = 18.dp, bottom = 4.dp))
        is Doc.Block.Note -> Text(styled(b.text), style = reading.copy(fontStyle = FontStyle.Italic, fontSize = 17.sp, lineHeight = 22.sp), modifier = sides.padding(top = 12.dp, bottom = 6.dp))
        is Doc.Block.Bullet -> Row(sides.padding(top = 4.dp, bottom = 6.dp)) {
            TextMMD("•", style = reading, modifier = Modifier.width(18.dp))
            Text(styled(b.text), style = reading)
        }
        // A table's row: its first cell in bold, then each other cell under its column's name. A table across this
        // screen would have columns a few letters wide.
        is Doc.Block.Entry -> Column(sides.padding(top = 6.dp, bottom = 8.dp)) {
            Text(b.text, style = reading, fontWeight = FontWeight.Bold)
            for ((column, cell) in b.facts) Text(buildAnnotatedString {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append("$column: ") }
                append(cell)
            }, style = reading, modifier = Modifier.padding(top = 2.dp))
        }
        is Doc.Block.Para -> Text(styled(b.text), style = reading, modifier = sides.padding(top = 4.dp, bottom = 8.dp))
    }
}

/**
 * The documents that ship inside the app, cut into blocks to show a page at a time. Written for the kinds of text they
 * come in: short Markdown (# titles, ## sections, - bullets, **bold**, *a note in italics*, and tables) and plain
 * licence text, whose hard-wrapped lines are joined back into paragraphs so they fill the Kompakt's narrow screen. As
 * the other Slow Pixels apps' (CompactCamera, CompactButtons, App Grid), with tables added: this app's privacy policy
 * has two.
 */
object Doc {
    sealed class Block {
        abstract val text: String
        data class Heading(override val text: String) : Block()
        data class Para(override val text: String) : Block()
        data class Bullet(override val text: String) : Block()
        /** A line in italics, such as who made it and when it took effect. */
        data class Note(override val text: String) : Block()
        /** A row of a table: its first cell, then each other cell with its column's name. */
        data class Entry(override val text: String, val facts: List<Pair<String, String>>) : Block()
    }

    fun parse(source: String): List<Block> {
        val out = mutableListOf<Block>()
        val lines = mutableListOf<String>()
        var bullet = false
        // The table being read: its columns' names, once its first row has gone by.
        var columns: List<String>? = null
        fun flush() {
            if (lines.isEmpty()) return
            val text = lines.joinToString(" ") { it.trim() }.replace(Regex("\\s+"), " ").trim()
            lines.clear()
            if (text.isEmpty()) return
            out += when {
                bullet -> Block.Bullet(text)
                text.length > 2 && text.startsWith("*") && !text.startsWith("**") && text.endsWith("*") -> Block.Note(text.trim('*').trim())
                else -> Block.Para(text)
            }
            bullet = false
        }
        for (raw in source.lines()) {
            val t = raw.trim()
            if (t.startsWith("|") && t.endsWith("|") && t.length > 1) {
                flush()
                val cells = t.trim('|').split('|').map { it.trim() }
                when {
                    // The line of dashes under a table's first row.
                    cells.all { c -> c.isNotEmpty() && c.all { it == '-' || it == ':' } } -> Unit
                    columns == null -> columns = cells
                    else -> out += Block.Entry(cells.first(), cells.drop(1).mapIndexedNotNull { i, c -> columns!!.getOrNull(i + 1)?.takeIf { c.isNotEmpty() }?.let { it to c } })
                }
                continue
            }
            columns = null
            when {
                t.isEmpty() -> flush()
                // The document's own title: the screen's header says it.
                t.startsWith("# ") -> flush()
                t.startsWith("## ") -> { flush(); out += Block.Heading(t.removePrefix("## ").trim()) }
                // Licence sections, "==== Apache License 2.0 ====".
                t.startsWith("====") && t.endsWith("====") -> { flush(); out += Block.Heading(t.trim('=').trim()) }
                t.startsWith("- ") -> { flush(); bullet = true; lines += t.removePrefix("- ") }
                else -> lines += t
            }
        }
        flush()
        return out
    }

    /** [text] in pieces, each bold or not, from Markdown's **bold**. */
    fun spans(text: String): List<Pair<String, Boolean>> {
        val parts = text.split("**")
        // An odd count of ** leaves the last one as written.
        if (parts.size % 2 == 0) return listOf(text to false)
        return parts.mapIndexedNotNull { i, s -> if (s.isEmpty()) null else s to (i % 2 == 1) }
    }
}
