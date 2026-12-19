package app.kompakt.bible.read

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.paddingFromBaseline
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.data.Canon
import app.kompakt.bible.data.Chapter
import app.kompakt.bible.data.Kind
import app.kompakt.bible.data.referenceLabel
import app.kompakt.bible.ui.BackSlot
import app.kompakt.bible.ui.BibleGlyph
import app.kompakt.bible.ui.BigButton
import app.kompakt.bible.ui.BookmarkGlyph
import app.kompakt.bible.ui.Centered
import app.kompakt.bible.ui.Chevron
import app.kompakt.bible.ui.CopyGlyph
import app.kompakt.bible.ui.Fonts
import app.kompakt.bible.ui.Goto
import app.kompakt.bible.ui.Header
import app.kompakt.bible.ui.HeaderButton
import app.kompakt.bible.ui.Nav
import app.kompakt.bible.ui.PencilGlyph
import app.kompakt.bible.ui.PlayPauseIcon
import app.kompakt.bible.ui.PressIcon
import app.kompakt.bible.ui.Screen
import app.kompakt.bible.ui.ShareGlyph
import app.kompakt.bible.ui.Space
import app.kompakt.bible.ui.Type
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import app.kompakt.bible.ui.SpeakerGlyph
import app.kompakt.bible.ui.TextGlyph
import app.kompakt.bible.ui.HighlightGlyph
import com.mudita.mmd.components.text.TextMMD
import kotlinx.coroutines.delay
import kotlin.math.abs

/** Whether the reader has the whole screen, kept while the app runs. */
object Reading {
    var full by mutableStateOf(false)
    /** Whether the page keeps up with the reading aloud. A page turned by hand stops it, until Follow or the reading catches up. */
    var tracking by mutableStateOf(true)
}

/** The side keys move the reader while it's open (MainActivity hands them here). */
object PageTurns {
    var handler: ((forward: Boolean) -> Unit)? = null
        set(value) { field = value; if (value != null) shown?.invoke() }

    /** Told each time the reader's pages come up (MainActivity keeps a keyboard's keys coming: holdKeys there). */
    var shown: (() -> Unit)? = null

    /**
     * A keyboard's own page keys: Page Down and the right arrow go on, Page Up and the left arrow go back (the Mac's
     * Bible window sends them, and so does a keyboard joined to the phone). Null for every other key.
     */
    fun keyboard(keyCode: Int): Boolean? = when (keyCode) {
        android.view.KeyEvent.KEYCODE_PAGE_DOWN, android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> true
        android.view.KeyEvent.KEYCODE_PAGE_UP, android.view.KeyEvent.KEYCODE_DPAD_LEFT -> false
        else -> null
    }
}

/** The chapter laid out last, so coming back to the Bible tab shows it at once. */
private object LastLayout {
    var key: Any? = null
    var laid: ChapterLayout? = null
}

/**
 * The Bible, a chapter at a time, in whole pages as an e-reader turns them: swipe or press a side key for the next
 * page, and past the last page on to the next chapter. The pages are cut afresh for each text size. Tap the page for
 * the whole screen (no header, tabs or status bar), and again to come back: the page is cut taller there, keeping the
 * line at its top. Hold a verse to choose it, tap more to add them, then highlight, bookmark, note, copy or share. Tap
 * a small letter for its footnote. The panel's E Ink mode is left to MuditaOS.
 */
@Composable
fun ReaderScreen(nav: Nav, statusTop: Dp = 0.dp) {
    val context = LocalContext.current
    val settings by BibleApp.settings.values.collectAsState()
    val installed by BibleApp.bibles.installed.collectAsState()
    // Opened from a link: the translation it named (when added and it has the book) is read for this visit only, and
    // nothing of the reader's own is changed: their translation, their place, their plan's day.
    val fromLink = remember { Goto.link.also { Goto.link = false } }
    val visiting = remember { Goto.translation.also { Goto.translation = null } }
    val linkNote = remember { Goto.note.also { Goto.note = null } }
    val chosenBible = remember(settings.translation, installed, visiting) { visiting?.let { BibleApp.bibles.bible(it) } ?: BibleApp.bible() }
    if (chosenBible == null) {
        Column(Modifier.fillMaxSize().padding(top = statusTop)) {
            Header(Words.of(R.string.reader_bible))
            Centered(Words.of(R.string.reader_getting_ready), listOf(Words.of(R.string.reader_getting_ready_once))) { BibleGlyph() }
        }
        return
    }
    // The first screen of the Bible tab has no ←; opened from a list (search, a plan) it goes back there.
    val pushed = nav.stack.size > 1
    // Where to go: a passage asked for (search, a plan), else where reading left off.
    val start = remember { Goto.ref.also { Goto.ref = null } }
    val startChoose = remember { Goto.choose.also { Goto.choose = false } }
    // The day of a plan being read through (its id and the day): the one this passage was opened from, or, when the
    // reader is come back to with no passage asked for, the one that was under way. A passage opened from anywhere else
    // (the books, a search) ends it.
    val startPlan = remember { Goto.plan.also { Goto.plan = null } }
    var planAt by remember { mutableStateOf(if (start != null) startPlan else settings.planId.takeIf { it.isNotEmpty() && settings.planDay > 0 }?.let { it to settings.planDay }) }
    LaunchedEffect(planAt) { if (!fromLink) BibleApp.settings.update { it.copy(planId = planAt?.first ?: "", planDay = planAt?.second ?: 0) } }
    val plansNow by BibleApp.plans.active.collectAsState()
    var book by remember { mutableStateOf(start?.book ?: settings.book) }
    var chapterNo by remember { mutableIntStateOf(start?.chapter ?: settings.chapter) }
    var wantVerse by remember { mutableIntStateOf(start?.verse?.coerceAtLeast(1) ?: settings.verse) }
    val audio by BibleApp.audio.state.collectAsState()
    // Slow Pixels on the Mac read on while the phone was put down: picked up again, the page goes there (below).
    val awake by BibleApp.resumed.collectAsState()
    var macSeen by remember { mutableIntStateOf(app.kompakt.bible.MacLink.moves.value) }
    // While the BSB is read aloud, the chapter being read shows in the BSB, so the words heard are the words seen. When
    // the reading stops, the chosen translation comes back; the setting itself never changes.
    val following = audio.active && !audio.esv && audio.book == book && audio.chapter == chapterNo
    val bible = remember(chosenBible, following) { if (following) BibleApp.bibles.bible("engbsb") ?: chosenBible else chosenBible }
    var landLast by remember { mutableStateOf(false) }
    val chosen = remember { mutableStateListOf<Int>().apply { if (start != null && startChoose && start.verse > 0) addAll(start.verse..start.end) } }
    var footnote by remember { mutableStateOf<Int?>(null) }
    var status by remember { mutableStateOf("") }
    // Why the link's translation isn't the one shown ("The NRSV isn't added, so this is the BSB."), once.
    LaunchedEffect(Unit) { if (linkNote != null) status = linkNote }
    // What the Undo beside the status line puts back.
    var undo by remember { mutableStateOf<List<app.kompakt.bible.data.Saved>>(emptyList()) }

    // Read here, not in the background, so the page comes up whole in one go. The app warms the book up at launch.
    val key = "${bible.id}/$book/$chapterNo"
    // An online translation fetches the chapter the first time; it shows "Getting…", or what went wrong and Try again.
    var fetched by remember(key) { mutableStateOf<Chapter?>(null) }
    var problem by remember(key) { mutableStateOf<String?>(null) }
    var tries by remember(key) { mutableIntStateOf(0) }
    val whole: Chapter? = remember(key) { bible.chapter(book, chapterNo) } ?: fetched
    if (bible.online && whole == null) LaunchedEffect(key, tries) {
        problem = null
        runCatching { bible.load(book, chapterNo) }
            .onSuccess { if (it == null) problem = Words.of(R.string.reader_that_not_in_translation) else fetched = it }
            .onFailure { problem = it.message ?: Words.of(R.string.reader_couldnt_get_it_sentence) }
    }

    val saved by BibleApp.saved.all.collectAsState()
    val marks = remember(saved, book, chapterNo) { BibleApp.saved.marks(book, chapterNo) }
    val noteVerses = remember(saved, book, chapterNo) { BibleApp.saved.notesIn(book, chapterNo) }
    // The touch handler lives across changes, so it reads these rather than the values from when it began.
    val marksNow by androidx.compose.runtime.rememberUpdatedState(marks)
    val notesNow by androidx.compose.runtime.rememberUpdatedState(noteVerses)

    /** The chapter being read aloud when the reader last looked ("JHN 3"). */
    var heard by remember { mutableStateOf("") }
    /** Follow was tapped: the page goes to the verse being read. */
    var followTick by remember { mutableIntStateOf(0) }
    // On a chapter turned to by hand, away from the one being read, the page no longer keeps up with the reading.
    LaunchedEffect(book, chapterNo) { if (audio.active && (audio.book != book || audio.chapter != chapterNo)) Reading.tracking = false }
    // A reading stopped, the next one starts out followed.
    LaunchedEffect(audio.active) { if (!audio.active) Reading.tracking = true }
    fun goChapter(b: String, c: Int, verse: Int = 1, last: Boolean = false) {
        chosen.clear(); footnote = null
        book = b; chapterNo = c; wantVerse = verse; landLast = last
    }
    // The plan's day as it stands: the plan, the day, whether it's marked read, and its chapters in reading order. Only
    // while the plan is still being followed, and only on one of the day's own chapters (the reader may be taken
    // elsewhere, by the reading aloud for one, and come back).
    val planDay = remember(planAt, plansNow) {
        planAt?.let { (id, day) -> app.kompakt.bible.data.Plan.byId(id)?.let { pl -> plansNow.firstOrNull { it.id == id }?.let { PlanDay(pl, day, day in it.done, pl.passages(day)) } } }
    }
    val planIndex = planDay?.chapters?.indexOf(book to chapterNo) ?: -1
    // Where the plan splits the chapter (the Navigators'), the page has the day's verses and no more: "Matthew 1:1–17".
    // Opened from anywhere else, the books among them, the chapter is whole.
    val part = planDay?.passages?.getOrNull(planIndex)?.takeIf { it.part }
    val chapter: Chapter? = remember(whole, part) { if (part == null) whole else whole?.part(part) }
    // Such a day is read aloud as it's read: each passage to its last verse, then the next, and the day's last one stops.
    val aloud = if (planDay != null && planIndex >= 0 && planDay.plan.splits) planDay.passages else emptyList()
    /** The chapter after or before this one: the plan's day's own while it's being read through, else the Bible's. */
    fun neighbour(forward: Boolean): Pair<String, Int>? =
        if (planDay != null && planIndex >= 0) planDay.chapters.getOrNull(planIndex + if (forward) 1 else -1) else bible.step(book, chapterNo, forward)
    // The day's last chapter: its end has "Mark as read" where the next chapter would be, and the reading stops there.
    val planEnd = planDay != null && planIndex >= 0 && planIndex == planDay.chapters.lastIndex
    /** The day is marked read from the end of its last chapter, and the reader gives way to the plan, as the day's page does. */
    fun finishDay() {
        val d = planDay ?: return
        BibleApp.plans.start(d.plan.id)
        BibleApp.plans.mark(d.plan.id, d.day, true)
        planAt = null
        BibleApp.settings.update { it.copy(planId = "", planDay = 0) }
        val next = BibleApp.plans.progress(d.plan.id)?.next(d.plan)
        if (nav.back()) {
            // Back on the day's page: on from it as its own "Mark as read" goes, to the plan's days or the next day's page.
            if (nav.top == Screen.PlanDay(d.plan.id, d.day)) { nav.back(); if (next != null && nav.top !is Screen.Plan) nav.open(Screen.PlanDay(d.plan.id, next)) }
        } else nav.open(Screen.Plan(d.plan.id))
    }
    fun step(forward: Boolean, last: Boolean = false) {
        // Turning to the chapter after or before while it's read aloud takes the reading along; a paused one stays.
        val along = audio.playing && audio.book == book && audio.chapter == chapterNo
        neighbour(forward)?.let { (b, n) ->
            goChapter(b, n, last = last)
            if (along) { BibleApp.audio.play(b, n, 0, settings.audioSpeed, day = aloud); Reading.tracking = true }
        }
    }

    // The whole screen: the status bar goes too, and comes back on leaving the reader.
    val full = Reading.full
    DisposableEffect(full) {
        val window = (context as? android.app.Activity)?.window
        val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, it.decorView) }
        if (full) bars?.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        onDispose { bars?.show(androidx.core.view.WindowInsetsCompat.Type.statusBars()) }
    }

    // Back puts away a footnote or the chosen verses first, as ✕ does, then the whole screen, before leaving the reader.
    androidx.activity.compose.BackHandler(enabled = chosen.isNotEmpty() || footnote != null || full) {
        if (footnote != null) footnote = null else if (chosen.isNotEmpty()) chosen.clear() else Reading.full = false
    }

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val density = LocalDensity.current
            // A printed page's margins, wider than a list's.
            val margin = with(density) { 24.dp.toPx() }
            // Below the header; on the whole screen, from near the top, with the header, tabs and status bar gone.
            val topPad = if (full) 20.dp else statusTop + Space.Header + Space.Rule + 12.dp
            val topPx = with(density) { topPad.toPx() }
            val width = constraints.maxWidth
            if (chapter == null && bible.online) {
                Column(Modifier.fillMaxSize().padding(top = topPad)) {
                    if (problem == null) Centered(Words.of(R.string.reader_getting_chapter, Canon.single(bible.name(book), book), chapterNo), listOf(" ")) { BibleGlyph() }
                    else {
                        Centered(Words.of(R.string.reader_couldnt_get_it), listOf(problem!!)) { BibleGlyph() }
                        Box(Modifier.padding(horizontal = 12.dp)) { BigButton(Words.of(R.string.common_try_again), filled = true) { tries++ } }
                    }
                }
            } else if (chapter == null) {
                // Kept as the place all the same, so choosing a translation that has it (a plan's Genesis, read in a New
                // Testament) comes back here and not to where reading was before.
                LaunchedEffect(key) { if (visiting == null) BibleApp.settings.update { it.copy(book = book, chapter = chapterNo, verse = wantVerse) } }
                Column(Modifier.fillMaxSize().padding(top = topPad)) {
                    Centered(Words.of(R.string.reader_not_in_translation), listOf(BibleApp.bibles.translation(bible.id)?.abbr?.let { Words.of(R.string.reader_chapter_not_in, bible.name(book), chapterNo, it) }
                        ?: Words.of(R.string.reader_chapter_not_in_it, bible.name(book), chapterNo))) { BibleGlyph() }
                }
            } else {
                val measurer = rememberTextMeasurer(cacheSize = 0)
                // A Bible read right to left (Hebrew, Arabic, Persian) is laid out as its readers' books are: the text from
                // the right, the next page a swipe to the right, the marks in the margins mirrored.
                val rtl = BibleApp.bibles.translation(bible.id)?.rtl == true
                val look = TextLook(Fonts.of(settings.font), settings.textSize.toFloat(), settings.spacing.factor, settings.jesusBold, rtl)
                // The screen's own scale is part of it: the same chapter on another screen (the Mac's Bible window) is cut again.
                val laid = remember(chapter, look, width, density.density, density.fontScale) {
                    val k = listOf(key, part, look, width, density.density, density.fontScale)
                    if (LastLayout.key == k) LastLayout.laid!!
                    else ChapterLayout.make(measurer, density, chapter, chapterNo.toString(), look, (width - 2 * margin).toInt()).also { LastLayout.key = k; LastLayout.laid = it }
                }
                // The whole screen's pages are taller: the text runs from near the top to the foot.
                val usable = constraints.maxHeight
                val footPx = with(density) { 34.dp.toPx() }
                val pageH = (usable - topPx - footPx).coerceAtLeast(with(density) { 120.dp.toPx() })
                val credit = BibleApp.bibles.translation(bible.id)?.credit
                val creditStyle = MaterialTheme.typography.labelMedium.copy(fontSize = 15.sp)
                // Room for the chapter's end: its credit, then the chapter buttons.
                val endH = remember(credit, width, creditStyle, planEnd) {
                    with(density) {
                        val c = credit?.let { measurer.measure(it, creditStyle, constraints = androidx.compose.ui.unit.Constraints.fixedWidth((width - 2 * margin).toInt().coerceAtLeast(1))).size.height * 1.1f + 18.dp.toPx() } ?: 0f
                        // The day's end has a line over its button: the plan and the day.
                        c + 18.dp.toPx() + 48.dp.toPx() + 4.dp.toPx() + if (planEnd) 30.dp.toPx() else 0f
                    }
                }
                // On the last page the chapter's end takes the page number's place too.
                // The line at the top of the page: cut again for the whole screen and back, the page still starts there.
                val anchor = remember(laid) { floatArrayOf(-1f) }
                val pages = remember(laid, pageH, endH) { laid.pages(pageH, endH - footPx, anchor[0]) }
                var page by remember(pages) {
                    mutableIntStateOf(when {
                        // From the first drawing on, the page shown is the place (the first page's top is 0).
                        anchor[0] >= 0f -> pages.of(anchor[0])
                        landLast -> pages.count - 1
                        wantVerse <= 1 -> 0
                        else -> pages.of(laid.top(wantVerse))
                    })
                }
                val p = page.coerceIn(0, pages.count - 1)
                val textPage = p < pages.tops.size
                val pTop = if (textPage) pages.tops[p] else 0f
                val pBottom = if (textPage) pages.bottoms[p] else 0f
                anchor[0] = pages.tops[minOf(p, pages.tops.size - 1)]
                fun turn(forward: Boolean) {
                    chosen.clear(); footnote = null
                    // A page turned by hand while the chapter is read aloud stays: the page stops keeping up until Follow.
                    val within = if (forward) page < pages.count - 1 else page > 0
                    if (within && audio.active && audio.book == book && audio.chapter == chapterNo) Reading.tracking = false
                    if (forward) { if (page < pages.count - 1) page++ else step(true) }
                    else { if (page > 0) page-- else step(false, last = true) }
                }
                // Where reading has got to, once the page has been there a moment.
                LaunchedEffect(pages, p) {
                    landLast = false
                    delay(600)
                    wantVerse = if (textPage) laid.verseOn(pTop, pBottom) else laid.verses.keys.maxOrNull() ?: 1
                    // A translation read only for a link's visit keeps the reader's own place where it was.
                    if (visiting == null) BibleApp.settings.update { it.copy(book = book, chapter = chapterNo, verse = wantVerse) }
                }
                // A side key turns the whole page, and at the end of a chapter on to the next.
                DisposableEffect(pages) {
                    PageTurns.handler = { forward -> turn(forward) }
                    onDispose { PageTurns.handler = null }
                }
                // Back started the chapter being read again: so does the page, from the first.
                val restartsSeen = remember { audio.restarts }
                LaunchedEffect(audio.restarts) {
                    if (audio.restarts > restartsSeen && audio.book == book && audio.chapter == chapterNo && chosen.isEmpty()) { page = 0; Reading.tracking = true }
                }
                // Follow: to the page with the verse being read.
                LaunchedEffect(followTick) {
                    if (followTick > 0 && audio.active && audio.book == book && audio.chapter == chapterNo && audio.verse in laid.verses) page = pages.of(laid.top(audio.verse))
                }
                // Reading along: when the verse being read starts on another page, the page turns to it, unless a page was
                // turned by hand; then it waits until the reading reaches the page shown, or Follow.
                LaunchedEffect(audio.book, audio.chapter, audio.verse, audio.playing) {
                    if (!audio.playing || !audio.active) return@LaunchedEffect
                    val now = "${audio.book} ${audio.chapter}"
                    if (audio.book != book || audio.chapter != chapterNo) {
                        // The page goes on with the reading only if it was showing the chapter being read, and not while
                        // verses are chosen or a footnote is open; a chapter turned to by hand stays put.
                        if (Reading.tracking && heard == "$book $chapterNo" && chosen.isEmpty() && footnote == null) { heard = now; goChapter(audio.book, audio.chapter, maxOf(1, audio.verse)) }
                        else if (heard != "$book $chapterNo") heard = now
                        return@LaunchedEffect
                    }
                    heard = now
                    // A verse that isn't on these pages (a plan's few verses, the whole chapter being read) turns nothing.
                    if (audio.verse !in laid.verses || chosen.isNotEmpty()) return@LaunchedEffect
                    val at = pages.of(laid.top(audio.verse))
                    if (!Reading.tracking) { if (at == p) Reading.tracking = true; return@LaunchedEffect }
                    if (at != page) page = at
                }
                // The Mac's place (MacLink), taken while the phone was put down: shown on coming back to it, not while
                // it's being read, and not over chosen verses, a footnote or the phone's own reading aloud.
                LaunchedEffect(awake) {
                    val moved = app.kompakt.bible.MacLink.moves.value
                    if (!awake || moved == macSeen) return@LaunchedEffect
                    macSeen = moved
                    if (audio.playing || chosen.isNotEmpty() || footnote != null) return@LaunchedEffect
                    val s = BibleApp.settings.values.value
                    if (s.book != book || s.chapter != chapterNo) goChapter(s.book, s.chapter, s.verse)
                    else pages.of(laid.top(s.verse)).let { if (it != page) page = it }
                    // The paused reading was moved there too (Audio.cue): the page keeps up with it again.
                    if (audio.active && audio.book == s.book && audio.chapter == s.chapter) Reading.tracking = true
                }
                val reading = if (audio.active && audio.book == book && audio.chapter == chapterNo) audio.verse else 0
                val swipe = with(density) { 70.dp.toPx() }
                val ribbonZone = with(density) { 48.dp.toPx() }
                Box(Modifier.fillMaxSize()
                    .semantics {
                        customActions = listOf(CustomAccessibilityAction(Words.of(R.string.common_next_page)) { turn(true); true }, CustomAccessibilityAction(Words.of(R.string.common_previous_page)) { turn(false); true },
                            CustomAccessibilityAction(Words.of(R.string.reader_chapter_after)) { step(true); true }, CustomAccessibilityAction(Words.of(R.string.reader_chapter_before)) { step(false); true })
                    }
                    .pointerInput(laid, pages, p) {
                        // A swipe either way turns the page; a hold chooses a verse, and a tap gives the page the whole screen.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var total = Offset.Zero
                            var moved = false
                            var lifted = false
                            suspend fun AwaitPointerEventScope.follow(untilMoved: Boolean) {
                                while (true) {
                                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                                    val ch = ev.changes.firstOrNull { it.id == down.id } ?: run { lifted = true; return }
                                    total += ch.positionChange()
                                    if (total.getDistance() > viewConfiguration.touchSlop) moved = true
                                    // A swipe is the page's, even one that starts on a button at the chapter's end.
                                    if (moved) ch.consume()
                                    if (!ch.pressed) { lifted = true; return }
                                    if (untilMoved && moved) return
                                }
                            }
                            val held = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) { follow(true); false } ?: true
                            val at = down.position
                            // The touch, as a place in the chapter.
                            fun point(): Offset? {
                                val y = at.y - topPx
                                if (!textPage || y < 0f || y > pBottom - pTop) return null
                                return Offset(at.x - margin, pTop + y)
                            }
                            if (held && !moved) {
                                point()?.let { laid.hit(it) as? ChapterLayout.Hit.Verse }?.let { h ->
                                    footnote = null
                                    if (h.number !in chosen) chosen.add(h.number)
                                }
                                follow(false)
                                return@awaitEachGesture
                            }
                            if (!lifted) follow(false)
                            if (moved) {
                                // Left or up for the next page, right or down for the one before; in a right-to-left Bible,
                                // right for the next, as its readers turn a book's pages.
                                if (abs(total.x) > abs(total.y)) { if (abs(total.x) > swipe) turn(if (rtl) total.x > 0 else total.x < 0) }
                                else if (abs(total.y) > swipe) turn(total.y < 0)
                                return@awaitEachGesture
                            }
                            // A tap on one of the page's own buttons (the chapter's end) is the button's alone: it has taken
                            // the touch by the time the page sees it again.
                            if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.id == down.id && it.isConsumed }) return@awaitEachGesture
                            val pt = point()
                            // A tap on a bookmark's ribbon takes it off, with Undo in case of a slip.
                            if (pt != null && chosen.isEmpty() && (if (rtl) at.x < ribbonZone else at.x > size.width - ribbonZone)) {
                                val v = (marksNow[Kind.Bookmark] ?: emptySet()).firstOrNull { b -> laid.lines(b).firstOrNull()?.let { pt.y >= it.top && pt.y < it.bottom } == true }
                                if (v != null) {
                                    undo = BibleApp.saved.removeTouching(Kind.Bookmark, book, chapterNo, listOf(v))
                                    status = Words.of(R.string.reader_bookmark_removed)
                                    return@awaitEachGesture
                                }
                            }
                            // A note's mark in the outer margin (the right, or the left in a right-to-left Bible) opens the note.
                            if (pt != null && (if (rtl) at.x < margin + 4 else at.x > size.width - margin - 4)) {
                                notesNow.firstOrNull { n -> laid.lines(n.verses.last()).any { pt.y >= it.top && pt.y < it.bottom } }?.let {
                                    nav.open(Screen.EditNote(it.id)); return@awaitEachGesture
                                }
                            }
                            val h = pt?.let { laid.hit(it) }
                            when {
                                footnote != null -> footnote = null
                                h is ChapterLayout.Hit.Note -> footnote = h.index
                                // While choosing, a tap adds a verse or takes it away.
                                chosen.isNotEmpty() -> if (h is ChapterLayout.Hit.Verse) { if (h.number in chosen) chosen.remove(h.number) else chosen.add(h.number) }
                                else -> Reading.full = !Reading.full
                            }
                        }
                    }) {
                    if (textPage) Canvas(Modifier.padding(top = topPad).fillMaxWidth().height(with(density) { pageH.toDp() })) {
                        val em = settings.textSize.sp.toPx()
                        val under = 3.dp.toPx()
                        fun on(l: ChapterLayout.Line) = l.bottom > pTop + 0.5f && l.top < pBottom - 0.5f
                        clipRect(0f, 0f, size.width, pBottom - pTop + 1f) {
                            translate(margin, -pTop) {
                                // A highlighter's stroke, under the words.
                                for (v in marks[Kind.Highlight] ?: emptySet()) for (l in laid.lines(v)) if (on(l))
                                    drawRoundRect(Color(0xFFDEDEDE), Offset(l.left - 2.dp.toPx(), l.baseline - em * 0.92f),
                                        Size(l.right - l.left + 4.dp.toPx(), em * 1.22f), CornerRadius(2.dp.toPx()))
                                for (b in laid.blocks) if (b.bottom > pTop && b.top < pBottom) drawText(b.layout, topLeft = Offset(0f, b.top))
                                for (v in chosen) for (l in laid.lines(v)) if (on(l))
                                    drawLine(Color.Black, Offset(l.left, l.baseline + under), Offset(l.right, l.baseline + under), 2.dp.toPx(),
                                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())))
                                val edge = size.width - margin * 2
                                // Bookmarks: a small ribbon in the margin a verse ends at (the right; the left, right to left)
                                // by the verse's first line.
                                for (v in marks[Kind.Bookmark] ?: emptySet()) laid.lines(v).firstOrNull()?.takeIf { on(it) }?.let { l ->
                                    val x = if (rtl) -15.dp.toPx() else edge + 7.dp.toPx()
                                    val y = l.top + (l.bottom - l.top) / 2 - 7.dp.toPx()
                                    drawPath(Path().apply {
                                        moveTo(x, y); lineTo(x + 8.dp.toPx(), y); lineTo(x + 8.dp.toPx(), y + 13.dp.toPx())
                                        lineTo(x + 4.dp.toPx(), y + 9.dp.toPx()); lineTo(x, y + 13.dp.toPx()); close()
                                    }, Color.Black)
                                }
                                // Notes: a dot in the same margin by the verse's last line.
                                for (n in noteVerses) laid.lines(n.verses.last()).lastOrNull()?.takeIf { on(it) }?.let { l ->
                                    drawCircle(Color.Black, 3.5.dp.toPx(), Offset(if (rtl) -11.dp.toPx() else edge + 11.dp.toPx(), l.baseline - 4.dp.toPx()))
                                }
                                // The verse being read aloud: a bar in the margin its lines start from (the left; the right, right
                                // to left) beside its lines on this page.
                                if (reading > 0) laid.lines(reading).filter { on(it) }.let { ls ->
                                    val x = if (rtl) edge + margin / 2 else -margin / 2
                                    if (ls.isNotEmpty()) drawLine(Color.Black, Offset(x, ls.first().top + 4.dp.toPx()),
                                        Offset(x, ls.last().bottom - 4.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
                                }
                            }
                        }
                    }
                    if (p == pages.count - 1) Column(Modifier.fillMaxWidth().padding(top = topPad + with(density) { (pBottom - pTop).toDp() })) {
                        // The chapter's end: on to the next, as a book's last line turns the page.
                        val next = neighbour(true)
                        val before = neighbour(false)
                        // The credit its publisher asks for, at each chapter's end.
                        credit?.let { c ->
                            TextMMD(c, style = creditStyle, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 18.dp))
                        }
                        // The end of a plan's day (the author, 2026-12-01: "instead of going to the next chapter, you have a check
                        // mark to manually complete your reading there"): the plan and the day, then Mudita's one filled
                        // commit, "Mark as read" with a check. A day already read says so instead.
                        if (planEnd && planDay != null) Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            TextMMD("${planDay.plan.name} · ${Words.of(R.string.plans_day, planDay.day)}", style = MaterialTheme.typography.labelMedium, fontSize = 15.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(22.dp))
                            androidx.compose.foundation.layout.Spacer(Modifier.height(10.dp))
                            if (planDay.read) Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                                app.kompakt.bible.ui.DoneGlyph(true, 26.dp)
                                TextMMD(Words.of(R.string.plans_day_read), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(start = 10.dp))
                            } else CheckButton(Words.of(R.string.plans_mark_read)) { finishDay() }
                        }
                        else Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            // Right to left, the next chapter is on the left, its arrow pointing the way the pages go.
                            if (rtl) {
                                if (next != null) BigButton(chapterName(R.string.reader_to_chapter_before, bible, next, rtl = true), modifier = Modifier.weight(1f)) { goChapter(next.first, next.second) }
                                if (before != null) BigButton(chapterName(R.string.reader_to_chapter_after, bible, before, rtl = true), modifier = Modifier.weight(1f)) { goChapter(before.first, before.second) }
                            } else {
                                if (before != null) BigButton(chapterName(R.string.reader_to_chapter_before, bible, before), modifier = Modifier.weight(1f)) { goChapter(before.first, before.second) }
                                if (next != null) BigButton(chapterName(R.string.reader_to_chapter_after, bible, next), modifier = Modifier.weight(1f)) { goChapter(next.first, next.second) }
                            }
                        }
                    }
                    // Where the page is in the chapter, small at the foot.
                    if (pages.count > 1 && p < pages.count - 1) TextMMD(Words.of(R.string.reader_page_of, p + 1, pages.count), style = MaterialTheme.typography.labelSmall, fontSize = 14.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = with(density) { (topPx + pageH).toDp() } + 6.dp))
                }
                // The choice bar lies over the foot of the page.
                if (chosen.isNotEmpty()) ChoiceBar(Modifier.align(Alignment.BottomCenter),
                    highlighted = chosen.all { it in (marks[Kind.Highlight] ?: emptySet()) },
                    bookmarked = chosen.any { it in (marks[Kind.Bookmark] ?: emptySet()) },
                    onAction = { action ->
                        val verses = chosen.sorted()
                        val quote = verses.mapNotNull { chapter.verses[it] }.joinToString(" ")
                        // Where a publisher asks, quotations carry its mark in brackets: (NET), (ESV).
                        val abbr = BibleApp.bibles.translation(bible.id)?.let { if (it.credit != null) "(${it.abbr})" else it.abbr } ?: bible.id
                        val ref = referenceLabel(bible.name(book), chapterNo, verses)
                        when (action) {
                            Action.Highlight -> if (verses.all { it in (marks[Kind.Highlight] ?: emptySet()) }) BibleApp.saved.clear(Kind.Highlight, book, chapterNo, verses)
                                else BibleApp.saved.add(Kind.Highlight, book, chapterNo, verses.filterNot { it in (marks[Kind.Highlight] ?: emptySet()) }, quote, bible.id)
                            Action.Bookmark -> if (verses.any { it in (marks[Kind.Bookmark] ?: emptySet()) }) {
                                undo = BibleApp.saved.removeTouching(Kind.Bookmark, book, chapterNo, verses)
                                status = Words.of(R.string.reader_bookmark_removed)
                            } else BibleApp.saved.add(Kind.Bookmark, book, chapterNo, verses, quote, bible.id)
                            Action.Note -> {
                                val n = BibleApp.saved.add(Kind.Note, book, chapterNo, verses, quote, bible.id)
                                nav.open(Screen.EditNote(n.id))
                            }
                            Action.Copy -> { copy(context, passage(quote, ref, abbr)); status = Words.of(R.string.reader_copied, ref) }
                            Action.Share -> share(context, passage(quote, ref, abbr))
                        }
                        chosen.clear()
                    })
                footnote?.let { i -> chapter.notes.getOrNull(i)?.let { n ->
                    NotePanel(Modifier.align(Alignment.BottomCenter), "${ChapterLayout.noteMark(i)}   ${bible.name(book)} $chapterNo:${n.verse}", n.text) { footnote = null }
                } }
                // A longer note (why the BSB is heard) stays as long as an Undo does.
                LaunchedEffect(status, undo) { if (status.isNotEmpty()) { delay(if (undo.isNotEmpty() || status.length > 40) 6_000 else 3_000); status = ""; undo = emptyList() } }
                if (status.isNotEmpty() && chosen.isEmpty()) {
                    if (undo.isNotEmpty()) app.kompakt.bible.ui.UndoBar(Modifier.align(Alignment.BottomCenter), status) { BibleApp.saved.restore(undo); undo = emptyList(); status = "" }
                    else Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White).padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        TextMMD(status, style = MaterialTheme.typography.labelMedium, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
            // The header lies over the text, white behind it, so showing and hiding it moves nothing.
            if (!full) Column(Modifier.fillMaxWidth().background(Color.White)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}.padding(top = statusTop)) {
                if (chosen.isEmpty()) ReaderHeader(
                    title = "${Canon.single(bible.name(book), book)} $chapterNo${part?.verses ?: ""}",
                    abbr = BibleApp.bibles.translation(bible.id)?.abbr ?: bible.id,
                    onBack = if (pushed) ({ nav.back() }) else null,
                    onTitle = { nav.open(Screen.Books(if (Canon.order(book) in 39..65) 1 else 0)) },
                    onTranslation = { nav.open(Screen.Translations) },
                    listening = audio.active,
                    // The speaker turns listening on and off. Off, the page goes back to the chosen translation at the
                    // verse reached, and on again plays from there.
                    onListen = {
                        if (audio.active) {
                            // Not keeping up (a page turned by hand), the page stays where it was put.
                            val at = if (Reading.tracking && audio.book == book && audio.chapter == chapterNo) audio.verse else 0
                            BibleApp.audio.stop()
                            if (at > 0) goChapter(book, chapterNo, at)
                        } else if (!BibleApp.audio.hasAudio(book)) status = Words.of(R.string.reader_no_audio_for_book)
                        else {
                            BibleApp.audio.play(book, chapterNo, wantVerse, settings.audioSpeed, day = aloud)
                            Reading.tracking = true
                            // A translation with no recording of its own is read in the BSB: say so for a moment.
                            val own = chosenBible.id == "engbsb" || (chosenBible.id == app.kompakt.bible.data.Online.ESV_ID && BibleApp.settings.esvCode.isNotBlank())
                            if (!own) {
                                status = Words.of(R.string.reader_no_recording_hearing_bsb, BibleApp.bibles.translation(chosenBible.id)?.abbr ?: chosenBible.id)
                                undo = emptyList()
                            }
                        }
                    },
                    onText = { nav.open(Screen.TextSettings) },
                ) else Header(Words.many(R.plurals.reader_verses_chosen, chosen.size, chosen.size), onBack = { chosen.clear() }, close = true)
            }
        }
        if (audio.active && !full) {
            val here = audio.book == book && audio.chapter == chapterNo
            val bookName = Canon.single(bible.name(audio.book), audio.book)
            val name = "$bookName ${audio.chapter}"
            // Not keeping up: where the reading is, and Follow to go there.
            val place = if (Reading.tracking) name else if (here && audio.verse > 0) Words.of(R.string.reader_reading_verse, audio.verse)
                else if (audio.verse > 0) Words.of(R.string.reader_reading_chapter_verse, bookName, audio.chapter, audio.verse) else Words.of(R.string.reader_reading_chapter, bookName, audio.chapter)
            ListeningBar(audio, place, onFollow = if (Reading.tracking) null else ({
                Reading.tracking = true
                if (!here) { heard = "${audio.book} ${audio.chapter}"; goChapter(audio.book, audio.chapter, maxOf(1, audio.verse)) } else followTick++
            })) { nav.open(Screen.Listen) }
        }
    }
}

/** A day of a plan being read through: whether it's marked read, and its chapters in the order they're read. */
private class PlanDay(val plan: app.kompakt.bible.data.Plan, val day: Int, val read: Boolean, val passages: List<app.kompakt.bible.data.Passage>) {
    val chapters = passages.map { it.book to it.chapter }
}

/** Mudita's filled commit with a check before its word: the end of a plan's day. */
@Composable
private fun CheckButton(label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(48.dp).background(Color.Black, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        Canvas(Modifier.size(20.dp)) {
            val s = size.width
            val p = Path().apply { moveTo(s * 0.10f, s * 0.54f); lineTo(s * 0.40f, s * 0.82f); lineTo(s * 0.92f, s * 0.18f) }
            drawPath(p, Color.White, style = androidx.compose.ui.graphics.drawscope.Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
        TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = Color.White, modifier = Modifier.padding(start = 10.dp))
    }
}

/**
 * A chapter button's words ("‹ John 2"). In a right-to-left Bible the book and number are kept together as one
 * right-to-left piece, so "יוחנן 2" reads right to left beside the arrow instead of being pulled apart around it.
 */
private fun chapterName(id: Int, bible: app.kompakt.bible.data.Bible, at: Pair<String, Int>, rtl: Boolean = false) =
    if (rtl) Words.of(id, "\u2067" + Canon.single(bible.name(at.first), at.first), at.second.toString() + "\u2069")
    else Words.of(id, Canon.single(bible.name(at.first), at.first), at.second)

enum class Action { Highlight, Bookmark, Note, Copy, Share }

/** "words of the passage" then "Luke 11:1-4 BSB": what goes into a message. */
fun passage(quote: String, ref: String, abbr: String) =
    // The NET Bible's terms ask for its quotations to carry "(NET)".
    "$quote\n\n${ref.replace('–', '-')} ${if (abbr == "NET") "(NET)" else abbr}"

fun copy(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Bible", text))
}

fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, Words.of(R.string.reader_share_title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** The reader's header: the book and chapter (tap to go elsewhere), the translation, listen and text size. */
@Composable
private fun ReaderHeader(title: String, abbr: String, onBack: (() -> Unit)?, onTitle: () -> Unit, onTranslation: () -> Unit, listening: Boolean, onListen: () -> Unit, onText: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(Space.Header).padding(start = if (onBack == null) Space.Margin else 0.dp, end = 4.dp, top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) BackSlot(onBack)
        // The book and chapter at the largest size that fits beside the header's buttons, whatever the phone's text size
        // and however long the book's name is in the Bible's language. Where even the smallest doesn't fit, the name is
        // cut short and the chapter's number still shows (at the largest text, "Psalm 125" used to read "Psalm …").
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null,
            role = Role.Button, onClickLabel = Words.of(R.string.reader_choose_book_chapter), onClick = onTitle), contentAlignment = Alignment.CenterStart) {
            val style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            val measurer = rememberTextMeasurer(cacheSize = 4)
            val density = LocalDensity.current
            val room = constraints.maxWidth - with(density) { 22.dp.toPx() }
            val fit = remember(title, room, density.fontScale) {
                // At the larger text sizes it may come down as small as it does at the ordinary one, so "Matthew 1:18–25" (a
                // plan's verses) isn't "M… 1:18–25".
                val sizes = listOf(26f, 22f, 19f, 17f, 16f, 14f) + if (density.fontScale > 1f) listOf(16f / density.fontScale, 14f / density.fontScale) else emptyList()
                sizes.firstOrNull { measurer.measure(title, style.copy(fontSize = it.sp), maxLines = 1).size.width <= room } ?: sizes.last()
            }
            val name = title.substringBeforeLast(' ', title)
            val number = if (' ' in title) " " + title.substringAfterLast(' ') else ""
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextMMD(name, style = style, fontWeight = FontWeight.Bold, fontSize = fit.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (number.isNotEmpty()) TextMMD(number, style = style, fontWeight = FontWeight.Bold, fontSize = fit.sp, maxLines = 1)
                // A small ▾: the title opens the books.
                Canvas(Modifier.padding(start = 6.dp).size(10.dp, 6.dp)) {
                    val p = Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(size.width / 2, size.height); close() }
                    drawPath(p, Color.Black)
                }
            }
        }
        HeaderButton(abbr, onClick = onTranslation)
        PressIcon(Words.of(if (listening) R.string.reader_stop_listening else R.string.reader_listen), onListen) { SpeakerGlyph(26.dp, waves = listening) }
        PressIcon(Words.of(R.string.reader_text_size_font), onText) { TextGlyph(26.dp) }
    }
    Box(Modifier.fillMaxWidth().height(Space.Rule).background(Color.Black))
}

/** Mudita Phone's tabs, as a bar of what to do with the chosen verses. */
@Composable
private fun ChoiceBar(modifier: Modifier, highlighted: Boolean, bookmarked: Boolean, onAction: (Action) -> Unit) {
    Column(modifier.fillMaxWidth().background(Color.White).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}) {
        Box(Modifier.fillMaxWidth().height(2.25.dp).background(Color.Black))
        Row(Modifier.fillMaxWidth().height(58.dp)) {
            val items: List<Triple<Action, String, @Composable () -> Unit>> = listOf(
                Triple(Action.Highlight, Words.of(if (highlighted) R.string.reader_remove_highlight else R.string.reader_highlight)) { HighlightGlyph(struck = highlighted) },
                Triple(Action.Bookmark, Words.of(if (bookmarked) R.string.reader_unmark else R.string.reader_bookmark)) { BookmarkGlyph(filled = bookmarked) },
                Triple(Action.Note, Words.of(R.string.reader_note)) { PencilGlyph() },
                Triple(Action.Copy, Words.of(R.string.reader_copy)) { CopyGlyph() },
                Triple(Action.Share, Words.of(R.string.reader_share)) { ShareGlyph() },
            )
            for ((action, label, icon) in items) Column(Modifier.weight(1f).fillMaxHeight()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { onAction(action) }
                .semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(top = 9.dp).size(20.dp)) { icon() }
                TextMMD(label, style = MaterialTheme.typography.titleMedium, fontSize = 14.sp, maxLines = 1, modifier = Modifier.paddingFromBaseline(top = 20.dp))
            }
        }
    }
}

/** A footnote, over the foot of the page: tap anywhere to put it away. */
@Composable
private fun NotePanel(modifier: Modifier, title: String, text: String, onClose: () -> Unit) {
    Column(modifier.fillMaxWidth().background(Color.White)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClose)) {
        Box(Modifier.fillMaxWidth().height(Space.Rule).background(Color.Black))
        TextMMD(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 18.sp,
            modifier = Modifier.padding(start = Space.Margin, end = Space.Margin, top = 12.dp))
        TextMMD(text, style = MaterialTheme.typography.bodyLarge, fontSize = 19.sp, maxLines = 8, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = Space.Margin, end = Space.Margin, top = 6.dp, bottom = 22.dp))
    }
}

/** While the Bible is being read aloud: play or pause, where it is, and a tap for the listening screen. */
@Composable
private fun ListeningBar(a: app.kompakt.bible.audio.Audio.State, place: String, onFollow: (() -> Unit)? = null, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color.White)) {
        Box(Modifier.fillMaxWidth().height(2.25.dp).background(Color.Black))
        // What went wrong, in full, above the bar; the bar's button then tries again.
        if (a.error != null) TextMMD(a.error, style = MaterialTheme.typography.bodyLarge, fontSize = Type.Small, maxLines = 2,
            modifier = Modifier.fillMaxWidth().padding(start = Space.Margin, end = Space.Margin, top = 8.dp))
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.heightIn(min = 52.dp).widthIn(min = 52.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { BibleApp.audio.toggle() }
                .semantics { contentDescription = Words.of(if (a.error != null) R.string.common_try_again else if (a.playing) R.string.reader_pause else R.string.reader_play) }, contentAlignment = Alignment.Center) {
                if (a.error != null) TextMMD(Words.of(R.string.common_try_again), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 19.sp,
                    modifier = Modifier.padding(horizontal = 10.dp))
                else PlayPauseIcon(a.playing, 30.dp)
            }
            Row(Modifier.weight(1f).fillMaxHeight().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onOpen)
                .semantics(mergeDescendants = true) {}.padding(end = Space.Margin), verticalAlignment = Alignment.CenterVertically) {
                TextMMD(if (a.waiting && a.error == null) Words.of(R.string.reader_loading_reading) else place, style = MaterialTheme.typography.titleMedium, fontSize = 19.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 4.dp))
                if (onFollow != null) Box(Modifier.padding(end = 6.dp)) { HeaderButton(Words.of(R.string.reader_follow), onClick = onFollow) }
                Chevron()
            }
        }
    }
}
