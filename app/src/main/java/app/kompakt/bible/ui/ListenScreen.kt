package app.kompakt.bible.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kompakt.bible.BibleApp
import app.kompakt.bible.R
import app.kompakt.bible.Words
import app.kompakt.bible.audio.Headphones
import app.kompakt.bible.data.Canon
import app.kompakt.bible.data.Ref
import com.mudita.mmd.components.text.TextMMD
import kotlin.math.abs

private enum class Panel { Audio, Sleep }

/**
 * The Bible read aloud, as Clearbooks' and Clearcast's players: where it is, play and pause, and along the foot Audio
 * (speed, headphones), Sleep and Read along. Nothing ticks: the screen changes only when the verse does.
 */
@Composable
fun ListenScreen(nav: Nav) {
    val a by BibleApp.audio.state.collectAsState()
    val settings by BibleApp.settings.values.collectAsState()
    if (!a.active) {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    var panel by remember { mutableStateOf<Panel?>(null) }
    BackHandler(panel != null) { panel = null }
    val name = remember(a.book) { BibleApp.bible()?.name(a.book) ?: Canon.name(a.book) }
    val last = remember(a.book, a.chapter, a.esv, a.verse > 0) { BibleApp.audio.lastVerse(a.book, a.chapter, a.esv) }
        .let { l -> a.passage?.takeIf { it.part && !it.toEnd && l > 0 }?.last ?: l }
    // Where the bar begins: verse 1, or the first of a plan's few verses.
    val first = maxOf(1, a.passage?.first ?: 1)
    val title = "${Canon.single(name, a.book)} ${a.chapter}"
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().height(Space.Header).padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                BackSlot({ nav.back() })
                Column(Modifier.weight(1f).padding(end = Space.Margin)) {
                    TextMMD(if (a.esv) "English Standard Version" else "Berean Standard Bible", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    TextMMD(Words.of(if (a.esv) R.string.listen_from_crossway else R.string.listen_read_by_bob_hays), style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
                }
            }
            Box(Modifier.fillMaxWidth().height(Space.Rule).background(Color.Black))
            // Where the reading is: the chapter, big, with the chapters either side a tap away.
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Space.Margin), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                BibleGlyph(72.dp)
                Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                    PressIcon(Words.of(R.string.listen_chapter_before), { BibleApp.audio.chapter(false) }) { Arrow(false) }
                    TextMMD(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, fontSize = 30.sp, textAlign = TextAlign.Center,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    PressIcon(Words.of(R.string.listen_chapter_after), { BibleApp.audio.chapter(true) }) { Arrow(true) }
                }
                TextMMD(a.error?.let { Words.of(R.string.listen_error_tap_play, it) } ?: when {
                    a.waiting -> Words.of(R.string.listen_loading)
                    a.verse > 0 && last > 0 -> Words.of(R.string.listen_verse_of, a.verse, last)
                    a.esv -> Words.of(if (a.playing) R.string.listen_reading else R.string.listen_paused)
                    else -> " "
                }, style = MaterialTheme.typography.titleMedium, fontSize = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                // How far through the chapter: moves a step with each verse.
                // Crossway's recording has no verse times of its own: until they're placed, no bar, and its steps are 15 seconds.
                // Tap along it to go to that verse. The ESV's shows once its verses are placed.
                if (!a.esv || last > 0) Box(Modifier.padding(top = 1.dp).fillMaxWidth().height(48.dp)
                    .pointerInput(first, last) { detectTapGestures { at -> if (last >= first) BibleApp.audio.toVerse(first + (at.x / size.width * (last - first + 1)).toInt().coerceIn(0, last - first)) } }
                    .semantics { contentDescription = Words.of(R.string.listen_verse_bar_description, a.verse, last) },
                    contentAlignment = Alignment.Center) {
                    Meter(if (last >= first) (a.verse - first + 1).coerceAtLeast(0).toFloat() / (last - first + 1) else 0f)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Key(Words.of(if (a.esv && a.verse == 0) R.string.listen_back_15_seconds else R.string.listen_verse_before), { BibleApp.audio.step(false) }) { StepIcon(false, 40.dp) }
                Key(Words.of(if (a.error != null) R.string.common_try_again else if (a.playing) R.string.listen_pause else R.string.listen_play), { BibleApp.audio.toggle() }) { RoundKey(a.playing) }
                Key(Words.of(if (a.esv && a.verse == 0) R.string.listen_ahead_15_seconds else R.string.listen_verse_after), { BibleApp.audio.step(true) }) { StepIcon(true, 40.dp) }
            }
            Box(Modifier.fillMaxWidth().height(2.25.dp).background(Color.Black))
            Row(Modifier.fillMaxWidth().height(68.dp), verticalAlignment = Alignment.CenterVertically) {
                Cell(Words.of(R.string.listen_audio), if (abs(settings.audioSpeed - 1f) > 0.01f) speedText(settings.audioSpeed) else Words.of(R.string.listen_audio), { panel = Panel.Audio }) { SpeedGlyph() }
                Cell(Words.of(R.string.listen_sleep_timer), when {
                    a.sleepChapter -> Words.of(R.string.listen_sleep_end_of_chapter_short)
                    a.sleepAt != null -> Words.of(R.string.listen_sleep_on)
                    else -> Words.of(R.string.listen_sleep)
                }, { panel = Panel.Sleep }) { TimerGlyph() }
                Cell(Words.of(R.string.listen_read_along), Words.of(R.string.listen_read_along), {
                    // A plan's day being read aloud opens as that day, with its own verses.
                    nav.passage(Ref(a.book, a.chapter, maxOf(1, a.verse)), plan = settings.planId.takeIf { a.passage != null && it.isNotEmpty() }?.let { it to settings.planDay })
                }) { SmallBookGlyph() }
                Cell(Words.of(R.string.listen_stop_listening), Words.of(R.string.listen_stop), { BibleApp.audio.stop() }) { CloseGlyph(22.dp) }
            }
        }
        panel?.let { p ->
            Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { panel = null }) {
                val shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.White, shape).border(2.dp, Color.Black, shape)
                    .clickable(remember { MutableInteractionSource() }, indication = null) {}
                    .padding(start = Space.Margin, end = Space.Margin, top = 14.dp, bottom = 12.dp)) {
                    when (p) {
                        Panel.Audio -> AudioPanel(settings.audioSpeed, settings.smartSpeed)
                        Panel.Sleep -> SleepPanel { panel = null }
                    }
                }
            }
        }
    }
}

/** Recordings' big key: a black disc in a ring, the symbol white. */
@Composable
private fun RoundKey(playing: Boolean) {
    Canvas(Modifier.size(84.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.width / 2
        drawCircle(Color.Black, r - 1.5.dp.toPx(), c, style = Stroke(3.dp.toPx()))
        drawCircle(Color.Black, r - 7.dp.toPx(), c)
        val s = r * 0.42f
        if (playing) for (x in listOf(c.x - s * 0.72f, c.x + s * 0.24f))
            drawRoundRect(Color.White, Offset(x, c.y - s), Size(s * 0.48f, s * 2), androidx.compose.ui.geometry.CornerRadius(s * 0.1f))
        else drawPath(androidx.compose.ui.graphics.Path().apply { moveTo(c.x - s * 0.7f, c.y - s); lineTo(c.x + s, c.y); lineTo(c.x - s * 0.7f, c.y + s); close() }, Color.White)
    }
}

fun speedText(s: Float): String = String.format(java.util.Locale.US, "%.2f", s).trimEnd('0').trimEnd('.') + "×"

private fun setSpeed(s: Float) {
    val v = (Math.round(s * 10) / 10f).coerceIn(0.5f, 2.5f)
    BibleApp.settings.update { it.copy(audioSpeed = v) }
    BibleApp.audio.speed(v)
}

/** Speed and headphones, as the Audio sheet in Clearbooks and Clearcast. */
@Composable
private fun ColumnScope.AudioPanel(speed: Float, smart: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextMMD(Words.of(R.string.listen_audio), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.weight(1f))
        for (s in listOf(1f, 1.2f, 1.5f)) {
            val chosen = abs(speed - s) < 0.01f
            Column(Modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { setSpeed(s) }
                .semantics { selected = chosen }.padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                TextMMD(if (s == 1f) Words.of(R.string.listen_speed_normal) else speedText(s), style = MaterialTheme.typography.bodyMedium, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                Box(Modifier.padding(top = 4.dp).width(36.dp).height(3.dp).background(if (chosen) Color.Black else Color.White))
            }
        }
    }
    Dotted(Modifier.padding(vertical = 2.dp))
    HeadphonesRow()
    Dotted(Modifier.padding(vertical = 2.dp))
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        TextMMD(Words.of(R.string.listen_speed), style = MaterialTheme.typography.bodyMedium, fontSize = 20.sp, modifier = Modifier.weight(1f))
        SquareKey(Words.of(R.string.listen_slower), { setSpeed(speed - 0.1f) }, "−")
        TextMMD(if (abs(speed - 1f) < 0.01f) Words.of(R.string.listen_speed_normal) else speedText(speed), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center, modifier = Modifier.width(76.dp))
        SquareKey(Words.of(R.string.listen_faster), { setSpeed(speed + 0.1f) }, "+")
    }
    Dotted(Modifier.padding(vertical = 2.dp))
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Switch) {
        BibleApp.settings.update { it.copy(smartSpeed = !smart) }
        BibleApp.audio.smartSpeed(!smart)
    }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            TextMMD(Words.of(R.string.listen_smart_speed), style = MaterialTheme.typography.bodyMedium, fontSize = 20.sp)
            TextMMD(Words.of(R.string.listen_shorter_silences), style = MaterialTheme.typography.labelSmall)
        }
        TextMMD(Words.of(if (smart) R.string.listen_smart_speed_on else R.string.listen_smart_speed_off), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
}

/** Headphones and a Connect square like MuditaOS's Manage Device: Android lets only the system connect a headset. */
@Composable
private fun HeadphonesRow() {
    val ctx = LocalContext.current
    val resumed by BibleApp.resumed.collectAsState()
    var changes by remember { mutableIntStateOf(0) }
    val state = remember(changes, resumed) { Headphones.state(ctx) }
    DisposableEffect(Unit) {
        val audio = ctx.getSystemService(android.media.AudioManager::class.java)
        val watch = object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out android.media.AudioDeviceInfo>?) { changes++ }
            override fun onAudioDevicesRemoved(removed: Array<out android.media.AudioDeviceInfo>?) { changes++ }
        }
        audio?.registerAudioDeviceCallback(watch, android.os.Handler(android.os.Looper.getMainLooper()))
        onDispose { audio?.unregisterAudioDeviceCallback(watch) }
    }
    // Asked only when Connect is first tapped; refused still gets you to Bluetooth and USB.
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        changes++
        Headphones.open(ctx, if (granted) Headphones.state(ctx).address else null)
    }
    val readable = Headphones.canRead(ctx)
    val detail = when {
        state.name != null -> state.name + " · " + Words.of(if (state.connected) R.string.listen_headphones_connected else R.string.listen_headphones_not_connected)
        !readable -> "Bluetooth"
        state.known == 0 -> Words.of(R.string.listen_headphones_none_paired)
        else -> Words.many(R.plurals.listen_headphones_paired, state.known, state.known)
    }
    // The button's word, and its whole name for a screen reader.
    val (actionId, actionDescriptionId) = when {
        state.connected -> R.string.listen_headphones_manage to R.string.listen_headphones_manage_description
        readable && state.known == 0 -> R.string.listen_headphones_pair to R.string.listen_headphones_pair_description
        else -> R.string.listen_headphones_connect to R.string.listen_headphones_connect_description
    }
    val action = Words.of(actionId)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            TextMMD(Words.of(R.string.listen_headphones), style = MaterialTheme.typography.bodyMedium, fontSize = 20.sp)
            TextMMD(detail, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val shape = RoundedCornerShape(10.dp)
        Column(Modifier.widthIn(min = 64.dp).clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button) {
            if (Headphones.canRead(ctx)) Headphones.open(ctx, state.address) else ask.launch(android.Manifest.permission.BLUETOOTH_CONNECT)
        }.semantics(mergeDescendants = true) { contentDescription = Words.of(actionDescriptionId) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(36.dp).clip(shape).border(2.dp, Color.Black, shape), contentAlignment = Alignment.Center) { HeadphonesGlyph() }
            TextMMD(action, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun ColumnScope.SleepPanel(close: () -> Unit) {
    val a by BibleApp.audio.state.collectAsState()
    TextMMD(Words.of(R.string.listen_sleep_timer), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, fontSize = 22.sp, modifier = Modifier.padding(vertical = 8.dp))
    Dotted()
    for (m in listOf(5, 10, 15, 30, 60)) Choice(if (m == 60) Words.of(R.string.listen_sleep_in_1_hour) else Words.many(R.plurals.listen_sleep_in_minutes, m, m)) { BibleApp.audio.sleep(m); close() }
    Choice(Words.of(R.string.listen_sleep_end_of_chapter), a.sleepChapter) { BibleApp.audio.sleepAtChapterEnd(); close() }
    if (a.sleepAt != null || a.sleepChapter) Choice(Words.of(R.string.listen_sleep_turn_off)) { BibleApp.audio.sleep(null); close() }
}

@Composable
private fun Choice(label: String, bold: Boolean = false, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart) {
        TextMMD(label, style = MaterialTheme.typography.bodyMedium, fontSize = 20.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
    }
    Dotted()
}

@Composable
private fun SquareKey(description: String, onClick: () -> Unit, glyph: String) {
    val shape = RoundedCornerShape(10.dp)
    Box(Modifier.size(48.dp).clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(36.dp).clip(shape).border(2.dp, Color.Black, shape), contentAlignment = Alignment.Center) {
            TextMMD(glyph, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Key(label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(Modifier.clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }.padding(10.dp), contentAlignment = Alignment.Center) { icon() }
}

@Composable
private fun RowScope.Cell(description: String, label: String, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Column(Modifier.weight(1f).fillMaxHeight().clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
        .semantics(mergeDescendants = true) { contentDescription = description }, horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { icon() }
        TextMMD(label, style = MaterialTheme.typography.labelMedium, fontSize = 14.sp, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
    }
}

/** ‹ or ›, larger than a row's. */
@Composable
private fun Arrow(forward: Boolean) {
    Canvas(Modifier.size(14.dp, 24.dp)) {
        val w = 2.25.dp.toPx()
        val (a, b) = if (forward) w to size.width - w else size.width - w to w
        drawLine(Color.Black, Offset(a, w), Offset(b, size.height / 2), w, StrokeCap.Round)
        drawLine(Color.Black, Offset(b, size.height / 2), Offset(a, size.height - w), w, StrokeCap.Round)
    }
}

