package app.kompakt.bible.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.sin

/*
 * Little pen drawings for Today, a different one each day of the week and a night sky after dark: black lines on white,
 * as the E Ink panel likes, drawn on a 360 × 120 sheet. They give Home something to smile at, the way a woodcut does in
 * an old Bible.
 */

private class Pen(val d: DrawScope) {
    val k = d.size.height / 120f
    val line = Stroke(1.8f * d.density, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * k, y * k)
    fun path(fill: Boolean = false, block: Path.() -> Unit) {
        val path = Path().apply(block)
        if (fill) d.drawPath(path, Color.Black) else d.drawPath(path, Color.Black, style = line)
    }
    fun Path.m(x: Float, y: Float) = moveTo(x * k, y * k)
    fun Path.l(x: Float, y: Float) = lineTo(x * k, y * k)
    fun Path.q(a: Float, b: Float, x: Float, y: Float) = quadraticTo(a * k, b * k, x * k, y * k)
    fun seg(x1: Float, y1: Float, x2: Float, y2: Float) = d.drawLine(Color.Black, p(x1, y1), p(x2, y2), line.width, StrokeCap.Round)
    fun circle(x: Float, y: Float, r: Float, fill: Boolean = false) {
        if (fill) d.drawCircle(Color.Black, r * k, p(x, y)) else d.drawCircle(Color.Black, r * k, p(x, y), style = line)
    }
    fun rays(x: Float, y: Float, r1: Float, r2: Float, from: Int, to: Int, step: Int) {
        var a = from
        while (a <= to) {
            val t = Math.toRadians(a.toDouble())
            seg(x + r1 * cos(t).toFloat(), y + r1 * sin(t).toFloat(), x + r2 * cos(t).toFloat(), y + r2 * sin(t).toFloat())
            a += step
        }
    }
    fun bird(x: Float, y: Float, s: Float = 7f) = path { m(x - s, y - s * 0.3f); q(x - s * 0.4f, y - s * 0.8f, x, y); q(x + s * 0.4f, y - s * 0.8f, x + s, y - s * 0.3f) }
    fun star(x: Float, y: Float, s: Float = 4f) { seg(x - s, y, x + s, y); seg(x, y - s, x, y + s) }
    /** Solid white under its line, so a hill hides what's behind it. */
    fun hill(x1: Float, y1: Float, top: Float, topY: Float, x2: Float, y2: Float) {
        d.drawPath(Path().apply { m(x1, y1); q(top, topY, x2, y2); l(x2, 116f); l(x1, 116f); close() }, Color.White)
        path { m(x1, y1); q(top, topY, x2, y2) }
    }
    fun white(block: Path.() -> Unit) = d.drawPath(Path().apply(block), Color.White)
    fun waves(y: Float, from: Float, to: Float, step: Float = 30f) {
        var x = from
        while (x < to) { path { m(x, y); q(x + step / 4, y - 5, x + step / 2, y); q(x + step * 3 / 4, y + 5, x + step, y) }; x += step + 12 }
    }
    fun sheep(x: Float, y: Float) {
        white { m(x - 14, y + 1); l(x - 14, y - 12); l(x + 12, y - 16); l(x + 14, y + 1); close() }
        path {
            m(x - 13, y); q(x - 18, y - 6, x - 12, y - 10); q(x - 10, y - 17, x - 3, y - 14); q(x + 3, y - 18, x + 8, y - 13)
            q(x + 15, y - 12, x + 13, y - 5); q(x + 15, y + 1, x + 8, y + 1); l(x - 13, y)
        }
        circle(x + 16, y - 11, 4.5f, fill = true)
        seg(x - 7, y + 1, x - 7, y + 8); seg(x + 6, y + 1, x + 6, y + 8)
    }
}

private fun Pen.sunrise() {
    circle(180f, 92f, 24f)
    rays(180f, 92f, 32f, 44f, 190, 350, 20)
    bird(84f, 30f); bird(108f, 44f, 5f); bird(276f, 36f, 6f)
    hill(0f, 104f, 80f, 62f, 190f, 112f)
    hill(150f, 112f, 280f, 58f, 360f, 98f)
    seg(0f, 116f, 360f, 116f)
}

private fun Pen.sea() {
    path { m(140f, 88f); l(226f, 88f); q(222f, 104f, 204f, 106f); l(160f, 106f); q(146f, 104f, 140f, 88f) }
    seg(182f, 88f, 182f, 22f)
    path { m(186f, 26f); q(226f, 50f, 224f, 78f); l(186f, 78f); l(186f, 26f) }
    path { m(178f, 34f); q(150f, 56f, 150f, 78f); l(178f, 78f); l(178f, 34f) }
    circle(300f, 32f, 13f); rays(300f, 32f, 19f, 26f, 0, 330, 30)
    path { m(40f, 40f); q(46f, 26f, 60f, 32f); q(72f, 20f, 84f, 32f); q(98f, 32f, 96f, 42f); l(40f, 42f); q(34f, 42f, 40f, 40f) }
    waves(112f, 6f, 340f); waves(100f, 26f, 120f); waves(100f, 246f, 350f)
}

private fun Pen.shepherd() {
    hill(0f, 92f, 150f, 42f, 360f, 96f)
    sheep(116f, 80f); sheep(214f, 76f); sheep(282f, 92f)
    seg(58f, 76f, 58f, 112f); path { m(58f, 76f); q(58f, 62f, 70f, 66f); q(74f, 72f, 68f, 76f) }
    circle(308f, 26f, 11f); rays(308f, 26f, 16f, 22f, 0, 330, 30)
    bird(60f, 28f, 6f); bird(84f, 20f, 5f)
    seg(0f, 116f, 360f, 116f)
}

private fun Pen.olive() {
    path { m(170f, 112f); q(176f, 88f, 168f, 70f); m(190f, 112f); q(186f, 90f, 196f, 72f) }
    path {
        m(128f, 64f); q(114f, 50f, 132f, 40f); q(130f, 20f, 156f, 24f); q(176f, 6f, 198f, 24f)
        q(226f, 18f, 228f, 42f); q(246f, 52f, 230f, 66f); q(222f, 80f, 200f, 72f); q(180f, 84f, 160f, 72f); q(138f, 80f, 128f, 64f)
    }
    for ((x, y) in listOf(150f to 46f, 176f to 36f, 202f to 44f, 168f to 60f, 214f to 58f, 190f to 58f)) circle(x, y, 2.6f, fill = true)
    hill(0f, 112f, 90f, 84f, 170f, 112f); hill(190f, 112f, 280f, 84f, 360f, 110f)
    circle(58f, 34f, 12f); rays(58f, 34f, 18f, 25f, 0, 330, 30)
    bird(296f, 34f); seg(0f, 116f, 360f, 116f)
}

private fun Pen.lamp() {
    path { m(142f, 88f); l(204f, 88f); l(232f, 78f); q(230f, 94f, 206f, 98f); q(198f, 108f, 174f, 108f); q(148f, 108f, 142f, 88f) }
    path { m(142f, 92f); q(128f, 92f, 130f, 100f); q(132f, 106f, 150f, 104f) }
    path { m(228f, 70f); q(218f, 58f, 228f, 40f); q(240f, 58f, 228f, 70f) }
    rays(228f, 56f, 24f, 34f, 170, 370, 25)
    seg(70f, 112f, 290f, 112f)
    star(84f, 40f); star(300f, 32f); star(120f, 22f, 3f); star(330f, 66f, 3f); star(46f, 70f, 3f)
}

private fun Pen.dove() {
    path { m(142f, 58f); q(166f, 40f, 196f, 52f); q(214f, 56f, 224f, 44f); q(230f, 40f, 236f, 44f); l(246f, 48f); l(236f, 52f); q(230f, 74f, 196f, 78f); q(164f, 80f, 112f, 66f); q(130f, 64f, 142f, 58f) }
    path { m(176f, 50f); q(150f, 20f, 112f, 14f); q(130f, 34f, 158f, 50f) }
    path { m(190f, 50f); q(186f, 24f, 164f, 10f); q(176f, 34f, 176f, 50f) }
    circle(228f, 47f, 1.6f, fill = true)
    path { m(246f, 49f); q(262f, 52f, 270f, 62f) }
    path { m(262f, 54f); q(268f, 50f, 272f, 52f); q(268f, 56f, 262f, 54f) }
    path { m(266f, 60f); q(274f, 58f, 276f, 62f); q(270f, 64f, 266f, 60f) }
    hill(0f, 112f, 110f, 88f, 220f, 114f); hill(180f, 114f, 290f, 92f, 360f, 110f)
    seg(0f, 116f, 360f, 116f)
}

private fun Pen.mountain() {
    path { m(70f, 112f); l(150f, 34f); l(190f, 76f); l(216f, 52f); l(290f, 112f) }
    path { m(132f, 52f); l(144f, 60f); l(150f, 50f); l(160f, 60f); l(168f, 52f) }
    rays(150f, 34f, 12f, 26f, 215, 325, 22)
    bird(64f, 44f); bird(86f, 30f, 5f); bird(296f, 40f, 6f)
    seg(0f, 116f, 360f, 116f)
}

private fun Pen.night() {
    path { m(286f, 16f); q(254f, 30f, 272f, 62f); q(292f, 72f, 310f, 52f); q(278f, 56f, 286f, 16f) }
    for ((x, y) in listOf(44f to 26f, 90f to 50f, 130f to 20f, 176f to 40f, 214f to 16f, 332f to 28f, 236f to 58f, 22f to 62f)) star(x, y)
    for ((x, y) in listOf(68f to 16f, 152f to 62f, 340f to 72f, 112f to 72f)) star(x, y, 2.2f)
    hill(0f, 104f, 90f, 74f, 200f, 112f); hill(160f, 112f, 280f, 80f, 360f, 100f)
    white { m(96f, 116f); l(96f, 90f); l(116f, 74f); l(136f, 90f); l(136f, 116f); close() }
    path { m(96f, 116f); l(96f, 90f); l(116f, 74f); l(136f, 90f); l(136f, 116f) }
    seg(92f, 93f, 116f, 74f)
    path(fill = true) { m(110f, 94f); l(122f, 94f); l(122f, 106f); l(110f, 106f) }
    seg(0f, 116f, 360f, 116f)
}

/** Today's drawing: one for each day of the week, and the night sky in the [evening]. */
@Composable
fun Scene(date: LocalDate, evening: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(92.dp).semantics { contentDescription = Words.of(R.string.ui_pen_drawing_for_today) }) {
        val pen = Pen(this)
        // The sheet, centred; its ground runs on to both edges of the screen.
        translate(left = (size.width - 360f * pen.k) / 2) {
            if (evening) pen.night() else when (date.dayOfWeek.value) {
                1 -> pen.sunrise()
                2 -> pen.sea()
                3 -> pen.shepherd()
                4 -> pen.olive()
                5 -> pen.dove()
                6 -> pen.mountain()
                else -> pen.lamp()
            }
        }
        val ground = 116f * pen.k
        if (evening || date.dayOfWeek.value != 2 && date.dayOfWeek.value != 7) drawLine(Color.Black, Offset(0f, ground), Offset(size.width, ground), pen.line.width, StrokeCap.Round)
    }
}

/** A small ornament between things: a line, a diamond, a line. */
@Composable
fun Flourish(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.width(120.dp).height(12.dp)) {
            val y = size.height / 2
            val w = 1.5.dp.toPx()
            val c = size.width / 2
            val s = 4.dp.toPx()
            drawLine(Color.Black, Offset(0f, y), Offset(c - 12.dp.toPx(), y), w, StrokeCap.Round)
            drawLine(Color.Black, Offset(c + 12.dp.toPx(), y), Offset(size.width, y), w, StrokeCap.Round)
            drawPath(Path().apply { moveTo(c, y - s); lineTo(c + s, y); lineTo(c, y + s); lineTo(c - s, y); close() }, Color.Black)
        }
    }
}

/** A row's picture: the morning sun, or a crescent and a star. */
@Composable
fun DayGlyph(evening: Boolean, size: Dp = 44.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.dp.toPx()
        val line = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (evening) {
            drawPath(Path().apply {
                moveTo(s * 0.58f, s * 0.12f); quadraticTo(s * 0.14f, s * 0.26f, s * 0.26f, s * 0.64f); quadraticTo(s * 0.46f, s * 0.94f, s * 0.82f, s * 0.68f)
                quadraticTo(s * 0.4f, s * 0.66f, s * 0.58f, s * 0.12f)
            }, Color.Black, style = line)
            drawLine(Color.Black, Offset(s * 0.7f, s * 0.26f), Offset(s * 0.7f, s * 0.42f), w, StrokeCap.Round)
            drawLine(Color.Black, Offset(s * 0.62f, s * 0.34f), Offset(s * 0.78f, s * 0.34f), w, StrokeCap.Round)
        } else {
            val c = Offset(s / 2, s * 0.62f)
            drawArc(Color.Black, 180f, 180f, false, Offset(c.x - s * 0.2f, c.y - s * 0.2f), Size(s * 0.4f, s * 0.4f), style = line)
            drawLine(Color.Black, Offset(s * 0.08f, c.y), Offset(s * 0.92f, c.y), w, StrokeCap.Round)
            for (a in listOf(200, 235, 270, 305, 340)) {
                val t = Math.toRadians(a.toDouble())
                drawLine(Color.Black, Offset(c.x + s * 0.29f * cos(t).toFloat(), c.y + s * 0.29f * sin(t).toFloat()),
                    Offset(c.x + s * 0.4f * cos(t).toFloat(), c.y + s * 0.4f * sin(t).toFloat()), w, StrokeCap.Round)
            }
            drawLine(Color.Black, Offset(s * 0.28f, s * 0.78f), Offset(s * 0.72f, s * 0.78f), w, StrokeCap.Round)
        }
    }
}

/** A ticked list: a plan. */
@Composable
fun PlanGlyph(size: Dp = 44.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.dp.toPx()
        val line = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
        drawRoundRect(Color.Black, Offset(s * 0.16f, s * 0.1f), Size(s * 0.68f, s * 0.8f), androidx.compose.ui.geometry.CornerRadius(s * 0.1f), style = line)
        drawPath(Path().apply { moveTo(s * 0.32f, s * 0.5f); lineTo(s * 0.45f, s * 0.63f); lineTo(s * 0.69f, s * 0.36f) }, Color.Black, style = line)
    }
}

/** The tabs' little icons, on Phone's 1.7 dp line; [on] is the chosen tab's solid look. */
@Composable
fun HomeTabGlyph(on: Boolean) {
    Canvas(Modifier.size(16.dp)) {
        val s = size.width
        val body = Path().apply {
            moveTo(s * 0.5f, s * 0.08f); lineTo(s * 0.94f, s * 0.46f); lineTo(s * 0.8f, s * 0.46f); lineTo(s * 0.8f, s * 0.92f)
            lineTo(s * 0.2f, s * 0.92f); lineTo(s * 0.2f, s * 0.46f); lineTo(s * 0.06f, s * 0.46f); close()
        }
        if (on) drawPath(body, Color.Black)
        drawPath(body, Color.Black, style = Stroke(1.7.dp.toPx(), join = StrokeJoin.Round))
    }
}

@Composable
fun SearchTabGlyph() {
    Canvas(Modifier.size(16.dp)) {
        val s = size.width
        val w = 1.7.dp.toPx()
        drawCircle(Color.Black, s * 0.32f, Offset(s * 0.42f, s * 0.42f), style = Stroke(w))
        drawLine(Color.Black, Offset(s * 0.66f, s * 0.66f), Offset(s * 0.94f, s * 0.94f), w, StrokeCap.Round)
    }
}
