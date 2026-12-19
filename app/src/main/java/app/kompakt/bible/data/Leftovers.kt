package app.kompakt.bible.data

import android.content.Context
import java.io.File

/**
 * What the ChatGPT passage finder left on a phone that used it. The finder was taken out in 1.0.10 (the app has no AI),
 * so its sealed sign-in and the sign-in page's cookies and storage are deleted the next time the app starts. Nothing
 * else in the app uses a WebView. The questions it kept go in [Settings]. Costs a few file checks once they're gone.
 */
object Leftovers {
    fun clear(context: Context) = clear(context.filesDir, File(context.applicationInfo.dataDir), context.cacheDir)

    fun clear(files: File, data: File, cache: File) {
        runCatching { File(files, "chatgpt-auth.json").delete() }
        for (dir in listOf(File(data, "app_webview"), File(cache, "WebView"), File(cache, "org.chromium.android_webview")))
            runCatching { if (dir.exists()) dir.deleteRecursively() }
    }
}
