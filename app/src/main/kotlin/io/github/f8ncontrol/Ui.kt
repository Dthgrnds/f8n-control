package io.github.f8ncontrol

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.*
import io.github.f8ncontrol.core.*

/** Colours from the logo: a dark recorder with a metal rim, on a cream page by day and a near-black one at night. */
private class Palette(
    val pageTop: Color, val pageBottom: Color, val pageInk: Color, val pageDim: Color,
    val pageBlue: Color, val pageRed: Color, val pageGreen: Color,
    val rimTop: Color, val rimBottom: Color, val panel: Color, val control: Color, val edge: Color, val well: Color,
    val ink: Color, val dim: Color, val blue: Color, val red: Color, val amber: Color, val green: Color,
    val capTop: Color, val capBottom: Color, val meterAlpha: Float,
) {
    val page = Brush.verticalGradient(listOf(pageTop, pageBottom))
    val rim = Brush.verticalGradient(listOf(rimTop, rimBottom))
}

private val Day = Palette(
    pageTop = Color(0xFFFFFDF8), pageBottom = Color(0xFFEAE6DD), pageInk = Color(0xFF0B1420), pageDim = Color(0xFF4D5766),
    pageBlue = Color(0xFF005DC8), pageRed = Color(0xFFC81E10), pageGreen = Color(0xFF178A00),
    rimTop = Color(0xFFD5DAE2), rimBottom = Color(0xFF8E98A8), panel = Color(0xFF182230), control = Color(0xFF101925),
    edge = Color(0xFF5F6D80), well = Color(0xFF060C14),
    ink = Color(0xFFFFFFFF), dim = Color(0xFFAEB8C6), blue = Color(0xFF005DC8), red = Color(0xFFFF3325),
    amber = Color(0xFFFFC400), green = Color(0xFF3DDB1A),
    capTop = Color(0xFFEEF1F5), capBottom = Color(0xFFA4ADBC), meterAlpha = 1f,
)

private val Night = Palette(
    pageTop = Color(0xFF05080D), pageBottom = Color(0xFF05080D), pageInk = Color(0xFFB9C1CC), pageDim = Color(0xFF7F8997),
    pageBlue = Color(0xFF4C8FDD), pageRed = Color(0xFFE0402F), pageGreen = Color(0xFF35B018),
    rimTop = Color(0xFF2B3543), rimBottom = Color(0xFF1D2530), panel = Color(0xFF0D141E), control = Color(0xFF141D29),
    edge = Color(0xFF2F3A49), well = Color(0xFF020408),
    ink = Color(0xFFB9C1CC), dim = Color(0xFF7F8997), blue = Color(0xFF0B4A94), red = Color(0xFFCC3426),
    amber = Color(0xFFC79A0A), green = Color(0xFF2FA616),
    capTop = Color(0xFF98A1AF), capBottom = Color(0xFF666F7D), meterAlpha = .8f,
)

private val OnLight = Color(0xFF080F18)
private val MeterYellow = Color(0xFFE9F500)
private val MeterLime = Color(0xFF92ED00)
private val MeterGreen = Color(0xFF22C900)
private val LocalPalette = staticCompositionLocalOf { Day }
private val P: Palette @Composable @ReadOnlyComposable get() = LocalPalette.current

@Composable
fun App(c: Controller, onScan: () -> Unit, onShareLog: () -> Unit) {
    val p = if (c.night) Night else Day
    val scheme = if (c.night) darkColorScheme(primary = p.pageBlue, onPrimary = OnLight, surface = p.panel, onSurface = p.pageInk,
        surfaceContainerHigh = p.panel, onSurfaceVariant = p.pageInk)
    else lightColorScheme(primary = p.pageBlue, onPrimary = Color.White, surface = p.pageTop, onSurface = p.pageInk,
        surfaceContainerHigh = p.pageTop, onSurfaceVariant = p.pageInk)
    var menu by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    val live = c.link == Controller.Link.CONNECTED || c.link == Controller.Link.DEMO
    BackHandler(menu) { menu = false }
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = scheme) {
            Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = p.pageInk) {
                Column(Modifier.background(p.page).safeDrawingPadding().padding(8.dp)) {
                    Header(c, live, menu) { menu = !menu }
                    Spacer(Modifier.height(6.dp))
                    Banners(c)
                    when {
                        menu -> MenuScreen(c, live, onShareLog, onTest = { testing = true }, onClose = { menu = false })
                        live -> MixerScreen(c)
                        else -> ConnectScreen(c, onScan)
                    }
                }
                if (testing) KeyTest(c) { testing = false }
            }
        }
    }
}

@Composable
private fun Banners(c: Controller) {
    c.state.popup?.let {
        Text("F8n: $it", Modifier.fillMaxWidth().background(P.amber, RoundedCornerShape(10.dp)).padding(12.dp, 8.dp),
            color = OnLight, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
    }
    c.message?.let { text ->
        Row(Modifier.fillMaxWidth().background(P.panel, RoundedCornerShape(10.dp)).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f).padding(vertical = 8.dp), color = P.ink, fontSize = 14.sp)
            TextButton({ c.message = null }) { Text("Dismiss", color = P.ink, fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(6.dp))
    }
}

// --- Header: status on the left, night mode and settings always in the upper right ---

@Composable
private fun Header(c: Controller, live: Boolean, menu: Boolean, onMenu: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= 600.dp
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!live) Wordmark()
                    else {
                        Status(c.state, first = true, second = wide, product = !c.capabilities.transport)
                        if (wide) TransportRow(c)
                    }
                }
                NightButton(c)
                MenuButton(menu, onMenu)
            }
            if (live && !wide) {
                Status(c.state, first = false, second = true, product = !c.capabilities.transport)
                TransportRow(c)
            }
        }
    }
}

@Composable
private fun Wordmark() {
    Column(Modifier.padding(start = 8.dp)) {
        Text(buildAnnotatedString {
            append("Field")
            withStyle(SpanStyle(color = P.pageBlue)) { append("Fader") }
        }, fontSize = 32.sp, lineHeight = 36.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, maxLines = 1)
        val blue = P.pageBlue
        // The waveform under the name in the logo.
        Canvas(Modifier.size(158.dp, 24.dp)) {
            val mid = size.height / 2
            val pen = 3.dp.toPx()
            val bars = listOf(.12f, .22f, .36f, .54f, .72f, 1f, .72f, .54f, .36f, .22f, .12f)
            val step = 7.dp.toPx()
            bars.forEachIndexed { i, h ->
                val x = size.width / 2 + (i - 5) * step
                val half = (size.height - pen) / 2 * h
                drawLine(blue, Offset(x, mid - half), Offset(x, mid + half), pen, StrokeCap.Round)
            }
            val gap = 6.4f * step
            drawLine(blue, Offset(pen, mid), Offset(size.width / 2 - gap, mid), pen, StrokeCap.Round)
            drawLine(blue, Offset(size.width / 2 + gap, mid), Offset(size.width - pen, mid), pen, StrokeCap.Round)
        }
    }
}

@Composable
private fun NightButton(c: Controller) {
    val ink = P.ink
    val night = c.night
    Box(Modifier.size(60.dp, 68.dp).clip(RoundedCornerShape(14.dp)).background(P.panel)
        .border(2.dp, P.rim, RoundedCornerShape(14.dp)).clickable { c.switchNight() }
        .semantics { contentDescription = "Night mode"; stateDescription = if (night) "On" else "Off" },
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(28.dp)) { // shows what a tap changes to: a moon by day, a sun at night
            val w = size.width
            if (night) {
                drawCircle(ink, w * .22f)
                repeat(8) {
                    val a = Math.PI * it / 4
                    val d = Offset(Math.cos(a).toFloat(), Math.sin(a).toFloat())
                    drawLine(ink, center + d * (w * .34f), center + d * (w * .47f), w * .08f, StrokeCap.Round)
                }
            } else {
                val disc = Path().apply { addOval(Rect(Offset(w * .47f, w * .53f), w * .42f)) }
                val bite = Path().apply { addOval(Rect(Offset(w * .68f, w * .36f), w * .36f)) }
                drawPath(Path.combine(PathOperation.Difference, disc, bite), ink)
            }
        }
    }
}

@Composable
private fun MenuButton(open: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(80.dp, 68.dp).clip(RoundedCornerShape(14.dp)).background(P.blue).clickable(onClick = onClick)
        .semantics { contentDescription = if (open) "Close settings" else "Settings" }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(34.dp)) {
            val w = size.width
            val pen = w * .13f
            if (open) {
                drawLine(Color.White, Offset(w * .15f, w * .15f), Offset(w * .85f, w * .85f), pen, StrokeCap.Round)
                drawLine(Color.White, Offset(w * .85f, w * .15f), Offset(w * .15f, w * .85f), pen, StrokeCap.Round)
            } else listOf(.18f, .5f, .82f).forEach {
                drawLine(Color.White, Offset(w * .07f, w * it), Offset(w * .93f, w * it), pen, StrokeCap.Round)
            }
        }
    }
}

// --- Settings: six large tiles, 3 x 2, or 2 x 3 when the phone is upright ---

private class Tile(val title: String, val value: String, val enabled: Boolean, val color: Color? = null, val onClick: () -> Unit)

@Composable
private fun MenuScreen(c: Controller, live: Boolean, onShareLog: () -> Unit, onTest: () -> Unit, onClose: () -> Unit) {
    val mixer = c.mixerName != null
    val connected = c.link == Controller.Link.CONNECTED
    val tiles = listOf(
        Tile("USB MIXER", c.mixerName ?: "Find", true) { if (!mixer) c.findMixer() },
        Tile("FADERS", if (!mixer) "No mixer" else if (c.bank == SurfaceMapper.Bank.TRACKS) "Tracks" else "Outputs", mixer) { c.toggleBank() },
        Tile("KNOBS", if (!mixer) "No mixer" else if (c.knobs == SurfaceMapper.Knobs.PAN) "Pan" else "Trim", mixer) { c.toggleKnobs() },
        Tile("BUTTON TEST", if (connected) "Open" else "No recorder", connected, onClick = onTest),
        Tile("BLUETOOTH LOG", "Share", true, onClick = onShareLog),
        Tile("RECORDER", if (live) "Disconnect" else "Not connected", live, P.red) { onClose(); c.disconnect() },
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = if (maxWidth > maxHeight) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(columns).forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { MenuTile(it, Modifier.weight(1f).fillMaxHeight()) }
                }
            }
        }
    }
}

@Composable
private fun MenuTile(t: Tile, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).background(P.panel).border(2.dp, P.rim, shape)
        .clickable(t.enabled, onClick = t.onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text(t.title, color = P.dim, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(t.value, color = if (!t.enabled) P.dim.copy(alpha = .6f) else t.color ?: P.ink, fontSize = 24.sp, lineHeight = 28.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ConnectScreen(c: Controller, onScan: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("On the recorder, turn on Bluetooth for F8 Control. Close Zoom's F8 Control app first.", color = P.pageDim)
        if (c.link == Controller.Link.CONNECTING) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(Modifier.size(24.dp))
                Text("Connecting and reading mixer settings", Modifier.weight(1f, fill = false))
                TextButton({ c.disconnect() }) { Text("Cancel") }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onScan, Modifier.height(56.dp), enabled = !c.scanning, shape = shape) {
                    Text(if (c.scanning) "Searching" else "Find recorder", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton({ c.startDemo() }, Modifier.height(56.dp), shape = shape, border = BorderStroke(2.dp, P.pageBlue)) {
                    Text("Try demo", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
            c.found.forEach { f ->
                Row(Modifier.fillMaxWidth().clip(shape).background(P.panel).border(2.dp, P.rim, shape)
                    .clickable { c.connect(f) }.padding(18.dp)) {
                    Text(f.name, Modifier.weight(1f), color = P.ink, fontWeight = FontWeight.Bold)
                    Text("Connect", color = P.ink)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Status(s: RecorderState, first: Boolean, second: Boolean, product: Boolean) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.Center) {
        val item = Modifier.align(Alignment.CenterVertically)
        val digits = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        if (first) {
            TransportSymbol(s.transport, item)
            Text(s.counter ?: "--:--:--", item, fontSize = 20.sp, fontWeight = FontWeight.Bold, style = digits)
            s.timecode?.let { Text("TC $it", item, fontSize = 15.sp, style = digits) }
        }
        if (second) {
            s.take?.takeIf { it.isNotEmpty() }?.let { Text(it, item, fontSize = 13.sp) }
            Text(power(s), item, color = P.pageDim, fontSize = 13.sp)
            s.cards.forEachIndexed { i, card ->
                val status = when (card) {
                    null -> "?"
                    0 -> "no card"
                    1 -> s.remaining[i]?.let { "$it left" } ?: "ok"
                    3 -> "playing"
                    else -> "can't use card"
                }
                Text("SD${i + 1} $status", item, color = if (card == 2) P.pageRed else P.pageDim, fontSize = 13.sp)
            }
            if (product) Text(s.product ?: "F8n", item, color = P.pageDim, fontSize = 13.sp)
        }
    }
}

@Composable
private fun TransportRow(c: Controller) {
    if (!c.capabilities.transport) return
    val t = c.state.transport
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        TransportPad(Transport.STOP, "Stop", false, P.ink) { c.press(Key.STOP) }
        TransportPad(Transport.PLAY, "Play", t == Transport.PLAY, P.green) { c.press(Key.PLAY) }
        TransportPad(Transport.REC, "Record", t == Transport.REC, P.red) { c.press(Key.REC) }
        Text(c.state.product ?: "F8n", Modifier.padding(start = 6.dp), color = P.pageDim, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun MixerScreen(c: Controller) {
    val s = c.state
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxOf(60.dp, (maxWidth - 44.dp) / 11)
        Row(Modifier.fillMaxHeight().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            s.tracks.forEachIndexed { i, t -> TrackStrip(c, i, t, Modifier.width(width)) }
            listOf("L/R", "MAIN", "SUB").forEachIndexed { i, name -> OutputStrip(c, i, name, Modifier.width(width)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KeyTest(c: Controller, onClose: () -> Unit) {
    AlertDialog(onClose, confirmButton = { TextButton(onClose) { Text("Close") } }, title = { Text("Button test") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Each button sends an unconfirmed key code. Use a spare SD card. Tap one, watch the F8n, note what happens.")
            listOf("Record, play, stop?" to 0x00..0x02, "Tracks 1-8" to 0x0C..0x13, "PFL 1-8?" to 0x14..0x1B).forEach { (name, codes) ->
                Text(name, color = P.pageDim, fontSize = 13.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    codes.forEach { code -> Pad("%02X".format(code), false, P.ink, Modifier.width(48.dp)) { c.testKey(code) } }
                }
            }
            Text(c.testResult, fontSize = 13.sp)
        }
    })
}

private fun power(s: RecorderState): String {
    val volts = s.decivolts?.let { "%.1f V".format(java.util.Locale.ROOT, it / 10.0) } ?: return "Power ?"
    return if (s.onDc == true) "DC $volts" else volts
}

/** The usual square, triangle, circle and bars. The name is kept for screen readers. */
@Composable
private fun TransportSymbol(t: Transport?, modifier: Modifier = Modifier, tint: Color? = null) {
    val (label, color) = when (t) {
        null -> "Status unknown" to P.pageDim
        Transport.STOP -> "Stopped" to P.pageInk
        Transport.REC -> "Recording" to P.pageRed
        Transport.REC_PAUSE -> "Recording paused" to P.pageRed
        Transport.PLAY -> "Playing" to P.pageGreen
        Transport.PLAY_PAUSE -> "Playback paused" to P.pageGreen
        Transport.REW, Transport.PREV -> "Searching back" to P.pageGreen
        Transport.FF, Transport.NEXT -> "Searching forward" to P.pageGreen
    }
    Canvas(modifier.size(20.dp).semantics { contentDescription = label }) {
        val c = tint ?: color
        val w = size.width
        fun triangle(left: Float, right: Float) = drawPath(Path().apply {
            moveTo(left, w * .1f); lineTo(right, w / 2); lineTo(left, w * .9f); close()
        }, c)
        when (t) {
            null -> drawRect(c, Offset(w * .15f, w * .45f), Size(w * .7f, w * .1f))
            Transport.STOP -> drawRect(c, Offset(w * .12f, w * .12f), Size(w * .76f, w * .76f))
            Transport.REC -> drawCircle(c, w * .42f)
            Transport.PLAY -> triangle(w * .15f, w * .92f)
            Transport.REC_PAUSE, Transport.PLAY_PAUSE -> listOf(.18f, .58f).forEach {
                drawRect(c, Offset(w * it, w * .12f), Size(w * .24f, w * .76f))
            }
            Transport.REW, Transport.PREV -> { triangle(w * .5f, w * .02f); triangle(w * .98f, w * .5f) }
            Transport.FF, Transport.NEXT -> { triangle(w * .02f, w * .5f); triangle(w * .5f, w * .98f) }
        }
    }
}

@Composable
private fun TransportPad(symbol: Transport, label: String, on: Boolean, color: Color, onClick: () -> Unit) {
    Box(Modifier.size(64.dp, 40.dp).clip(RoundedCornerShape(8.dp)).background(if (on) color else P.control)
        .border(1.5.dp, P.edge, RoundedCornerShape(8.dp))
        .clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        TransportSymbol(symbol, tint = if (on) OnLight else if (symbol == Transport.REC) P.red else P.ink)
    }
}

@Composable
private fun TrackStrip(c: Controller, i: Int, t: Track, modifier: Modifier) {
    val knobs = c.knobs.takeIf { c.mixerName != null }
    Strip(modifier, t.name) {
        ValueBox("Trim", "Track ${i + 1} trim", t.trim, Param.TRIM.max, ZoomProtocol::trimLabel, knobs == SurfaceMapper.Knobs.TRIM) { c.set(Param.TRIM, i, it) }
        ValueBox("Pan", "Track ${i + 1} pan", t.pan, Param.PAN.max, ZoomProtocol::panLabel, knobs == SurfaceMapper.Knobs.PAN,
            onDoubleTap = { c.set(Param.PAN, i, ZoomProtocol.PAN_CENTRE) }) { c.set(Param.PAN, i, it) }
        Fader("Track ${i + 1} fader", t.fader, Param.FADER.max, listOf(t.meter), Modifier.weight(1f)) { c.set(Param.FADER, i, it) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Pad("R", t.armed == true || t.playing, if (t.playing) P.green else P.red, Modifier.weight(1f).semantics { contentDescription = "Arm track ${i + 1}" }, c.capabilities.arm) { c.toggleArm(i) }
            Pad("S", t.solo == true, P.amber, Modifier.weight(1f).semantics { contentDescription = "Solo track ${i + 1}" }, c.capabilities.solo) { c.toggleSolo(i) }
        }
    }
}

@Composable
private fun OutputStrip(c: Controller, i: Int, name: String, modifier: Modifier) {
    val v = c.state.outputs[i]
    Strip(modifier, name) {
        Text(v?.let(ZoomProtocol::outputLabel) ?: "--", fontSize = 13.sp, color = P.dim)
        Fader("$name output", v, Param.OUTPUT.max, c.state.outputMeters.slice(i * 2..i * 2 + 1), Modifier.weight(1f)) { c.set(Param.OUTPUT, i, it) }
    }
}

@Composable
private fun Strip(modifier: Modifier, name: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxHeight().background(P.panel, RoundedCornerShape(12.dp))
        .border(2.dp, P.rim, RoundedCornerShape(12.dp)).padding(horizontal = 5.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(name, color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun Pad(text: String, on: Boolean, color: Color, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Box(modifier.height(40.dp).clip(RoundedCornerShape(6.dp)).background(if (on) color else P.control)
        .border(1.dp, if (on) color else P.edge, RoundedCornerShape(6.dp)).clickable(enabled, onClick = onClick).semantics { selected = on }, contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            color = if (on) OnLight else if (!enabled) P.dim.copy(alpha = .45f) else P.ink)
    }
}

@Composable
private fun Pad(text: String, on: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) =
    Pad(text, on, color, modifier, true, onClick)

/** Vertical drag that moves relative to the current value, so touching never causes a jump. */
@Composable
private fun Modifier.dragValue(value: Int?, max: Int, travel: () -> Float, onChange: (Int) -> Unit): Modifier {
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    var exact by remember { mutableFloatStateOf(0f) }
    return draggable(rememberDraggableState { dy ->
        exact = (exact - dy / travel().coerceAtLeast(1f) * max).coerceIn(0f, max.toFloat())
        change(Math.round(exact))
    }, Orientation.Vertical, enabled = value != null, onDragStarted = { exact = (current ?: 0).toFloat() })
}

private fun Modifier.adjustable(label: String, text: String, value: Int?, max: Int, onChange: (Int) -> Unit) = semantics {
    contentDescription = label
    stateDescription = text
    if (value != null) {
        progressBarRangeInfo = ProgressBarRangeInfo(value.toFloat(), 0f..max.toFloat())
        setProgress { onChange(Math.round(it)); true }
    }
}

@Composable
private fun ValueBox(title: String, label: String, value: Int?, max: Int, format: (Int) -> String,
                     active: Boolean, // the mixer's knobs control this row
                     onDoubleTap: (() -> Unit)? = null, onChange: (Int) -> Unit) {
    val travel = with(LocalDensity.current) { 240.dp.toPx() }
    val text = value?.let(format) ?: "--"
    val reset by rememberUpdatedState(onDoubleTap)
    Column(Modifier.fillMaxWidth().background(if (active) P.blue else P.control, RoundedCornerShape(6.dp))
        .border(1.dp, P.edge, RoundedCornerShape(6.dp))
        .dragValue(value, max, { travel }, onChange)
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { reset?.invoke() }) }
        .adjustable(label, text, value, max, onChange).padding(vertical = 3.dp)) {
        Text(title, Modifier.fillMaxWidth(), color = if (active) Color.White else P.dim, fontSize = 11.sp, lineHeight = 13.sp, textAlign = TextAlign.Center)
        Text(text, Modifier.fillMaxWidth(), color = if (active) Color.White else P.ink, fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Fader(label: String, value: Int?, max: Int, meters: List<Int>, modifier: Modifier, onChange: (Int) -> Unit) {
    val density = LocalDensity.current
    val cap = with(density) { 26.dp.toPx() }
    val p = P
    var height by remember { mutableFloatStateOf(1f) }
    Canvas(modifier.fillMaxWidth().dragValue(value, max, { height - cap }, onChange)
        .adjustable(label, value?.toString() ?: "unknown", value, max, onChange)) {
        height = size.height
        val meterWidth = 6.dp.toPx()
        meters.forEachIndexed { i, level ->
            val x = size.width - 4.dp.toPx() - (meters.size - i) * (meterWidth + 2.dp.toPx())
            drawRect(p.well, Offset(x, 0f), Size(meterWidth, size.height))
            val h = size.height * level / 127f
            // P.green to yellow as in the logo, red for the last few steps before full scale.
            val scale = Brush.verticalGradient(0f to p.red, .055f to p.red, .055f to MeterYellow, .21f to MeterYellow,
                .45f to MeterLime, 1f to MeterGreen, startY = 0f, endY = size.height)
            drawRect(scale, Offset(x, size.height - h), Size(meterWidth, h), alpha = p.meterAlpha)
        }
        val x = size.width * .36f
        drawLine(p.well, Offset(x, cap / 2), Offset(x, size.height - cap / 2), 5.dp.toPx())
        if (value != null) {
            val y = (size.height - cap) * (1 - value / max.toFloat())
            val w = 34.dp.toPx()
            drawRoundRect(Brush.verticalGradient(listOf(p.capTop, p.capBottom), y, y + cap), Offset(x - w / 2, y), Size(w, cap), CornerRadius(4.dp.toPx()))
            drawLine(p.blue, Offset(x - w / 2, y + cap / 2), Offset(x + w / 2, y + cap / 2), 3.dp.toPx())
        }
    }
}
