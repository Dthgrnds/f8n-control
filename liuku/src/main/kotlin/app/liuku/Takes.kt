package app.liuku

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.liuku.core.*

private val figures = TextStyle(fontFeatureSettings = "tnum")
private val sources = listOf(Triple(Source.PLANE, Glyph.PLANE, R.string.plane), Triple(Source.CAR, Glyph.CAR, R.string.car), Triple(Source.CLOTH, Glyph.CLOTH, R.string.cloth),
    Triple(Source.BANG, Glyph.BANG, R.string.bang), Triple(Source.TALK, Glyph.TALK, R.string.talk), Triple(Source.WIND, Glyph.WIND, R.string.wind))
private fun span(d: Disturbance) = Report.clockOf(d.from) + if (d.to - d.from >= 1) "–" + Report.clockOf(d.to) else ""

/** Covers the channels only, so STOP and the marks stay in reach. */
@Composable
private fun Sheet(m: UiModel, info: String?, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().background(C.bg).pointerInput(Unit) { detectTapGestures {} }.padding(6.dp), Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        @Composable fun step(by: Int, g: Glyph, id: Int, can: Boolean) { val t = stringResource(id)
            Box(Modifier.size(48.dp, 44.dp).press(can, t) { m.browse(by) }.semantics { contentDescription = t }, Alignment.Center) { Sign(g, if (can) C.ink else C.line) } }
        val i = m.takes.indexOfFirst { it.id == m.takeId }
        step(-1, Glyph.ARROW_BACK, R.string.earlier_take, i > 0)
        val t = m.take; val r = m.view.recorder
        val name = listOfNotNull(if (t != null) t.scene else r.scene, stringResource(R.string.take_n, (if (t != null) t.number else r.take)?.toString() ?: "–")).joinToString(" ")
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(name, color = C.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (info != null) Text(info, color = C.dim, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        step(1, Glyph.ARROW, R.string.later_take, i >= 0 && i < m.takes.lastIndex)
        val close = stringResource(R.string.close)
        Box(Modifier.size(48.dp, 44.dp).press(label = close) { m.closePanel() }, Alignment.Center) { Sign(Glyph.CROSS, C.ink, label = close) }
    }
    content()
}

@Composable
private fun Field(text: String, hint: String, modifier: Modifier, lines: Int = 1, onChange: (String) -> Unit) =
    BasicTextField(text, onChange, modifier.border(1.dp, C.line, RoundedCornerShape(8.dp)).background(C.panel, RoundedCornerShape(8.dp)).padding(10.dp, 9.dp).semantics { contentDescription = hint },
        textStyle = TextStyle(C.ink, 16.sp), singleLine = lines == 1, minLines = lines, maxLines = lines, cursorBrush = SolidColor(C.ink),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default)) { inner ->
        Box { if (text.isEmpty()) Text(hint, Modifier.clearAndSetSemantics {}, C.dim, 16.sp, maxLines = 1); inner() }
    }

@Composable
fun Disturbances(m: UiModel) = Box(Modifier.fillMaxSize()) {
    val t = m.take
    Sheet(m, t?.withoutSource?.takeIf { it > 0 }?.let { stringResource(R.string.without_source, it) }) {
        if (t == null || t.length <= 0) Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) { Text(stringResource(R.string.no_take), color = C.ink, fontSize = 16.sp, textAlign = TextAlign.Center) }
        else {
            Timeline(m, t)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                @Composable fun tool(id: Int, on: Boolean, can: Boolean, weight: Float, act: () -> Unit) { val text = stringResource(id)
                    Box(Modifier.weight(weight).height(44.dp).clip(RoundedCornerShape(8.dp)).background(if (on) C.ink else C.panel).press(can, text, act).semantics { selected = on }.alpha(if (can) 1f else .4f), Alignment.Center) {
                        Text(text, color = if (on) C.bg else C.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) } }
                tool(R.string.mark_now, false, m.rolling, 1.3f) { m.disturbNow() }
                tool(R.string.last_minute, !m.wholeTake, true, 1f) { m.wholeTake = false }
                tool(R.string.whole_take, m.wholeTake, true, 1f) { m.wholeTake = true }
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(5.dp)) {
                if (t.disturbances.isEmpty()) Text(stringResource(R.string.timeline_help), Modifier.fillMaxWidth().padding(16.dp), C.dim, 15.sp, textAlign = TextAlign.Center)
                t.disturbances.sortedByDescending { it.id }.forEach { d -> key(t.id, d.id) { if (d.done && m.unfolded != d.id) Folded(m, d) else Unfolded(m, d) } }
            }
        }
    }
    m.picking?.let { n -> t?.disturbances?.find { it.id == n }?.let { Picker(m, t, it) } }
}

@Composable
private fun Chips(channels: Set<Int>) = Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    channels.sorted().forEach { Text(Mate.name(it), Modifier.size(18.dp).background(C.channel(it), RoundedCornerShape(4.dp)), Color.Black, 12.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, lineHeight = 18.sp) }
}

@Composable
private fun Folded(m: UiModel, d: Disturbance) {
    val (_, glyph, id) = sources.first { it.first == d.source }; val label = stringResource(R.string.change)
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).background(C.panel, RoundedCornerShape(8.dp)).press(label = label) { m.unfolded = d.id }.padding(horizontal = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(span(d), color = C.ink, fontSize = 13.sp, style = figures)
        Sign(glyph, C.ink, label = stringResource(id)); Chips(d.channels)
        Text(d.text, color = C.ink, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Unfolded(m: UiModel, d: Disturbance) = Column(Modifier.fillMaxWidth().background(C.panel, RoundedCornerShape(8.dp)).padding(4.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(span(d).replace("–", "–\n"), Modifier.width(46.dp), C.ink, 12.sp, lineHeight = 14.sp, style = figures)
        sources.forEach { (s, g, id) -> val on = d.source == s; val name = stringResource(id)
            Box(Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(6.dp)).background(if (on) C.ink else Color.Transparent).press(label = name) { m.change(d.id) { it.copy(source = if (on) null else s) } }.semantics { contentDescription = name; selected = on }, Alignment.Center) { Sign(g, if (on) C.bg else C.ink) } }
        val pick = stringResource(R.string.choose_channels)
        Box(Modifier.size(44.dp, 46.dp).press(label = pick) { m.picking = d.id }.semantics { contentDescription = pick }, Alignment.Center) { Sign(Glyph.ARROW, C.ink) }
    }
    Row(Modifier.padding(bottom = 2.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        Chips(d.channels)
        Field(d.text, stringResource(R.string.description), Modifier.weight(1f)) { m.describe(d.id, it) }
        val bin = stringResource(R.string.remove)
        Box(Modifier.size(44.dp).press(label = bin) { m.remove(d.id) }.semantics { contentDescription = bin }, Alignment.Center) { Sign(Glyph.BIN, C.ink, 21.dp) }
    }
}

/** Levels above, disturbances below in the colours of their channels, never on top of the levels. */
@Composable
private fun Timeline(m: UiModel, t: Take) {
    val label = stringResource(R.string.timeline)
    val shown = if (m.wholeTake) 0.0 to maxOf(10.0, t.length) else maxOf(0.0, t.length - 60) to maxOf(60.0, t.length)
    // While a finger is down the picture stands still.
    var held by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    var draft by remember { mutableStateOf<Pair<Double, Double>?>(null) }
    val latest by rememberUpdatedState(shown)
    val (a, b) = held ?: shown
    val c = C; val colours = (1..Mate.FIRST + 2).map { C.channel(it) }
    Column {
        Canvas(Modifier.fillMaxWidth().height(if (m.sideways) 66.dp else 96.dp).clip(RoundedCornerShape(6.dp)).background(C.panel).semantics { contentDescription = label }
            .pointerInput(t.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(); down.consume()
                    val s = latest; held = s
                    fun at(x: Float) = s.first + (x / size.width).coerceIn(0f, 1f) * (s.second - s.first)
                    val from = at(down.position.x); var x = down.position.x; var dragged = false; var ended = false
                    draft = from to from
                    while (true) {
                        val p = awaitPointerEvent().changes.find { it.id == down.id } ?: break
                        x = p.position.x; if (kotlin.math.abs(x - down.position.x) > viewConfiguration.touchSlop) dragged = true
                        p.consume(); draft = from to if (dragged) at(x) else from
                        if (!p.pressed) { ended = true; break }
                    }
                    if (ended) m.disturb(from, if (dragged) at(x) else from)
                    held = null; draft = null
                }
            }) {
            val top = size.height * .62f; val bar = 2.dp.toPx(); val per = (b - a) / size.width
            fun x(s: Double) = ((s - a) / per).toFloat()
            var px = 0f
            while (px < size.width) {
                val from = ((a + px * per) * Wave.PER_SECOND).toInt(); val v = t.wave.peak(from, maxOf(from + 1, ((a + (px + bar) * per) * Wave.PER_SECOND).toInt())) / 127f
                if (v > 0) drawRect(c.dim, Offset(px, top * (1 - v) / 2), Size(bar * .7f, (top * v).coerceAtLeast(1f)))
                px += bar
            }
            val lanes = ArrayList<Double>(); val high = 7.dp.toPx(); val step = 9.dp.toPx()
            val all = t.disturbances.sortedBy { it.from } + listOfNotNull(draft?.let { Disturbance(0, minOf(it.first, it.second), maxOf(it.first, it.second)) })
            for (d in all) {
                var n = lanes.indexOfFirst { it < d.from }; if (n < 0) { n = lanes.size; lanes += 0.0 }
                lanes[n] = maxOf(d.to, d.from + (b - a) * .02)
                val x0 = x(d.from); val w = maxOf(6.dp.toPx(), x(d.to) - x0); val y = top + 3.dp.toPx() + minOf(n, 3) * step
                val list = d.channels.sorted().map { colours[it - 1] }.ifEmpty { listOf(c.ink) }
                list.forEachIndexed { i, k -> drawRect(k, Offset(x0, y + i * high / list.size), Size(w, high / list.size)) }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) { listOf(a, b).forEach { Text(Report.clockOf(it), color = C.dim, fontSize = 11.sp, lineHeight = 13.sp, style = figures) } }
    }
}

/** Placed as the knobs on the recorder. OK, or a tap outside, closes it; every choice is already saved. */
@Composable
private fun Picker(m: UiModel, t: Take, d: Disturbance) {
    val spots = remember { mutableStateMapOf<Int, Rect>() }
    val now by rememberUpdatedState(d.channels)
    val low = m.several; val gap = if (low) 8.dp else 12.dp // the recorder row takes room
    fun set(n: Int, on: Boolean) = m.change(d.id) { it.copy(channels = if (on) it.channels + n else it.channels - n) }
    Box(Modifier.fillMaxSize().background(Color(0xBB000000)).clickable(remember { MutableInteractionSource() }, null) { m.closePicker() }, Alignment.Center) {
        // Gaps and greyed channels neither choose nor close.
        Column(Modifier.padding(8.dp).widthIn(max = 380.dp).background(C.bg, RoundedCornerShape(14.dp)).border(1.dp, C.line, RoundedCornerShape(14.dp)).pointerInput(Unit) { detectTapGestures {} }.padding(if (low) 10.dp else 14.dp), Arrangement.spacedBy(gap)) {
            Column(Modifier.pointerInput(t.id, d.id) {
                // A finger may slide over several; the first one decides whether they are chosen or removed.
                awaitEachGesture {
                    val down = awaitFirstDown()
                    fun under(o: Offset) = spots.entries.find { it.value.contains(o) }?.key?.takeIf { it in t.armed }
                    val first = under(down.position) ?: return@awaitEachGesture
                    val on = first !in now; down.consume(); set(first, on)
                    while (true) { val p = awaitPointerEvent().changes.find { it.id == down.id } ?: break; if (!p.pressed) { p.consume(); break }; under(p.position)?.let { if ((it in now) != on) set(it, on) }; p.consume() }
                }
            }, Arrangement.spacedBy(gap)) {
                // The small recorders below, in their own row.
                val small = (1..Mate.LABELS.size).map { Mate.FIRST - 1 + it }.filter { it in t.armed || it in d.channels }
                ((1..m.view.recorder.channels.size).let { it.chunked(if (it.last <= 6) 3 else 4) } + listOf(small).filter { it.isNotEmpty() }).forEach { list -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { list.forEach { n ->
                    val can = n in t.armed; val on = n in d.channels; val label = if (n >= Mate.FIRST) stringResource(R.string.mate_label, Mate.name(n)) else stringResource(R.string.channel, n)
                    Column(Modifier.weight(1f).height(if (low) 48.dp else 64.dp).onGloballyPositioned { p -> p.parentLayoutCoordinates?.parentLayoutCoordinates?.let { spots[n] = it.localBoundingBoxOf(p) } }.clip(RoundedCornerShape(10.dp)).background(if (on) C.channel(n) else Color.Transparent).border(3.dp, if (on) C.channel(n) else C.line, RoundedCornerShape(10.dp)).alpha(if (can) 1f else .4f)
                        .semantics(mergeDescendants = true) { contentDescription = label; selected = on; role = Role.Checkbox; if (can) onClick { set(n, n !in now); true } else disabled() }, Arrangement.Center, Alignment.CenterHorizontally) {
                        Text(Mate.name(n), color = if (on) (if (n >= Mate.FIRST) C.bg else Color.Black) else C.ink, fontSize = 23.sp, lineHeight = 25.sp, fontWeight = FontWeight.Black)
                        if (!can) Text(stringResource(R.string.not_armed), color = C.ink, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1, softWrap = false)
                    }
                } } }
            }
            val ok = stringResource(R.string.ok)
            Box(Modifier.fillMaxWidth().height(if (low) 48.dp else 50.dp).background(C.ink, RoundedCornerShape(10.dp)).press(label = ok) { m.closePicker() }, Alignment.Center) { Text(ok, color = C.bg, fontSize = 18.sp, fontWeight = FontWeight.Black) }
        }
    }
}

@Composable
fun Notes(m: UiModel) {
    val names = sources.associate { it.first to stringResource(it.third) }
    Sheet(m, m.take?.marks?.sorted()?.joinToString(", ") { it.text }?.ifEmpty { null }) {
        if (!m.canNote) { Text(stringResource(R.string.no_takes), color = C.dim, fontSize = 16.sp); return@Sheet }
        // Kept here while typing: the text comes back from the take list one step later.
        key(m.takeId) {
            var text by remember { mutableStateOf(m.take?.text.orEmpty()) }
            Field(text, stringResource(R.string.note_hint), Modifier.fillMaxWidth(), 3) { text = it; m.write(it) }
            Text(stringResource(R.string.note_count, text.length), color = C.dim, fontSize = 13.sp, lineHeight = 15.sp)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(5.dp)) {
            m.takes.asReversed().filter { it.id != m.takeId }.take(100).forEach { t -> key(t.id) { TakeRow(t) { m.choose(t.id) } } }
        }
        m.links?.let { links ->
            val share = stringResource(R.string.share_report)
            Row(Modifier.fillMaxWidth().height(44.dp).background(C.panel, RoundedCornerShape(8.dp)).press(m.takes.isNotEmpty(), share) { links.shareReport(m.report { names.getValue(it) }) }, Arrangement.Center, Alignment.CenterVertically) {
                Sign(Glyph.SHARE, C.ink, 20.dp); Spacer(Modifier.width(8.dp)); Text(share, color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TakeRow(t: Take, onClick: () -> Unit) = Column(Modifier.fillMaxWidth().background(C.panel, RoundedCornerShape(8.dp)).press(onClick = onClick).padding(10.dp, 7.dp), Arrangement.spacedBy(2.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(listOfNotNull(t.scene, stringResource(R.string.take_n, t.number?.toString() ?: "–")).joinToString(" "), color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        if (t.circled) Sign(Glyph.CIRCLE, C.ink, 18.dp, stringResource(R.string.circle))
        if (NoteMark.NG in t.marks) Sign(Glyph.CROSS, C.ink, 18.dp, stringResource(R.string.ng))
        if (NoteMark.ROOM_TONE in t.marks) Sign(Glyph.QUIET, C.ink, 18.dp, stringResource(R.string.room_tone))
        if (t.falseTake) Sign(Glyph.FALSE_TAKE, C.ink, 18.dp, stringResource(R.string.false_take))
    }
    if (t.parts.isNotEmpty()) Text(t.parts.map { partText(it) }.joinToString("   "), color = C.ink, fontSize = 13.sp)
    if (t.text.isNotBlank()) Text(t.text, color = C.ink, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    val more = listOfNotNull(Report.clockOf(t.length), t.disturbances.size.takeIf { it > 0 }?.let { stringResource(R.string.disturbance_count, it) }, t.claps.lastOrNull()?.let { stringResource(R.string.clap_at, it) })
    Text(more.joinToString("   "), color = C.dim, fontSize = 13.sp, style = figures, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
