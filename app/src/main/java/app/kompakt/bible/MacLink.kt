package app.kompakt.bible

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import app.kompakt.bible.audio.Audio
import app.kompakt.bible.audio.Mp3
import app.kompakt.bible.data.Canon
import app.kompakt.bible.data.Plan
import app.kompakt.bible.data.PlanProgress
import app.kompakt.bible.data.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * The Kompakt Mac link (protocol 1, Clearcast's docs/kompakt-mac-link.md): Slow Pixels on the Mac reads what you're
 * listening to over the USB cable, plays it, and hands back where you got to. The phone stays the source of truth.
 *
 * Only the cable gets in: `adb shell` runs as the shell user (root on an emulator after `adb root`), and adb only
 * works once you've allowed USB debugging from that Mac. Every other caller is refused. Nothing here opens a screen
 * or starts the reading aloud.
 *
 * How the Bible fits it (AGENTS.md, "Mac link"):
 * - An item is a chapter read aloud, "JHN-3": always the BSB's recording by Bob Hays (public domain, with its verse
 *   times), even for someone reading the ESV, as Crossway doesn't allow its recording to be kept and the Mac keeps a
 *   copy. Its verses are its chapter marks.
 * - The app keeps no recordings: it streams them from openbible.com. So `audio/<id>/0` has the phone fetch the chapter
 *   whole into its cache (the newest few are kept) and hands that over; the Mac still gets it only from the phone.
 *   `playable` means there's a recording to fetch, which needs the phone online.
 * - The app keeps one place, not one per chapter: where reading left off (the reader follows the reading aloud), or
 *   the reading aloud itself while it's loaded, whichever is newer. That chapter has the place's time as `position`
 *   and its date as `lastPlayedAt`; every other chapter starts at 0. Nothing is ever marked heard: at a chapter's end
 *   the phone goes on to the next, so a `played` chapter from the Mac moves the place to the start of the next one.
 * - The Mac's place is taken only if it's newer than the phone's place (whatever chapter that's in), never while the
 *   phone is reading aloud. A paused reading moves to it, ready to go on; the reader goes there when next opened.
 */
class MacLink : ContentProvider() {

    override fun onCreate() = true

    private fun checkCaller() {
        val uid = Binder.getCallingUid()
        if (uid != SHELL_UID && uid != ROOT_UID) throw SecurityException("CompactBible's Mac link only answers the USB cable")
    }

    override fun getType(uri: Uri): String? {
        checkCaller()
        return when (uri.pathSegments.firstOrNull()) {
            "info", "library", "item" -> "application/json"
            "audio" -> "audio/mpeg"
            else -> null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        checkCaller()
        if (mode != "r") throw SecurityException("Read only")
        val parts = uri.pathSegments
        val id = parts.getOrNull(1)
        try {
            return when (parts.firstOrNull()) {
                "info" -> json(info())
                "library" -> json(library())
                "item" -> json(item(chapter(id) ?: throw FileNotFoundException("No chapter $id")))
                "audio" -> {
                    val c = chapter(id)?.takeIf { it.recorded } ?: throw FileNotFoundException("No recording of $id")
                    if (parts.size != 3 || parts[2] != "0") throw FileNotFoundException("A chapter has one track, 0")
                    ParcelFileDescriptor.open(recording(c), ParcelFileDescriptor.MODE_READ_ONLY)
                }
                else -> throw FileNotFoundException("Unknown: ${uri.path}")
            }
        } catch (e: FileNotFoundException) {
            throw e
        } catch (e: SecurityException) {
            throw e
        } catch (e: Exception) {
            throw FileNotFoundException(e.message ?: e.toString())
        }
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        checkCaller()
        val answer = runCatching {
            when (method) {
                "progress" -> progress(JSONObject(arg ?: "{}"))
                else -> JSONObject().put("ok", false).put("error", "unknown method")
            }
        }.getOrElse { JSONObject().put("ok", false).put("error", it.message ?: "failed") }
        return Bundle().apply { putString("json", answer.toString()) }
    }

    // region A chapter, and the phone's place

    /** A chapter read aloud: [book] is its USFM code ("JHN"), and its id goes in a path as it is ("JHN-3"). */
    private class Ch(val book: String, val chapter: Int) {
        val id get() = "$book-$chapter"
        val title get() = "${Canon.single(Canon.name(book), book)} $chapter"
        val recorded get() = Canon.order(book) < 66
    }

    private fun chapter(id: String?): Ch? {
        val m = id?.let { ID.matchEntire(it) } ?: return null
        val b = Canon.book(m.groupValues[1]) ?: return null
        val n = m.groupValues[2].toInt()
        return if (n in 1..b.chapters) Ch(b.code, n) else null
    }

    /** The phone's place: a chapter, the verse and the time in it (the BSB recording's clock), and when it was set. */
    private class Place(val ch: Ch, val verse: Int, val ms: Long, val at: Long, val playing: Boolean)

    /** What the app holds now, read on its main thread (where the player lives). */
    private class Now(val settings: Settings.Values, val audio: Audio.State?, val audioMs: Long, val heardAt: Long, val plans: List<PlanProgress>)

    private fun now(): Now {
        val a = BibleApp.audio
        val s = a.state.value.takeIf { it.active }
        return Now(BibleApp.settings.values.value, s, if (s != null && !s.esv) a.player.currentPosition else 0L, a.heardAt, BibleApp.plans.active.value)
    }

    /**
     * Read on the main thread, where the player is: that also waits for the app to have started, as the cable can ask
     * before the app's own start has finished. The verse times are read in first, away from it.
     */
    private fun snapshot(): Now {
        onMain { }
        BibleApp.audio.bsbTimes("GEN", 1)
        return onMain { now() }
    }

    private fun place(n: Now): Place {
        val s = n.settings
        val ch = Ch(s.book, s.chapter)
        val mac = macPlace()
        val reading = Place(ch, s.verse, mac?.takeIf { it.matches(s) }?.ms ?: verseMs(ch, s.verse), s.placeAt, false)
        val a = n.audio ?: return reading
        val at = if (a.playing) System.currentTimeMillis() else n.heardAt
        if (!a.playing && at < reading.at) return reading
        val heard = Ch(a.book, a.chapter)
        return Place(heard, maxOf(1, a.verse), if (a.esv) verseMs(heard, a.verse) else n.audioMs, at, a.playing)
    }

    private fun times(c: Ch) = BibleApp.audio.bsbTimes(c.book, c.chapter).orEmpty()

    /** Where [verse] starts on the BSB recording; the start of the recording for the first verse. */
    private fun verseMs(c: Ch, verse: Int): Long = if (verse <= 1) 0 else times(c).firstOrNull { it.first >= verse }?.second ?: 0

    /** The verse being read at [ms], as the phone's player counts it. */
    private fun verseAt(c: Ch, ms: Long): Int = maxOf(1, times(c).lastOrNull { it.second <= ms + 150 }?.first ?: 1)

    /** The chapters after [c], across books, as the reading goes on. */
    private fun following(c: Ch, count: Int): List<Ch> {
        val out = mutableListOf<Ch>()
        var b = Canon.book(c.book) ?: return out
        var n = c.chapter
        while (out.size < count) {
            if (n < b.chapters) n++
            else {
                val i = Canon.order(b.code)
                if (i >= 65) break
                b = Canon.books[i + 1]
                n = 1
            }
            out += Ch(b.code, n)
        }
        return out
    }

    /** The Mac's exact place, kept beside the reading place (which keeps only a verse) for as long as that's unchanged. */
    private class MacPlace(val book: String, val chapter: Int, val verse: Int, val ms: Long, val at: Long) {
        fun matches(s: Settings.Values) = s.book == book && s.chapter == chapter && s.verse == verse && s.placeAt == at
    }

    private val prefs get() = context!!.getSharedPreferences("maclink", Context.MODE_PRIVATE)

    private fun macPlace(): MacPlace? = prefs.let { p ->
        MacPlace(p.getString("book", null) ?: return null, p.getInt("chapter", 0), p.getInt("verse", 0), p.getLong("ms", 0), p.getLong("at", 0))
    }

    // endregion

    // region Answers

    private fun info() = JSONObject().put("protocol", PROTOCOL).put("app", "CompactBible").put("package", context!!.packageName)
        .put("version", runCatching { context!!.packageManager.getPackageInfo(context!!.packageName, 0).versionName }.getOrNull() ?: "")
        .put("kind", "bible")

    private fun library(): JSONObject {
        val n = snapshot()
        val place = place(n)
        val groups = JSONArray()
        val items = JSONObject()
        val shown = HashSet<String>()
        fun group(title: String, chapters: List<Ch>) {
            val list = chapters.filter { shown.add(it.id) }
            if (list.isEmpty()) return
            groups.put(JSONObject().put("title", title).put("items", JSONArray(list.map { it.id })))
            for (c in list) items.put(c.id, summary(c, place))
        }
        group("Where you left off", listOf(place.ch))
        group("Next chapters", following(place.ch, NEXT))
        // The next day of each plan being followed, as Home offers it.
        for (p in n.plans) {
            val plan = Plan.byId(p.id) ?: continue
            val day = p.next(plan) ?: continue
            group("${plan.name}, day $day", plan.day(day).flatMap { r -> (r.from..r.to).map { Ch(r.book, it) } })
        }
        return JSONObject().put("updatedAt", System.currentTimeMillis()).put("groups", groups).put("items", items)
    }

    private fun summary(c: Ch, place: Place) = JSONObject().apply {
        val here = place.ch.id == c.id
        put("title", c.title)
        put("subtitle", READER)
        durationOf(c)?.let { put("duration", it) }
        put("position", if (here) place.ms / 1000.0 else 0.0)
        put("played", false)
        if (here && place.at > 0) put("lastPlayedAt", place.at)
        put("playable", c.recorded)
    }

    private fun item(c: Ch): JSONObject {
        val n = snapshot()
        val tracks = JSONArray()
        if (c.recorded) tracks.put(JSONObject().put("path", "audio/${c.id}/0").put("type", "audio/mpeg").apply { durationOf(c)?.let { put("duration", it) } })
        return summary(c, place(n)).apply {
            put("id", c.id)
            put("tracks", tracks)
            put("speed", Math.round(n.settings.audioSpeed * 100) / 100.0)
            // The verses, as the phone's Listen steps through them.
            put("chapters", JSONArray(times(c).map { (v, ms) -> JSONObject().put("title", "Verse $v").put("start", ms / 1000.0) }))
            put("skips", JSONArray())
            put("mutes", JSONArray())
        }
    }

    /**
     * Where the Mac got to. The phone takes it only if it's newer than the phone's own place, and never while the phone
     * is reading aloud. `played` moves the place on to the next chapter's start, as the phone does at a chapter's end.
     */
    private fun progress(o: JSONObject): JSONObject {
        val c = chapter(o.optString("id")) ?: return JSONObject().put("ok", false).put("error", "unknown id")
        val at = o.optLong("at", 0L)
        val played = o.optBoolean("played", false)
        val position = o.optDouble("position", 0.0).let { if (it.isNaN() || it < 0) 0.0 else it }
        val ms = (position * 1000).toLong()
        snapshot()
        val next = if (played) following(c, 1).firstOrNull() else null
        val to = next ?: c
        val verse = when {
            next != null -> 1
            played -> times(c).lastOrNull()?.first ?: 1
            else -> verseAt(c, ms)
        }
        val toMs = if (next != null) 0L else ms
        return onMain {
            val place = place(now())
            val here = place.ch.id == c.id
            fun refused(error: String) = JSONObject().put("ok", false).put("error", error)
                .put("position", if (here) place.ms / 1000.0 else 0.0).put("played", false)
                .apply { if (here && place.at > 0) put("lastPlayedAt", place.at) }
            when {
                place.playing && here -> refused("playing")
                place.playing || at <= place.at -> refused("older")
                else -> {
                    BibleApp.settings.update { it.copy(book = to.book, chapter = to.chapter, verse = verse, placeAt = at) }
                    prefs.edit().putString("book", to.book).putInt("chapter", to.chapter).putInt("verse", verse)
                        .putLong("ms", toMs).putLong("at", at).apply()
                    BibleApp.audio.cue(to.book, to.chapter, verse, toMs, at)
                    moves.value++
                    JSONObject().put("ok", true).put("position", position).put("played", played).put("lastPlayedAt", at)
                }
            }
        }
    }

    // endregion

    // region The recordings

    /**
     * The chapter's recording on the phone: fetched from openbible.com first, whole, if it isn't here. The newest few
     * are kept in the cache, so a second read is instant.
     */
    private fun recording(c: Ch): File {
        val dir = File(context!!.cacheDir, "maclink/audio").apply { mkdirs() }
        val f = File(dir, "${c.id}.mp3")
        synchronized(locks.getOrPut(c.id) { Any() }) {
            if (!f.exists()) fetch(Audio.url(c.book, c.chapter), f, c)
        }
        f.setLastModified(System.currentTimeMillis())
        val now = System.currentTimeMillis()
        dir.listFiles()?.let { all ->
            all.filter { it.name.endsWith(".part") && now - it.lastModified() > 10 * 60_000 }.forEach { it.delete() }
            all.filter { it.name.endsWith(".mp3") && it != f }.sortedByDescending { it.lastModified() }.drop(KEEP - 1).forEach { it.delete() }
        }
        return f
    }

    private fun fetch(url: String, to: File, c: Ch) {
        val part = File(to.path + ".part")
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", "CompactBible")
            // As it is, so its length is known and checked.
            conn.setRequestProperty("Accept-Encoding", "identity")
            val status = conn.responseCode
            if (status !in 200..299) throw FileNotFoundException("openbible.com answered $status for ${c.title}")
            val size = conn.contentLengthLong
            if (size > MOST) throw FileNotFoundException("${c.title} is too long")
            val got = conn.inputStream.use { input -> part.outputStream().use { input.copyTo(it, 64 * 1024) } }
            if (size > 0 && got != size) throw FileNotFoundException("${c.title} came cut short ($got of $size bytes)")
            val start = part.inputStream().use { s -> ByteArray(3).also { s.read(it) } }
            val mp3 = (start[0] == 'I'.code.toByte() && start[1] == 'D'.code.toByte() && start[2] == '3'.code.toByte()) ||
                (start[0].toInt() and 0xFF == 0xFF && start[1].toInt() and 0xE0 == 0xE0)
            if (!mp3) throw FileNotFoundException("openbible.com didn't send a recording of ${c.title}")
            if (!part.renameTo(to)) throw FileNotFoundException("Couldn't keep ${c.title}")
        } catch (e: FileNotFoundException) {
            part.delete()
            throw e
        } catch (e: java.net.UnknownHostException) {
            part.delete()
            throw FileNotFoundException("The phone has no internet, so it can't get ${c.title} from openbible.com")
        } catch (e: IOException) {
            part.delete()
            throw FileNotFoundException("Couldn't get ${c.title} from openbible.com (${e.message})")
        } finally {
            conn.disconnect()
        }
    }

    /** A fetched recording's length in seconds, counted once; unknown until the phone has it. */
    private fun durationOf(c: Ch): Double? {
        durations[c.id]?.let { return it }
        val f = File(context!!.cacheDir, "maclink/audio/${c.id}.mp3").takeIf { it.exists() } ?: return null
        val s = runCatching { Mp3.seconds(f) }.getOrNull() ?: return null
        return (Math.round(s * 1000) / 1000.0).also { durations[c.id] = it }
    }

    // endregion

    /** An answer as a file to read: written to the cache, opened, and removed (the open file stays readable). */
    private fun json(o: JSONObject): ParcelFileDescriptor {
        val dir = File(context!!.cacheDir, "maclink").apply { mkdirs() }
        val f = File.createTempFile("answer", ".json", dir)
        f.writeText(o.toString())
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY).also { f.delete() }
    }

    /** Runs [block] on the main thread and waits for it, a few seconds at most. */
    private fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val task = FutureTask(block)
        Handler(Looper.getMainLooper()).post(task)
        return try {
            task.get(5, TimeUnit.SECONDS)
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        } catch (e: TimeoutException) {
            task.cancel(false)
            throw IllegalStateException("The app is busy. Try again.")
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        checkCaller(); return null
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? { checkCaller(); return null }
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int { checkCaller(); return 0 }
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int { checkCaller(); return 0 }

    companion object {
        const val PROTOCOL = 1
        private const val SHELL_UID = 2000
        private const val ROOT_UID = 0
        private val ID = Regex("""^([1-3A-Z][A-Z0-9]{2})-(\d{1,3})$""")
        private const val READER = "Berean Standard Bible, read by Bob Hays"
        /** The chapters listed after the place. */
        private const val NEXT = 5
        /** The recordings kept on the phone for the Mac: Psalm 119, the longest, is about 15 MB. */
        private const val KEEP = 6
        private const val MOST = 40L * 1024 * 1024
        private val locks = ConcurrentHashMap<String, Any>()
        private val durations = ConcurrentHashMap<String, Double>()

        /**
         * Counts the places taken from the Mac, so the reader can go to the latest when the phone is next picked up.
         * Changed on the main thread.
         */
        val moves = MutableStateFlow(0)
    }
}
