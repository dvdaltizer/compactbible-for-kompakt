package app.kompakt.bible.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mudita.mmd.components.text.TextMMD

/*
 * Line glyphs drawn to one stroke weight, as the other Kompakt apps' icons. The reader's bar uses the Phone tabs'
 * 1.7 dp line at 20 dp; header icons are 28 dp at 8.5% of their size.
 */

private fun DrawScope.ink(w: Float) = Stroke(width = w, cap = StrokeCap.Round, join = StrokeJoin.Round)

/** A bookmark ribbon: drawn in line, or solid when kept. */
@Composable
fun BookmarkGlyph(filled: Boolean = false, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val ribbon = Path().apply {
            moveTo(s * 0.26f, s * 0.1f); lineTo(s * 0.74f, s * 0.1f); lineTo(s * 0.74f, s * 0.9f)
            lineTo(s * 0.5f, s * 0.7f); lineTo(s * 0.26f, s * 0.9f); close()
        }
        if (filled) drawPath(ribbon, Color.Black)
        drawPath(ribbon, Color.Black, style = ink(if (size > 24.dp) s * 0.085f else 1.7.dp.toPx()))
    }
}

/**
 * A highlighter leaning on the stroke it has just drawn; [struck] through, it takes one away. All black: the grey band
 * the first one had (an A on a pale stroke) was too faint to see on the Kompakt.
 */
@Composable
fun HighlightGlyph(struck: Boolean = false, size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = if (size > 24.dp) s * 0.085f else 1.7.dp.toPx()
        // The stroke, as thick as a marker's.
        drawRoundRect(Color.Black, Offset(s * 0.04f, s * 0.82f), Size(s * 0.92f, s * 0.15f), CornerRadius(s * 0.04f))
        val barrel = Path().apply {
            moveTo(s * 0.40f, s * 0.44f); lineTo(s * 0.72f, s * 0.08f); lineTo(s * 0.94f, s * 0.28f); lineTo(s * 0.60f, s * 0.62f); close()
        }
        // Its chisel tip, flat on the stroke.
        val tip = Path().apply {
            moveTo(s * 0.40f, s * 0.44f); lineTo(s * 0.60f, s * 0.62f); lineTo(s * 0.44f, s * 0.74f); lineTo(s * 0.24f, s * 0.74f); close()
        }
        drawPath(barrel, Color.Black, style = ink(w))
        drawPath(tip, Color.Black, style = ink(w))
        if (struck) {
            // White either side of the line, so it reads as struck through and not as part of the pen.
            drawLine(Color.White, Offset(s * 0.08f, s * 0.06f), Offset(s * 0.92f, s * 0.9f), w * 2.6f, StrokeCap.Round)
            drawLine(Color.Black, Offset(s * 0.08f, s * 0.06f), Offset(s * 0.92f, s * 0.9f), w, StrokeCap.Round)
        }
    }
}

/** Mudita's pencil, as in Notes' header: a note. */
@Composable
fun PencilGlyph(size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = if (size > 24.dp) s * 0.085f else 1.7.dp.toPx()
        val body = Path().apply {
            moveTo(s * 0.62f, s * 0.12f); lineTo(s * 0.88f, s * 0.38f); lineTo(s * 0.34f, s * 0.92f)
            lineTo(s * 0.08f, s * 0.92f); lineTo(s * 0.08f, s * 0.66f); close()
        }
        drawPath(body, Color.Black, style = ink(w))
        drawLine(Color.Black, Offset(s * 0.5f, s * 0.24f), Offset(s * 0.76f, s * 0.5f), w)
    }
}

/** Two pages, one over the other: copy. */
@Composable
fun CopyGlyph(size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 1.7.dp.toPx()
        val r = CornerRadius(s * 0.1f)
        drawRoundRect(Color.Black, Offset(s * 0.3f, s * 0.06f), Size(s * 0.6f, s * 0.64f), r, style = ink(w))
        drawRoundRect(Color.White, Offset(s * 0.1f, s * 0.3f), Size(s * 0.6f, s * 0.64f), r)
        drawRoundRect(Color.Black, Offset(s * 0.1f, s * 0.3f), Size(s * 0.6f, s * 0.64f), r, style = ink(w))
    }
}

/** A box with an arrow leaving it: share. */
@Composable
fun ShareGlyph(size: Dp = 20.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 1.7.dp.toPx()
        val box = Path().apply {
            moveTo(s * 0.34f, s * 0.38f); lineTo(s * 0.14f, s * 0.38f); lineTo(s * 0.14f, s * 0.94f)
            lineTo(s * 0.86f, s * 0.94f); lineTo(s * 0.86f, s * 0.38f); lineTo(s * 0.66f, s * 0.38f)
        }
        drawPath(box, Color.Black, style = ink(w))
        drawLine(Color.Black, Offset(s * 0.5f, s * 0.64f), Offset(s * 0.5f, s * 0.04f), w, StrokeCap.Round)
        drawLine(Color.Black, Offset(s * 0.3f, s * 0.22f), Offset(s * 0.5f, s * 0.04f), w, StrokeCap.Round)
        drawLine(Color.Black, Offset(s * 0.7f, s * 0.22f), Offset(s * 0.5f, s * 0.04f), w, StrokeCap.Round)
    }
}

/** A speaker with two waves: listen. */
@Composable
fun SpeakerGlyph(size: Dp = 28.dp, waves: Boolean = true) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = s * 0.085f
        val body = Path().apply {
            moveTo(s * 0.1f, s * 0.38f); lineTo(s * 0.26f, s * 0.38f); lineTo(s * 0.48f, s * 0.18f)
            lineTo(s * 0.48f, s * 0.82f); lineTo(s * 0.26f, s * 0.62f); lineTo(s * 0.1f, s * 0.62f); close()
        }
        drawPath(body, Color.Black, style = ink(w))
        // Without its sound waves, it's the speaker turned off.
        if (waves) {
            drawArc(Color.Black, -45f, 90f, false, Offset(s * 0.42f, s * 0.32f), Size(s * 0.24f, s * 0.36f), style = ink(w))
            drawArc(Color.Black, -50f, 100f, false, Offset(s * 0.4f, s * 0.16f), Size(s * 0.48f, s * 0.68f), style = ink(w))
        }
    }
}

/** "Aa": text size and type. */
@Composable
fun TextGlyph(size: Dp = 28.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        // An icon, so its letters keep their size whatever the phone's text size is (at the largest, "Aa" was cut to "A").
        TextMMD("Aa", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { (size * 0.72f).toSp() }, maxLines = 1)
    }
}

/** Notes' magnifier: search. */
@Composable
fun SearchGlyph(size: Dp = 28.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = s * 0.085f
        val r = s * 0.28f
        drawCircle(Color.Black, r, Offset(s * 0.42f, s * 0.42f), style = Stroke(w))
        drawLine(Color.Black, Offset(s * 0.62f, s * 0.62f), Offset(s * 0.88f, s * 0.88f), w, StrokeCap.Round)
    }
}

/** ▶ or ❚❚, solid, as Clearcast's player. */
@Composable
fun PlayPauseIcon(playing: Boolean, size: Dp = 40.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        if (playing) {
            val w = s * 0.22f
            val h = s * 0.7f
            val top = (s - h) / 2
            drawRoundRect(Color.Black, Offset(s * 0.2f, top), Size(w, h), CornerRadius(w * 0.2f))
            drawRoundRect(Color.Black, Offset(s * 0.58f, top), Size(w, h), CornerRadius(w * 0.2f))
        } else {
            val p = Path().apply { moveTo(s * 0.25f, s * 0.12f); lineTo(s * 0.88f, s * 0.5f); lineTo(s * 0.25f, s * 0.88f); close() }
            drawPath(p, Color.Black)
        }
    }
}

/** |◀ or ▶|: the verse before or after. */
@Composable
fun StepIcon(forward: Boolean, size: Dp = 30.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = s * 0.1f
        val tri = Path().apply {
            if (forward) { moveTo(s * 0.18f, s * 0.2f); lineTo(s * 0.7f, s * 0.5f); lineTo(s * 0.18f, s * 0.8f) }
            else { moveTo(s * 0.82f, s * 0.2f); lineTo(s * 0.3f, s * 0.5f); lineTo(s * 0.82f, s * 0.8f) }
            close()
        }
        drawPath(tri, Color.Black)
        val x = if (forward) s * 0.8f else s * 0.2f
        drawLine(Color.Black, Offset(x, s * 0.2f), Offset(x, s * 0.8f), w, StrokeCap.Round)
    }
}

/** ✕. */
@Composable
fun CloseGlyph(size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.25.dp.toPx()
        drawLine(Color.Black, Offset(s * 0.15f, s * 0.15f), Offset(s * 0.85f, s * 0.85f), w, StrokeCap.Round)
        drawLine(Color.Black, Offset(s * 0.85f, s * 0.15f), Offset(s * 0.15f, s * 0.85f), w, StrokeCap.Round)
    }
}

/** An open book with a cross on its spine page: empty states and the Bible. */
@Composable
fun BibleGlyph(size: Dp = 64.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.25.dp.toPx()
        val left = Path().apply {
            moveTo(s * 0.5f, s * 0.24f); quadraticTo(s * 0.32f, s * 0.14f, s * 0.08f, s * 0.18f); lineTo(s * 0.08f, s * 0.8f)
            quadraticTo(s * 0.32f, s * 0.76f, s * 0.5f, s * 0.86f)
        }
        val right = Path().apply {
            moveTo(s * 0.5f, s * 0.24f); quadraticTo(s * 0.68f, s * 0.14f, s * 0.92f, s * 0.18f); lineTo(s * 0.92f, s * 0.8f)
            quadraticTo(s * 0.68f, s * 0.76f, s * 0.5f, s * 0.86f)
        }
        drawPath(left, Color.Black, style = ink(w)); drawPath(right, Color.Black, style = ink(w))
        drawLine(Color.Black, Offset(s * 0.5f, s * 0.24f), Offset(s * 0.5f, s * 0.86f), w)
        drawLine(Color.Black, Offset(s * 0.71f, s * 0.32f), Offset(s * 0.71f, s * 0.62f), w, StrokeCap.Round)
        drawLine(Color.Black, Offset(s * 0.63f, s * 0.41f), Offset(s * 0.79f, s * 0.41f), w, StrokeCap.Round)
    }
}

/** A circle with a tick: done. */
@Composable
fun DoneGlyph(done: Boolean, size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.25.dp.toPx()
        if (done) drawCircle(Color.Black, s / 2) else drawCircle(Color.Black, s / 2 - w / 2, style = Stroke(w))
        if (done) {
            drawLine(Color.White, Offset(s * 0.27f, s * 0.52f), Offset(s * 0.44f, s * 0.68f), w, StrokeCap.Round)
            drawLine(Color.White, Offset(s * 0.44f, s * 0.68f), Offset(s * 0.74f, s * 0.36f), w, StrokeCap.Round)
        }
    }
}

/** Sound bars: the speed and audio settings. */
@Composable
fun SpeedGlyph(size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.dp.toPx()
        for ((x, h) in listOf(0.16f to 0.3f, 0.38f to 0.7f, 0.62f to 0.46f, 0.84f to 0.2f))
            drawLine(Color.Black, Offset(s * x, s * (0.5f - h / 2)), Offset(s * x, s * (0.5f + h / 2)), w, StrokeCap.Round)
    }
}

/** A clock: the sleep timer. */
@Composable
fun TimerGlyph(size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.dp.toPx()
        drawCircle(Color.Black, s / 2 - w, style = Stroke(w))
        drawLine(Color.Black, Offset(s / 2, s * 0.26f), Offset(s / 2, s / 2), w, StrokeCap.Round)
        drawLine(Color.Black, Offset(s / 2, s / 2), Offset(s * 0.68f, s * 0.6f), w, StrokeCap.Round)
    }
}

/** A closed book, line-drawn, for bars and tabs: the Bible. */
@Composable
fun SmallBookGlyph(size: Dp = 26.dp, line: Dp = 2.dp, filled: Boolean = false) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = line.toPx()
        val cover = Path().apply {
            moveTo(s * 0.16f, s * 0.78f); lineTo(s * 0.16f, s * 0.2f); quadraticTo(s * 0.16f, s * 0.08f, s * 0.28f, s * 0.08f)
            lineTo(s * 0.86f, s * 0.08f); lineTo(s * 0.86f, s * 0.66f); lineTo(s * 0.28f, s * 0.66f)
            quadraticTo(s * 0.16f, s * 0.66f, s * 0.16f, s * 0.78f)
        }
        if (filled) drawPath(cover, Color.Black)
        drawPath(cover, Color.Black, style = ink(w))
        val pages = Path().apply {
            moveTo(s * 0.16f, s * 0.78f); quadraticTo(s * 0.16f, s * 0.92f, s * 0.28f, s * 0.92f); lineTo(s * 0.86f, s * 0.92f); lineTo(s * 0.86f, s * 0.66f)
        }
        drawPath(pages, Color.Black, style = ink(w))
        val c = if (filled) Color.White else Color.Black
        drawLine(c, Offset(s * 0.52f, s * 0.2f), Offset(s * 0.52f, s * 0.54f), w, StrokeCap.Round)
        drawLine(c, Offset(s * 0.41f, s * 0.31f), Offset(s * 0.63f, s * 0.31f), w, StrokeCap.Round)
    }
}

/** Headphones, for the Connect square. */
@Composable
fun HeadphonesGlyph(size: Dp = 22.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 1.9.dp.toPx()
        drawArc(Color.Black, 180f, 180f, false, Offset(s * 0.12f, s * 0.14f), Size(s * 0.76f, s * 0.76f), style = ink(w))
        drawRoundRect(Color.Black, Offset(s * 0.06f, s * 0.52f), Size(s * 0.2f, s * 0.34f), CornerRadius(s * 0.06f))
        drawRoundRect(Color.Black, Offset(s * 0.74f, s * 0.52f), Size(s * 0.2f, s * 0.34f), CornerRadius(s * 0.06f))
    }
}

/** The phone's edge with its two side keys. */
@Composable
fun SideKeyGlyph(size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.dp.toPx()
        drawRoundRect(Color.Black, Offset(s * 0.26f, s * 0.06f), Size(s * 0.42f, s * 0.88f), CornerRadius(s * 0.08f), style = ink(w))
        drawLine(Color.Black, Offset(s * 0.82f, s * 0.26f), Offset(s * 0.82f, s * 0.44f), w, StrokeCap.Round)
        drawLine(Color.Black, Offset(s * 0.82f, s * 0.54f), Offset(s * 0.82f, s * 0.72f), w, StrokeCap.Round)
    }
}

/** A circle with a question mark. */
@Composable
fun HelpGlyph(size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.dp.toPx()
        drawCircle(Color.Black, s * 0.42f, style = ink(w))
        drawPath(Path().apply { moveTo(s * 0.37f, s * 0.4f); quadraticTo(s * 0.38f, s * 0.26f, s * 0.5f, s * 0.26f); quadraticTo(s * 0.64f, s * 0.27f, s * 0.63f, s * 0.4f)
            quadraticTo(s * 0.62f, s * 0.48f, s * 0.5f, s * 0.54f); lineTo(s * 0.5f, s * 0.6f) }, Color.Black, style = ink(w))
        drawCircle(Color.Black, w * 0.7f, Offset(s * 0.5f, s * 0.73f))
    }
}

/** A circle with an i, as Crash Reporting's. */
@Composable
fun InfoGlyph(size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.dp.toPx()
        drawCircle(Color.Black, s * 0.42f, style = ink(w))
        drawCircle(Color.Black, w * 0.7f, Offset(s * 0.5f, s * 0.3f))
        drawLine(Color.Black, Offset(s * 0.5f, s * 0.46f), Offset(s * 0.5f, s * 0.72f), w, StrokeCap.Round)
    }
}


/** A mug of coffee: a cup with a handle and two wisps of steam. For Buy me a coffee. */
@Composable
fun CupGlyph(size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val s = this.size.width
        val w = 2.dp.toPx()
        drawPath(Path().apply {
            moveTo(s * 0.14f, s * 0.42f); lineTo(s * 0.70f, s * 0.42f); lineTo(s * 0.70f, s * 0.72f)
            quadraticTo(s * 0.70f, s * 0.88f, s * 0.54f, s * 0.88f); lineTo(s * 0.30f, s * 0.88f)
            quadraticTo(s * 0.14f, s * 0.88f, s * 0.14f, s * 0.72f); close()
        }, Color.Black, style = ink(w))
        drawPath(Path().apply {
            moveTo(s * 0.70f, s * 0.50f); quadraticTo(s * 0.90f, s * 0.50f, s * 0.90f, s * 0.62f)
            quadraticTo(s * 0.90f, s * 0.74f, s * 0.70f, s * 0.74f)
        }, Color.Black, style = ink(w))
        for (x in floatArrayOf(0.34f, 0.52f)) drawPath(Path().apply {
            moveTo(s * x, s * 0.32f); quadraticTo(s * (x - 0.07f), s * 0.24f, s * x, s * 0.18f)
            quadraticTo(s * (x + 0.07f), s * 0.12f, s * x, s * 0.05f)
        }, Color.Black, style = ink(w))
    }
}
