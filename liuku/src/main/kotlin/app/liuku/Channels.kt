package app.liuku

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import app.liuku.core.*

@Composable
fun ChannelArea(m: UiModel, modifier: Modifier) {
    val v = m.view
    BoxWithConstraints(modifier) {
        val oneRow = m.several && maxHeight < 340.dp // the row of recorders has taken the room for two rows of channels
        Column(Modifier.fillMaxSize().alpha(if (v.lost) .35f else 1f), Arrangement.spacedBy(4.dp)) {
            val all = v.recorder.channels
            val open = m.open
            when {
                m.renaming != null -> all[m.renaming!! - 1].let { key(it.number) { NameEditor(m, it) } }
                m.layout == Layout.OUTPUTS -> Outputs(m)
                open != null -> Large(m, all[open - 1])
                m.layout == Layout.ROW || oneRow && m.layout == Layout.GRID -> Strips(m, all)
                m.layout == Layout.GRID -> all.chunked(if (all.size <= 6) 3 else 4).forEach { Strips(m, it, Modifier.weight(1f)) }
                else -> {
                    val shown = all.filter { it.number in m.armed }
                    val hidden = v.signal.filter { it !in m.armed }.sorted()
                    if (hidden.isNotEmpty()) Text(stringResource(R.string.hidden_signal, hidden.joinToString(", ")),
                        Modifier.fillMaxWidth().background(C.pfl, RoundedCornerShape(6.dp)).padding(8.dp, 4.dp), C.onMark, 14.sp, fontWeight = FontWeight.Bold)
                    if (shown.isEmpty()) Box(Modifier.fillMaxSize(), Alignment.Center) { Text(stringResource(R.string.none_armed), color = C.ink, fontSize = 18.sp) }
                    else shown.chunked(if (oneRow) 8 else if (shown.size <= 5) 5 else (shown.size + 1) / 2).forEach { Strips(m, it, Modifier.weight(1f)) }
                }
            }
        }
        if (v.lost) Box(Modifier.fillMaxSize().background(Color(0x66C00000)), Alignment.Center) {
            Sign(Glyph.BLUETOOTH_OFF, C.ink.copy(alpha = .45f), 190.dp)
            val left = m.lostAt?.let { 300 - (m.now - it) / 1000 }
            val more = when { left == null -> ""; left > 0 -> "\n" + stringResource(R.string.reconnecting, "%d:%02d".format(left / 60, left % 60)); else -> "\n" + stringResource(R.string.reconnect_help) }
            Text(stringResource(R.string.no_contact) + more, Modifier.align(Alignment.BottomCenter).padding(10.dp)
                .background(Color(0xFF8E0F0A), RoundedCornerShape(8.dp)).padding(12.dp, 8.dp), Color.White, 16.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Strips(m: UiModel, channels: List<Channel>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        // Decided for the whole row: rounding makes some strips a pixel wider than others.
        val width = (maxWidth - 3.dp * (channels.size - 1)) / channels.size
        val low = maxHeight < 200.dp && width >= 100.dp // two rows on a phone held sideways
        Row(Modifier.fillMaxSize(), Arrangement.spacedBy(3.dp)) { channels.forEach { if (low) LowStrip(m, it, Modifier.weight(1f)) else Strip(m, it, width, Modifier.weight(1f)) } }
    }
}

@Composable
private fun Strip(m: UiModel, ch: Channel, width: Dp, modifier: Modifier) {
    val label = stringResource(R.string.channel, ch.number)
    val off = ch.armed == false
    Box(modifier.fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(C.panel)
        .press(label = label) { m.open = ch.number }.semantics { contentDescription = label }) {
        val buttons = width >= 105.dp // room for two targets of 48 dp, the gap and the edges
        val big = width >= 64.dp
        Column(Modifier.fillMaxSize().padding(3.dp), Arrangement.spacedBy(3.dp), Alignment.CenterHorizontally) {
            Text("${ch.number}", Modifier.fillMaxWidth().background(C.channel(ch.number).copy(alpha = if (off) .45f else 1f), RoundedCornerShape(4.dp)),
                Color.Black, if (big) 24.sp else 20.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            if (big) Name(m, ch, off, 14, Modifier.fillMaxWidth().height(24.dp), Arrangement.Center)
            else Text(ch.name, color = if (off) C.dim else C.ink, fontSize = 12.sp, lineHeight = 13.sp, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                Fader(ch, m.ghosts[ch.number - 1], Modifier.fillMaxSize().alpha(if (off) .35f else 1f))
                if (off) Text(stringResource(if (ch.number in m.view.signal) R.string.not_armed else R.string.empty),
                    (if (big) Modifier else Modifier.upwards()).background(C.panel, RoundedCornerShape(4.dp)).padding(4.dp, 2.dp), C.ink, if (big) 15.sp else if (m.several && m.sideways) 10.sp else 16.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, lineHeight = if (!big && m.several && m.sideways) 12.sp else 18.sp)
            }
            if (ch.number in m.view.muted) Text(stringResource(R.string.muted), Modifier.background(C.ink, RoundedCornerShape(3.dp)).padding(horizontal = if (big) 3.dp else 1.dp), C.panel, if (big) 14.sp else 11.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
            else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ch.pan?.let(::panLabel) ?: "–", color = if (off) C.dim else C.ink, fontSize = if (big) 14.sp else 12.sp, maxLines = 1)
                if (big && ch.phantom == true) Phantom(m, 11)
            }
            if (!big && m.view.recorder.channels.any { it.phantom == true }) Box(Modifier.height(16.dp), Alignment.Center) { if (ch.phantom == true) Phantom(m, 10) }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp)) {
                val part = Modifier.weight(1f).then(if (buttons) Modifier.height(48.dp) else Modifier.height(20.dp))
                Mark("REC", ch.armed == true, C.armed, part.then(if (buttons) Modifier.press(!m.view.recording, stringResource(R.string.arm)) { m.session.send(Command.Arm(ch.number)) } else Modifier))
                if (big) Mark("PFL", ch.pfl == true, C.pfl, part.then(if (buttons) Modifier.press(label = "PFL") { m.session.send(Command.Pfl(ch.number)) } else Modifier))
            }
            if (!big) Mark("PFL", ch.pfl == true, C.pfl, Modifier.fillMaxWidth().height(20.dp))
        }
    }
}

/** The name with a pen after it; a tap changes it. During a take there is no pen. */
@Composable
private fun Name(m: UiModel, ch: Channel, off: Boolean, size: Int, modifier: Modifier, side: Arrangement.Horizontal, instead: String = "") {
    val change = stringResource(R.string.rename, ch.number); val may = m.view.canRename
    val colour = if (off) C.dim else C.ink
    Row(modifier.then(if (may) Modifier.press(label = change) { m.renaming = ch.number }.semantics { contentDescription = change } else Modifier), side, Alignment.CenterVertically) {
        Text(ch.name.ifEmpty { instead }, Modifier.weight(1f, fill = false), colour, size.sp, fontWeight = if (size > 20) FontWeight.Bold else null, lineHeight = (size + 3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (may) Sign(Glyph.PENCIL, C.dim, (size * .9f).dp, modifier = Modifier.padding(start = 2.dp))
    }
}

/** Lies at the top, so the keyboard never covers it. */
@Composable
private fun NameEditor(m: UiModel, ch: Channel) {
    var text by remember { mutableStateOf(TextFieldValue(ch.name, TextRange(0, ch.name.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun save() { m.session.rename(ch.number, text.text); m.renaming = null }
    val field = stringResource(R.string.rename, ch.number); val close = stringResource(R.string.close); val save = stringResource(R.string.save)
    Column(Modifier.fillMaxSize().background(C.panel, RoundedCornerShape(8.dp)).padding(10.dp), Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("${ch.number}", Modifier.background(C.channel(ch.number), RoundedCornerShape(6.dp)).padding(horizontal = 12.dp), Color.Black, 26.sp, fontWeight = FontWeight.Black)
            BasicTextField(text, { new ->
                // Cleaned while typing, so what is seen is what the recorder gets.
                val clean = TrackName.clean(new.text)
                text = if (clean == new.text) new else TextFieldValue(clean, TextRange((new.selection.end - (new.text.length - clean.length)).coerceIn(0, clean.length)))
            }, Modifier.weight(1f).heightIn(min = 48.dp).border(2.dp, C.ink, RoundedCornerShape(6.dp)).padding(10.dp, 13.dp).focusRequester(focus).semantics { contentDescription = field },
                textStyle = TextStyle(C.ink, 18.sp, FontWeight.Bold), singleLine = true, cursorBrush = SolidColor(C.ink),
                keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { save() }))
            Box(Modifier.size(48.dp).press(label = close) { m.renaming = null }, Alignment.Center) { Sign(Glyph.CROSS, C.ink, label = close) }
            Box(Modifier.size(48.dp).press(text.text.isNotBlank(), save) { save() }, Alignment.Center) { Sign(Glyph.CHECK, if (text.text.isBlank()) C.dim else C.ink, 30.dp, save) }
        }
        Text(stringResource(R.string.name_rules, text.text.length, TrackName.MAX), color = C.dim, fontSize = 13.sp)
    }
}

/** Voltage on the microphone input. An outline, so it is not taken for an armed channel. */
@Composable
private fun Phantom(m: UiModel, size: Int) = Text("${m.view.recorder.phantomVolts ?: 48}V", Modifier.border(1.dp, C.high, RoundedCornerShape(3.dp)).padding(horizontal = 2.dp), C.high, size.sp, lineHeight = (size + 3).sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)

/** Fader beside the text and small buttons, for strips that are wider than they are high. */
@Composable
private fun LowStrip(m: UiModel, ch: Channel, modifier: Modifier) {
    val label = stringResource(R.string.channel, ch.number)
    val off = ch.armed == false
    Row(modifier.fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(C.panel)
        .press(label = label) { m.open = ch.number }.semantics { contentDescription = label }.padding(4.dp), Arrangement.spacedBy(4.dp)) {
        Column(Modifier.weight(1f).fillMaxHeight()) {
            // The pen stands beside the number here, so the name gets the whole width.
            val change = stringResource(R.string.rename, ch.number); val may = m.view.canRename
            Column(Modifier.fillMaxWidth().then(if (may) Modifier.press(label = change) { m.renaming = ch.number }.semantics { contentDescription = change } else Modifier)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${ch.number}", Modifier.background(C.channel(ch.number).copy(alpha = if (off) .45f else 1f), RoundedCornerShape(4.dp)).padding(horizontal = 6.dp),
                        Color.Black, 16.sp, fontWeight = FontWeight.Black, lineHeight = 20.sp)
                    if (may) Sign(Glyph.PENCIL, C.dim, 14.dp)
                    if (ch.phantom == true) Phantom(m, 10)
                }
                Text(ch.name, color = if (off) C.dim else C.ink, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(if (ch.number in m.view.muted) stringResource(R.string.muted) else if (off) stringResource(if (ch.number in m.view.signal) R.string.not_armed else R.string.empty) else ch.pan?.let(::panLabel) ?: "–",
                Modifier.weight(1f).wrapContentHeight(), if (off) C.dim else C.ink, 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // The buttons look small, but the touch area is higher.
            Row(Modifier.fillMaxWidth().height(44.dp), Arrangement.spacedBy(4.dp)) {
                val part = Modifier.weight(1f).fillMaxHeight()
                Box(part.press(!m.view.recording, stringResource(R.string.arm)) { m.session.send(Command.Arm(ch.number)) }, Alignment.BottomCenter) { Mark("REC", ch.armed == true, C.armed, Modifier.fillMaxWidth().height(24.dp)) }
                Box(part.press(label = "PFL") { m.session.send(Command.Pfl(ch.number)) }, Alignment.BottomCenter) { Mark("PFL", ch.pfl == true, C.pfl, Modifier.fillMaxWidth().height(24.dp)) }
            }
        }
        Fader(ch, m.ghosts[ch.number - 1], Modifier.width(36.dp).fillMaxHeight().alpha(if (off) .35f else 1f))
    }
}

/** Turns text to read from bottom to top, so whole words fit in a narrow strip. */
private fun Modifier.upwards() = layout { measurable, limits ->
    val p = measurable.measure(Constraints(maxWidth = limits.maxHeight, maxHeight = limits.maxWidth))
    layout(p.height, p.width) { p.placeWithLayer((p.height - p.width) / 2, (p.width - p.height) / 2) { rotationZ = -90f } }
}

/** Filled when on, only an outline when off, so it can be read without colour. */
@Composable
fun Mark(text: String, on: Boolean, colour: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Box(modifier.clip(shape).background(if (on) colour else Color.Transparent).border(1.dp, if (on) colour else C.line, shape), Alignment.Center) {
        Text(text, color = if (on) C.onMark else C.dim, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun Fader(ch: Channel, ghost: Int?, modifier: Modifier) {
    val c = C
    Canvas(modifier) {
        val capH = 14.dp.toPx()
        val w = size.width; val mw = (w * .2f).coerceIn(6.dp.toPx(), 14.dp.toPx())
        val x = w * .36f
        drawLine(c.line, Offset(x, capH / 2), Offset(x, size.height - capH / 2), 3.dp.toPx())
        drawRect(c.well, Offset(w - mw - 2.dp.toPx(), 0f), Size(mw, size.height))
        ch.meter?.let { level ->
            // Three steps, so level is also readable without colour.
            listOf(Triple(0f, .7f, c.low), Triple(.7f, .92f, c.mid), Triple(.92f, 1f, c.high)).forEach { (from, to, colour) ->
                val top = minOf(level / 127f, to)
                if (top > from) drawRect(colour, Offset(w - mw - 2.dp.toPx(), size.height * (1 - top)), Size(mw, size.height * (top - from) - 1f))
            }
        }
        // Where the physical fader stands when it does not agree with the recorder.
        ghost?.let {
            val gw = minOf(w * .6f, 40.dp.toPx()); val y = (size.height - capH) * (1 - it / 127f)
            drawRoundRect(c.ink, Offset(x - gw / 2, y), Size(gw, capH), CornerRadius(3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
        }
        ch.fader?.let {
            val cw = minOf(w * .6f, 40.dp.toPx())
            val y = (size.height - capH) * (1 - it / 121f)
            drawRoundRect(c.cap, Offset(x - cw / 2, y), Size(cw, capH), CornerRadius(3.dp.toPx()))
            drawLine(c.bg, Offset(x - cw / 2, y + capH / 2), Offset(x + cw / 2, y + capH / 2), 2.dp.toPx())
        }
    }
}

@Composable
private fun Large(m: UiModel, ch: Channel) {
    val label = stringResource(R.string.channel, ch.number)
    val s = m.session; val v = m.view.recorder; val trims = m.driver.trims
    Column(Modifier.fillMaxSize().background(C.panel, RoundedCornerShape(8.dp)).verticalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${ch.number}", Modifier.background(C.channel(ch.number), RoundedCornerShape(6.dp)).padding(horizontal = 16.dp), Color.Black, 30.sp, fontWeight = FontWeight.Black)
            Name(m, ch, false, 22, Modifier.weight(1f).height(48.dp), Arrangement.Start, label)
            // The recorder tells, but ignores every attempt to change it from outside.
            val volts = v.phantomVolts ?: 48; val hot = ch.phantom == true
            val state = stringResource(when (ch.phantom) { true -> R.string.phantom_on; false -> R.string.phantom_off; null -> R.string.phantom_unknown }, volts)
            Box(Modifier.heightIn(min = 48.dp).press(label = state) { m.toggle(Panel.PHANTOM) }.semantics { contentDescription = state }, Alignment.Center) {
                Text(if (ch.phantom == null) "$volts V ?" else if (hot) "$volts V" else "$volts V –", Modifier.clearAndSetSemantics {}.border(if (hot) 2.dp else 1.dp, if (hot) C.high else C.line, RoundedCornerShape(5.dp)).padding(8.dp, 4.dp), if (hot) C.high else C.dim, 15.sp, fontWeight = FontWeight.Black, maxLines = 1)
            }
            val close = stringResource(R.string.close)
            Box(Modifier.size(48.dp).press(label = close) { m.open = null }, Alignment.Center) { Sign(Glyph.CROSS, C.ink, label = close) }
        }
        val fader = stringResource(R.string.fader); val pan = stringResource(R.string.pan); val trim = stringResource(R.string.trim)
        Level(fader, "$label $fader", ch.fader, 121, { (if (v.wideFaders) wideFaderDb(it) else faderDb(it)) + if (it == 0) "" else " dB" }) { s.send(Command.Fader(ch.number, it)) }
        Level(pan, "$label $pan", ch.pan, 200, ::panLabel) { s.send(Command.Pan(ch.number, it)) }
        Level(trim, "$label $trim", ch.trim, trims.last - trims.first, { "+${it + trims.first} dB" }) { s.send(Command.Trim(ch.number, it)) }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Mark("REC", ch.armed == true, C.armed, Modifier.weight(1f).height(52.dp).press(!m.view.recording, stringResource(R.string.arm)) { s.send(Command.Arm(ch.number)) })
            Mark("PFL", ch.pfl == true, C.pfl, Modifier.weight(1f).height(52.dp).press(label = "PFL") { s.send(Command.Pfl(ch.number)) })
        }
    }
}

@Composable
private fun Outputs(m: UiModel) {
    Column(Modifier.fillMaxSize().background(C.panel, RoundedCornerShape(8.dp)).verticalScroll(rememberScrollState()).padding(12.dp), Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.view_outputs), Modifier.weight(1f), C.ink, 22.sp, fontWeight = FontWeight.Bold)
            val close = stringResource(R.string.close)
            Box(Modifier.size(48.dp).press(label = close) { m.toggleOutputs() }, Alignment.Center) { Sign(Glyph.CROSS, C.ink, label = close) }
        }
        listOf("L/R", "MAIN", "SUB").take(m.view.recorder.outputs.size).forEachIndexed { i, n ->
            Level(n, n, m.view.recorder.outputs[i], 121, { if (it == 0) "Mute" else "%+.1f dB".format(java.util.Locale.ROOT, -48 + (it - 1) * .5) }) { m.session.send(Command.Output(i, it)) }
        }
    }
}
