package app.kompakt.bible.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.data.Kept
import app.kompakt.bible.data.OnlineBible
import app.kompakt.bible.data.PageKeys
import app.kompakt.bible.data.ReadingFont
import app.kompakt.bible.data.Settings
import app.kompakt.bible.data.Spacing
import app.kompakt.bible.data.Translation
import com.mudita.mmd.components.text.TextMMD
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(nav: Nav) {
    val s by BibleApp.settings.values.collectAsState()
    Page(Words.of(R.string.common_settings), nav) {
        item { SettingRow(Words.of(R.string.settings_translation), { SmallBookGlyph(26.dp) }, BibleApp.bibles.translation(s.translation)?.abbr ?: s.translation, opens = true) { nav.open(Screen.Translations) } }
        item { SettingRow(Words.of(R.string.settings_text), { TextGlyph(26.dp) }, s.font.label.substringBefore(' '), opens = true) { nav.open(Screen.TextSettings) } }
        item { SettingRow(Words.of(R.string.settings_dark_mode), { DayGlyph(true, 26.dp) }, switch = s.dark) { BibleApp.settings.update { it.copy(dark = !it.dark) } } }
        item { SettingRow(Words.of(R.string.settings_side_keys), { SideKeyGlyph() }, opens = true) { nav.open(Screen.SideKeys) } }
        item { SettingRow(Words.of(R.string.help_title), { HelpGlyph() }, opens = true) { nav.open(Screen.Help) } }
        item { SettingRow(Words.of(R.string.about_title), { InfoGlyph() }, opens = true) { AboutPlace.row = null; nav.open(Screen.About) } }
        item { SettingRow(Words.of(R.string.coffee_title), { CupGlyph() }, opens = true) { nav.open(Screen.Coffee) } }
    }
}

/** A radio row: the circle in the icon column, the label lined up with its dotted line. */
@Composable
fun RadioRow(label: String, chosen: Boolean, fontFamily: androidx.compose.ui.text.font.FontFamily? = null, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp)
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton, onClick = onClick)
        .semantics(mergeDescendants = true) { selected = chosen }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(Space.IconColumn), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(24.dp)) {
                val w = 2.25.dp.toPx()
                drawCircle(Color.Black, size.width / 2 - w / 2, style = Stroke(w))
                if (chosen) drawCircle(Color.Black, size.width * 0.25f)
            }
        }
        TextMMD(label, style = MaterialTheme.typography.titleMedium, fontSize = Type.Label, fontFamily = fontFamily,
            fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f).padding(end = Space.Margin))
    }
    RowDivider(Space.IconColumn)
}

/** Font, size and spacing, with a verse set the way it will read. */
@Composable
fun TextSettingsScreen(nav: Nav) {
    val s by BibleApp.settings.values.collectAsState()
    Page(Words.of(R.string.settings_text), nav) {
        item("preview") {
            Box(Modifier.fillMaxWidth().padding(start = Space.Margin, end = Space.Margin, top = 14.dp, bottom = 6.dp)
                .border(1.dp, Color.Black, RoundedCornerShape(8.dp)).padding(12.dp)) {
                TextMMD(Words.of(R.string.settings_text_sample),
                    style = MaterialTheme.typography.bodyLarge, fontFamily = Fonts.of(s.font), fontSize = s.textSize.sp,
                    lineHeight = (s.textSize * s.spacing.factor).sp)
            }
        }
        item("size") {
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = Space.Margin, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                TextMMD(Words.of(R.string.settings_text_size), style = MaterialTheme.typography.titleMedium, fontSize = Type.Label, modifier = Modifier.weight(1f))
                val i = Settings.SIZES.indexOf(s.textSize).let { if (it < 0) 2 else it }
                StepKey(false, i > 0, Words.of(R.string.settings_text_smaller)) { BibleApp.settings.update { v -> v.copy(textSize = Settings.SIZES[i - 1]) } }
                TextMMD(s.textSize.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = Type.Label,
                    modifier = Modifier.width(48.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                StepKey(true, i < Settings.SIZES.lastIndex, Words.of(R.string.settings_text_larger)) { BibleApp.settings.update { v -> v.copy(textSize = Settings.SIZES[i + 1]) } }
            }
            RowDivider()
        }
        item("jesus") { SettingRow(Words.of(R.string.settings_jesus_bold), switch = s.jesusBold) { BibleApp.settings.update { it.copy(jesusBold = !it.jesusBold) } } }
        item("font-h") { Heading(Words.of(R.string.settings_font)) }
        for (f in ReadingFont.entries) item("font-$f") { RadioRow(f.label, s.font == f, Fonts.of(f)) { BibleApp.settings.update { it.copy(font = f) } } }
        item("spacing-h") { Heading(Words.of(R.string.settings_line_spacing)) }
        for (sp in Spacing.entries) item("sp-$sp") { RadioRow(sp.label, s.spacing == sp) { BibleApp.settings.update { it.copy(spacing = sp) } } }
    }
}

@Composable
fun SideKeysScreen(nav: Nav) {
    val s by BibleApp.settings.values.collectAsState()
    Page(Words.of(R.string.settings_side_keys), nav) {
        item { Note(Words.of(R.string.settings_side_keys_note)) }
        for (k in PageKeys.entries) item(k.name) { RadioRow(k.label, s.pageKeys == k) { BibleApp.settings.update { it.copy(pageKeys = k) } } }
    }
}

/** Read aloud in its own words: the BSB (Bob Hays) and the ESV (Crossway's recording). */
private fun readAloud(id: String) = id == "engbsb" || id == app.kompakt.bible.data.Online.ESV_ID

// ---- Translations ----------------------------------------------------------------------------------------------

/**
 * The translations: those on the phone (tap to read in it), then the other English ones free to use, then other
 * languages. Tap one not on the phone to download it from eBible.org (2–4 MB).
 */
@Composable
fun TranslationsScreen(nav: Nav) {
    val s by BibleApp.settings.values.collectAsState()
    val installed by BibleApp.bibles.installed.collectAsState()
    val busy by BibleApp.bibles.busy.collectAsState()
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val catalog = BibleApp.bibles.catalog
    // What's kept to read offline of the ones read online, counted once when the list opens.
    val keptNow = remember(installed) { installed.mapNotNull { id -> BibleApp.bibles.kept(id)?.let { id to it } }.toMap() }
    fun get(t: Translation) {
        if (busy.containsKey(t.id)) return
        error = ""
        scope.launch { runCatching { BibleApp.bibles.install(t.id) }.onFailure { error = Words.of(R.string.translations_problem_with, t.abbr, it.message ?: Words.of(R.string.translations_download_failed)) } }
    }
    Column(Modifier.fillMaxSize()) {
        Header(Words.of(R.string.translations_title), onBack = { nav.back() })
        PagedColumn(Modifier.fillMaxWidth().weight(1f)) {
            item("note") { DashedNote(if (error.isNotEmpty()) error else Words.of(R.string.translations_note)) }
            item("on-h") { Heading(Words.of(R.string.translations_ready_to_read)) }
            for (id in installed.sortedBy { i -> catalog.indexOfFirst { it.id == i }.let { if (it < 0) 999 else it } }) {
                val t = BibleApp.bibles.translation(id) ?: continue
                item("on-${t.id}") {
                    ListRow(t.name, subtitle = "${t.abbr} · " + when {
                            t.online == null -> BibleApp.bibles.languageName(t.language)
                            keptNow[t.id]?.let { it.want != Kept.None && it.have >= it.total } == true -> Words.of(R.string.translations_kept_offline)
                            else -> Words.of(R.string.translations_online)
                        }, value = if (t.id == s.translation) Words.of(R.string.common_reading) else null,
                        longClickLabel = Words.of(R.string.translations_about_this), onLongClick = { nav.open(Screen.TranslationInfo(t.id)) },
                        after = if (readAloud(t.id)) ({ SpeakerGlyph(18.dp) }) else null) {
                        BibleApp.settings.update { it.copy(translation = t.id) }
                        nav.back()
                    }
                }
            }
            // The popular ones whose publishers allow them only online: there for anyone who wants them, off until added.
            item("add-h") { Heading(Words.of(R.string.translations_add_if_you_want)) }
            // Stays listed once added, so its code (and Remove) are always a tap away.
            item("esv") {
                ListRow("English Standard Version", subtitle = "ESV · " + Words.of(R.string.translations_online_your_code),
                    value = if (app.kompakt.bible.data.Online.ESV_ID in installed) Words.of(R.string.common_added) else null, opens = true,
                    after = { SpeakerGlyph(18.dp) }) { nav.open(Screen.Esv) }
            }
            item("api") { ListRow(Words.of(R.string.translations_api_bible_more), subtitle = Words.of(R.string.translations_api_bible_your_code), opens = true) { nav.open(Screen.ApiBible) } }
            item("own") { ListRow(Words.of(R.string.translations_own_file), subtitle = Words.of(R.string.translations_own_file_formats), opens = true) { nav.open(Screen.ImportBible) } }
            val english = catalog.filter { it.language == "English" && it.id !in installed }
            if (english.isNotEmpty()) item("en-h") { Heading(Words.of(R.string.translations_free_to_download)) }
            for (t in english) item("en-${t.id}") {
                ListRow(t.name, subtitle = "${t.abbr} · ${t.contents}", value = busy[t.id] ?: Words.of(R.string.common_get)) { get(t) }
            }
            item("other") {
                Box(Modifier.padding(top = 16.dp)) {
                    ListRow(Words.of(R.string.translations_other_languages), value = catalog.count { it.language != "English" }.toString(), opens = true) { nav.open(Screen.Languages) }
                }
            }
        }
    }
}

@Composable
fun LanguagesScreen(nav: Nav) {
    // Each language under the name the phone's language has for it, in that language's own alphabetical order. The
    // catalogue's English name stays the row's key and what the next screen is opened with.
    val langs = remember {
        val collator = java.text.Collator.getInstance()
        BibleApp.bibles.catalog.filter { it.language != "English" }.groupBy { it.language }
            .map { (lang, list) -> Triple(lang, BibleApp.bibles.languageName(lang), list) }.sortedWith { a, b -> collator.compare(a.second, b.second) }
    }
    Page(Words.of(R.string.translations_languages), nav) {
        for ((lang, shown, list) in langs) item(lang) {
            ListRow(shown, value = list.size.toString(), opens = true) { nav.open(Screen.Language(lang)) }
        }
    }
}

@Composable
fun LanguageScreen(nav: Nav, name: String) {
    val installed by BibleApp.bibles.installed.collectAsState()
    val busy by BibleApp.bibles.busy.collectAsState()
    val s by BibleApp.settings.values.collectAsState()
    var error by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val list = remember(name) { BibleApp.bibles.catalog.filter { it.language == name } }
    Column(Modifier.fillMaxSize()) {
        Header(BibleApp.bibles.languageName(name), onBack = { nav.back() })
        StatusLine(error)
        PagedColumn(Modifier.fillMaxWidth().weight(1f)) {
            for (t in list) item(t.id) {
                val on = t.id in installed
                ListRow(t.name, subtitle = listOfNotNull(t.native?.takeIf { it != name }, t.contents).joinToString(" · "),
                    value = when { busy.containsKey(t.id) -> busy[t.id]; t.id == s.translation -> Words.of(R.string.common_reading); on -> null; else -> Words.of(R.string.common_get) },
                    longClickLabel = if (on) Words.of(R.string.translations_about_this) else null, onLongClick = if (on) { { nav.open(Screen.TranslationInfo(t.id)) } } else null) {
                    if (on) { BibleApp.settings.update { it.copy(translation = t.id) }; nav.read() }
                    else if (!busy.containsKey(t.id)) { error = ""; scope.launch { runCatching { BibleApp.bibles.install(t.id) }.onFailure { error = it.message ?: Words.of(R.string.translations_download_failed) } } }
                }
            }
        }
    }
}

/**
 * A translation's details and licence, keeping it to read offline where its publisher allows that, and Remove (not for
 * the one being read).
 */
@Composable
fun TranslationInfoScreen(nav: Nav, id: String) {
    // Read with the list of Bibles brought in, so a new name shows as soon as it's given.
    val own by BibleApp.bibles.own.collectAsState()
    val t = remember(id, own) { BibleApp.bibles.translation(id) } ?: return Page(Words.of(R.string.settings_translation), nav) {}
    val s by BibleApp.settings.values.collectAsState()
    val copyright = remember(id) { if (t.online != null) "" else BibleApp.bibles.bible(id)?.copyright().orEmpty() }
    var removing by remember { mutableStateOf(false) }
    val fetching by BibleApp.bibles.keeping.collectAsState()
    // Counted on the phone when the page opens, and again whenever fetching starts, gets further or stops.
    val kept = remember(id, fetching[id]) { BibleApp.bibles.kept(id) }
    val online = remember(id) { BibleApp.bibles.bible(id) as? OnlineBible }
    var asking by remember { mutableStateOf<Kept?>(null) }
    var dropping by remember { mutableStateOf(false) }
    fun button(label: String, filled: Boolean = false, onClick: () -> Unit): @Composable () -> Unit =
        { Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp)) { BigButton(label, filled = filled, onClick = onClick) } }
    Box(Modifier.fillMaxSize()) {
        Page(t.abbr, nav) {
            item { InfoRow(Words.of(R.string.translations_name), t.name) }
            item { InfoRow(Words.of(R.string.translations_contains), t.contents) }
            item { InfoRow(Words.of(R.string.translations_licence), t.license) }
            t.online?.let { o -> item { InfoRow(Words.of(R.string.translations_read_online_from), "${o.publisher} (${o.site})") } }
            when {
                t.online == null -> item("offline") { InfoRow(Words.of(R.string.translations_offline), Words.of(R.string.translations_offline_all_here)) }
                kept == null || online == null -> item("offline") {
                    InfoRow(Words.of(R.string.translations_offline), Words.of(R.string.translations_offline_esv))
                }
                else -> {
                    val nt = kept.want == Kept.NewTestament
                    val hasOld = online.chapters(Kept.Whole).size > online.chapters(Kept.NewTestament).size
                    item("offline") {
                        InfoRow(Words.of(R.string.translations_offline), when {
                            kept.running -> Words.of(if (nt) R.string.translations_offline_fetching_nt else R.string.translations_offline_fetching_whole, kept.have, kept.total)
                            kept.want == Kept.None -> Words.of(R.string.translations_offline_can_keep)
                            kept.problem.isNotEmpty() -> Words.of(R.string.translations_offline_problem, kept.have, kept.total, kept.problem)
                            kept.have >= kept.total -> Words.of(if (nt) R.string.translations_offline_kept_nt else R.string.translations_offline_kept_whole)
                            else -> Words.of(if (nt) R.string.translations_offline_part_nt else R.string.translations_offline_part_whole, kept.have, kept.total)
                        })
                    }
                    when {
                        kept.running -> item("stop", button(Words.of(R.string.translations_offline_stop)) { BibleApp.bibles.stopKeeping(id) })
                        kept.want == Kept.None -> {
                            if (hasOld) item("keep-nt", button(Words.of(R.string.translations_keep_nt)) { asking = Kept.NewTestament })
                            item("keep-all", button(Words.of(R.string.translations_keep_whole)) { asking = Kept.Whole })
                        }
                        else -> {
                            if (kept.have < kept.total) item("carry-on", button(Words.of(R.string.translations_offline_carry_on), filled = true) { BibleApp.bibles.keepOffline(BibleApp.scope, id, kept.want) })
                            else if (kept.want == Kept.NewTestament && hasOld) item("keep-all", button(Words.of(R.string.translations_keep_whole)) { asking = Kept.Whole })
                            item("drop", button(Words.of(R.string.translations_remove_offline_copy)) { dropping = true })
                        }
                    }
                }
            }
            if (copyright.isNotEmpty()) item { InfoRow(Words.of(if (id.startsWith(app.kompakt.bible.data.Bibles.OWN)) R.string.translations_from_the_file else R.string.translations_from_the_publisher), copyright.take(1200)) }
            // A Bible brought in from a file is named after the file: its reader can give it a better one.
            if (id.startsWith(app.kompakt.bible.data.Bibles.OWN)) item("name", button(Words.of(R.string.translations_change_name)) { nav.open(Screen.NameBible(id)) })
            if (id != s.translation) item {
                Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp)) { BigButton(Words.of(R.string.translations_remove_from_phone)) { removing = true } }
            }
        }
        asking?.let { want ->
            val chapters = online?.chapters(want)?.size ?: 0
            Sheet(Words.of(if (want == Kept.Whole) R.string.translations_keep_whole_ask else R.string.translations_keep_nt_ask),
                Words.of(R.string.translations_keep_ask_line, "%,d".format(chapters)),
                onDismiss = { asking = null }) {
                BigButton(Words.of(R.string.translations_keep_it), filled = true) { asking = null; BibleApp.bibles.keepOffline(BibleApp.scope, id, want) }
                BigButton(Words.of(R.string.common_cancel)) { asking = null }
            }
        }
        if (dropping) Sheet(Words.of(R.string.translations_remove_offline_copy_ask), Words.of(R.string.translations_remove_offline_copy_line, t.abbr), onDismiss = { dropping = false }) {
            BigButton(Words.of(R.string.common_remove)) { BibleApp.bibles.dropKept(id); dropping = false }
            BigButton(Words.of(R.string.common_cancel), filled = true) { dropping = false }
        }
        if (removing) Sheet(Words.of(R.string.translations_remove_ask, t.abbr), Words.of(R.string.common_highlights_stay), onDismiss = { removing = false }) {
            BigButton(Words.of(R.string.common_remove)) { BibleApp.bibles.remove(id); removing = false; nav.back() }
            BigButton(Words.of(R.string.common_cancel), filled = true) { removing = false }
        }
    }
}

// ---- Help, About ------------------------------------------------------------------------------------------------

/**
 * Help, in plain American English (the author's wording, 2026-11-22): what to do first, then what happens. Every label and
 * menu path named here is the one on the screen it sends the reader to; if one of those changes, this does too.
 */
@Composable
fun HelpScreen(nav: Nav) {
    Page(Words.of(R.string.help_title), nav) {
        for ((key, what, how) in listOf(
            Triple("turn-pages", R.string.help_turn_pages_title, R.string.help_turn_pages_body),
            Triple("next-chapter", R.string.help_next_chapter_title, R.string.help_next_chapter_body),
            Triple("full-screen", R.string.help_full_screen_title, R.string.help_full_screen_body),
            Triple("books-chapters", R.string.help_books_chapters_title, R.string.help_books_chapters_body),
            Triple("change-translation", R.string.help_change_translation_title, R.string.help_change_translation_body),
            Triple("read-offline", R.string.help_read_offline_title, R.string.help_read_offline_body),
            Triple("import", R.string.help_import_title, R.string.help_import_body),
            Triple("search", R.string.help_search_title, R.string.help_search_body),
            Triple("search-topic", R.string.help_search_topic_title, R.string.help_search_topic_body),
            Triple("jump-verse", R.string.help_jump_verse_title, R.string.help_jump_verse_body),
            Triple("select-verses", R.string.help_select_verses_title, R.string.help_select_verses_body),
            Triple("footnotes", R.string.help_footnotes_title, R.string.help_footnotes_body),
            Triple("highlight", R.string.help_highlight_title, R.string.help_highlight_body),
            Triple("bookmark", R.string.help_bookmark_title, R.string.help_bookmark_body),
            Triple("note", R.string.help_note_title, R.string.help_note_body),
            Triple("listen", R.string.help_listen_title, R.string.help_listen_body),
            Triple("while-listening", R.string.help_while_listening_title, R.string.help_while_listening_body),
            Triple("words-of-jesus", R.string.help_words_of_jesus_title, R.string.help_words_of_jesus_body),
            Triple("share", R.string.help_share_title, R.string.help_share_body),
            Triple("search-tips", R.string.help_search_tips_title, R.string.help_search_tips_body),
        )) item(key) { InfoRow(Words.of(what), Words.of(how)) }
    }
}

/** About, as Software Update: the app's tile in the middle, its name and version, then a row. */
@Composable
fun AboutScreen(nav: Nav) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "" }
    // Come back to from one of its own pages, About opens where that page's row is, not at its top again.
    Page(Words.of(R.string.about_title), nav, openAt = AboutPlace.row) {
        // About: what it is, who made it and how to reach them, what it does
        // with your information in a line, then the privacy policy, the terms and the licences in full (from the app's
        // own files, so they read with no connection), where the Bibles and the rest come from, a tip, and the credits.
        item { Centered("CompactBible", listOf(Words.of(R.string.about_version, version))) { BookTile() } }
        item { InfoRow(Words.of(R.string.about_made_by), MADE_BY) }
        item { InfoRow(Words.of(R.string.about_questions), SUPPORT_EMAIL) }
        item { InfoRow(Words.of(R.string.sources_privacy_title), Words.of(R.string.sources_privacy_body)) }
        for (d in Document.entries) item(d.name) { ListRow(Words.of(d.label), opens = true) { AboutPlace.row = d.name; nav.open(Screen.Document(d.name)) } }
        item("sources") { ListRow(Words.of(R.string.about_sources_licences), opens = true) { AboutPlace.row = "sources"; nav.open(Screen.Sources) } }
        item("coffee") { ListRow(Words.of(R.string.coffee_title), opens = true) { AboutPlace.row = "coffee"; nav.open(Screen.Coffee) } }
        item { Credits() }
    }
}

/** The row of About last opened, so About comes back to it. Settings clears it: from there, About opens at its top. */
object AboutPlace { var row: String? = null }

@Composable
private fun BookTile() {
    IconTile { SmallBookGlyph(30.dp) }
}

@Composable
fun SourcesScreen(nav: Nav) {
    Page(Words.of(R.string.sources_title), nav) {
        item { InfoRow(Words.of(R.string.sources_bible_texts_title), Words.of(R.string.sources_bible_texts_body)) }
        item { InfoRow(Words.of(R.string.sources_words_of_jesus_title), Words.of(R.string.sources_words_of_jesus_body)) }
        item { InfoRow(Words.of(R.string.sources_audio_title), Words.of(R.string.sources_audio_body)) }
        item { InfoRow(Words.of(R.string.sources_topics_title), Words.of(R.string.sources_topics_body)) }
        item { InfoRow(Words.of(R.string.sources_devotional_title), Words.of(R.string.sources_devotional_body)) }
        item { InfoRow(Words.of(R.string.plans_title), Words.of(R.string.sources_plans_body)) }
        // The Navigators' notice and terms stay in English, word for word, as they ask.
        item { InfoRow("Navigators Bible Reading Plan", app.kompakt.bible.data.Plan.NAVIGATORS_NOTICE + " Reprints: Permission is granted to reprint unlimited copies of the Navigators Bible Reading Plan for non-commercial use. All copyright information must be retained.") }
        item { InfoRow(Words.of(R.string.sources_online_title), Words.of(R.string.sources_online_body)) }
        // The NET Bible's own notice stays in English, as its publisher words it.
        item { InfoRow("NET Bible", Words.of(R.string.sources_net_bible_if_added, "Scripture quoted by permission. Quotations designated (NET) are from the NET Bible® copyright ©1996, 2019 by Biblical Studies Press, L.L.C. http://netbible.com All rights reserved.")) }
        item { InfoRow(Words.of(R.string.sources_fonts_title), Words.of(R.string.sources_fonts_body)) }
        item { InfoRow(Words.of(R.string.sources_design_title), Words.of(R.string.sources_design_body)) }
        item { InfoRow(Words.of(R.string.sources_privacy_title), Words.of(R.string.sources_privacy_body)) }
    }
}
