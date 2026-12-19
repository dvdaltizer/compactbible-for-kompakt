package app.kompakt.bible

import android.app.Application
import app.kompakt.bible.audio.Audio
import app.kompakt.bible.data.Bible
import app.kompakt.bible.data.Bibles
import app.kompakt.bible.data.Daily
import app.kompakt.bible.data.PlanStore
import app.kompakt.bible.data.SavedStore
import app.kompakt.bible.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BibleApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        Words.resources = resources
        settings = Settings(this)
        bibles = Bibles(java.io.File(filesDir, "bibles"), java.io.File(filesDir, "online"), { path -> assets.open(path).use { it.readBytes() } },
            esvCode = { settings.esvCode }, apiCode = { settings.apiCode })
        // A translation that's no longer offered (the NLT, taken out in 1.0.11) can't stay the one being read.
        if (bibles.translation(settings.values.value.translation) == null) settings.update { it.copy(translation = "engbsb") }
        saved = SavedStore(this)
        plans = PlanStore(this)
        daily = Daily(this)
        // The Bibles that come with the app are unpacked on first launch, the one being read first; then its verses
        // are read in for search, so the first search is quick.
        scope.launch {
            // ChatGPT is gone (1.0.10): so is what its sign-in left on the phone.
            app.kompakt.bible.data.Leftovers.clear(this@BibleApp)
            val first = settings.values.value.translation
            for (id in listOf(first) + bibles.catalog.filter { it.bundled }.map { it.id }) runCatching { bibles.install(id) }
            // The books Home and the reader open on, then every verse for search.
            // A damaged file mustn't stop the app opening: the reader says what it can't show.
            runCatching {
                bible()?.let { b ->
                    b.prepare(Daily.verseOfDay().book)
                    b.prepare(settings.values.value.book)
                    b.warm()
                }
            }.onFailure { android.util.Log.w("Bible", "getting ready", it) }
            // The topics, so the first search by topic is quick.
            runCatching { app.kompakt.bible.data.Topics.warm() }
            // What's kept to read offline is looked after: a check with API.Bible when one is due, and any chapters
            // still to fetch. Not on mobile data, where it isn't asked for: a whole Bible is some 25 MB.
            runCatching { if (!metered()) bibles.tendKept(scope) }
        }
        // While a Bible is being fetched for offline, the phone stays awake for it though the screen may sleep.
        scope.launch {
            val lock = (getSystemService(POWER_SERVICE) as android.os.PowerManager).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "CompactBible:offline")
                .apply { setReferenceCounted(false) }
            bibles.keeping.collect { all ->
                runCatching { if (all.values.any { it.running }) lock.acquire(10 * 60_000L) else if (lock.isHeld) lock.release() }
            }
        }
    }

    /** Whether the connection is one that's paid for by the megabyte (or there's none to ask about). */
    private fun metered(): Boolean = runCatching {
        (getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager).isActiveNetworkMetered
    }.getOrDefault(true)



    companion object {
        private lateinit var instance: BibleApp
        val context: android.content.Context get() = instance
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        lateinit var settings: Settings
            private set
        lateinit var bibles: Bibles
            private set
        lateinit var saved: SavedStore
            private set
        lateinit var plans: PlanStore
            private set
        lateinit var daily: Daily
            private set
        /** The app is on screen, so Headphones can look again on coming back from Bluetooth settings. */
        val resumed = kotlinx.coroutines.flow.MutableStateFlow(false)
        /** Made when first needed, so opening the app doesn't start an audio player. */
        val audio: Audio by lazy { Audio(instance) }

        /** The translation being read, or the first one on the phone. */
        fun bible(): Bible? = bibles.bible(settings.values.value.translation)
            ?: bibles.installed.value.firstOrNull()?.let { bibles.bible(it) }
    }
}
