package app.kompakt.bible.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.data.Online
import app.kompakt.bible.data.RemoteBible
import com.mudita.mmd.components.text.TextMMD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Sorts what an API.Bible code can read: the account's own picks, popular ones first, without the free ones. */
private object ApiBibles {
    /** The ones people look for most: first, under Your Bibles; any others go below. */
    private val popular = listOf("niv", "csb", "nkjv", "nasb", "nlt", "amp", "msg", "nirv", "nrsv", "lsb", "cev", "gnt", "gnb", "ncv",
        "icb", "erv", "gw", "ceb", "tpt", "leb", "net")

    fun popular(b: RemoteBible) = popular.any { norm(b.abbr).startsWith(it) }

    private fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }

    /**
     * The account's own Bibles (its three picks on the free plan): [all] less the public-domain and Creative Commons
     * ones every account gets, many of them free to download here already. The popular ones first.
     */
    fun offer(all: List<RemoteBible>): List<RemoteBible> {
        val ours = BibleApp.bibles.catalog.flatMap { listOf(norm(it.abbr), norm(it.name)) }.toSet()
        return all.filterNot { it.open || norm(it.abbr) in ours || norm(it.name) in ours }.distinctBy { norm(it.name) }
            .sortedWith(compareBy({ b -> popular.indexOfFirst { norm(b.abbr).startsWith(it) }.let { i -> if (i < 0) 99 else i } }, { it.name }))
    }
}

/** "NIV", "NIV and CSB", "NIV, CSB and NKJV". */
private fun andList(names: List<String>): String = when {
    names.size < 2 -> names.joinToString("")
    names.size == 2 -> Words.of(R.string.online_list_two, names[0], names[1])
    else -> Words.of(R.string.online_list_last, names.dropLast(1).joinToString(", "), names.last())
}

/** A code box as Settings' text fields: a rounded outline, the hint in grey, ready to type in ([ready], when it's empty). */
@Composable
internal fun CodeField(value: String, onValueChange: (String) -> Unit, hint: String, ready: Boolean = true, capitals: KeyboardCapitalization = KeyboardCapitalization.None) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (ready && value.isEmpty()) focus.requestFocus() }
    Box(Modifier.fillMaxWidth().padding(start = Space.Margin, end = Space.Margin, top = 14.dp)
        .heightIn(min = 52.dp).border(2.25.dp, Color.Black, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart) {
        if (value.isEmpty()) TextMMD(hint, style = MaterialTheme.typography.bodyLarge, fontSize = 20.sp, color = Color(0xFF8A8A8A))
        BasicTextField(value, onValueChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 20.sp, color = Color.Black),
            cursorBrush = SolidColor(Color.Black),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, capitalization = capitals),
            modifier = Modifier.fillMaxWidth().focusRequester(focus))
    }
}

/**
 * The ESV, read online with the owner's own free code from Crossway. The code and Save sit at the top, above the
 * keyboard; the code is checked with Crossway before it's kept, and kept only on this phone.
 */
@Composable
fun EsvScreen(nav: Nav) {
    val installed by BibleApp.bibles.installed.collectAsState()
    val added = Online.ESV_ID in installed
    var code by remember { mutableStateOf(BibleApp.settings.esvCode) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    fun save() {
        if (busy || code.isBlank()) return
        focus.clearFocus()
        busy = true
        status = Words.of(R.string.online_esv_checking)
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Online.checkEsv(code) } }
                .onSuccess {
                    BibleApp.settings.esvCode = code
                    BibleApp.bibles.addOnline(Online.ESV)
                    status = Words.of(R.string.online_code_confirmed)
                    confirmed = true
                }
                .onFailure { status = it.message ?: Words.of(R.string.online_cannot_check_code) }
            busy = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header("ESV", onBack = { nav.back() }) { HeaderButton(Words.of(R.string.common_save), filled = true) { save() } }
            CodeField(code, { code = it; status = "" }, Words.of(R.string.online_esv_code_hint))
            StatusLine(status)
            PagedColumn(Modifier.fillMaxWidth().weight(1f)) {
                item { DashedNote(Words.of(R.string.online_esv_intro)) }
                item { Heading(Words.of(R.string.online_getting_a_code)) }
                item { Note(Words.of(R.string.online_esv_step_1)) }
                item { Note(Words.of(R.string.online_esv_step_2)) }
                item { Note(Words.of(R.string.online_esv_step_3)) }
                item { Note(Words.of(R.string.online_esv_step_4)) }
                item { InfoRow(Words.of(R.string.online_esv_kept_title), Words.of(R.string.online_esv_kept_text)) }
                item { InfoRow(Words.of(R.string.online_copyright), Online.ESV.copyright) }
                if (added) item { Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp)) { BigButton(Words.of(R.string.online_esv_remove)) { removing = true } } }
                // The code is kept but the ESV was taken off the list (from its details): one tap puts it back.
                else if (BibleApp.settings.esvCode.isNotBlank()) item { Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp)) {
                    BigButton(Words.of(R.string.online_esv_add), filled = true) { BibleApp.bibles.addOnline(Online.ESV); confirmed = true }
                } }
            }
        }
        if (confirmed) Sheet(Words.of(R.string.online_code_confirmed), Words.of(R.string.online_esv_added_text), onDismiss = { confirmed = false }) {
            BigButton(Words.of(R.string.online_esv_read), filled = true) {
                confirmed = false
                BibleApp.settings.update { it.copy(translation = Online.ESV_ID) }
                nav.read()
            }
            BigButton(Words.of(R.string.common_done)) { confirmed = false; nav.back() }
        }
        if (removing) Sheet(Words.of(R.string.online_esv_remove_question), Words.of(R.string.common_highlights_stay), onDismiss = { removing = false }) {
            BigButton(Words.of(R.string.common_remove)) {
                BibleApp.bibles.remove(Online.ESV_ID); BibleApp.settings.esvCode = ""
                if (BibleApp.settings.values.value.translation == Online.ESV_ID) BibleApp.settings.update { it.copy(translation = "engbsb") }
                removing = false; nav.back()
            }
            BigButton(Words.of(R.string.common_cancel), filled = true) { removing = false }
        }
    }
}

/**
 * The NIV, CSB, NKJV, NASB and others, read online through the American Bible Society's API.Bible with the owner's own
 * free code. Their free plan lets each account pick three. Nothing is reported about what's read.
 */
@Composable
fun ApiBibleScreen(nav: Nav) {
    val installed by BibleApp.bibles.installed.collectAsState()
    var code by remember { mutableStateOf(BibleApp.settings.apiCode) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<RemoteBible>?>(null) }
    /** After Save: the code worked, and these Bibles on the account aren't added yet. */
    var offer by remember { mutableStateOf<List<RemoteBible>?>(null) }
    /** After adding: what was added, to say so plainly. */
    var addedNow by remember { mutableStateOf<List<String>?>(null) }
    var adding by remember { mutableStateOf<String?>(null) }
    var firstAdded by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    fun look(c: String, saved: Boolean = true) {
        if (busy || c.isBlank()) return
        focus.clearFocus()
        busy = true
        status = Words.of(R.string.online_api_checking)
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { Online.apiBibles(c) } }
                .onSuccess { list ->
                    BibleApp.settings.apiCode = c
                    val all = ApiBibles.offer(list)
                    found = all
                    status = if (saved) Words.of(R.string.online_code_confirmed) else ""
                    if (saved) offer = all.filter { ApiBibles.popular(it) && "api-${it.id}" !in BibleApp.bibles.installed.value }
                }
                .onFailure { status = it.message ?: Words.of(R.string.online_cannot_check_code) }
            busy = false
        }
    }
    LaunchedEffect(Unit) { if (code.isNotBlank()) look(code, saved = false) }
    /** Adds [bibles] one after another, saying which is being added, then what was. */
    fun add(bibles: List<RemoteBible>) {
        if (busy || bibles.isEmpty()) return
        busy = true
        scope.launch {
            val done = ArrayList<String>()
            for ((i, b) in bibles.withIndex()) {
                val name = b.abbr.ifEmpty { b.name }
                adding = b.id
                status = if (bibles.size > 1) Words.of(R.string.online_adding_numbered, name, i + 1, bibles.size) else Words.of(R.string.online_adding_named, name)
                runCatching { withContext(Dispatchers.IO) { Online.apiTranslation(code, b) } }
                    .onSuccess { t -> BibleApp.bibles.addOnline(t); if (done.isEmpty()) firstAdded = t.id; done += t.abbr }
                    .onFailure { status = Words.of(R.string.online_cannot_add, name, it.message ?: ""); adding = null; busy = false; if (done.isNotEmpty()) addedNow = done; return@launch }
            }
            adding = null
            status = Words.many(R.plurals.online_names_added, done.size, andList(done))
            addedNow = done
            busy = false
        }
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        Header(Words.of(R.string.online_more_bibles), onBack = { nav.back() }) { HeaderButton(Words.of(R.string.common_save), filled = true) { look(code) } }
        CodeField(code, { code = it; status = "" }, Words.of(R.string.online_api_code_hint))
        StatusLine(status)
        PagedColumn(Modifier.fillMaxWidth().weight(1f)) {
            val list = found
            if (list == null) {
                item { DashedNote(Words.of(R.string.online_api_intro)) }
                // The steps follow API.Bible's own form, page by page, as it was on 2026-11-21 (its first two pages were
                // read; the pages after Create Account weren't, so step 5 only says what to leave empty).
                item { Heading(Words.of(R.string.online_getting_a_code)) }
                item { Note(Words.of(R.string.online_api_form_note)) }
                item { Note(Words.of(R.string.online_api_step_1)) }
                item { Note(Words.of(R.string.online_api_step_2)) }
                item { Note(Words.of(R.string.online_api_step_3)) }
                item { Note(Words.of(R.string.online_api_step_4)) }
                item { Note(Words.of(R.string.online_api_step_5)) }
                item { Note(Words.of(R.string.online_api_step_6)) }
                item { InfoRow(Words.of(R.string.online_api_free_plan_title), Words.of(R.string.online_api_free_plan_text)) }
                item { InfoRow(Words.of(R.string.online_api_offline_title), Words.of(R.string.online_api_offline_text)) }
                item { InfoRow(Words.of(R.string.online_api_privacy_title), Words.of(R.string.online_api_privacy_text)) }
            } else {
                val (yours, others) = list.partition(ApiBibles::popular)
                for ((key, title, group) in listOf(Triple("Your Bibles", R.string.online_your_bibles, yours), Triple("Others on your account", R.string.online_others_on_account, others))) {
                    if (group.isEmpty()) continue
                    item(key) { Heading(Words.of(title)) }
                    for (b in group) item(b.id) {
                        val on = "api-${b.id}" in installed
                        // Once added, a tap opens its details: that's where it's kept to read offline.
                        ListRow(b.name, subtitle = b.abbr, value = when { on -> Words.of(R.string.common_added); adding == b.id -> Words.of(R.string.online_adding); else -> Words.of(R.string.common_add) }, opens = on) {
                            if (on) nav.open(Screen.TranslationInfo("api-${b.id}")) else add(listOf(b))
                        }
                    }
                }
                if (list.isEmpty()) item { Note(Words.of(R.string.online_api_none_english)) }
            }
        }
    }
    offer?.let { o ->
        val names = andList(o.map { it.abbr.ifEmpty { it.name } })
        when {
            o.isEmpty() && found.isNullOrEmpty() -> Sheet(Words.of(R.string.online_code_confirmed), Words.of(R.string.online_api_no_bibles_yet), onDismiss = { offer = null }) {
                BigButton(Words.of(R.string.common_ok), filled = true) { offer = null }
            }
            o.isEmpty() -> Sheet(Words.of(R.string.online_code_confirmed), andList(found.orEmpty().filter(ApiBibles::popular).map { it.abbr.ifEmpty { it.name } })
                    .let { if (it.isEmpty()) Words.of(R.string.online_api_all_added) else Words.many(R.plurals.online_names_already_added, found.orEmpty().count(ApiBibles::popular), it) }, onDismiss = { offer = null }) {
                BigButton(Words.of(R.string.common_ok), filled = true) { offer = null }
            }
            else -> Sheet(Words.of(R.string.online_code_confirmed), Words.many(R.plurals.online_api_offer, o.size, names), onDismiss = { offer = null }) {
                BigButton(if (o.size == 1) Words.of(R.string.online_api_add_one, names) else Words.many(R.plurals.online_api_add_all, o.size, o.size), filled = true) { offer = null; add(o) }
                BigButton(Words.of(R.string.online_choose_myself)) { offer = null }
            }
        }
    }
    addedNow?.let { a ->
        Sheet(if (a.size == 1) Words.of(R.string.online_one_added_title, a[0]) else Words.many(R.plurals.online_bibles_added_title, a.size, a.size),
            Words.many(R.plurals.online_names_now_in_translations, a.size, andList(a)), onDismiss = { addedNow = null }) {
            BigButton(Words.of(R.string.online_read_named, a[0]), filled = true) {
                addedNow = null
                BibleApp.settings.update { it.copy(translation = firstAdded) }
                nav.read()
            }
            BigButton(Words.of(R.string.common_done)) { addedNow = null }
        }
    }
    }
}
