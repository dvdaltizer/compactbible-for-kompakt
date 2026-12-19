package app.kompakt.bible.ui

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/*
 * A list that follows the finger, for search results only (1.1.12). 1.1.9 to 1.1.11 scrolled every list, as MuditaOS
 * K 2.0's Settings and InkApps do. Then Mudita's Product Owner said (forum, Dec 7, 2026) its guidelines mean pages, with
 * scrolling kept only for long lists that keep changing and are searched, as InkApps' are, and the founder said he
 * isn't a fan of scrolling on E Ink. So every other list turns whole pages again (ui/Paging.kt), and the author agreed.
 *
 * The only scroll bar is 2.0 Settings' thin line: 5 px on the right edge, as long as the share of the list that
 * shows, there only while the list moves and gone in one redraw half a second after it stops (2.0 fades it in two
 * steps; on E Ink one redraw is calmer). Every position is read while drawing, never while composing, so a still
 * list draws nothing.
 *
 * It's solid black (1.1.11). 1.1.9 drew Settings' own grey, #A0A0A0, and on the panel it came out much lighter than
 * Settings' (the author: "doesnt seem as dark as mudita's"): in the mode an app gets, MuditaOS turns grey into scattered
 * dots, and a strip 5 px wide keeps few of them. 1.1.10's fixed dots, every other pixel black, were "still not dark
 * enough": single black pixels come out paler on the panel than they are. Solid black has nothing to dither.
 *
 */

/** Solid black (1.1.11). Grey and then dots, every other pixel (1.1.10), both still came out lighter than 2.0 Settings' bar. */
private val BarInk = androidx.compose.ui.graphics.Color.Black
private const val BAR_PX = 5f
private const val HIDE_AFTER_MS = 500L

@Composable
private fun barShown(moving: () -> Boolean): () -> Boolean {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        snapshotFlow { moving() }.collectLatest { now ->
            if (now) shown = true else { delay(HIDE_AFTER_MS); shown = false }
        }
    }
    return { shown }
}

private fun DrawScope.bar(scrolled: Float, total: Float, view: Float) {
    if (total <= view + 1f || view <= 0f) return
    val length = kotlin.math.floor(maxOf(view * view / total, 48f))
    // Whole pixels, so no edge is blended into a grey the panel would dither.
    val top = kotlin.math.floor((scrolled / (total - view)).coerceIn(0f, 1f) * (size.height - length))
    drawRect(BarInk, Offset(kotlin.math.floor(size.width) - BAR_PX, top), Size(BAR_PX, length))
}

/** The thin bar for a LazyColumn. Row heights are estimated from the rows on screen. */
@Composable
fun Modifier.thinScrollBar(state: LazyListState): Modifier {
    val shown = barShown { state.isScrollInProgress }
    return drawWithContent {
        drawContent()
        if (!shown()) return@drawWithContent
        val info = state.layoutInfo
        val rows = info.visibleItemsInfo
        if (rows.isEmpty()) return@drawWithContent
        val each = rows.sumOf { it.size }.toFloat() / rows.size
        val view = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
        bar(state.firstVisibleItemIndex * each + state.firstVisibleItemScrollOffset, each * info.totalItemsCount, view)
    }
}

/** A lazy list that follows the finger, with the thin bar unless [scrollBar] is false. Only search results use it. */
@Composable
fun ScrollLazyColumn(modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(), scrollBar: Boolean = true,
                     content: LazyListScope.() -> Unit) {
    LazyColumn(modifier.then(if (scrollBar) Modifier.thinScrollBar(state) else Modifier), state = state, content = content)
}
