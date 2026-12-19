package app.kompakt.bible.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.data.Bible
import app.kompakt.bible.data.Topics
import app.kompakt.bible.data.Canon
import app.kompakt.bible.data.Ref
import com.mudita.mmd.components.text.TextMMD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ---- Books, chapters, verses -----------------------------------------------------------------------------------

/** The books of the translation being read, by Testament, two to a row so the Old Testament is a few pages. */
@Composable
fun BooksScreen(nav: Nav, testament: Int) {
    val installed by BibleApp.bibles.installed.collectAsState()
    val settings by BibleApp.settings.values.collectAsState()
    val bible = remember(installed, settings.translation) { BibleApp.bible() } ?: return Page(Words.of(R.string.find_books), nav) {}
    var tab by remember { mutableIntStateOf(testament) }
    val groups = remember(bible) {
        listOf(
            "Old" to bible.books.filter { it.testament == Canon.Testament.Old },
            "New" to bible.books.filter { it.testament == Canon.Testament.New },
            "Other" to bible.books.filter { it.testament == Canon.Testament.Deutero },
        ).filter { it.second.isNotEmpty() }
    }
    Column(Modifier.fillMaxSize()) {
        Header(Words.of(R.string.find_books), onBack = { nav.back() }) {
            PressIcon(Words.of(R.string.common_search), { nav.open(Screen.Search) }) { SearchGlyph(28.dp) }
        }
        // Three tabs have room for "Old" and "New" only; two name each Testament whole.
        val short = groups.size > 2
        val labels = groups.map { (k, _) -> when (k) {
            "Old" -> Words.of(if (short) R.string.find_old_testament_short else R.string.find_old_testament)
            "New" -> Words.of(if (short) R.string.find_new_testament_short else R.string.find_new_testament)
            else -> Words.of(R.string.find_apocrypha)
        } }
        val chosen = tab.coerceIn(0, groups.lastIndex.coerceAtLeast(0))
        if (groups.size > 1) Tabs(labels, chosen) { tab = it }
        val books = groups.getOrNull(chosen)?.second ?: emptyList()
        PagedColumn(Modifier.fillMaxWidth().weight(1f), openAt = books.indexOfFirst { it.code == settings.book }.takeIf { it >= 0 }?.let { "row${it / 2}" }) {
            for (row in books.chunked(2).withIndex()) item("row${row.index}") {
                Row(Modifier.fillMaxWidth().height(60.dp).padding(start = Space.Margin, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (b in row.value) Box(Modifier.weight(1f).height(60.dp)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                            if (b.chapters == 1) { nav.passage(Ref(b.code, 1, 1)) } else nav.open(Screen.Chapters(b.code))
                        }, contentAlignment = Alignment.CenterStart) {
                        TextMMD(b.name, style = MaterialTheme.typography.titleMedium, fontSize = 18.sp,
                            fontWeight = if (b.code == settings.book) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (row.value.size == 1) Spacer(Modifier.weight(1f))
                }
                RowDivider()
            }
        }
    }
}

/** A keypad of numbers, as Calculator's: plain bold figures, and the current one in a black key like its "=". */
@OptIn(ExperimentalFoundationApi::class)
private fun NumberGrid(count: Int, current: Int, longLabel: String? = null, onLong: ((Int) -> Unit)? = null, onPick: (Int) -> Unit): PagedScope.() -> Unit = {
    val perRow = 5
    for (r in 0 until (count + perRow - 1) / perRow) item("r$r") {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 2.dp, top = 3.dp, bottom = 3.dp)) {
            for (c in 0 until perRow) {
                val n = r * perRow + c + 1
                if (n > count) { Spacer(Modifier.weight(1f)); continue }
                Box(Modifier.weight(1f).height(58.dp)
                    .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
                        onLongClickLabel = longLabel, onLongClick = onLong?.let { { it(n) } }) { onPick(n) },
                    contentAlignment = Alignment.Center) {
                    if (n == current) Box(Modifier.size(52.dp).background(Color.Black, RoundedCornerShape(14.dp)))
                    TextMMD(n.toString(), style = MaterialTheme.typography.titleMedium, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        color = if (n == current) Color.White else Color.Black)
                }
            }
        }
    }
}

@Composable
fun ChaptersScreen(nav: Nav, book: String) {
    val settings by BibleApp.settings.values.collectAsState()
    val bible = remember { BibleApp.bible() } ?: return Page(Words.of(R.string.find_chapters), nav) {}
    val info = bible.info(book) ?: return Page(Canon.name(book), nav) {}
    val current = if (settings.book == book) settings.chapter else 0
    Page(info.name, nav, openAt = if (current > 0) "r${(current - 1) / 5}" else null, content = NumberGrid(info.chapters, current,
        longLabel = Words.of(R.string.find_choose_a_verse), onLong = { nav.open(Screen.Verses(book, it)) }) { nav.passage(Ref(book, it, 1)) })
}

@Composable
fun VersesScreen(nav: Nav, book: String, chapter: Int) {
    val bible = remember { BibleApp.bible() } ?: return Page(Words.of(R.string.find_verses), nav) {}
    val count = remember(book, chapter) { bible.verseCount(book, chapter) }
    Page("${bible.name(book)} $chapter", nav, content = NumberGrid(count, 0) { nav.passage(Ref(book, chapter, it), choose = true) })
}

// ---- Search ----------------------------------------------------------------------------------------------------

/**
 * The English name of a topic typed in the phone's own language, or null when what's typed isn't one. The index of
 * topics is English, so "depresja" finds nothing in it; but the topics on the Topics screen have a name in every
 * language, and typing one of those names is the same as tapping it.
 */
internal fun topicInOwnWords(typed: String): String? {
    val asked = Bible.fold(typed)
    if (asked.length < 2) return null
    return COMMON_TOPICS.firstOrNull { (_, label) -> Bible.fold(Words.of(label)) == asked }?.first?.lowercase()
}

/** A topic's name as the phone's language has it, where it's one of those on the Topics screen; else as the index has it. */
internal fun topicName(english: String): String =
    COMMON_TOPICS.firstOrNull { it.first.equals(english, ignoreCase = true) }?.let { Words.of(it.second).lowercase() } ?: english

private val OWN_REFERENCE = Regex("""(.+?)\s*(\d{1,3})(?:\s*[:,.]\s*(\d{1,3})(?:\s*[-–]\s*(\d{1,3}))?)?""")

/**
 * A reference written with a book's name as one of the reader's own Bibles has it, or the start of that name:
 * "Jana 3,16", "Mateusza 5", "Johannes 3,16". English names and their short forms are [Canon.parse]'s; this is for
 * the rest. [books] are the books of every translation on the phone, so a Polish name finds its chapter whichever
 * translation is open. A name must be a book's whole name, or begin one book's name and no other's.
 */
internal fun referenceInOwnWords(text: String, books: List<app.kompakt.bible.data.BookInfo>): app.kompakt.bible.data.Ref? {
    val m = OWN_REFERENCE.matchEntire(text.trim()) ?: return null
    val name = Bible.fold(m.groupValues[1])
    if (name.length < 2) return null
    val whole = books.filter { Bible.fold(it.name) == name || Bible.fold(it.longName) == name }.map { it.code }.toSet()
    val code = (if (whole.isNotEmpty()) whole else books.filter { Bible.fold(it.name).startsWith(name) }.map { it.code }.toSet()).singleOrNull() ?: return null
    val verse = m.groupValues[3].toIntOrNull() ?: 0
    return app.kompakt.bible.data.Ref(code, m.groupValues[2].toInt(), verse, m.groupValues[4].toIntOrNull() ?: verse)
}

/** The last search, so ← from a passage comes back to its results. */
object SearchState { var query = "" }

/**
 * Search: a reference ("John 3:16", "ps 23") goes straight there; words find every verse that has them all
 * ("forgiv" finds forgive and forgiveness; quotes find a phrase). A topic ("depression", "verses about worry")
 * brings the passages people chose for it first (Topics: on the phone, nothing is sent). With nothing typed: the books,
 * and a list of topics to start from.
 */
@Composable
fun SearchScreen(nav: Nav) {
    var query by remember { mutableStateOf(SearchState.query) }
    val bible = remember { BibleApp.bible() }
    var results by remember { mutableStateOf<Pair<List<Bible.Hit>, Int>?>(null) }
    /** The topics the search asks about ("verses about anxiety") and their passages, found before the words. */
    var topics by remember { mutableStateOf<Pair<List<String>, List<Bible.Hit>>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        SearchState.query = query
        if (query.trim().length < 2 || bible == null) { results = null; topics = null; return@LaunchedEffect }
        delay(450)
        searching = true
        problem = null
        // First what the search is about, if it names a topic; the words come from the translation being read, or, for
        // one read online that hasn't kept the chapter, from the BSB (it isn't fetched a passage at a time).
        topics = withContext(Dispatchers.Default) {
            runCatching {
                // A topic typed in the phone's own language is looked up by its English name: the index is English.
                Topics.find(topicInOwnWords(query) ?: query)?.let { found ->
                    val bsb = if (bible.online) BibleApp.bibles.bible("engbsb") else null
                    fun words(b: Bible, r: app.kompakt.bible.data.Ref) = b.chapter(r.book, r.chapter)?.let { Bible.text(it, r) }?.takeIf { it.isNotBlank() }
                    found.topics.map(::topicName) to found.passages.mapNotNull { passage ->
                        val r = bible.here(passage)
                        words(bible, r)?.let { Bible.Hit(r, it) } ?: bsb?.let { b -> words(b, r)?.let { Bible.Hit(r, it, "BSB") } }
                    }
                }?.takeIf { it.second.isNotEmpty() }
            }.getOrNull()
        }
        // Then the words: a question's framing words ("verses about") are left out. An online translation searches at
        // its service, which can fail (no internet, the day's limit).
        val words = Topics.wordsToFind(query)
        results = withContext(Dispatchers.Default) { runCatching { bible.search(words) }.getOrElse { problem = it.message ?: Words.of(R.string.find_couldnt_search); null } }
        searching = false
    }
    // Only a place this translation has: an online Bible may hold one Testament.
    // The books of every translation kept on the phone, by the names each gives them: a few small lists, read once.
    val ownBooks = remember(bible) {
        BibleApp.bibles.installed.value.mapNotNull { id -> BibleApp.bibles.bible(id)?.takeIf { !it.online || it === bible } }.flatMap { it.books }
    }
    val ref = remember(query, bible) { (Canon.parse(query) ?: referenceInOwnWords(query, ownBooks))?.takeIf { r -> query.trim().length >= 2 && bible?.info(r.book)?.let { r.chapter in 1..it.chapters } == true } }
    val terms = remember(query) { Bible.fold(Topics.wordsToFind(query).trim('"')).split(' ').filter { it.isNotBlank() }.flatMap { Bible.forms(it) }.distinct() }
    val focus = LocalFocusManager.current
    Column(Modifier.fillMaxSize()) {
        SearchHeader(query, { query = it }, Words.of(R.string.find_topic_word_or_verse), onBack = { nav.back() }, autoFocus = query.isEmpty())
        val r = results
        val t = topics
        val p = problem
        val about = t?.let { (names, hits) -> Words.many(R.plurals.find_passages_about, hits.size, hits.size, names.joinToString(", ")) }
        // The passages about the topic and what came [next] (the verses with the words, or why they couldn't be searched
        // for) as the one sentence [id]; [next] alone when the search names no topic.
        fun aboutThen(id: Int, next: String) = t?.let { (names, hits) -> Words.many(id, hits.size, hits.size, names.joinToString(", "), next) } ?: next
        if (query.isNotBlank()) StatusLine(when {
            searching -> Words.of(R.string.find_searching)
            p != null -> aboutThen(R.plurals.find_passages_about_then_problem, p)
            r == null -> about ?: ""
            // A reference typed ("John 3:16") has its Go to row; it isn't "no verses".
            r.second == 0 -> about ?: if (ref != null) "" else Words.of(R.string.find_no_verses_found)
            r.second > r.first.size -> aboutThen(R.plurals.find_passages_about_then_verses,
                Words.many(R.plurals.find_verses_with_words_first_shown, r.second, r.second, r.first.size))
            about != null -> aboutThen(R.plurals.find_passages_about_then_verses, Words.many(R.plurals.find_verses_with_words, r.second, r.second))
            else -> Words.many(R.plurals.find_verses_found, r.second, r.second)
        }, lines = 2)
        // Search results scroll, as InkApps' lists do: Mudita keeps scrolling only for a long list that changes with
        // every search (its Product Owner, Dec 7, 2026). Every other list here turns whole pages.
        ScrollLazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            if (query.isBlank()) {
                item("books") { ListRow(Words.of(R.string.find_books_of_the_bible), subtitle = Words.of(R.string.find_old_and_new_testament), opens = true, picture = { SmallBookGlyph(44.dp, 2.dp) }) { nav.open(Screen.Books(0)) } }
                item("topics") { ListRow(Words.of(R.string.find_topics), subtitle = Words.of(R.string.find_worry_grief_depression_hope), opens = true, picture = { Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { SearchGlyph(36.dp) } }) { nav.open(Screen.Topics) } }
            }
            if (ref != null && bible != null) item("go") {
                ListRow(Words.of(R.string.find_go_to, ref.label(bible.name(ref.book))), opens = true) { focus.clearFocus(); nav.passage(ref, choose = ref.verse > 0) }
            }
            // What it's about first, best first, as people voted on OpenBible.info; then the verses with the words.
            if (t != null && !searching) items(t.second, key = { "t.${it.ref.key}.${it.ref.end}" }) { hit ->
                HitRow(bible!!.name(hit.ref.book), hit, emptyList()) { focus.clearFocus(); nav.passage(hit.ref, choose = true) }
            }
            if (r != null) items(r.first, key = { it.ref.key }) { hit ->
                HitRow(bible!!.name(hit.ref.book), hit, terms) { focus.clearFocus(); nav.passage(hit.ref, choose = true) }
            }
        }
    }
}

/**
 * Topics to start from, for what someone is going through: each one searches for itself, and the passages people chose
 * for it on OpenBible.info come first. All of them are topics in assets/topics.txt (TopicsTest checks).
 * Each is its English name, which is what's searched for (the topics are in English only), and the label shown for it
 * in the phone's language.
 */
val COMMON_TOPICS: List<Pair<String, Int>> = listOf(
    "Addiction" to R.string.topic_addiction, "Anger" to R.string.topic_anger, "Anxiety" to R.string.topic_anxiety,
    "Comfort" to R.string.topic_comfort, "Contentment" to R.string.topic_contentment, "Courage" to R.string.topic_courage,
    "Death" to R.string.topic_death, "Depression" to R.string.topic_depression, "Doubt" to R.string.topic_doubt,
    "Encouragement" to R.string.topic_encouragement, "Faith" to R.string.topic_faith, "Family" to R.string.topic_family,
    "Fear" to R.string.topic_fear, "Forgiveness" to R.string.topic_forgiveness, "Friendship" to R.string.topic_friendship,
    "Gratitude" to R.string.topic_gratitude, "Grief" to R.string.topic_grief, "Guidance" to R.string.topic_guidance,
    "Guilt" to R.string.topic_guilt, "Healing" to R.string.topic_healing, "Hope" to R.string.topic_hope,
    "Jealousy" to R.string.topic_jealousy, "Joy" to R.string.topic_joy, "Loneliness" to R.string.topic_loneliness,
    "Love" to R.string.topic_love, "Marriage" to R.string.topic_marriage, "Money" to R.string.topic_money,
    "Parenting" to R.string.topic_parenting, "Patience" to R.string.topic_patience, "Peace" to R.string.topic_peace,
    "Prayer" to R.string.topic_prayer, "Purpose" to R.string.topic_purpose, "Rest" to R.string.topic_rest,
    "Shame" to R.string.topic_shame, "Sickness" to R.string.topic_sickness, "Strength" to R.string.topic_strength,
    "Stress" to R.string.topic_stress, "Suffering" to R.string.topic_suffering, "Temptation" to R.string.topic_temptation,
    "Trust" to R.string.topic_trust, "Wisdom" to R.string.topic_wisdom, "Work" to R.string.topic_work,
    "Worry" to R.string.topic_worry,
)

/** The topics, two to a row as the books are; a tap goes back to Search with that topic found. */
@Composable
fun TopicsScreen(nav: Nav) {
    Page(Words.of(R.string.find_topics), nav) {
        for (row in COMMON_TOPICS.chunked(2).withIndex()) item("row${row.index}") {
            Row(Modifier.fillMaxWidth().height(60.dp).padding(start = Space.Margin, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for ((name, label) in row.value) Box(Modifier.weight(1f).height(60.dp)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
                        SearchState.query = name.lowercase()
                        nav.back()
                    }, contentAlignment = Alignment.CenterStart) {
                    TextMMD(Words.of(label), style = MaterialTheme.typography.titleMedium, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (row.value.size == 1) Spacer(Modifier.weight(1f))
            }
            RowDivider()
        }
    }
}

/** A verse found: its reference in bold, then its words with the words searched for in bold. */
@Composable
private fun HitRow(name: String, hit: Bible.Hit, terms: List<String>, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 74.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) {}
        .padding(start = Space.Margin, end = Space.Margin, top = 12.dp, bottom = 12.dp)) {
        TextMMD(hit.ref.label(name) + (hit.from?.let { " · $it" } ?: ""), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        TextMMD(bolden(hit.text, terms), style = MaterialTheme.typography.bodyLarge, fontSize = 19.sp, maxLines = 4, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp))
    }
    RowDivider()
}

/** [text] with the words that begin with any of [terms] in bold. */
private fun bolden(text: String, terms: List<String>): AnnotatedString = buildAnnotatedString {
    val words = Regex("[\\p{L}\\p{N}’']+").findAll(text).toList()
    var at = 0
    for (w in words) {
        val folded = Bible.fold(w.value)
        if (terms.any { folded.startsWith(it.substringBefore(' ')) }) {
            append(text.substring(at, w.range.first))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(w.value) }
            at = w.range.last + 1
        }
    }
    append(text.substring(at))
}
