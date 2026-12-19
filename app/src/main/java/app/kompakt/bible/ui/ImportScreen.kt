package app.kompakt.bible.ui

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.data.Import
import app.kompakt.bible.data.Translation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** The phone's own SQLite, for the Bibles that are database files (MyBible, MySword, e-Sword). Opened to read only. */
internal class SqliteTables(file: File) : Import.Tables {
    private val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)

    override fun names(): Set<String> = buildSet {
        db.rawQuery("SELECT name FROM sqlite_master WHERE type IN ('table', 'view')", null).use { c -> while (c.moveToNext()) add(c.getString(0)) }
    }

    override fun rows(sql: String, each: (List<String?>) -> Unit) {
        db.rawQuery(sql, null).use { c ->
            val n = c.columnCount
            while (c.moveToNext()) each(List(n) { i -> if (c.isNull(i)) null else c.getString(i) })
        }
    }

    override fun close() = db.close()
}

/** The biggest file that's read: Bibles are 2 to 40 MB, and anything far past that isn't one. */
private const val MOST_BYTES = 300L * 1024 * 1024

/**
 * Copies the chosen file into the app's own cache (a database can only be opened from a real file), reads it as a
 * Bible, and takes the copy away again whatever happened.
 */
private suspend fun bringIn(context: Context, uri: Uri): Translation {
    val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()
    val copy = File(context.cacheDir, "import.tmp")
    try {
        (context.contentResolver.openInputStream(uri) ?: throw IOException(Words.of(R.string.import_couldnt_open_file))).use { input ->
            copy.outputStream().use { out ->
                val buf = ByteArray(256 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MOST_BYTES) throw IOException(Words.of(R.string.import_too_big))
                    out.write(buf, 0, n)
                }
            }
        }
        return BibleApp.bibles.importFile(copy, name) { f -> runCatching { SqliteTables(f) }.getOrNull() }
    } finally {
        for (f in context.cacheDir.listFiles { f -> f.name.startsWith("import.tmp") } ?: emptyArray()) f.delete()
    }
}

/**
 * A Bible the reader has as a file, brought in to read like any other: chosen with the phone's own file chooser, and
 * kept only on the phone. What it reads, what it can't (ebooks), and how to get a file onto the phone are said here.
 */
@Composable
fun ImportScreen(nav: Nav) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val own by BibleApp.bibles.own.collectAsState()
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var added by remember { mutableStateOf<Translation?>(null) }
    var problem by remember { mutableStateOf("") }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null || busy) return@rememberLauncherForActivityResult
        busy = true
        status = Words.of(R.string.import_reading_file)
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { bringIn(context, uri) } }
                .onSuccess { added = it }
                .onFailure { problem = it.message ?: Words.of(R.string.import_couldnt_read) }
            status = ""
            busy = false
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Header(Words.of(R.string.import_your_own_bible), onBack = { nav.back() })
            StatusLine(status)
            PagedColumn(Modifier.fillMaxWidth().weight(1f)) {
                item("note") { DashedNote(Words.of(R.string.import_optional_note)) }
                item("choose") {
                    Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 16.dp)) {
                        BigButton(Words.of(R.string.import_choose_file), filled = true, enabled = !busy) {
                            runCatching { choose.launch(arrayOf("*/*")) }.onFailure { problem = Words.of(R.string.import_no_file_chooser) }
                        }
                    }
                }
                if (own.isNotEmpty()) {
                    item("own-h") { Heading(Words.of(R.string.import_brought_in)) }
                    for (t in own) item("own-${t.id}") {
                        ListRow(t.name, subtitle = "${t.abbr} · ${t.contents}", opens = true) { nav.open(Screen.TranslationInfo(t.id)) }
                    }
                }
                item("kinds-h") { Heading(Words.of(R.string.import_files_it_reads)) }
                item("kinds") { Note(Words.of(R.string.import_kinds_note)) }
                item("ebooks") { Note(Words.of(R.string.import_not_ebooks_note)) }
                item("how-h") { Heading(Words.of(R.string.import_getting_file_heading)) }
                item("how") { Note(Words.of(R.string.import_getting_file_note)) }
                item("yours") { InfoRow(Words.of(R.string.import_yours_to_add), Words.of(R.string.import_yours_to_add_note)) }
            }
        }
        added?.let { t ->
            Sheet(Words.of(R.string.import_added_title, t.abbr), Words.of(R.string.import_added_message, t.name, t.contents), onDismiss = { added = null }) {
                BigButton(Words.of(R.string.import_read_it), filled = true) {
                    added = null
                    BibleApp.settings.update { it.copy(translation = t.id) }
                    nav.read()
                }
                BigButton(Words.of(R.string.common_done)) { added = null }
            }
        }
        if (problem.isNotEmpty()) Sheet(Words.of(R.string.import_couldnt_add_title), problem, onDismiss = { problem = "" }) {
            BigButton(Words.of(R.string.common_ok), filled = true) { problem = "" }
        }
    }
}

/** The name and short name of a Bible brought in from a file: it comes named after the file, which is rarely what it's called. */
@Composable
fun NameBibleScreen(nav: Nav, id: String) {
    val t = remember(id) { BibleApp.bibles.translation(id) } ?: return Page(Words.of(R.string.import_name), nav) {}
    var name by remember { mutableStateOf(t.name) }
    var short by remember { mutableStateOf(t.abbr) }
    Column(Modifier.fillMaxSize()) {
        Header(Words.of(R.string.import_name), onBack = { nav.back() }) {
            HeaderButton(Words.of(R.string.common_save), filled = true) { BibleApp.bibles.renameOwn(id, name, short); nav.back() }
        }
        Heading(Words.of(R.string.import_name))
        CodeField(name, { name = it.take(60) }, Words.of(R.string.import_name_hint), ready = false, capitals = androidx.compose.ui.text.input.KeyboardCapitalization.Words)
        Heading(Words.of(R.string.import_short_name))
        CodeField(short, { short = it.take(6) }, Words.of(R.string.import_short_name_hint), ready = false, capitals = androidx.compose.ui.text.input.KeyboardCapitalization.Characters)
        Note(Words.of(R.string.import_short_name_note))
    }
}
