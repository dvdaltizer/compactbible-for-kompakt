package app.kompakt.bible.audio

import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.kompakt.bible.BibleApp

/** Keeps the reading going with the screen off, with lock-screen and headphone controls (as Clearbooks'). */
class PlaybackService : MediaSessionService() {
    private val session get() = BibleApp.audio.session

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(
            androidx.media3.session.DefaultMediaNotificationProvider.Builder(this).build()
                .apply { setSmallIcon(app.kompakt.bible.R.drawable.ic_notification) }
        )
        addSession(session)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session.player
        if (!p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        removeSession(session)
        super.onDestroy()
    }
}
