package app.kompakt.bible.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.data.Canon
import app.kompakt.bible.data.Kind
import app.kompakt.bible.data.Plan
import app.kompakt.bible.data.Ref
import app.kompakt.bible.data.Saved
import com.mudita.mmd.components.text.TextMMD
import java.text.DateFormat
import java.util.Date

private fun bookName(code: String) = BibleApp.bible()?.name(code) ?: Canon.name(code)

/** A plan's number of days as the phone writes numbers: "1,095". */
private fun count(n: Int): String = java.text.NumberFormat.getIntegerInstance().format(n)

// ---- Plans -----------------------------------------------------------------------------------------------------

/** Plans under way show as Storage shows the phone: a big number and a bar. The rest are a list. */
@Composable
fun PlansScreen(nav: Nav) {
    val active by BibleApp.plans.active.collectAsState()
    val mine = active.mapNotNull { p -> Plan.byId(p.id)?.let { p to it } }
    Page(Words.of(R.string.plans_title), if (nav.atTab) null else nav) {
        for ((p, plan) in mine) item("on-${plan.id}") {
            // "days" over "read" beside the number: one sentence in the words, a line each here.
            val daysRead = Words.many(R.plurals.plans_days_read, p.done.size).split('\n')
            ProgressBlock(plan.name, p.done.size.toString(), daysRead[0], daysRead.getOrElse(1) { "" }, Words.many(R.plurals.plans_days, plan.days, count(plan.days)), p.done.size.toFloat() / plan.days, { PlanGlyph(26.dp) }) { nav.open(Screen.Plan(plan.id)) }
        }
        val rest = Plan.list.filter { pl -> mine.none { it.second.id == pl.id } }
        if (mine.isNotEmpty() && rest.isNotEmpty()) item("more") { Heading(Words.of(R.string.plans_more)) }
        for (plan in rest) item(plan.id) {
            ListRow(plan.name, subtitle = "${Words.many(R.plurals.plans_days, plan.days, count(plan.days))} · ${plan.about}", opens = true) { nav.open(Screen.Plan(plan.id)) }
        }
    }
}

/** A plan: what it is and Start, or its days, the next one in bold. */
@Composable
fun PlanScreen(nav: Nav, id: String) {
    val plan = Plan.byId(id) ?: return Page(Words.of(R.string.plans_plan), nav) {}
    val active by BibleApp.plans.active.collectAsState()
    val p = active.firstOrNull { it.id == id }
    var stopping by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        if (p == null) Page(plan.name, nav) {
            item { Centered(Words.many(R.plurals.plans_days, plan.days, count(plan.days)), listOf(plan.about)) { IconTile { PlanGlyph(30.dp) } } }
            item { DashedNote(Words.of(R.string.plans_own_pace)) }
            item {
                Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp)) {
                    BigButton(Words.of(R.string.plans_start), filled = true) { BibleApp.plans.start(id); nav.open(Screen.PlanDay(id, 1)) }
                }
            }
            // Whose plan it is, in their own words, where they ask for it.
            plan.notice?.let { n ->
                item { TextMMD(n, style = MaterialTheme.typography.labelMedium, fontSize = 15.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(start = Space.Margin, end = Space.Margin, top = 16.dp, bottom = 8.dp)) }
            }
        } else {
            val next = p.next(plan)
            Column(Modifier.fillMaxSize()) {
                Header(plan.name, onBack = { nav.back() }) { HeaderButton(Words.of(R.string.plans_stop)) { stopping = true } }
                // Opens with the next day near the top.
                PagedLazyColumn(Modifier.fillMaxWidth().weight(1f), state = androidx.compose.foundation.lazy.rememberLazyListState(maxOf(0, (next ?: 1) - 2))) {
                    if (next == null) item("done") { Centered(Words.of(R.string.plans_finished), listOf(Words.many(R.plurals.plans_all_days_read, plan.days, count(plan.days)))) { IconTile { DoneGlyph(true, 30.dp) } } }
                    items((1..plan.days).toList(), key = { it }) { d ->
                        ListRow(Words.of(R.string.plans_day, d), subtitle = plan.line(d, ::bookName), subtitleLines = 3, bold = d == next,
                            state = if (d in p.done) Words.of(R.string.plans_day_read) else null, value = if (d in p.done) Words.of(R.string.plans_day_read) else null, opens = true) {
                            nav.open(Screen.PlanDay(id, d))
                        }
                    }
                }
            }
        }
        if (stopping) Sheet(Words.of(R.string.plans_stop_question, plan.name), Words.of(R.string.plans_stop_forgotten), onDismiss = { stopping = false }) {
            BigButton(Words.of(R.string.plans_stop_plan)) { BibleApp.plans.stop(id); stopping = false; nav.back() }
            BigButton(Words.of(R.string.common_cancel), filled = true) { stopping = false }
        }
    }
}

/** One day of a plan: its chapters to open, and Mark as read. */
@Composable
fun PlanDayScreen(nav: Nav, id: String, day: Int) {
    val plan = Plan.byId(id) ?: return Page(Words.of(R.string.plans_plan), nav) {}
    val active by BibleApp.plans.active.collectAsState()
    val done = active.firstOrNull { it.id == id }?.done?.contains(day) == true
    Page(Words.of(R.string.plans_day, day), nav) {
        item { TextMMD(plan.name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = Space.Margin, top = 12.dp, bottom = 4.dp)) }
        for (r in plan.day(day)) item("${r.book}${r.from}") {
            // Opened as this day's reading: the reader goes through the day's chapters and ends with "Mark as read".
            ListRow(r.label(bookName(r.book)), opens = true) { nav.passage(Ref(r.book, r.from, maxOf(1, r.first)), plan = id to day) }
        }
        item {
            Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp)) {
                BigButton(if (done) Words.of(R.string.plans_mark_not_read) else Words.of(R.string.plans_mark_read), filled = !done) {
                    BibleApp.plans.start(id)
                    BibleApp.plans.mark(id, day, !done)
                    // Marked here, the day is no longer being read through in the reader.
                    BibleApp.settings.update { if (it.planId == id && it.planDay == day) it.copy(planId = "", planDay = 0) else it }
                    if (!done) {
                        // On to the next day's page, so the plan reads straight through.
                        val next = BibleApp.plans.progress(id)?.next(plan)
                        nav.back()
                        if (next != null && nav.top !is Screen.Plan) nav.open(Screen.PlanDay(id, next))
                    }
                }
            }
        }
    }
}

// ---- Highlights, bookmarks, notes ------------------------------------------------------------------------------

/** The Saved tab: what's been kept, by kind, in App Layout's tiled rows, then the newest few under SMS's date lines. */
@Composable
fun SavedScreen(nav: Nav) {
    val all by BibleApp.saved.all.collectAsState()
    val recent = remember(all) { all.sortedByDescending { it.time }.take(6) }
    Page(Words.of(R.string.saved_title), null) {
        item("h") { ListRow(Words.of(R.string.saved_highlights), value = all.count { it.kind == Kind.Highlight }.toString(), opens = true, picture = { IconTile { HighlightGlyph(size = 26.dp) } }) { nav.open(Screen.SavedList(Kind.Highlight)) } }
        item("b") { ListRow(Words.of(R.string.saved_bookmarks), value = all.count { it.kind == Kind.Bookmark }.toString(), opens = true, picture = { IconTile { BookmarkGlyph(size = 26.dp) } }) { nav.open(Screen.SavedList(Kind.Bookmark)) } }
        item("n") { ListRow(Words.of(R.string.saved_notes), value = all.count { it.kind == Kind.Note }.toString(), opens = true, picture = { IconTile { PencilGlyph(24.dp) } }) { nav.open(Screen.SavedList(Kind.Note)) } }
        var day = ""
        for (s in recent) {
            val (key, label) = dayLabel(s.time)
            if (label != day) { day = label; item("d$key") { DateLine(label, Modifier.padding(top = 6.dp)) } }
            item("s${s.id}") {
                ListRow(s.label(bookName(s.book)), subtitle = if (s.kind == Kind.Note && s.note.isNotBlank()) s.note else s.quote) {
                    if (s.kind == Kind.Note) nav.open(Screen.EditNote(s.id)) else nav.passage(Ref(s.book, s.chapter, s.verses.first(), s.verses.last()))
                }
            }
        }
    }
}

/** The day's row key, which is the same in every language, and the day as it's shown. */
private fun dayLabel(time: Long): Pair<String, String> {
    val d = java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val today = java.time.LocalDate.now()
    return when (d) {
        today -> "Today" to Words.of(R.string.saved_today)
        today.minusDays(1) -> "Yesterday" to Words.of(R.string.saved_yesterday)
        else -> d.toString() to dateInWords(d, weekday = false)
    }
}

@Composable
fun SavedListScreen(nav: Nav, kind: Kind) {
    val all by BibleApp.saved.all.collectAsState()
    val list = remember(all, kind) { all.filter { it.kind == kind }.sortedByDescending { it.time } }
    var deleting by remember { mutableStateOf<Saved?>(null) }
    var removed by remember { mutableStateOf<Saved?>(null) }
    LaunchedEffect(removed) { if (removed != null) { kotlinx.coroutines.delay(6_000); removed = null } }
    val title = Words.of(when (kind) { Kind.Highlight -> R.string.saved_highlights; Kind.Bookmark -> R.string.saved_bookmarks; Kind.Note -> R.string.saved_notes })
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header(title, onBack = { nav.back() })
            if (list.isEmpty()) {
                // The advice is one sentence in the words, with a line break where it turns: a line each here.
                Centered(Words.of(when (kind) { Kind.Highlight -> R.string.saved_no_highlights; Kind.Bookmark -> R.string.saved_no_bookmarks; Kind.Note -> R.string.saved_no_notes }),
                    Words.of(when (kind) { Kind.Highlight -> R.string.saved_no_highlights_how; Kind.Bookmark -> R.string.saved_no_bookmarks_how; Kind.Note -> R.string.saved_no_notes_how }).split('\n')) {
                    when (kind) { Kind.Highlight -> HighlightGlyph(size = 64.dp); Kind.Bookmark -> BookmarkGlyph(size = 64.dp); Kind.Note -> PencilGlyph(64.dp) }
                }
            } else PagedLazyColumn(Modifier.fillMaxWidth().weight(1f), rowHeight = 104.dp) {
                items(list, key = { it.id }) { s ->
                    val abbr = BibleApp.bibles.translation(s.translation)?.abbr ?: ""
                    if (kind == Kind.Bookmark) BookmarkRow(s.label(bookName(s.book)) + if (abbr.isNotEmpty()) " $abbr" else "", s.quote,
                        onOpen = { nav.passage(Ref(s.book, s.chapter, s.verses.first(), s.verses.last())) },
                        onRemove = { BibleApp.saved.delete(s.id); removed = s })
                    else ListRow(s.label(bookName(s.book)) + if (abbr.isNotEmpty()) " $abbr" else "",
                        subtitle = if (kind == Kind.Note && s.note.isNotBlank()) s.note else s.quote,
                        longClickLabel = Words.of(R.string.saved_delete), onLongClick = { deleting = s }) {
                        if (kind == Kind.Note) nav.open(Screen.EditNote(s.id)) else nav.passage(Ref(s.book, s.chapter, s.verses.first(), s.verses.last()))
                    }
                }
            }
        }
        removed?.let { s -> UndoBar(Modifier.align(Alignment.BottomCenter), Words.of(R.string.saved_bookmark_removed)) { BibleApp.saved.restore(listOf(s)); removed = null } }
        deleting?.let { s ->
            Sheet(Words.of(R.string.saved_delete_question, s.label(bookName(s.book))), null, onDismiss = { deleting = null }) {
                BigButton(Words.of(R.string.saved_delete)) { BibleApp.saved.delete(s.id); deleting = null }
                BigButton(Words.of(R.string.common_cancel), filled = true) { deleting = null }
            }
        }
    }
}

/** A bookmark in the list: tap the words to go there, tap its solid ribbon to take it off. */
@Composable
private fun BookmarkRow(label: String, quote: String, onOpen: () -> Unit, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 74.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) {}.padding(start = Space.Margin, top = 12.dp, bottom = 12.dp)) {
            TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = Type.Label, maxLines = 2, overflow = TextOverflow.Ellipsis)
            TextMMD(quote, style = MaterialTheme.typography.bodyLarge, fontSize = Type.Small, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        Box(Modifier.size(64.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onRemove)
            .semantics { contentDescription = Words.of(R.string.saved_remove_bookmark) }, contentAlignment = Alignment.Center) { BookmarkGlyph(filled = true, size = 28.dp) }
    }
    RowDivider()
}

/** A note on some verses: the verses, then the note. Leaving saves it; an empty note is dropped. */
@Composable
fun EditNoteScreen(nav: Nav, id: Long) {
    val saved = remember { BibleApp.saved.all.value.firstOrNull { it.id == id } } ?: return Page(Words.of(R.string.saved_note), nav) { item { Note(Words.of(R.string.saved_note_deleted)) } }
    var text by remember { mutableStateOf(saved.note) }
    var deleting by remember { mutableStateOf(false) }
    var gone by remember { mutableStateOf(false) }
    fun keep() {
        if (gone) return
        if (text.isBlank()) BibleApp.saved.delete(id)
        else if (text != saved.note) BibleApp.saved.update(saved.copy(note = text.trim(), time = System.currentTimeMillis()))
    }
    DisposableEffect(Unit) { onDispose { keep() } }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header(Words.of(R.string.saved_note), onBack = { nav.back() }) {
                if (saved.note.isNotEmpty()) HeaderButton(Words.of(R.string.saved_delete)) { deleting = true }
                HeaderButton(Words.of(R.string.common_done), filled = true) { nav.back() }
            }
            // The note box first, so it stays above the keyboard; the verses under it.
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { if (saved.note.isEmpty()) focus.requestFocus() }
            Box(Modifier.fillMaxWidth().padding(start = Space.Margin, end = Space.Margin, top = 12.dp)
                .heightIn(min = 140.dp).border(2.25.dp, Color.Black, RoundedCornerShape(12.dp)).padding(12.dp)) {
                if (text.isEmpty()) TextMMD(Words.of(R.string.saved_your_note), style = MaterialTheme.typography.bodyLarge, fontSize = 20.sp, color = Color(0xFF8A8A8A))
                BasicTextField(text, { text = it }, textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, color = Color.Black),
                    cursorBrush = SolidColor(Color.Black), keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus))
            }
            TextMMD(saved.label(bookName(saved.book)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 20.sp,
                modifier = Modifier.padding(start = Space.Margin, end = Space.Margin, top = 18.dp))
            TextMMD(saved.quote, style = MaterialTheme.typography.bodyLarge, fontSize = 19.sp, maxLines = 6, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = Space.Margin, end = Space.Margin, top = 4.dp))
            TextMMD(DateFormat.getDateInstance(DateFormat.LONG).format(Date(saved.time)), style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(start = Space.Margin, end = Space.Margin, top = 10.dp))
        }
        if (deleting) Sheet(Words.of(R.string.saved_delete_note_question), null, onDismiss = { deleting = false }) {
            BigButton(Words.of(R.string.saved_delete)) { gone = true; BibleApp.saved.delete(id); deleting = false; nav.back() }
            BigButton(Words.of(R.string.common_cancel), filled = true) { deleting = false }
        }
    }
}
