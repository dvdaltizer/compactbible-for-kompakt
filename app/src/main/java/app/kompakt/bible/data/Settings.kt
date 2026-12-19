package app.kompakt.bible.data

import android.content.Context
import app.kompakt.bible.R
import app.kompakt.bible.Words
import kotlinx.coroutines.flow.MutableStateFlow

/** The reading fonts: Lato (Mudita's own) first. */
enum class ReadingFont(val label: String) { Lato("Lato"), Literata("Literata"), Atkinson("Atkinson Hyperlegible"), Serif("Noto Serif") }

/** Space between lines, as a multiple of the text size. */
enum class Spacing(val labelId: Int, val factor: Float) {
    Tight(R.string.settings_spacing_compact, 1.3f), Normal(R.string.settings_spacing_normal, 1.5f), Loose(R.string.settings_spacing_relaxed, 1.75f), Wide(R.string.settings_spacing_wide, 2.0f);
    val label: String get() = Words.of(labelId)
}

/** Which side key turns forward; Off leaves both keys to the volume. */
enum class PageKeys(val labelId: Int) {
    DownForward(R.string.settings_side_keys_down_next), UpForward(R.string.settings_side_keys_up_next), Off(R.string.settings_side_keys_off);
    val label: String get() = Words.of(labelId)
}

/** The few choices there are. Everything else just works. */
class Settings(context: Context) {
    data class Values(
        val translation: String = "engbsb",
        val font: ReadingFont = ReadingFont.Lato,
        val textSize: Int = 20,
        val spacing: Spacing = Spacing.Normal,
        val dark: Boolean = false,
        val pageKeys: PageKeys = PageKeys.DownForward,
        /** Where reading left off: the chapter and the first verse on the page. */
        val book: String = "JHN",
        val chapter: Int = 1,
        val verse: Int = 1,
        /**
         * When that place was set (ms since 1970; 0 before 1.0.1). Slow Pixels on the Mac moves it only with listening
         * newer than this ([app.kompakt.bible.MacLink]).
         */
        val placeAt: Long = 0,
        val audioSpeed: Float = 1f,
        /** Media3's silence skipping. Off by default: a reader's pauses are part of the reading. */
        val smartSpeed: Boolean = false,
        /** Jesus' words in bold: the E Ink panel's answer to red letters. */
        val jesusBold: Boolean = true,
        /**
         * The day of a plan being read through in the reader (its id and the day; none: "" and 0). Kept here, not in
         * memory, because the phone often stops the app while it's put down: picked up again, the reading's end still
         * has its "Mark as read".
         */
        val planId: String = "",
        val planDay: Int = 0,
    )

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // The ESV and API.Bible codes are kept sealed (security check-up 2026-11-12, SYNC-12); plain ones saved before are
    // sealed now, only once the sealed copy reads back the same. Opened once and kept in memory: they're read often.
    init {
        val e = prefs.edit()
        var changed = false
        for (k in listOf("esvCode", "apiCode")) Sealed.migrate(prefs.getString(k, null))?.let { e.putString(k, it); changed = true }
        // ChatGPT was taken out in 1.0.10: the questions it kept and its sign-in's IDs go with it (see Leftovers).
        for (k in listOf("askHistory", "clientId", "hostId")) if (prefs.contains(k)) { e.remove(k); changed = true }
        if (changed) e.apply()
    }
    @Volatile private var esvOpen: String? = null
    @Volatile private var apiOpen: String? = null
    val values = MutableStateFlow(read())

    private inline fun <reified E : Enum<E>> enumOf(key: String, default: E): E =
        runCatching { enumValueOf<E>(prefs.getString(key, null)!!) }.getOrDefault(default)

    private fun read() = Values(
        translation = prefs.getString("translation", null) ?: "engbsb",
        font = enumOf("font", ReadingFont.Lato),
        textSize = prefs.getInt("textSize", 20),
        spacing = enumOf("spacing", Spacing.Normal),
        dark = prefs.getBoolean("dark", false),
        pageKeys = enumOf("pageKeys", PageKeys.DownForward),
        book = prefs.getString("book", null) ?: "JHN",
        chapter = prefs.getInt("chapter", 1),
        verse = prefs.getInt("verse", 1),
        placeAt = prefs.getLong("placeAt", 0),
        audioSpeed = prefs.getFloat("audioSpeed", 1f),
        smartSpeed = prefs.getBoolean("smartSpeed", false),
        jesusBold = prefs.getBoolean("jesusBold", true),
        planId = prefs.getString("planId", null) ?: "",
        planDay = prefs.getInt("planDay", 0),
    )

    fun update(change: (Values) -> Values) {
        val old = values.value
        var v = change(old)
        if (v == old) return
        // A new place is dated now, unless it comes with its own time (the Mac's).
        if ((v.book != old.book || v.chapter != old.chapter || v.verse != old.verse) && v.placeAt == old.placeAt)
            v = v.copy(placeAt = System.currentTimeMillis())
        prefs.edit().putString("translation", v.translation).putString("font", v.font.name).putInt("textSize", v.textSize)
            .putString("spacing", v.spacing.name).putBoolean("dark", v.dark).putString("pageKeys", v.pageKeys.name)
            .putString("book", v.book).putInt("chapter", v.chapter).putInt("verse", v.verse).putLong("placeAt", v.placeAt)
            .putFloat("audioSpeed", v.audioSpeed).putBoolean("smartSpeed", v.smartSpeed).putBoolean("jesusBold", v.jesusBold)
            .putString("planId", v.planId).putInt("planDay", v.planDay).apply()
        values.value = v
    }

    /** The status bar's height, from the last launch, so the first frame is already in the right place. */
    var statusPx: Int
        get() = prefs.getInt("statusPx", 0)
        set(value) { prefs.edit().putInt("statusPx", value).apply() }

    /** Today's verse, kept so Home has it the moment it opens. */
    fun cachedVerse(key: String): String? = prefs.getString("verse:key", null)?.takeIf { it == key }?.let { prefs.getString("verse:text", null) }
    fun cacheVerse(key: String, text: String) { prefs.edit().putString("verse:key", key).putString("verse:text", text).apply() }

    /** The owner's own free codes for the ESV (api.esv.org) and API.Bible (api.bible); kept only on this phone. */
    var esvCode: String
        get() = esvOpen ?: Sealed.open(prefs.getString("esvCode", "")).also { esvOpen = it }
        set(value) { esvOpen = value.trim(); prefs.edit().putString("esvCode", Sealed.seal(value.trim())).apply() }
    var apiCode: String
        get() = apiOpen ?: Sealed.open(prefs.getString("apiCode", "")).also { apiOpen = it }
        set(value) { apiOpen = value.trim(); prefs.edit().putString("apiCode", Sealed.seal(value.trim())).apply() }

    companion object {
        val SIZES = listOf(16, 18, 20, 22, 24, 27, 30, 34)
    }
}
