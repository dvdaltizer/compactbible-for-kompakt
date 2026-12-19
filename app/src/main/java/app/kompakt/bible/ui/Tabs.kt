package app.kompakt.bible.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import com.mudita.mmd.components.text.TextMMD

/**
 * The status bar's height, known from the first frame: Android reports it a moment after the app first draws, and
 * waiting for it moved everything down each time the app opened. It's remembered from the last launch instead.
 */
@Composable
fun statusTop(): Dp {
    val density = LocalDensity.current
    val context = LocalContext.current
    val live = WindowInsets.statusBars.getTop(density)
    // On another screen (the Mac's Bible window is one) the bar is that screen's own, or isn't there at all: what
    // Android reports is the answer, and the phone's remembered height is left as it was.
    val screen = LocalView.current.display
    if (screen != null && screen.displayId != android.view.Display.DEFAULT_DISPLAY) return with(density) { live.toDp() }
    var px by remember {
        mutableIntStateOf(BibleApp.settings.statusPx.takeIf { it > 0 } ?: context.resources.getIdentifier("status_bar_height", "dimen", "android")
            .takeIf { it != 0 }?.let { context.resources.getDimensionPixelSize(it) } ?: 0)
    }
    SideEffect { if (live > 0 && live != px) { px = live; BibleApp.settings.statusPx = live } }
    return with(density) { px.toDp() }
}

private enum class Place(val labelId: Int, val screen: Screen) {
    Home(R.string.ui_tab_home, Screen.Home), Bible(R.string.ui_tab_bible, Screen.Reader), Plans(R.string.ui_tab_plans, Screen.Plans), Saved(R.string.ui_tab_saved, Screen.Saved);

    val label: String get() = Words.of(labelId)
}

/**
 * The app's four places, as small copies of the tiles on Mudita's app screen: a rounded square with a line drawing and
 * its name under it. The one you're in is filled, as Mudita fills its "+" and "=".
 */
@Composable
fun MainTabs(nav: Nav) {
    Column(Modifier.fillMaxWidth().background(Color.White)) {
        Box(Modifier.fillMaxWidth().height(Space.Rule).background(Color.Black))
        Row(Modifier.fillMaxWidth().height(74.dp).padding(horizontal = 8.dp)) {
            for (p in Place.entries) {
                val on = nav.top == p.screen
                val shape = RoundedCornerShape(12.dp)
                Column(Modifier.weight(1f).fillMaxHeight()
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { nav.tab(p.screen) }
                    .semantics(mergeDescendants = true) { selected = on }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.padding(top = 7.dp).size(40.dp).then(if (on) Modifier.background(Color.Black, shape) else Modifier.border(2.25.dp, Color.Black, shape)),
                        contentAlignment = Alignment.Center) { PlaceGlyph(p, if (on) Color.White else Color.Black) }
                    TextMMD(p.label, style = MaterialTheme.typography.titleMedium, fontSize = 15.sp, maxLines = 1,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

@Composable
private fun PlaceGlyph(p: Place, ink: Color) {
    Canvas(Modifier.size(24.dp)) {
        val s = size.width
        val line = Stroke(1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (p) {
            Place.Home -> {
                drawPath(Path().apply {
                    moveTo(s * 0.1f, s * 0.48f); lineTo(s * 0.5f, s * 0.12f); lineTo(s * 0.9f, s * 0.48f)
                    moveTo(s * 0.22f, s * 0.4f); lineTo(s * 0.22f, s * 0.88f); lineTo(s * 0.78f, s * 0.88f); lineTo(s * 0.78f, s * 0.4f)
                }, ink, style = line)
                drawLine(ink, Offset(s * 0.42f, s * 0.88f), Offset(s * 0.42f, s * 0.62f), line.width, StrokeCap.Round)
                drawLine(ink, Offset(s * 0.42f, s * 0.62f), Offset(s * 0.58f, s * 0.62f), line.width, StrokeCap.Round)
                drawLine(ink, Offset(s * 0.58f, s * 0.62f), Offset(s * 0.58f, s * 0.88f), line.width, StrokeCap.Round)
            }
            Place.Bible -> {
                drawPath(Path().apply {
                    moveTo(s * 0.18f, s * 0.8f); lineTo(s * 0.18f, s * 0.2f); quadraticTo(s * 0.18f, s * 0.08f, s * 0.3f, s * 0.08f)
                    lineTo(s * 0.84f, s * 0.08f); lineTo(s * 0.84f, s * 0.92f); lineTo(s * 0.3f, s * 0.92f)
                    quadraticTo(s * 0.18f, s * 0.92f, s * 0.18f, s * 0.8f); quadraticTo(s * 0.18f, s * 0.68f, s * 0.3f, s * 0.68f); lineTo(s * 0.84f, s * 0.68f)
                }, ink, style = line)
                drawLine(ink, Offset(s * 0.52f, s * 0.2f), Offset(s * 0.52f, s * 0.54f), line.width, StrokeCap.Round)
                drawLine(ink, Offset(s * 0.41f, s * 0.31f), Offset(s * 0.63f, s * 0.31f), line.width, StrokeCap.Round)
            }
            Place.Plans -> {
                drawRoundRect(ink, Offset(s * 0.14f, s * 0.2f), androidx.compose.ui.geometry.Size(s * 0.72f, s * 0.7f), androidx.compose.ui.geometry.CornerRadius(s * 0.1f), style = line)
                drawLine(ink, Offset(s * 0.34f, s * 0.08f), Offset(s * 0.34f, s * 0.28f), line.width, StrokeCap.Round)
                drawLine(ink, Offset(s * 0.66f, s * 0.08f), Offset(s * 0.66f, s * 0.28f), line.width, StrokeCap.Round)
                drawPath(Path().apply { moveTo(s * 0.33f, s * 0.56f); lineTo(s * 0.46f, s * 0.7f); lineTo(s * 0.68f, s * 0.44f) }, ink, style = line)
            }
            Place.Saved -> drawPath(Path().apply {
                moveTo(s * 0.26f, s * 0.1f); lineTo(s * 0.74f, s * 0.1f); lineTo(s * 0.74f, s * 0.9f)
                lineTo(s * 0.5f, s * 0.7f); lineTo(s * 0.26f, s * 0.9f); close()
            }, ink, style = line)
        }
    }
}
