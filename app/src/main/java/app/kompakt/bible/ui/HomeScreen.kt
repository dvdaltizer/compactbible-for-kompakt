package app.kompakt.bible.ui

import androidx.compose.foundation.layout.wrapContentHeight
import kotlinx.coroutines.launch
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.data.Bible
import app.kompakt.bible.data.Daily
import app.kompakt.bible.data.Plan
import app.kompakt.bible.data.Ref
import app.kompakt.bible.read.passage
import app.kompakt.bible.read.share
import com.mudita.mmd.components.text.TextMMD
import java.time.LocalDate

/** A screen with Mudita's header and a paged list under it. */
@Composable
fun Page(title: String, nav: Nav?, actions: @Composable () -> Unit = {}, scrollBar: Boolean = true, openAt: Any? = null,
         content: PagedScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header(title, onBack = nav?.let { { it.back() } }, actions = actions)
        PagedColumn(Modifier.fillMaxWidth().weight(1f), openAt = openAt, scrollBar = scrollBar, content = content)
    }
}

/** Opens [ref] in the reader, its verses chosen when [choose]; as part of a [plan]'s day (its id and the day) when given. */
fun Nav.passage(ref: Ref, choose: Boolean = false, plan: Pair<String, Int>? = null) {
    Goto.ref = ref
    Goto.choose = choose
    Goto.plan = plan
    read()
}

/**
 * Today, looked at afresh whenever the app comes back: it can sit open in the background overnight, and the morning
 * should find today's verse and greeting, not last night's.
 */
@Composable
internal fun rememberToday(): LocalDate {
    val back by BibleApp.resumed.collectAsState()
    return remember(back) { LocalDate.now() }
}

/**
 * Home, as YouVersion's: the day's verse under a little drawing, then the day's reading and plan as buttons. It's one
 * page, never a list: the verse's size gives way so that even a long passage fits. Reading itself is the Bible tab.
 */
@Composable
fun HomeScreen(nav: Nav, today: LocalDate = rememberToday()) {
    val settings by BibleApp.settings.values.collectAsState()
    val installed by BibleApp.bibles.installed.collectAsState()
    val active by BibleApp.plans.active.collectAsState()
    val audio by BibleApp.audio.state.collectAsState()
    val back by BibleApp.resumed.collectAsState()
    val hour = remember(back) { java.time.LocalTime.now().hour }
    val english = remember(today) { Daily.verseOfDay(today) }
    val bible = remember(settings.translation, installed) { BibleApp.bible() }
    // In an English Bible it's as it is, with nothing to look up, so Home opens without reading the book.
    fun own(b: Bible?, r: Ref) = if (b == null || BibleApp.bibles.translation(b.id)?.language == "English") r else b.here(r)
    val votd = remember(bible, english) { own(bible, english) }
    // Here at once, so nothing on the page moves as it opens: kept from the last launch, or read now.
    // An online translation may not have the verse to hand; then it's the BSB's, which is always on the phone.
    // So is one that hasn't the day's book at all (a New Testament by itself, on a day from Proverbs).
    val verseBible = remember(bible, votd) {
        bible?.takeIf { if (it.online) it.chapter(english.book, english.chapter) != null else it.info(english.book) != null } ?: BibleApp.bibles.bible("engbsb") ?: bible
    }
    val verseText = remember(verseBible, votd) {
        verseBible?.let { b ->
            val there = own(b, english)
            val k = "$today/${b.id}/${there.key}"
            BibleApp.settings.cachedVerse(k) ?: b.text(there).also { BibleApp.settings.cacheVerse(k, it) }
        }?.takeIf { it.isNotEmpty() }?.let(app.kompakt.bible.data.Daily::tidy)
    }
    val evening = remember(back) { BibleApp.daily.isEvening() }
    val night = hour >= 18 || hour < 5
    val abbr = verseBible?.let { BibleApp.bibles.translation(it.id)?.abbr } ?: ""
    val context = LocalContext.current
    val hello = when (hour) { in 5..11 -> Words.of(R.string.home_good_morning); in 12..17 -> Words.of(R.string.home_good_afternoon); else -> Words.of(R.string.home_good_evening) }
    val plan = active.firstNotNullOfOrNull { p -> Plan.byId(p.id)?.let { pl -> p.next(pl)?.let { n -> Triple(p.id, pl, n) } } }

    Column(Modifier.fillMaxSize()) {
        Header(hello) {
            PressIcon(Words.of(R.string.common_search), { nav.open(Screen.Search) }) { SearchGlyph(28.dp) }
            Sliders(Words.of(R.string.common_settings)) { nav.open(Screen.Settings) }
        }
        Scene(today, night, Modifier.padding(top = 8.dp))
        TheVerse(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 22.dp), dateInWords(today),
            verseText ?: if (bible == null) Words.of(R.string.home_getting_bible_ready) else " ",
            bible?.let { votd.label(it.name(votd.book)) + " " + abbr } ?: votd.label(), settings.font,
            onClick = { nav.passage(votd, choose = true) },
            onLongClick = verseText?.let { t -> { share(context, passage(t, votd.label(bible!!.name(votd.book)), abbr)) } })
        Row(Modifier.fillMaxWidth().height(66.dp).padding(start = 14.dp, end = 14.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (audio.active) Tile(if (audio.playing) Words.of(R.string.home_listening) else Words.of(R.string.home_paused), { nav.open(Screen.Listen) }, bare = true) { SpeakerGlyph(24.dp) }
            Tile(if (audio.active) (if (evening) Words.of(R.string.home_evening) else Words.of(R.string.home_morning)) else if (evening) Words.of(R.string.home_evening_reading) else Words.of(R.string.home_morning_reading), { nav.open(Screen.Devotional) }, bare = audio.active) { DayGlyph(evening, 24.dp) }
            if (plan != null) Tile(plan.second.line(plan.third) { code -> bible?.name(code) ?: app.kompakt.bible.data.Canon.name(code) },
                { nav.open(Screen.PlanDay(plan.first, plan.third)) }, bare = audio.active) { PlanGlyph(24.dp) }
            else Tile(Words.of(R.string.home_start_a_plan), { nav.tab(Screen.Plans) }, bare = audio.active) { PlanGlyph(24.dp) }
        }
    }
}

/** A button as in Mudita's sheets: outlined, a small drawing before its bold word. [bare]: three in a row have room for the word alone. */
@Composable
private fun RowScope.Tile(label: String, onClick: () -> Unit, bare: Boolean = false, icon: @Composable () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.weight(1f).fillMaxHeight().border(2.25.dp, Color.Black, shape)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) {}.padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (!bare) icon()
        TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = if (bare) 0.dp else 4.dp))
    }
}

/** The date, the day's verse and its reference, centred. The verse is set as large as fits the room there is. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TheVerse(modifier: Modifier, date: String, text: String, ref: String, font: app.kompakt.bible.data.ReadingFont, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    BoxWithConstraints(modifier
        .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
            onLongClickLabel = Words.of(R.string.home_share), onLongClick = onLongClick, onClick = onClick)
        .semantics(mergeDescendants = true) {}, contentAlignment = Alignment.Center) {
        val measurer = rememberTextMeasurer(cacheSize = 0)
        val density = LocalDensity.current
        val family = Fonts.of(font)
        val width = constraints.maxWidth
        // Date and reference take about 62 dp, with air around them.
        val room = constraints.maxHeight - with(density) { 74.dp.roundToPx() }
        val size = remember(text, family, width, room) {
            (24 downTo 15).firstOrNull { sp ->
                measurer.measure(text, TextStyle(fontFamily = family, fontSize = sp.sp, lineHeight = (sp * 1.4f).sp, textAlign = TextAlign.Center),
                    constraints = Constraints.fixedWidth(width)).size.height <= room
            } ?: 15
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            TextMMD(date, style = MaterialTheme.typography.labelLarge, fontSize = 15.sp)
            TextMMD(text, style = MaterialTheme.typography.bodyLarge, fontFamily = family, fontSize = size.sp, lineHeight = (size * 1.4f).sp,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            TextMMD(ref, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

/** A verse set as it's read, with its reference under it in bold. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VerseBlock(text: String, ref: String, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) {
    val settings by BibleApp.settings.values.collectAsState()
    Column(Modifier.fillMaxWidth()
        .combinedClickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
            onLongClickLabel = Words.of(R.string.home_share), onLongClick = onLongClick, onClick = onClick)
        .semantics(mergeDescendants = true) {}
        .padding(start = Space.Margin, end = Space.Margin, top = 8.dp, bottom = 14.dp)) {
        TextMMD(text, style = MaterialTheme.typography.bodyLarge, fontFamily = Fonts.of(settings.font), fontSize = 21.sp, lineHeight = 30.sp)
        TextMMD(ref, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

/**
 * The morning or evening reading. In English, and whenever it's asked for ([spurgeon]), C. H. Spurgeon's Morning and
 * Evening; in the phone's other languages, the day's verses from Daily Light, in a Bible in that language.
 */
@Composable
fun DevotionalScreen(nav: Nav, spurgeon: Boolean = false) {
    val lang = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language
    if (spurgeon || app.kompakt.bible.data.Daily.LIGHT_BIBLES[lang] == null) SpurgeonReading(nav) else LightReading(nav, lang)
}

/**
 * Daily Light on the Daily Path for today: Bible passages on one theme, read in the phone's language. The first is the
 * day's heading. Each passage opens in the reader. Without a Bible in that language on the phone it offers that
 * language's own, and meanwhile shows the verses in the one being read.
 */
@Composable
private fun LightReading(nav: Nav, lang: String) {
    val today = rememberToday()
    var evening by remember { mutableStateOf(BibleApp.daily.isEvening()) }
    val settings by BibleApp.settings.values.collectAsState()
    val installed by BibleApp.bibles.installed.collectAsState()
    val busy by BibleApp.bibles.busy.collectAsState()
    val own = remember(settings.translation, installed, lang) { app.kompakt.bible.data.Daily.lightBible(lang, BibleApp.bibles, settings.translation) }
    val bible = own ?: remember(settings.translation, installed) { BibleApp.bible()?.takeIf { !it.online } ?: BibleApp.bibles.bible("engbsb") }
    val offer = if (own == null) app.kompakt.bible.data.Daily.LIGHT_BIBLES[lang]?.let { BibleApp.bibles.translation(it) } else null
    val passages = remember(today, evening) { BibleApp.daily.light(today, evening) }
    // The verses are read from the Bible's books off the main thread; the page fills once, when they're all there.
    val texts by androidx.compose.runtime.produceState<List<Triple<app.kompakt.bible.data.Ref, String, String>>?>(null, bible, passages) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            val b = bible ?: return@withContext emptyList()
            passages.orEmpty().flatMap { app.kompakt.bible.data.Daily.pieces(it) }.mapNotNull { piece ->
                // The list is in the King James Version's numbering.
                val first = app.kompakt.bible.data.Ref(piece.b, piece.c, piece.v.first())
                val further = b.here(first).verse - first.verse
                val p = if (further == 0) piece else piece.copy(v = piece.v.map { it + further })
                val words = p.v.joinToString(" ") { v -> b.text(app.kompakt.bible.data.Ref(p.b, p.c, v)) }.trim()
                // Opened in the reader at the passage, its verses chosen; a passage that skips verses opens at its first.
                val ref = app.kompakt.bible.data.Ref(p.b, p.c, p.v.first(), if (p.v.last() - p.v.first() == p.v.size - 1) p.v.last() else p.v.first())
                if (words.isEmpty()) null else Triple(ref, app.kompakt.bible.data.referenceLabel(b.name(p.b), p.c, p.v), app.kompakt.bible.data.Daily.tidy(words))
            }
        }
    }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }
    val abbr = bible?.let { BibleApp.bibles.translation(it.id) }
    Column(Modifier.fillMaxSize()) {
        Header(if (evening) Words.of(R.string.home_evening) else Words.of(R.string.home_morning), onBack = { nav.back() }) { HeaderButton(if (evening) Words.of(R.string.home_morning) else Words.of(R.string.home_evening)) { evening = !evening } }
        androidx.compose.runtime.key(evening) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
                if (passages == null) { item { Note(Words.of(R.string.home_no_reading_today)) }; return@LazyColumn }
                item("date") { DateLine(dateInWords(today)) }
                // No Bible in the phone's language yet: its own, one tap away.
                if (offer != null) item("offer") {
                    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 18.dp)) {
                        TextMMD(Words.of(if (failed) R.string.bibles_couldnt_add else R.string.home_read_in_your_language), style = MaterialTheme.typography.bodyLarge,
                            fontSize = 18.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        // The Bible's name on its own line, whole however long it is ("Uwspółcześniona Biblia Gdańska").
                        TextMMD(offer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 19.sp,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 10.dp))
                        // While it comes, how it's going in words where the button was: never a faded button.
                        val now = busy[offer.id]
                        if (now != null) TextMMD(now, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = Type.Button,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().height(48.dp).wrapContentHeight())
                        else BigButton(Words.of(R.string.common_get)) {
                            failed = false
                            scope.launch { runCatching { BibleApp.bibles.install(offer.id) }.onFailure { failed = true } }
                        }
                    }
                }
                val list = texts ?: return@LazyColumn
                list.firstOrNull()?.let { (ref, label, words) ->
                    item("key") {
                        Column(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { nav.passage(ref, choose = true) }
                            .padding(top = 6.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            TextMMD(words, style = MaterialTheme.typography.bodyLarge, fontFamily = Fonts.of(settings.font), fontSize = 23.sp, lineHeight = 32.sp, textAlign = TextAlign.Center)
                            TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 8.dp))
                            Flourish(Modifier.padding(top = 16.dp))
                        }
                    }
                }
                items(list.size - 1) { i ->
                    val (ref, label, words) = list[i + 1]
                    Column(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { nav.passage(ref, choose = true) }
                        .padding(bottom = 16.dp)) {
                        TextMMD(words, style = MaterialTheme.typography.bodyLarge, fontFamily = Fonts.of(settings.font), fontSize = settings.textSize.sp,
                            lineHeight = (settings.textSize * settings.spacing.factor).sp, modifier = Modifier.fillMaxWidth())
                        TextMMD(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                item("source") {
                    TextMMD(Words.of(R.string.home_daily_light_source) + (abbr?.let { "\n" + it.name } ?: ""), style = MaterialTheme.typography.labelMedium, fontStyle = FontStyle.Italic,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 18.dp))
                }
                // Spurgeon's own reading is still here for anyone who reads English.
                item("spurgeon") { BigButton(Words.of(R.string.home_spurgeon_in_english)) { nav.open(Screen.Spurgeon) } }
            }
        }
    }
}

/** C. H. Spurgeon's Morning and Evening for today: running text, so it scrolls and glides under the finger as SMS does. */
@Composable
private fun SpurgeonReading(nav: Nav) {
    val today = rememberToday()
    var evening by remember { mutableStateOf(BibleApp.daily.isEvening()) }
    val r = remember(today, evening) { BibleApp.daily.devotional(today, evening) }
    val settings by BibleApp.settings.values.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Header(if (evening) Words.of(R.string.home_evening) else Words.of(R.string.home_morning), onBack = { nav.back() }) { HeaderButton(if (evening) Words.of(R.string.home_morning) else Words.of(R.string.home_evening)) { evening = !evening } }
        androidx.compose.runtime.key(evening) {
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 24.dp, end = 24.dp, bottom = 32.dp)) {
                if (r == null) { item { Note(Words.of(R.string.home_no_reading_today)) }; return@LazyColumn }
                item("date") { DateLine(dateInWords(today)) }
                item("key") {
                    val ref = app.kompakt.bible.data.Canon.parse(r.ref)
                    Column(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button) { ref?.let { nav.passage(it, choose = true) } }
                        .padding(top = 6.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Text(italics(r.key), style = MaterialTheme.typography.bodyLarge.copy(color = androidx.compose.ui.graphics.Color.Black), fontFamily = Fonts.of(settings.font), fontSize = 23.sp, lineHeight = 32.sp, textAlign = TextAlign.Center)
                        TextMMD(r.ref, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(top = 8.dp))
                        Flourish(Modifier.padding(top = 16.dp))
                    }
                }
                items(r.text.size) { i ->
                    androidx.compose.material3.Text(italics(r.text[i]), style = MaterialTheme.typography.bodyLarge.copy(color = androidx.compose.ui.graphics.Color.Black), fontFamily = Fonts.of(settings.font), fontSize = settings.textSize.sp,
                        lineHeight = (settings.textSize * settings.spacing.factor).sp, modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp))
                }
                item("source") {
                    TextMMD(Words.of(R.string.home_reading_source), style = MaterialTheme.typography.labelMedium, fontStyle = FontStyle.Italic,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                }
            }
        }
    }
}

/** A read-only fact as Mudita's About shows it: a small bold label over a larger value. */
@Composable
fun InfoRow(label: String, value: String) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(start = Space.Margin, end = Space.Margin, top = 12.dp, bottom = 12.dp)) {
        TextMMD(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        TextMMD(value, style = MaterialTheme.typography.bodyLarge, fontSize = 19.sp, modifier = Modifier.padding(top = 2.dp))
    }
    RowDivider()
}

/**
 * Spurgeon's text as CCEL gives it marks its italics with underscores ("_common mercies_"): shown in italics, without
 * the marks. An underscore left unpaired stays as it is.
 */
internal fun italics(text: String): androidx.compose.ui.text.AnnotatedString = androidx.compose.ui.text.buildAnnotatedString {
    val parts = text.split('_')
    if (parts.size % 2 == 0) { append(text); return@buildAnnotatedString }
    for ((i, piece) in parts.withIndex()) {
        if (i % 2 == 1) { val at = length; append(piece); addStyle(androidx.compose.ui.text.SpanStyle(fontStyle = FontStyle.Italic), at, length) } else append(piece)
    }
}
