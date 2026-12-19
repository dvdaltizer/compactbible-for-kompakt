package app.kompakt.bible

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Bundle
import android.content.Intent
import android.content.res.Configuration
import android.view.Display
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import app.kompakt.bible.data.PageKeys
import app.kompakt.bible.read.PageTurns
import app.kompakt.bible.read.ReaderScreen
import app.kompakt.bible.ui.*
import kotlinx.coroutines.launch
import com.mudita.mmd.ThemeMMD

/**
 * The screens open, kept while Android builds the activity again: a change of text size or of screen (the Mac's Bible
 * window is another screen, and each change of its text size is one) comes back to the same screen, not to Home.
 */
class Screens : androidx.lifecycle.ViewModel() {
    val nav = Nav()
}

class MainActivity : ComponentActivity() {
    private val nav by lazy {
        val make = object : androidx.lifecycle.ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = Screens() as T
        }
        androidx.lifecycle.ViewModelProvider(this, make)[Screens::class.java].nav
    }
    private lateinit var view: ComposeView
    private var shownDark: Boolean? = null

    /**
     * Holds the focus while the reader's pages are up and a keyboard is about, so every page key arrives. With nothing
     * focused, Android spends the first arrow or Page key after a touch on choosing something to focus (ViewRootImpl,
     * leaving touch mode) before the app is shown it, and in the Mac's Bible window every click is a touch. A plain
     * unseen view, not the Compose one, so nothing in Compose is given the focus and every other key goes where it
     * went with nothing focused.
     */
    private lateinit var keys: View
    private val pagesShown: () -> Unit = { keys.post { holdKeys() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        view = ComposeView(this).apply { setContent { ThemeMMD { App(nav) { dark -> applyDark(dark) } } } }
        setContentView(view)
        keys = View(this).apply {
            isFocusable = true
            isFocusableInTouchMode = true
            defaultFocusHighlightEnabled = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        addContentView(keys, android.view.ViewGroup.LayoutParams(1, 1))
        PageTurns.shown = pagesShown
        // The screen starts again when the phone's language changes: so do the few words kept with a Bible brought in.
        BibleApp.scope.launch { BibleApp.bibles.rereadOwn() }
        applyDark(BibleApp.settings.values.value.dark)
        // A link the app was started with; not again when Android builds the activity anew (a turn, a text size).
        if (savedInstanceState == null) openLink(intent)
    }

    /** A link while the app is open (it's singleTask): the same, at once. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openLink(intent)
    }

    /**
     * compactbible://read/<BOOK>/<chapter>[/<verse>][?version=<short name>] (read/ReadLink.kt): the Bible tab at that
     * chapter. Anything else, or a link that can't be read, does nothing.
     */
    private fun openLink(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val link = app.kompakt.bible.read.ReadLink.parse(intent.dataString) ?: return
        val bibles = BibleApp.bibles
        val own = BibleApp.bible()
        val added = bibles.installed.value.mapNotNull { id -> bibles.translation(id)?.let { id to it.abbr } }
        // The reader's own is the translation they chose last, when it's still on hand; with none, the BSB stands in.
        val chosen = BibleApp.settings.values.value.translation.takeIf { it in bibles.installed.value } ?: ""
        val visit = app.kompakt.bible.read.ReadLink.resolve(link, added, chosen, "engbsb") { id, book ->
            bibles.bible(id)?.let { b -> b.books.isEmpty() || b.info(book) != null } ?: false
        }
        // The note names the translation shown instead: the BSB, or the reader's own when the BSB hasn't the book.
        val shown = visit.translation?.let { bibles.bible(it) } ?: own
        val ownAbbr = shown?.let { bibles.translation(it.id)?.abbr } ?: ""
        Goto.ref = link.ref
        Goto.choose = false
        Goto.plan = null
        Goto.link = true
        Goto.translation = visit.translation
        Goto.note = when (val m = visit.missing) {
            null -> null
            is app.kompakt.bible.read.ReadLink.Missing.NotAdded -> Words.of(R.string.reader_link_not_added, m.version, ownAbbr)
            is app.kompakt.bible.read.ReadLink.Missing.NoBook ->
                Words.of(R.string.reader_link_no_book, m.abbr, shown?.name(link.ref.book) ?: app.kompakt.bible.data.Canon.name(link.ref.book), ownAbbr)
        }
        Goto.visits.intValue++
        nav.tab(Screen.Reader)
    }

    override fun onDestroy() {
        if (PageTurns.shown === pagesShown) PageTurns.shown = null
        super.onDestroy()
    }

    /** The phone's own screen; not the Mac's Bible window, which is another screen inside the phone. */
    private fun ownScreen() = (window.decorView.display?.displayId ?: Display.DEFAULT_DISPLAY) == Display.DEFAULT_DISPLAY

    private fun holdKeys() {
        if (PageTurns.handler == null || keys.isFocused) return
        // Only where a keyboard can be: the Mac's window, or a keyboard joined to the phone. Without one nothing changes.
        if (ownScreen() && resources.configuration.keyboard == Configuration.KEYBOARD_NOKEYS) return
        if (window.currentFocus?.onCheckIsTextEditor() == true) return
        keys.requestFocus()
    }

    /** A touch can leave nothing focused again (Compose drops its own focus on one): the keys are taken back after it. */
    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val took = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) holdKeys()
        return took
    }

    /**
     * Dark mode: the app is drawn in black and white only, so turning every pixel over gives white words on black
     * with nothing missed, on every screen, the reader included.
     */
    private fun applyDark(dark: Boolean) {
        if (shownDark == dark) return
        shownDark = dark
        if (dark) {
            val invert = ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f))
            view.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ColorMatrixColorFilter(invert) })
        } else view.setLayerType(View.LAYER_TYPE_NONE, null)
        window.statusBarColor = if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        window.navigationBarColor = window.statusBarColor
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
        window.decorView.setBackgroundColor(window.statusBarColor)
    }

    override fun onResume() {
        super.onResume()
        BibleApp.resumed.value = true
    }

    override fun onPause() {
        BibleApp.resumed.value = false
        super.onPause()
    }

    /**
     * In the reader, the side keys turn pages (Settings › Side keys); everywhere else they set the volume, and so they
     * do while the app is in the Mac's Bible window: they are the phone's keys, and reach the app there only because
     * it holds the phone's focus. A keyboard's Page Down, Page Up and left and right arrows turn pages too, whatever
     * that setting says and while a chapter is read aloud; never while something is being typed, where the arrows are
     * the cursor's.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val turn = PageTurns.handler
        val forward = PageTurns.keyboard(event.keyCode)
        if (turn != null && forward != null && window.currentFocus?.onCheckIsTextEditor() != true) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) turn(forward)
            return true
        }
        val side = BibleApp.settings.values.value.pageKeys
        val volume = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (turn != null && side != PageKeys.Off && volume && ownScreen() && !BibleApp.audio.state.value.playing) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                val down = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
                turn(if (side == PageKeys.DownForward) down else !down)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }
}

@Composable
internal fun App(nav: Nav, onDark: (Boolean) -> Unit = {}) {
    val settings by BibleApp.settings.values.collectAsState()
    LaunchedEffect(settings.dark) { onDark(settings.dark) }
    BackHandler(enabled = nav.stack.size > 1 || nav.top != Screen.Home) { if (!nav.back()) nav.tab(Screen.Home) }
    val top = statusTop()
    // The reader runs under the status bar itself, so going full screen moves nothing.
    Column(Modifier.fillMaxSize().background(Color.White).padding(top = if (nav.top == Screen.Reader) 0.dp else top).navigationBarsPadding().imePadding()) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (val s = nav.top) {
                Screen.Home -> HomeScreen(nav)
                // A new reader for each link, even when the reader is already the screen in front.
                Screen.Reader -> androidx.compose.runtime.key(Goto.visits.intValue) { ReaderScreen(nav, top) }
                is Screen.Books -> BooksScreen(nav, s.testament)
                is Screen.Chapters -> ChaptersScreen(nav, s.book)
                is Screen.Verses -> VersesScreen(nav, s.book, s.chapter)
                Screen.Search -> SearchScreen(nav)
                Screen.Saved -> SavedScreen(nav)
                Screen.Listen -> ListenScreen(nav)
                Screen.Topics -> TopicsScreen(nav)
                Screen.Devotional -> DevotionalScreen(nav)
                Screen.Spurgeon -> DevotionalScreen(nav, spurgeon = true)
                Screen.Plans -> PlansScreen(nav)
                is Screen.Plan -> PlanScreen(nav, s.id)
                is Screen.PlanDay -> PlanDayScreen(nav, s.id, s.day)
                is Screen.SavedList -> SavedListScreen(nav, s.kind)
                is Screen.EditNote -> EditNoteScreen(nav, s.id)
                Screen.Settings -> SettingsScreen(nav)
                Screen.TextSettings -> TextSettingsScreen(nav)
                Screen.Translations -> TranslationsScreen(nav)
                Screen.Languages -> LanguagesScreen(nav)
                is Screen.Language -> LanguageScreen(nav, s.name)
                is Screen.TranslationInfo -> TranslationInfoScreen(nav, s.id)
                Screen.SideKeys -> SideKeysScreen(nav)
                Screen.Help -> HelpScreen(nav)
                Screen.About -> AboutScreen(nav)
                Screen.Sources -> SourcesScreen(nav)
                Screen.Coffee -> CoffeeScreen(nav)
                is Screen.Document -> app.kompakt.bible.ui.DocumentScreen(nav, s.name)
                Screen.Esv -> EsvScreen(nav)
                Screen.ApiBible -> ApiBibleScreen(nav)
                Screen.ImportBible -> ImportScreen(nav)
                is Screen.NameBible -> NameBibleScreen(nav, s.id)
            }
        }
        // The tabs show on each tab's first screen; the keyboard and the whole-screen reader put them away.
        val fullReader = nav.top == Screen.Reader && app.kompakt.bible.read.Reading.full
        val typing = WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) > 0
        if (nav.atTab && !fullReader && !typing) MainTabs(nav)
    }
}
