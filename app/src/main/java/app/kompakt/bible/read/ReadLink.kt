package app.kompakt.bible.read

import app.kompakt.bible.data.Canon
import app.kompakt.bible.data.Ref

/**
 * Links that open a chapter from another app, asked for by a reader building a reading-plan app:
 *
 *     compactbible://read/<BOOK>/<chapter>[/<verse>][?version=<short name>]
 *
 * BOOK is a USFM code (GEN, MAT, JHN, TOB…), in any case. version is a translation's short name as the app shows it
 * (BSB, KJV, WEB, ESV, KJVA…), in any case. A link only opens a chapter: it never downloads, adds a translation or
 * changes a setting, and a translation it names is read for that visit only. A link that can't be read does nothing.
 */
object ReadLink {
    const val SCHEME = "compactbible"
    private const val PREFIX = "$SCHEME://read/"

    /** A link as read: where to open, and the translation it asks for, if any. */
    data class Link(val ref: Ref, val version: String?)

    /** Why a link's translation isn't the one read. */
    sealed interface Missing {
        /** No translation of that short name has been added. */
        data class NotAdded(val version: String) : Missing
        /** The translation ([abbr]) has been added but hasn't the book (Tobit in the BSB). */
        data class NoBook(val abbr: String) : Missing
    }

    /** The translation to read in for this visit (null: the reader's own), and why not the one asked for. */
    data class Visit(val translation: String?, val missing: Missing?)

    /** [text] read as a link, or null when it isn't one this app opens. */
    fun parse(text: String?): Link? {
        if (text == null || text.length > 300) return null
        if (!text.regionMatches(0, PREFIX, 0, PREFIX.length, ignoreCase = true)) return null
        val rest = text.substring(PREFIX.length).substringBefore('#')
        val path = rest.substringBefore('?')
        val query = rest.substringAfter('?', "")
        val parts = path.trim('/').split('/')
        if (parts.size !in 2..3) return null
        val book = Canon.book(parts[0].uppercase()) ?: return null
        val chapter = parts[1].toIntOrNull()?.takeIf { it in 1..book.chapters } ?: return null
        val verse = if (parts.size == 3) parts[2].toIntOrNull()?.takeIf { it in 1..200 } ?: return null else 0
        val version = query.split('&').map { it.split('=', limit = 2) }
            .firstOrNull { it.size == 2 && it[0].equals("version", ignoreCase = true) }?.get(1)
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrNull() }
            ?.trim()?.takeIf { it.isNotEmpty() && it.length <= 40 }
        return Link(Ref(book.code, chapter, verse), version)
    }

    /**
     * Which translation [link] is read in. [added] is each translation on hand, its id and short name; [own] the id of
     * the translation the reader chose last ("" when there's none on hand); [hasBook] whether a translation has a book.
     * The one asked for when it's added and has the book. Else, with the reason, the reader's own (the author, Dec 8, 2026:
     * "if they have their own preferred translation and they dont have the one of the link default to whatever they
     * used last"), or with none chosen [fallback], the BSB ("if there is nothing selected default to BSB"). A short name
     * is matched before an id, in any case. A link naming no translation is read in their own.
     */
    fun resolve(link: Link, added: List<Pair<String, String>>, own: String, fallback: String, hasBook: (id: String, book: String) -> Boolean): Visit {
        val asked = link.version ?: return Visit(null, null)
        fun instead(why: Missing) = Visit(if (own.isEmpty()) fallback.takeIf { it in added.map { a -> a.first } && hasBook(it, link.ref.book) } else null, why)
        val found = added.firstOrNull { it.second.equals(asked, ignoreCase = true) } ?: added.firstOrNull { it.first.equals(asked, ignoreCase = true) }
            ?: return instead(Missing.NotAdded(asked))
        if (found.first == own) return Visit(null, null)
        if (!hasBook(found.first, link.ref.book)) return instead(Missing.NoBook(found.second))
        return Visit(found.first, null)
    }
}
