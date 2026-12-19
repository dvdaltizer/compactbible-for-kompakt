@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.kompakt.bible.audio

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.data.Canon
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The Bible read aloud: Bob Hays' reading of the Berean Standard Bible (public domain), streamed a chapter at a time
 * from openbible.com. Each verse's start time comes with the app (assets/bsb_audio_times.txt, each verse's first sound,
 * measured from the recordings themselves by the Light version's scripts/audio_times.py), so the reader can follow along
 * verse by verse; the reader shows the BSB while it's read. The recordings change their bit rate as they go, so a jump
 * is found by counting the file's frames (index seeking), not from the header's rough table, which left the player's
 * clock up to 4.5 seconds off the voice (SeekCheck measures both).
 *
 * Someone reading the ESV hears Crossway's own recording instead, with their own code: its address comes from
 * Crossway's audio endpoint, and it streams without being kept (Crossway allows no more than 500 verses on the phone).
 * Crossway publishes no verse times, so once the recording's length is known each verse's start is placed in
 * proportion to its letters (only the times are kept, never the ESV's words); until then it steps 15 seconds at a time.
 */
class Audio(private val context: Context) {
    data class State(
        val book: String = "",
        val chapter: Int = 0,
        val playing: Boolean = false,
        /** Loading or buffering. */
        val waiting: Boolean = false,
        /** The verse being read now, or 0. */
        val verse: Int = 0,
        val error: String? = null,
        /** When the sleep timer stops the reading, or null. */
        val sleepAt: Long? = null,
        /** Stop at the end of this chapter. */
        val sleepChapter: Boolean = false,
        /** Crossway's ESV recording, not the BSB's. */
        val esv: Boolean = false,
        /** Counts the times the chapter was started again from its beginning, so the page can go back to its top. */
        val restarts: Int = 0,
        /** The plan's reading this is, while a day of a plan that splits chapters is read aloud: only its verses are read. */
        val passage: app.kompakt.bible.data.Passage? = null,
    ) {
        val active get() = book.isNotEmpty()
    }

    val state = MutableStateFlow(State())

    /** When the reading was last heard (ms since 1970): now while it plays, else when it paused. For the Mac link. */
    @Volatile var heardAt = 0L
        private set
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ticker: Job? = null
    private var sleeper: Job? = null
    private var loader: Job? = null
    /** Crossway's recording addresses, asked for once each ("JHN 3"), the next chapter ahead of time. */
    private val esvUrls = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The ESV's verse start times, placed by letters once a recording's length is known ("JHN 3"); and those under way. */
    private val esvTimes = mutableMapOf<String, List<Pair<Int, Long>>>()
    private val esvPlacing = mutableMapOf<String, kotlinx.coroutines.Deferred<List<Pair<Int, Long>>?>>()

    /** The day's readings in order, while a day of a plan that splits chapters by verse is read aloud (the Navigators'). */
    private var day: List<app.kompakt.bible.data.Passage> = emptyList()

    /** Where the verse after the plan's reading starts in the recording, or null: the recording is read to its end. */
    private fun endsAt(): Long? {
        val s = state.value
        val p = s.passage?.takeIf { it.part && !it.toEnd } ?: return null
        return (if (s.esv) esvTimes else times)["${s.book} ${s.chapter}"]?.firstOrNull { it.first > p.last }?.second
    }

    /** Where the plan's reading starts in the recording: 0 from verse 1, so the chapter is announced. */
    private fun startsAt(): Long {
        val s = state.value
        val p = s.passage?.takeIf { it.first > 1 } ?: return 0
        return (if (s.esv) esvTimes else times)["${s.book} ${s.chapter}"]?.firstOrNull { it.first >= p.first }?.second ?: 0
    }

    /** Whether the ESV is being read, with a code: then its own recording plays. */
    private fun wantsEsv(): Boolean = app.kompakt.bible.BibleApp.settings.let {
        it.values.value.translation == app.kompakt.bible.data.Online.ESV_ID && it.esvCode.isNotBlank()
    }

    private fun esvUrl(book: String, chapter: Int): String = esvUrls.getOrPut("$book $chapter") {
        app.kompakt.bible.data.Online.esvAudio(app.kompakt.bible.BibleApp.settings.esvCode, book, chapter)
    }

    /** Each chapter's verse start times in milliseconds, by "GEN 1". */
    private val times: Map<String, List<Pair<Int, Long>>> by lazy {
        runCatching {
            context.assets.open("bsb_audio_times.txt").bufferedReader().readLines().mapNotNull { line ->
                val (key, rest) = line.split('\t').takeIf { it.size == 2 } ?: return@mapNotNull null
                key to rest.split(' ').mapNotNull { p ->
                    val (v, s) = p.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
                    v.toInt() to (s.toDouble() * 1000).toLong()
                }
            }.toMap()
        }.getOrDefault(emptyMap())
    }

    fun hasAudio(book: String) = Canon.order(book) < 66

    /** The BSB recording's verse start times for [book] [chapter], in ms on its own clock, or null. */
    fun bsbTimes(book: String, chapter: Int): List<Pair<Int, Long>>? = times["$book $chapter"]

    /** Give up after one retry, not ExoPlayer's three: a site that's down shows as such in seconds, not 40. */
    private val retryOnce = androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy(1)
    /** The BSB's recordings, found by counting frames, so a jump lands on the verse and the clock stays with the voice. */
    private val exact by lazy {
        androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context,
            androidx.media3.extractor.DefaultExtractorsFactory().setMp3ExtractorFlags(androidx.media3.extractor.mp3.Mp3Extractor.FLAG_ENABLE_INDEX_SEEKING))
            .setLoadErrorHandlingPolicy(retryOnce)
    }
    /** Waiting for the ESV's verses to be placed before playing from the verse on screen. */
    private var holding = false

    val player: ExoPlayer by lazy {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context).setLoadErrorHandlingPolicy(retryOnce))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_SPEECH).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(isPlaying: Boolean) { update(); if (isPlaying) tick() }
                    // A pause from outside (headset, lock screen, a call taking the sound) while still loading: it's
                    // paused now, not loading, and the button says play.
                    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) = update()
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        // this@Audio: inside player.apply a bare next() was the player's own (skip to the next item, of
                        // which there's none), so a chapter's end used to stop the reading instead of going on.
                        if (playbackState == Player.STATE_ENDED) this@Audio.goOn() else update()
                    }
                    override fun onPlayerError(error: PlaybackException) {
                        Log.w(TAG, "audio", error)
                        // Most often the recording's site can't be reached (openbible.com has had whole days down).
                        val unreached = if (state.value.esv) R.string.listen_error_reach_crossway else R.string.listen_error_reach_openbible
                        val io = error.errorCode in 2000..2999
                        state.value = state.value.copy(playing = false, waiting = false,
                            error = Words.of(if (io) unreached else R.string.listen_error_chapter))
                    }
                })
            }
    }

    /**
     * What a headset, the lock screen or the notification sees: its next and previous change chapter as the Listen
     * screen's arrows do (the player alone has one chapter at a time, so they'd do nothing or only rewind).
     */
    val session: MediaSession by lazy {
        val chapters = object : androidx.media3.common.ForwardingPlayer(player) {
            private val extra = Player.Commands.Builder().addAll(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM).build()
            override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon().addAll(extra).build()
            override fun isCommandAvailable(command: Int) = command in listOf(Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM) || super.isCommandAvailable(command)
            override fun hasNextMediaItem() = true
            override fun hasPreviousMediaItem() = true
            override fun seekToNext() = chapter(true)
            override fun seekToNextMediaItem() = chapter(true)
            override fun seekToPrevious() = chapter(false)
            override fun seekToPreviousMediaItem() = chapter(false)
        }
        MediaSession.Builder(context, chapters).build()
    }

    private fun update() {
        state.value = state.value.copy(playing = holding || player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING),
            waiting = holding || (player.playWhenReady && (player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_IDLE)),
            verse = verseAt(player.currentPosition))
        if (state.value.playing) heardAt = System.currentTimeMillis()
    }

    /** Follows the reading while it plays: the verse changes only every few seconds, and only then does anything redraw. */
    private fun tick() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive && player.isPlaying) {
                heardAt = System.currentTimeMillis()
                val at = player.currentPosition
                // The plan's reading ends in the quiet before its next verse, and the day goes on from there.
                val left = endsAt()?.let { it - STOP_EARLY - at }
                if (left != null && left <= 0) { goOn(ended = true); return@launch }
                val v = verseAt(at)
                if (v != state.value.verse) state.value = state.value.copy(verse = v)
                delay(if (left == null) 250 else (left / player.playbackParameters.speed).toLong().coerceIn(20, 250))
            }
        }
    }

    private fun verseAt(ms: Long): Int {
        val s = state.value
        val key = "${s.book} ${s.chapter}"
        if (s.esv) return esvTimes[key]?.let { at(it, ms) } ?: run { place(s.book, s.chapter); 0 }
        return times[key]?.let { at(it, ms) } ?: 0
    }

    /** The verse being read at [ms]: none before the first start, else the last one begun. */
    private fun at(list: List<Pair<Int, Long>>, ms: Long): Int {
        if (list.isEmpty() || ms < list.first().second - 300) return 0
        return list.lastOrNull { it.second <= ms + 150 }?.first ?: 0
    }

    private var listener: Job? = null

    /**
     * Finds the reader's pauses in an ESV chapter and moves each verse's start to one near where its words put it
     * ([Pauses.place]): Crossway's recording is fetched once more and measured, not played, and nothing of it is kept.
     * Dropped if the reading moves to another chapter first; on any failure the words' places stand.
     */
    private fun listen(book: String, chapter: Int, words: Pauses.Words, length: Long) {
        listener?.cancel()
        listener = scope.launch {
            fun here() = state.value.let { it.esv && it.book == book && it.chapter == chapter }
            val bytes = try {
                kotlinx.coroutines.withTimeoutOrNull(60_000) { Sound.fetch(kotlinx.coroutines.withContext(Dispatchers.IO) { esvUrl(book, chapter) }) }
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Throwable) { null } ?: return@launch
            if (!here()) return@launch
            val loud = kotlinx.coroutines.withTimeoutOrNull(60_000) { Sound.loudness(bytes) } ?: return@launch
            // What was measured and what plays must be the same recording, start to end.
            if (kotlin.math.abs(loud.length - length) > maxOf(2_000L, length / 50)) return@launch
            val placed = kotlinx.coroutines.withContext(Dispatchers.Default) { Pauses.place(words, loud.length / 1000.0, Pauses.pauses(loud.db)) }
            esvTimes["$book $chapter"] = placed
            if (here()) state.value = state.value.copy(verse = verseAt(player.currentPosition))
        }
    }

    /** Places the ESV chapter's verses, once, then shows the verse being read at once. */
    private fun place(book: String, chapter: Int) {
        if (esvPlacing.containsKey("$book $chapter")) return
        scope.launch {
            esvTimesFor(book, chapter) ?: return@launch
            val s = state.value
            if (s.esv && s.book == book && s.chapter == chapter) state.value = s.copy(verse = verseAt(player.currentPosition))
        }
    }

    /** The ESV chapter's verse times, once its recording's length is known (waiting up to 30 seconds) and its words are to hand. */
    private suspend fun esvTimesFor(book: String, chapter: Int): List<Pair<Int, Long>>? {
        val key = "$book $chapter"
        esvTimes[key]?.let { return it }
        val job = esvPlacing.getOrPut(key) {
            scope.async {
                var length = 0L
                kotlinx.coroutines.withTimeoutOrNull(30_000) {
                    while (true) {
                        val s = state.value
                        if (!s.esv || s.book != book || s.chapter != chapter) break
                        // This chapter's recording, not the one before, which can still be in the player for a moment.
                        val mine = esvUrls[key]?.let { it == player.currentMediaItem?.localConfiguration?.uri?.toString() } == true
                        val d = player.duration
                        if (mine && player.playbackState != Player.STATE_IDLE && d != C.TIME_UNSET && d > 0) { length = d; break }
                        delay(250)
                    }
                }
                if (length <= 0) return@async null
                val chapterText = runCatching {
                    kotlinx.coroutines.withContext(Dispatchers.IO) {
                        app.kompakt.bible.BibleApp.bibles.bible(app.kompakt.bible.data.Online.ESV_ID)?.load(book, chapter)
                    }
                }.getOrNull() ?: return@async null
                val words = Pauses.words(chapterText).takeIf { it.verses.isNotEmpty() } ?: return@async null
                // The words' places show at once; the reader's pauses, found in a few seconds, then put them right.
                listen(book, chapter, words, length)
                Pauses.estimate(words, length).also { esvTimes[key] = it }
            }
        }
        val list = job.await()
        // Left before its length was known: try again when the chapter plays again.
        if (list == null) esvPlacing.remove(key)
        return list
    }

    /**
     * Plays [book] [chapter] from [verse] (0: the start). As one of a plan [day]'s readings when the day splits chapters:
     * then only its verses, the day's next reading after them, and quiet at the day's end.
     */
    fun play(book: String, chapter: Int, verse: Int = 0, speed: Float = 1f, esv: Boolean = wantsEsv(), day: List<app.kompakt.bible.data.Passage> = emptyList()) {
        if (!hasAudio(book)) return
        loader?.cancel()
        holding = false
        this.day = day
        val passage = day.firstOrNull { it.book == book && it.chapter == chapter }
        playFrom(book, chapter, if (passage != null && passage.part) maxOf(verse, passage.first) else verse, speed, esv, passage)
    }

    private fun playFrom(book: String, chapter: Int, verse: Int, speed: Float, esv: Boolean, passage: app.kompakt.bible.data.Passage?) {
        state.value = State(book, chapter, playing = true, waiting = true, sleepAt = state.value.sleepAt, sleepChapter = state.value.sleepChapter, esv = esv, passage = passage)
        val title = "${Canon.name(book)} $chapter"
        if (!esv) {
            start(url(book, chapter), title, Words.of(R.string.listen_artist_bsb), speed, exact = true, at =
                if (verse > 1) times["$book $chapter"]?.firstOrNull { it.first >= verse }?.second ?: 0 else 0)
            return
        }
        // Crossway's address is asked for first, away from the screen; the next chapter's is asked for after it. The
        // reading before is stopped meanwhile, so its last word (its end, above all) can't be taken for this one's.
        if (listener?.isActive == true) listener?.cancel()
        player.stop()
        holding = true
        update()
        loader = scope.launch {
            val url = runCatching { kotlinx.coroutines.withContext(Dispatchers.IO) { esvUrl(book, chapter) } }
                .getOrElse { e ->
                    holding = false
                    state.value = state.value.copy(playing = false, waiting = false, error = (e as? app.kompakt.bible.data.Net.Failure)?.message ?: Words.of(R.string.listen_error_could_not_play))
                    return@launch
                }
            // From the verse on screen: quiet until the verses are placed, so the chapter's opening isn't heard first.
            holding = verse > 1
            start(url, title, Words.of(R.string.listen_artist_esv), speed, exact = false, at = 0, go = !holding)
            if (holding) launch {
                val at = esvTimesFor(book, chapter)?.firstOrNull { it.first >= verse }?.second
                val s = state.value
                if (!holding || !s.esv || s.book != book || s.chapter != chapter) return@launch
                holding = false
                if (at != null) player.seekTo(at)
                player.play()
                update()
            }
            val after = if (passage != null) day.getOrNull(day.indexOf(passage) + 1)?.let { it.book to it.chapter } else following(book, chapter)
            after?.let { (b, c) -> launch(Dispatchers.IO) { runCatching { esvUrl(b, c) } } }
        }
    }

    private fun start(url: String, title: String, artist: String, speed: Float, exact: Boolean, at: Long, go: Boolean = true, service: Boolean = true) {
        val item = MediaItem.Builder().setUri(url).setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(artist).build()).build()
        if (exact) player.setMediaSource(this.exact.createMediaSource(item)) else player.setMediaItem(item)
        player.setPlaybackSpeed(speed)
        player.skipSilenceEnabled = app.kompakt.bible.BibleApp.settings.values.value.smartSpeed
        player.prepare()
        if (at > 0) player.seekTo(at)
        if (go) player.play()
        if (service) startService()
    }

    /**
     * Slow Pixels on the Mac read on from here ([app.kompakt.bible.MacLink]): a paused reading moves to [book] [chapter]
     * without playing, so Play on the phone, or on the headset, goes on from the Mac's place. [ms] is on the BSB
     * recording's own clock. Crossway's ESV recording has no times until it's placed, so an ESV reading in another
     * chapter is left to start from [verse] when Play is pressed, as the reader's Listen would. Does nothing while the
     * phone is reading aloud, or with nothing loaded. On the main thread.
     */
    fun cue(book: String, chapter: Int, verse: Int, ms: Long, at: Long) {
        val s = state.value
        if (!s.active || s.playing || holding || !hasAudio(book)) return
        loader?.cancel()
        heardAt = at
        // The Mac reads whole chapters, so from its place on it's no longer a plan's day.
        day = emptyList()
        state.value = s.copy(passage = null)
        val here = s.book == book && s.chapter == chapter && s.error == null && player.playbackState != Player.STATE_IDLE
        if (!s.esv) {
            if (here) player.seekTo(ms)
            else {
                state.value = State(book, chapter, sleepAt = s.sleepAt, sleepChapter = s.sleepChapter)
                start(url(book, chapter), "${Canon.name(book)} $chapter", Words.of(R.string.listen_artist_bsb),
                    player.playbackParameters.speed, exact = true, at = ms, go = false, service = false)
            }
            state.value = state.value.copy(verse = verseAt(ms), error = null)
            return
        }
        val placed = esvTimes["$book $chapter"]?.firstOrNull { it.first >= verse }?.second
        if (here && placed != null) {
            player.seekTo(placed)
            state.value = state.value.copy(verse = verseAt(placed))
            return
        }
        // Emptied, so Play (toggle) starts this chapter from the verse, placing it as from the reader.
        if (listener?.isActive == true) listener?.cancel()
        player.stop()
        player.clearMediaItems()
        state.value = State(book, chapter, verse = verse, sleepAt = s.sleepAt, sleepChapter = s.sleepChapter, esv = true)
    }

    fun toggle() {
        if (!state.value.active) return
        if (holding) { holding = false; loader?.cancel(); update(); return }
        // Nothing loaded (an error, or stopped before it began): start the chapter again from where it was.
        if (state.value.error != null || player.playbackState == Player.STATE_IDLE) { val s = state.value; play(s.book, s.chapter, s.verse, player.playbackParameters.speed, s.esv, day); return }
        if (player.isPlaying || player.playWhenReady) player.pause() else { player.play(); startService() }
        update()
    }

    /** The verse before or after the one being read. */
    fun step(forward: Boolean) {
        val key = "${state.value.book} ${state.value.chapter}"
        val list = (if (state.value.esv) esvTimes else times)[key]
        if (state.value.esv && list == null) {
            val to = player.currentPosition + if (forward) 15_000 else -15_000
            if (forward && player.duration > 0 && to >= player.duration) goOn() else player.seekTo(to.coerceAtLeast(0))
            return
        }
        if (list == null) return
        val now = state.value.verse
        val target = if (forward) list.firstOrNull { it.first > now } else list.lastOrNull { it.first < now }
        val p = state.value.passage?.takeIf { it.part }
        if (forward && (target == null || (p != null && !p.toEnd && target.first > p.last))) { goOn(); return }
        if (target == null || (p != null && target.first < p.first)) { player.seekTo(startsAt()); return }
        player.seekTo(target.second)
        state.value = state.value.copy(verse = target.first)
    }

    /** To the start of [verse] of the chapter being read (a tap along the Listen screen's bar). */
    fun toVerse(verse: Int) {
        val s = state.value
        if (!s.active || holding) return
        val list = (if (s.esv) esvTimes else times)["${s.book} ${s.chapter}"] ?: return
        val target = list.firstOrNull { it.first >= verse } ?: return
        player.seekTo(target.second)
        // The state as it is now: the jump itself can change it (loading) before this line.
        state.value = state.value.copy(verse = target.first)
    }

    fun speed(s: Float) = player.setPlaybackSpeed(s)

    fun smartSpeed(on: Boolean) { player.skipSilenceEnabled = on }

    /** The verses timed in this chapter: how far along the reading is, without a clock ticking on the panel. */
    fun lastVerse(book: String, chapter: Int, esv: Boolean = false) = (if (esv) esvTimes else times)["$book $chapter"]?.lastOrNull()?.first ?: 0

    /** The chapter before or after, across books. */
    fun chapter(forward: Boolean) {
        val s = state.value
        if (!s.active) return
        if (forward) { goOn(); return }
        // As on a CD player: back starts this chapter again, and only within its first 3 seconds goes to the one before.
        if (player.currentPosition - startsAt() > 3_000 && !holding) {
            if (s.error != null) play(s.book, s.chapter, 0, player.playbackParameters.speed, s.esv, day)
            else { player.seekTo(startsAt()); state.value = s.copy(verse = 0) }
            state.value = state.value.copy(restarts = s.restarts + 1)
            return
        }
        // In a plan's day, the reading before; at its first there's none, and this one starts again.
        if (s.passage != null) {
            val to = day.getOrNull(day.indexOf(s.passage) - 1) ?: s.passage
            play(to.book, to.chapter, 0, player.playbackParameters.speed, s.esv, day)
            return
        }
        val at = Canon.order(s.book)
        val (b, c) = when {
            s.chapter > 1 -> s.book to s.chapter - 1
            at > 0 -> Canon.books[at - 1].let { it.code to it.chapters }
            else -> return
        }
        play(b, c, 0, player.playbackParameters.speed, s.esv)
    }

    /** Stops the reading in [minutes]; null turns the timer off. */
    fun sleep(minutes: Int?) {
        sleeper?.cancel()
        state.value = state.value.copy(sleepChapter = false, sleepAt = minutes?.let { System.currentTimeMillis() + it * 60_000L })
        if (minutes != null) sleeper = scope.launch {
            delay(minutes * 60_000L)
            player.pause()
            state.value = state.value.copy(sleepAt = null)
        }
    }

    fun sleepAtChapterEnd() {
        sleeper?.cancel()
        state.value = state.value.copy(sleepAt = null, sleepChapter = true)
    }

    fun stop() {
        loader?.cancel()
        holding = false
        day = emptyList()
        ticker?.cancel()
        sleeper?.cancel()
        if (state.value.active) { player.stop(); player.clearMediaItems() }
        state.value = State()
    }

    /** At the end of a chapter the next one follows, as a reader would go on; in a plan's day, the day's next reading. */
    private fun goOn(ended: Boolean = player.playbackState == Player.STATE_ENDED) {
        val s = state.value
        if (s.sleepChapter && ended) { stop(); return }
        if (s.passage != null) {
            val to = day.getOrNull(day.indexOf(s.passage) + 1)
            if (to == null) {
                // After the day's last reading, quiet, and the place is its last verse: heard through on the Listen
                // screen, the reader comes back to the page with "Mark as read".
                val last = if (s.passage.part) s.passage.last else lastVerse(s.book, s.chapter, s.esv)
                app.kompakt.bible.BibleApp.settings.update { if (it.planId.isEmpty()) it else it.copy(book = s.book, chapter = s.chapter, verse = maxOf(1, last)) }
                stop()
                return
            }
            play(to.book, to.chapter, 0, player.playbackParameters.speed, s.esv, day)
            return
        }
        val (b, c) = following(s.book, s.chapter) ?: return stop()
        play(b, c, 0, player.playbackParameters.speed, s.esv)
    }

    /** The chapter after [book] [chapter], across books, or null at the end of Revelation. */
    private fun following(book: String, chapter: Int): Pair<String, Int>? {
        val info = Canon.book(book) ?: return null
        return when {
            chapter < info.chapters -> book to chapter + 1
            Canon.order(book) < 65 -> Canon.books[Canon.order(book) + 1].code to 1
            else -> null
        }
    }

    private fun startService() {
        val i = Intent(context, PlaybackService::class.java)
        runCatching { context.startService(i) }.onFailure {
            // Android 12 refuses startService from the background; a media session's play may start it in the foreground.
            runCatching { ContextCompat.startForegroundService(context, i) }
        }
    }

    companion object {
        private const val TAG = "BibleAudio"
        /** How long before a plan's next verse its reading stops (ms): in the pause, before the verse counts as begun. */
        private const val STOP_EARLY = 160L
        /** openbible.com's names for the books, in its files: BSB_01_Gen_001_H.mp3. */
        private val NAMES = listOf("Gen", "Exo", "Lev", "Num", "Deu", "Jos", "Jdg", "Rut", "1Sa", "2Sa", "1Ki", "2Ki", "1Ch", "2Ch",
            "Ezr", "Neh", "Est", "Job", "Psa", "Pro", "Ecc", "Sng", "Isa", "Jer", "Lam", "Ezk", "Dan", "Hos", "Jol", "Amo", "Oba",
            "Jon", "Mic", "Nam", "Hab", "Zep", "Hag", "Zec", "Mal", "Mat", "Mrk", "Luk", "Jhn", "Act", "Rom", "1Co", "2Co", "Gal",
            "Eph", "Php", "Col", "1Th", "2Th", "1Ti", "2Ti", "Tts", "Phm", "Heb", "Jas", "1Pe", "2Pe", "1Jn", "2Jn", "3Jn", "Jud", "Rev")

        fun url(book: String, chapter: Int): String {
            val i = Canon.order(book)
            return "https://openbible.com/audio/hays/BSB_%02d_%s_%03d_H.mp3".format(java.util.Locale.ROOT, i + 1, NAMES[i], chapter)
        }
    }
}
