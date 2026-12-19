package app.kompakt.bible.ui

import androidx.compose.runtime.mutableStateListOf
import app.kompakt.bible.data.Kind
import app.kompakt.bible.data.Ref

sealed interface Screen {
    data object Home : Screen
    data object Reader : Screen
    data class Books(val testament: Int = 0) : Screen
    data class Chapters(val book: String) : Screen
    data class Verses(val book: String, val chapter: Int) : Screen
    data object Search : Screen
    data object Listen : Screen
    data object Saved : Screen
    data object Topics : Screen
    data object Devotional : Screen
    /** Spurgeon's reading in English, from the verses-only reading the phone's other languages have. */
    data object Spurgeon : Screen
    data object Plans : Screen
    data class Plan(val id: String) : Screen
    data class PlanDay(val id: String, val day: Int) : Screen
    data class SavedList(val kind: Kind) : Screen
    data class EditNote(val id: Long) : Screen
    data object Settings : Screen
    data object TextSettings : Screen
    data object Translations : Screen
    data object Languages : Screen
    data class Language(val name: String) : Screen
    data class TranslationInfo(val id: String) : Screen
    data object SideKeys : Screen
    data object Help : Screen
    data object About : Screen
    data object Sources : Screen
    data object Coffee : Screen
    /** One of the documents About shows in full ([Document]'s name). */
    data class Document(val name: String) : Screen
    data object Esv : Screen
    data object ApiBible : Screen
    data object ImportBible : Screen
    data class NameBible(val id: String) : Screen
}

/**
 * Four places along the foot: Home, Bible, Plans and Saved. Each tab's screen sits at the bottom of a plain back
 * stack; ← and the phone's back key go back one step, and from another tab's first screen back to Home.
 */
class Nav {
    val stack = mutableStateListOf<Screen>(Screen.Home)
    val top get() = stack.last()
    val atTab get() = stack.size == 1
    fun open(s: Screen) { if (top != s) stack += s }
    fun back(): Boolean = if (stack.size > 1) { stack.removeAt(stack.lastIndex); true } else false
    /** Goes to a tab, whatever was open. */
    fun tab(s: Screen) {
        stack.clear()
        stack += s
    }
    /** Back to the reader if it's open under this screen, else over this one, so ← comes back here. */
    fun read() {
        val i = stack.indexOf(Screen.Reader)
        if (i >= 0) while (stack.size > i + 1) stack.removeAt(stack.lastIndex) else stack += Screen.Reader
    }
}

/** Where the reader should go next, set by whoever opens it: a passage, with the verses to show chosen. */
object Goto {
    var ref: Ref? = null
    /** Show [ref]'s verses chosen (from search), so they're easy to find on the page. */
    var choose: Boolean = false
    /** [ref] is opened from a day of a plan (its id and the day): the reader reads that day through and offers its "Mark as read". */
    var plan: Pair<String, Int>? = null
    /**
     * [ref] is opened from a link (read/ReadLink.kt): read it in [translation] (an id; null, the reader's own) for this
     * visit only, show [note] once, and leave the reader's own place and plan day as they were.
     */
    var link: Boolean = false
    var translation: String? = null
    var note: String? = null
    /** Counts links opened, so the reader starts afresh for each, even when it's already the screen in front. */
    val visits = androidx.compose.runtime.mutableIntStateOf(0)
}
