package app.kompakt.bible.data

import app.kompakt.bible.R
import app.kompakt.bible.Words
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Reads a file the app ships with, by its path in assets. */
typealias Assets = (String) -> ByteArray

/** A translation the app can offer (assets/catalog.json, built by scripts/prepare_assets.py). */
@Serializable
data class Translation(
    val id: String, val abbr: String, val name: String, val language: String, val license: String,
    val ot: Int = 0, val nt: Int = 0, val dc: Int = 0, val bundled: Boolean = false,
    val native: String? = null, val rtl: Boolean = false,
    /** Its language's three-letter code (ISO 639-3), as eBible.org gives it. */
    val code: String = "",
    /** The short credit shown after each chapter, where its publisher asks for one ("(NET) · netbible.org"). */
    val credit: String? = null,
    /** Read over the internet from this service, not kept on the phone. */
    val online: Service? = null,
    /** It comes in the app too, but goes on the phone only when the reader asks for it (eBible.org hasn't got it). */
    val packed: Boolean = false,
) {
    /** "Whole Bible", "New Testament", "Old Testament and 14 more"… */
    val contents: String get() = when {
        ot >= 39 && nt >= 27 && dc > 0 -> Words.of(R.string.bibles_contents_whole_with_apocrypha)
        ot >= 39 && nt >= 27 -> Words.of(R.string.bibles_contents_whole)
        ot == 0 && nt >= 27 -> Words.of(R.string.bibles_contents_new_testament)
        nt == 0 && ot > 0 -> if (dc > 0) Words.of(R.string.bibles_contents_old_testament_septuagint) else Words.of(R.string.bibles_contents_old_testament)
        nt >= 27 -> Words.of(R.string.bibles_contents_new_and_parts_of_old)
        else -> Words.of(R.string.bibles_contents_parts)
    }
}

/** A book as listed in a translation: its code, its name there, how many chapters. */
data class BookInfo(val code: String, val name: String, val longName: String, val chapters: Int, val file: String) {
    val testament get() = Canon.book(code)?.testament ?: Canon.Testament.Deutero
}

/**
 * The translations ready to read. Each one on the phone lives in [root]/<id>/ as its USFM books, an index of them, and
 * a plain list of every verse for search. The three in assets are put in place on first launch; the rest come from
 * eBible.org when asked for. The popular ones whose publishers don't let them be shared whole (ESV, NIV, CSB…) can be
 * added to read online if the owner wants: they're listed in [onlineDir]/list.json, with what each may keep beside it.
 */
class Bibles(
    private val root: File, private val onlineDir: File, private val assets: Assets,
    private val esvCode: () -> String = { "" }, private val apiCode: () -> String = { "" },
) {
    init {
        root.mkdirs()
        JesusWords.assets = assets
        Topics.assets = assets
    }
    private val json = Json { ignoreUnknownKeys = true }

    val catalog: List<Translation> = runCatching {
        json.decodeFromString<List<Translation>>(assets("catalog.json").toString(Charsets.UTF_8))
    }.getOrElse { emptyList() }

    private val onlineList = OnlineList(File(onlineDir, "list.json"))

    /** A Bible brought in from the reader's own file: what to call it, and the file it came from. */
    @Serializable
    private data class Own(val name: String, val abbr: String, val file: String = "")

    private fun readOwn(): List<Translation> = root.listFiles()?.filter { it.name.startsWith(OWN) && File(it, INDEX).exists() }?.mapNotNull { dir ->
        val own = runCatching { json.decodeFromString(Own.serializer(), File(dir, "own.json").readText()) }.getOrNull() ?: return@mapNotNull null
        val codes = runCatching { File(dir, INDEX).readLines().map { it.substringBefore('\t') } }.getOrDefault(emptyList())
        fun count(t: Canon.Testament) = codes.count { Canon.book(it)?.testament == t }
        Translation(dir.name, own.abbr, own.name, Words.of(R.string.bibles_own_file),
            if (own.file.isNotEmpty()) Words.of(R.string.bibles_own_file_named, own.file) else Words.of(R.string.bibles_own_file),
            count(Canon.Testament.Old), count(Canon.Testament.New), count(Canon.Testament.Deutero))
    }?.sortedBy { it.name.lowercase() } ?: emptyList()

    /** Each catalogue language's code, by the English name the catalogue lists it under. */
    private val languageCodes by lazy { catalog.filter { it.code.isNotEmpty() }.associate { it.language to it.code } }
    /** Two-letter codes by their three-letter ones ("pol" to "pl"): Android names languages by the two-letter kind. */
    private val shortCodes by lazy {
        java.util.Locale.getISOLanguages().associateBy { runCatching { java.util.Locale(it).isO3Language }.getOrDefault("") } +
            // eBible.org's codes for the standard form of a language that Android names by the language as a whole.
            mapOf("arb" to "ar", "pes" to "fa")
    }

    /**
     * [language], one of the catalogue's languages in English ("Polish"), named in the phone's language where Android
     * has a name for it ("Polnisch" on a German phone); else, and always in English, as the catalogue has it.
     */
    fun languageName(language: String): String {
        val locale = app.kompakt.bible.Words.resources?.configuration?.locales?.get(0) ?: java.util.Locale.getDefault()
        if (locale.language == "en") return language
        val code = languageCodes[language] ?: return language
        val shown = runCatching { java.util.Locale(shortCodes[code] ?: code).getDisplayLanguage(locale) }.getOrDefault("")
        return if (shown.isBlank() || shown.equals(code, ignoreCase = true) || shown.equals(shortCodes[code], ignoreCase = true)) language
            else shown.replaceFirstChar { it.titlecase(locale) }
    }

    /** The Bibles brought in from the reader's own files. */
    val own = MutableStateFlow(readOwn())

    /** Reads them afresh: "Your own file" among their details is in the phone's language, which may have changed. */
    fun rereadOwn() { own.value = readOwn() }
    /** The translations added to read online. */
    val online get() = onlineList.all

    fun translation(id: String): Translation? = catalog.firstOrNull { it.id == id } ?: own.value.firstOrNull { it.id == id } ?: onlineList.all.value.firstOrNull { it.id == id }?.let { t ->
        val ot = t.books.count { Canon.book(it.code)?.testament == Canon.Testament.Old }.let { if (t.books.isEmpty()) 39 else it }
        val nt = t.books.count { Canon.book(it.code)?.testament == Canon.Testament.New }.let { if (t.books.isEmpty()) 27 else it }
        Translation(t.id, t.abbr, t.name, "English", t.copyright, ot, nt, credit = Online.credit(t), online = t.service)
    }

    /** Ids ready to read: those on the phone, then those added online. */
    val installed = MutableStateFlow(scan())
    /** Id → what's happening to it now ("Downloading 40%"). */
    val busy = MutableStateFlow<Map<String, String>>(emptyMap())

    private fun local() = root.listFiles()?.filter { File(it, INDEX).exists() }?.map { it.name }?.toSet() ?: emptySet()
    private fun scan() = local() + onlineList.all.value.map { it.id }

    private val lock = Mutex()
    private val open = mutableMapOf<String, Bible>()

    fun bible(id: String): Bible? {
        if (id !in installed.value) return null
        return synchronized(open) {
            open.getOrPut(id) {
                val t = onlineList.all.value.firstOrNull { it.id == id }
                if (t == null) LocalBible(id, File(root, id), if (translation(id)?.code == "heb") Canon.HEBREW_NAMES else null)
                else OnlineBible(t, Online.source(t, esvCode, apiCode), Online.keep(t, onlineDir))
            }
        }
    }

    /** Adds [t] to read online (or puts its newer details in place). */
    fun addOnline(t: OnlineTranslation) {
        synchronized(open) { open.remove(t.id) }
        onlineList.put(t)
        installed.value = scan()
    }

    private fun status(id: String, s: String?) {
        busy.update { if (s == null) it - id else it + (id to s) }
    }

    /** Puts [id] on the phone: from the app itself when it comes in it, else from eBible.org. */
    suspend fun install(id: String) = lock.withLock {
        if (id in installed.value) return@withLock
        withContext(Dispatchers.IO) {
            val t = translation(id)
            val tmp = File(root, ".$id").apply { deleteRecursively(); mkdirs() }
            try {
                if (t?.bundled == true || t?.packed == true) {
                    status(id, Words.of(R.string.bibles_preparing))
                    unpackBundled(id, tmp)
                } else {
                    status(id, Words.of(R.string.bibles_downloading))
                    val zip = File(root, ".$id.zip")
                    download("https://ebible.org/Scriptures/${id}_usfm.zip", zip) { pct -> status(id, "$pct%") }
                    status(id, Words.of(R.string.bibles_preparing))
                    zip.inputStream().use { unzip(it, tmp, notes = id != NET) }
                    zip.delete()
                }
                index(tmp)
                val dir = File(root, id)
                dir.deleteRecursively()
                if (!tmp.renameTo(dir)) throw IOException(Words.of(R.string.bibles_couldnt_save))
                installed.value = scan()
            } catch (e: Exception) {
                tmp.deleteRecursively()
                File(root, ".$id.zip").delete()
                throw if (e is IOException) e else IOException(e.message ?: Words.of(R.string.bibles_couldnt_add))
            } finally {
                status(id, null)
            }
        }
    }

    /** Id → how its keeping for offline is going, while it's being fetched or after a problem stopped it. */
    val keeping = MutableStateFlow<Map<String, Keeping>>(emptyMap())
    private val keepJobs = HashMap<String, kotlinx.coroutines.Job>()

    /** How much of [id] is kept to read offline, counted on the phone; null when it isn't one that can be. */
    fun kept(id: String): Keeping? {
        keeping.value[id]?.let { return it }
        // Only one read online can be: the ones on the phone aren't opened just to be asked.
        if (onlineList.all.value.none { it.id == id }) return null
        return (bible(id) as? OnlineBible)?.takeIf { it.canKeep }?.keeping()
    }

    /**
     * Fetches what [want] covers of [id] to the phone, in [scope], so it reads with no connection: [keeping] says how
     * far it's got, every twenty chapters (each change is a redraw on E Ink), and why it stopped if it did. What was
     * fetched stays, and asking again carries on. [onlyIfDue] is the quiet look when the app opens: see
     * [OnlineBible.keepOffline].
     */
    fun keepOffline(scope: kotlinx.coroutines.CoroutineScope, id: String, want: Kept, onlyIfDue: Boolean = false) {
        val b = bible(id) as? OnlineBible ?: return
        if (!b.canKeep) return
        synchronized(keepJobs) {
            keepJobs.remove(id)?.cancel()
            keepJobs[id] = scope.launch {
                try {
                    if (!onlyIfDue) keeping.update { it + (id to b.keeping().let { k -> Keeping(want, if (k.want == want) k.have else 0, b.chapters(want).size, running = true) }) }
                    b.keepOffline(want, onlyIfDue) { have, total ->
                        if (have % 20 == 0 || have == total || keeping.value[id]?.running != true) keeping.update { it + (id to Keeping(want, have, total, running = true)) }
                    }
                    keeping.update { it - id }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    keeping.update { it - id }
                    throw e
                } catch (e: Exception) {
                    // Quietly, a missing connection isn't worth a word: it's looked after again next time.
                    if (onlyIfDue) keeping.update { it - id }
                    else keeping.update { it + (id to b.keeping().copy(want = want, problem = e.message ?: Words.of(R.string.bibles_couldnt_fetch))) }
                }
            }
        }
    }

    /** Stops fetching; what's on the phone stays. */
    fun stopKeeping(id: String) {
        synchronized(keepJobs) { keepJobs.remove(id)?.cancel() }
        keeping.update { it - id }
    }

    /** Back to reading [id] online only. */
    fun dropKept(id: String) {
        stopKeeping(id)
        (bible(id) as? OnlineBible)?.dropKept()
    }

    /** Looks after everything kept offline, unasked: a check with the service where one is due, and any chapters missing. */
    fun tendKept(scope: kotlinx.coroutines.CoroutineScope) {
        for (t in onlineList.all.value) {
            val want = (bible(t.id) as? OnlineBible)?.takeIf { it.canKeep }?.keeping()?.want ?: continue
            if (want != Kept.None && synchronized(keepJobs) { keepJobs[t.id]?.isActive != true }) keepOffline(scope, t.id, want, onlyIfDue = true)
        }
    }

    /**
     * Brings in the Bible in [file] (see [Import] for the kinds it reads), called [fileName] where it came from, and
     * leaves it ready to read like any other on the phone. One brought in before under the same name is replaced.
     * [database] opens a database file. Throws [Import.Unreadable] in plain words when it can't.
     */
    suspend fun importFile(file: File, fileName: String, database: (File) -> Import.Tables?): Translation = lock.withLock {
        withContext(Dispatchers.IO) {
            val draft = Import.read(file, fileName, database) { kjvVerses() }
            val slug = draft.name.lowercase().filter { it.isLetterOrDigit() }.take(24).ifEmpty { "bible" }
            val id = OWN + slug
            val tmp = File(root, ".$id").apply { deleteRecursively(); mkdirs() }
            try {
                draft.books.forEachIndexed { i, (code, usfm) -> File(tmp, "%02d-%s.usfm".format(minOf(i + 1, 99), code)).writeText(usfm) }
                if (draft.about.isNotEmpty()) File(tmp, "copr.htm").writeText(draft.about.replace("&", "&amp;").replace("<", "&lt;"))
                File(tmp, "own.json").writeText(json.encodeToString(Own.serializer(), Own(draft.name, draft.abbr, fileName)))
                index(tmp)
                synchronized(open) { open.remove(id) }
                val dir = File(root, id)
                dir.deleteRecursively()
                if (!tmp.renameTo(dir)) throw IOException(Words.of(R.string.bibles_couldnt_save))
                own.value = readOwn()
                installed.value = scan()
                translation(id) ?: throw IOException(Words.of(R.string.bibles_couldnt_save))
            } catch (e: Exception) {
                tmp.deleteRecursively()
                throw if (e is IOException) e else IOException(e.message ?: Words.of(R.string.import_couldnt_read))
            }
        }
    }

    /** Gives a Bible brought in from a file the name and short name its reader wants for it. */
    fun renameOwn(id: String, name: String, abbr: String) {
        val file = File(File(root, id), "own.json")
        val was = runCatching { json.decodeFromString(Own.serializer(), file.readText()) }.getOrNull() ?: return
        val n = name.collapse().trim().take(60).ifEmpty { was.name }
        val a = abbr.collapse().trim().take(6).ifEmpty { was.abbr }
        runCatching { file.writeText(json.encodeToString(Own.serializer(), was.copy(name = n, abbr = a))) }
        own.value = readOwn()
    }

    /** The King James Version's chapters in Bible order, each with how many verses it has, if the KJV is on the phone. */
    private fun kjvVerses(): List<Triple<String, Int, Int>>? {
        val counts = LinkedHashMap<Pair<String, Int>, Int>()
        runCatching {
            File(File(root, KJV), VERSES).useLines { lines ->
                for (l in lines) {
                    val p = l.split('\t', limit = 4)
                    if (p.size == 4) (p[0] to (p[1].toIntOrNull() ?: continue)).let { k -> counts[k] = maxOf(counts[k] ?: 0, p[2].toIntOrNull() ?: 0) }
                }
            }
        }
        return counts.takeIf { it.size >= 1189 }?.map { (k, v) -> Triple(k.first, k.second, v) }?.sortedWith(compareBy({ Canon.order(it.first) }, { it.second }))
    }

    fun remove(id: String) {
        stopKeeping(id)
        val was = synchronized(open) { open.remove(id) }
        if (onlineList.all.value.any { it.id == id }) {
            (was as? OnlineBible)?.forget()
            File(onlineDir, id).deleteRecursively()
            onlineList.remove(id)
        } else File(root, id).deleteRecursively()
        if (id.startsWith(OWN)) own.value = readOwn()
        installed.value = scan()
    }

    /** The Bibles that come in the app are zips like eBible.org's in assets/bibles/<id>.zip, made by scripts/prepare_assets.py and hungarian.py. */
    private fun unpackBundled(id: String, dir: File) {
        java.io.ByteArrayInputStream(assets("bibles/$id.zip")).use { unzip(it, dir, notes = id != NET) }
    }

    /** The books from an eBible.org zip. [notes] false drops footnotes (the NET Bible is free without its notes). */
    private fun unzip(input: InputStream, dir: File, notes: Boolean = true) {
        ZipInputStream(input.buffered()).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val name = e.name.substringAfterLast('/')
                if (e.isDirectory || !(name.endsWith(".usfm", true) || name.endsWith(".sfm", true) || name == "copr.htm")) continue
                // Strong's numbers aren't shown, and they double a book's size.
                if (name == "copr.htm") File(dir, name).outputStream().use { z.copyTo(it) }
                else File(dir, name).writeText(withoutStrongs(z.readBytes().toString(Charsets.UTF_8))
                    .let { if (notes) it else withoutNotes(it) })
            }
        }
    }

    /** Reads every book once: the list of books, and every verse's words for search. */
    private fun index(dir: File) {
        val files = dir.listFiles { f -> f.name.endsWith("sfm", true) }?.sortedBy { it.name } ?: emptyList()
        val books = mutableListOf<BookInfo>()
        dir.resolve(VERSES).bufferedWriter().use { out ->
            for (f in files) {
                val b = runCatching { Usfm.parse(f.readText(), f.name.drop(3).take(3)) }.getOrNull() ?: continue
                if (b.chapters.isEmpty() || b.code in SKIP) continue
                books += BookInfo(b.code, b.name, b.longName, b.chapters.maxOf { it.number }, f.name)
                for (c in b.chapters) for ((v, t) in c.verses) out.append(b.code).append('\t').append(c.number.toString()).append('\t')
                    .append(v.toString()).append('\t').append(t.replace('\t', ' ').replace('\n', ' ')).append('\n')
            }
        }
        if (books.isEmpty()) throw IOException(Words.of(R.string.bibles_no_books_found))
        dir.resolve(INDEX).writeText(books.joinToString("\n") { "${it.code}\t${it.name}\t${it.longName}\t${it.chapters}\t${it.file}" })
    }

    private fun download(url: String, to: File, progress: (Int) -> Unit) {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 30_000
        c.readTimeout = 60_000
        try {
            if (c.responseCode !in 200..299) throw IOException(Words.of(R.string.bibles_ebible_answered, c.responseCode))
            val total = c.contentLengthLong
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                to.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        // Every tenth: the row's word changes only now and then.
                        if (total > 0) { val pct = (done * 100 / total).toInt() / 10 * 10; if (pct != shown) { shown = pct; progress(pct) } }
                    }
                }
            }
        } catch (e: java.net.UnknownHostException) {
            throw IOException(Words.of(R.string.common_no_internet))
        } catch (e: java.net.SocketTimeoutException) {
            throw IOException(Words.of(R.string.bibles_ebible_too_slow))
        } catch (e: java.net.SocketException) {
            throw IOException(Words.of(R.string.bibles_connection_dropped))
        } catch (e: java.net.ProtocolException) {
            throw IOException(Words.of(R.string.bibles_connection_dropped))
        } catch (e: javax.net.ssl.SSLException) {
            throw IOException(Words.of(R.string.bibles_connection_dropped))
        } finally { c.disconnect() }
    }

    companion object {
        const val INDEX = "books.tsv"
        const val VERSES = "verses.tsv"
        private val STRONGS = Regex("""\|[^\\|\n]*?(\\\+?w\*)""")
        /** [usfm] with every footnote (\\f … \\f*) taken out, read by hand rather than with a Regex. */
        fun withoutNotes(usfm: String): String {
            val sb = StringBuilder(usfm.length)
            var i = 0
            while (i < usfm.length) {
                val start = usfm.indexOf("\\f ", i)
                if (start < 0) { sb.append(usfm, i, usfm.length); break }
                val end = usfm.indexOf("\\f*", start)
                if (end < 0) { sb.append(usfm, i, usfm.length); break }
                sb.append(usfm, i, start)
                i = end + 3
            }
            return sb.toString()
        }
        private val NOT_WORDS = Regex("<head.*?</head>|<ul class=.tnav.*?</ul>|<script.*?</script>|<style.*?</style>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        private val TAG = Regex("<[^>]+>")

        /**
         * A translation's licence page (eBible.org's copr.htm) as plain words: without the page's head, its row of
         * links to other pages ("^ < >") and its markup.
         */
        fun plainPage(html: String): String = Html.decode(html.removePrefix("\uFEFF").replace(NOT_WORDS, " ").replace(TAG, " ")).collapse().trim()

        /** [usfm] without the Strong's numbers hung on its words: they aren't shown, and they double a book's size. */
        fun withoutStrongs(usfm: String): String = usfm.replace(STRONGS, "$1")
        const val NET = "engnet"
        const val KAROLI = "hunkar"
        const val KJV = "eng-kjv2006"
        /** How the folder of a Bible brought in from the reader's own file starts. */
        const val OWN = "own-"
        /** Front and back matter that isn't a book of the Bible. */
        private val SKIP = setOf("FRT", "BAK", "OTH", "INT", "CNC", "GLO", "TDX", "NDX", "XXA", "XXB", "XXC", "XXD", "XXE", "XXF", "XXG")
    }
}

/** One translation, open for reading and search: on the phone ([LocalBible]) or read online ([OnlineBible]). */
abstract class Bible(val id: String) {
    abstract val books: List<BookInfo>
    /** Read over the internet: [chapter] has only what's been kept, and [load] fetches the rest. */
    open val online: Boolean get() = false

    fun info(code: String) = books.firstOrNull { it.code == code }
    fun name(code: String) = info(code)?.name ?: Canon.name(code)

    /** The chapter, if it's at hand now. */
    abstract fun chapter(code: String, n: Int): Chapter?

    /** The chapter, fetching it if it has to (online), off the main thread. Null when the book or chapter isn't there. */
    open suspend fun load(code: String, n: Int): Chapter? = chapter(code, n)

    /** Gets a book ready ahead of time. */
    open fun prepare(code: String) {}

    /** How many verses the chapter has, as far as is known here. */
    open fun verseCount(code: String, n: Int): Int = chapter(code, n)?.lastVerse ?: 0

    /**
     * [ref], given in the English numbering (the verse of the day, a topic's passages, Daily Light), as this Bible
     * numbers it: a verse or two further on in a Psalm whose title it counts ([Canon.TITLED_PSALMS]), which shows in
     * how many verses the Psalm has here. The few other places the verses of the day need are put right too.
     */
    fun here(ref: Ref): Ref {
        if (ref.verse <= 0 || online) return ref
        fun further(n: Int) = if (ref.verse + n < 1) ref else ref.copy(verse = ref.verse + n, end = ref.end + n)
        val english = if (ref.book == "PSA") Canon.TITLED_PSALMS[ref.chapter] else null
        return when {
            english != null -> (if (ref.chapter in setOf(51, 52, 54, 60)) 2 else 1).let { titles -> if (verseCount(ref.book, ref.chapter) == english + titles) further(titles) else ref }
            // "The grace of the Lord Jesus Christ": verse 14 in English, 13 in many others.
            ref.book == "2CO" && ref.chapter == 13 && ref.verse >= 13 && verseCount(ref.book, 13) == 13 -> further(-1)
            id == Bibles.KAROLI -> further(Canon.KAROLI_FURTHER["${ref.book} ${ref.chapter}"] ?: 0)
            else -> ref
        }
    }

    /** The words of [ref]'s verses, joined. */
    fun text(ref: Ref): String {
        val c = chapter(ref.book, ref.chapter) ?: return ""
        return text(c, ref)
    }

    /** The chapter after (or before) this one, across books. */
    fun step(code: String, chapter: Int, forward: Boolean): Pair<String, Int>? {
        val i = books.indexOfFirst { it.code == code }
        if (i < 0) return books.firstOrNull()?.let { it.code to 1 }
        val b = books[i]
        return if (forward) when {
            chapter < b.chapters -> code to chapter + 1
            i + 1 < books.size -> books[i + 1].code to 1
            else -> null
        } else when {
            chapter > 1 -> code to chapter - 1
            i > 0 -> books[i - 1].code to books[i - 1].chapters
            else -> null
        }
    }

    /** A verse found; [from] names another translation when its words had to be shown instead. */
    class Hit(val ref: Ref, val text: String, val from: String? = null)

    /** Loads the verses for search ahead of time, so the first search is quick. */
    open fun warm() {}

    /**
     * Verses with every word of [query] (whole words or their beginnings: "forgiv" finds forgive and forgiveness), or
     * the exact phrase when it's in quotes. Books in Bible order. Online, the service's own search, which can throw.
     */
    abstract fun search(query: String, limit: Int = 500): Pair<List<Hit>, Int>

    /** A translation's licence page, in plain words. */
    abstract fun copyright(): String

    companion object {
        /** The words of [ref]'s verses in [c], joined. */
        fun text(c: Chapter, ref: Ref): String {
            if (ref.verse <= 0) return c.verses.values.joinToString(" ")
            return (ref.verse..maxOf(ref.verse, ref.end)).mapNotNull { c.verses[it] }.joinToString(" ")
        }

        /** [term] and the beginning its other forms share ("worri" for worry, "anxi" for anxiety), when that's long enough. */
        fun forms(term: String): List<String> {
            val stem = Topics.stem(term)
            return if (stem != term && stem.length >= 4) listOf(term, stem) else listOf(term)
        }

        /** Whether [term] begins a word of [text] (no Regex: on Android each match makes a native copy of the text). */
        fun wordStart(text: String, term: String): Boolean {
            var i = text.indexOf(term)
            while (i >= 0) {
                if (i == 0 || text[i - 1] == ' ') return true
                i = text.indexOf(term, i + 1)
            }
            return false
        }

        /** Lower case, no accents or punctuation, so "Lord’s" finds "lords" and "Éternel" finds "eternel". */
        fun fold(s: String): String {
            val n = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
            val sb = StringBuilder(n.length)
            for (ch in n) {
                when {
                    Character.getType(ch) == Character.NON_SPACING_MARK.toInt() -> Unit
                    ch == '’' || ch == '\'' -> Unit
                    Character.isLetterOrDigit(ch) -> sb.append(ch)
                    else -> if (sb.isNotEmpty() && sb.last() != ' ') sb.append(' ')
                }
            }
            return sb.toString().trim()
        }
    }
}

/** A translation on the phone, from its USFM books. */
class LocalBible(id: String, private val dir: File, names: Map<String, String>? = null) : Bible(id) {
    /** [names], when given, take the place of the book names the Bible's own files have (see [Canon.HEBREW_NAMES]). */
    override val books: List<BookInfo> = runCatching {
        File(dir, Bibles.INDEX).readLines().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 5) null else {
                val name = names?.get(p[0])
                BookInfo(p[0], name ?: p[1], if (name != null && p[2] == p[1]) name else p[2], p[3].toIntOrNull() ?: 0, p[4])
            }
        }.sortedBy { Canon.order(it.code).let { o -> if (o == 999) 500 + it.file.take(2).toIntOrNull().let { n -> n ?: 0 } else o } }
    }.getOrElse { emptyList() }

    // The last few books read, parsed (Psalms takes about a tenth of a second).
    private val cache = object : LinkedHashMap<String, BookText>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BookText>?) = size > 4
    }

    fun book(code: String): BookText? {
        synchronized(cache) { cache[code]?.let { return it } }
        val info = info(code) ?: return null
        val b = runCatching { JesusWords.mark(Usfm.parse(File(dir, info.file).readText(), code)) }.getOrNull() ?: return null
        synchronized(cache) { cache[code] = b }
        return b
    }

    override fun chapter(code: String, n: Int): Chapter? = book(code)?.chapters?.firstOrNull { it.number == n }

    override fun prepare(code: String) { book(code) }

    private class Line(val ref: Ref, val text: String, val folded: String)
    @Volatile private var lines: List<Line>? = null

    private fun lines(): List<Line> = lines ?: synchronized(this) {
        lines ?: File(dir, Bibles.VERSES).useLines { seq ->
            seq.mapNotNull { l ->
                val p = l.split('\t', limit = 4)
                if (p.size < 4) null else Line(Ref(p[0], p[1].toInt(), p[2].toInt()), p[3], fold(p[3]))
            }.toList()
        }.also { lines = it }
    }

    override fun warm() { lines() }

    override fun search(query: String, limit: Int): Pair<List<Hit>, Int> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList<Hit>() to 0
        val phrase = q.length > 2 && q.startsWith('"') && q.endsWith('"')
        val terms = (if (phrase) listOf(fold(q.trim('"')).trim()) else fold(q).split(' ')).filter { it.isNotBlank() }
        if (terms.isEmpty()) return emptyList<Hit>() to 0
        // Each word in its other forms too: "worry" finds worried and worries, "anxiety" anxious.
        val forms = terms.map { if (phrase) listOf(it) else forms(it) }
        val out = mutableListOf<Hit>()
        var count = 0
        for (l in lines()) {
            if (forms.all { f -> f.any { wordStart(l.folded, it) } }) {
                count++
                if (out.size < limit) out += Hit(l.ref, l.text)
            }
        }
        return out to count
    }

    override fun copyright(): String = runCatching { Bibles.plainPage(File(dir, "copr.htm").readText()) }.getOrDefault("")
}
