package app.liuku

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.liuku.core.*

private val Red = Color(0xFFD3231A)
private val Yellow = Color(0xFFFFC52E)

fun word(r: Roll) = when (r) {
    Roll.STOPPED -> R.string.mate_ready; Roll.STARTING -> R.string.mate_starting; Roll.ROLLING -> R.string.recording; Roll.PAUSED -> R.string.mate_paused; Roll.STOPPING -> R.string.mate_stopping
    Roll.NOT_STOPPED -> R.string.mate_no_stop; Roll.NOT_CONFIRMED -> R.string.mate_no_start; Roll.UNKNOWN -> R.string.mate_lost; Roll.MAY_BE_RECORDING -> R.string.mate_maybe
}

private fun left(minutes: Int?) = minutes?.let { if (it >= 60) "${it / 60} h" else "$it min" } ?: "–"
private fun charge(p: Power?) = p?.run { if (external) decivolts?.let { "%.0f V".format(java.util.Locale.ROOT, it / 10.0) } else percent?.let { "$it %" } ?: decivolts?.let { "%.1f V".format(java.util.Locale.ROOT, it / 10.0) } } ?: "–"
private fun worry(p: Power?) = p?.takeIf { !it.external }?.percent?.let(Alert::recorder) ?: 0

/** One tile for each recorder, in places that never change. */
@Composable
fun RecorderRow(m: UiModel, low: Boolean) = Row(Modifier.fillMaxWidth().height(if (low) 60.dp else 80.dp).padding(4.dp, 4.dp, 4.dp, 0.dp), Arrangement.spacedBy(3.dp)) {
    m.crewView.members.forEach { Tile(m, it, low, Modifier.weight(1f)) }
}

@Composable
private fun Tile(m: UiModel, r: MemberView, low: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(6.dp); val night = m.theme == Theme.RED
    val red = if (night) C.ink else Red
    // In the red theme, colours cannot tell the states apart: filled is recording, a thick frame is a warning.
    val (ground, ink, edge) = when (r.roll) {
        Roll.ROLLING, Roll.STOPPING, Roll.NOT_STOPPED -> Triple(red, if (night) Color.Black else Color.White, red)
        Roll.NOT_CONFIRMED -> if (night) Triple(Color.Black, C.ink, C.ink) else Triple(Yellow, Color.Black, Yellow)
        Roll.UNKNOWN, Roll.MAY_BE_RECORDING -> Triple(C.panel, C.ink, C.high)
        else -> Triple(C.panel, C.ink, if (r.roll == Roll.STOPPED) C.line else C.ink)
    }
    val state = stringResource(word(r.roll)); val name = stringResource(R.string.mate_label, r.label)
    val hatch = r.roll == Roll.MAY_BE_RECORDING; val dashed = r.roll == Roll.STARTING || r.roll == Roll.STOPPING; val stripe = if (night) C.line else Red.copy(alpha = .45f)
    val thick = r.roll == Roll.NOT_CONFIRMED && night || m.mate == r.key
    Column(modifier.fillMaxHeight().clip(shape).background(ground).drawBehind {
        if (hatch) { val step = 14.dp.toPx(); var x = -size.height; while (x < size.width) { drawLine(stripe, androidx.compose.ui.geometry.Offset(x, size.height), androidx.compose.ui.geometry.Offset(x + size.height, 0f), 6.dp.toPx()); x += step } }
        val w = (if (thick) 3 else if (dashed) 2 else 1).dp.toPx()
        drawRoundRect(if (dashed) ink else if (m.mate == r.key) ink else edge, androidx.compose.ui.geometry.Offset(w / 2, w / 2), androidx.compose.ui.geometry.Size(size.width - w, size.height - w), androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()),
            androidx.compose.ui.graphics.drawscope.Stroke(w, pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())) else null))
    }.press(label = name) { m.toggleMate(r.key) }.semantics { contentDescription = name; stateDescription = state; selected = m.mate == r.key }.padding(6.dp, if (low) 3.dp else 5.dp), Arrangement.SpaceBetween) {
        // Does not follow the phone's text size, as it must fit.
        @Composable fun fixed(text: String, size: Int, weight: FontWeight, modifier: Modifier = Modifier, colour: Color = ink) { val s = with(LocalDensity.current) { size.dp.toSp() }
            Text(text, modifier.clearAndSetSemantics {}, colour, s, lineHeight = s * 1.12f, fontWeight = weight, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip) }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
            fixed(r.label, 17, FontWeight.Black)
            if (low) fixed(state, 11, FontWeight.Bold, Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
            if (!r.lost && r.view.link >= Link.WEAK) Sign(Glyph.BLUETOOTH, ink, 14.dp)
            if (r.follow == Follow.ROLLS) Sign(Glyph.LOOP, ink, 16.dp, stringResource(R.string.rolls))
            when {
                r.roll == Roll.ROLLING -> Box(Modifier.size(12.dp).background(ink, CircleShape))
                r.roll == Roll.PAUSED -> Row(Modifier.size(10.dp, 12.dp), Arrangement.SpaceBetween) { repeat(2) { Box(Modifier.size(3.dp, 12.dp).background(ink)) } }
                r.roll == Roll.STOPPED || dashed -> Box(Modifier.size(12.dp).border(2.dp, ink.copy(alpha = if (dashed) .5f else 1f), CircleShape))
                else -> fixed(if (r.lost) "?" else "!", 17, FontWeight.Black)
            }
        }
        if (!low) fixed(state, 12, FontWeight.Bold)
        Meter(r.meter, Modifier.fillMaxWidth().height(6.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            @Composable fun figure(text: String, alert: Int) { val hot = alert >= 3 && !(alert == 4 && m.blink)
                fixed(text, 11, if (alert >= 2) FontWeight.Black else FontWeight.Normal, if (hot) Modifier.background(ink, RoundedCornerShape(2.dp)).padding(horizontal = 2.dp) else Modifier, if (hot) (if (ground == C.panel) C.bg else ground) else ink) }
            val d = r.view.recorder.device
            figure(charge(d.power), worry(d.power)); figure(left(d.minutesLeft), d.minutesLeft?.let(Alert::timeLeft) ?: 0)
        }
    }
}

@Composable
private fun Meter(level: Int?, modifier: Modifier) { val c = C; Canvas(modifier) {
    drawRect(Color.Black); val v = (level ?: 0) / 127f
    fun part(from: Float, to: Float, k: Color) { if (v > from) drawRect(k, androidx.compose.ui.geometry.Offset(size.width * from, 0f), androidx.compose.ui.geometry.Size(size.width * (minOf(v, to) - from), size.height)) }
    part(0f, .7f, c.low); part(.7f, .92f, c.mid); part(.92f, 1f, c.high)
} }

@Composable
private fun Head(title: String, onClose: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f), C.ink, if (title.length > 22) 17.sp else 20.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
    val close = stringResource(R.string.close); Box(Modifier.size(48.dp, 40.dp).press(label = close, onClick = onClose), Alignment.Center) { Sign(Glyph.CROSS, C.ink, label = close) }
}

/** One recorder, in the place of the channels. */
@Composable
fun MateSheet(m: UiModel, r: MemberView) = Column(Modifier.fillMaxSize().background(C.bg).pointerInput(Unit) { detectTapGestures {} }.padding(4.dp).background(C.panel, RoundedCornerShape(10.dp)).verticalScroll(rememberScrollState()).padding(10.dp), Arrangement.spacedBy(8.dp)) {
    val main = r.key.isEmpty(); val d = r.view.recorder.device
    Head(listOf(r.label, r.name.ifEmpty { r.model }).joinToString(" · ")) { m.mate = null }
    val time = d.elapsedSeconds?.takeIf { r.roll.recording }?.let { "   %d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) }.orEmpty()
    Text(stringResource(when (r.roll) { Roll.NOT_CONFIRMED -> R.string.mate_no_start_long; Roll.NOT_STOPPED -> R.string.mate_no_stop_long; Roll.MAY_BE_RECORDING -> R.string.no_contact; Roll.UNKNOWN -> R.string.mate_lost_long; else -> word(r.roll) }) + time, color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp)
    d.message?.let { Text(it, color = C.ink, fontSize = 15.sp) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val start = stringResource(R.string.start_only); val stop = stringResource(R.string.stop_only)
        Choice(false, r.view.canRec && !r.view.rec.pending, start, Modifier.weight(1f), { m.startOnly(r.key) }) { Text(start, color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
        val can = r.view.recording && !r.view.stop.pending; val shape = RoundedCornerShape(10.dp)
        Hold(m.stopHold, can, stop, {}, { m.stopOnly(r.key) }, Modifier.weight(1f).height(60.dp).clip(shape).border(1.dp, C.line, shape).alpha(if (can) 1f else .4f)) { p ->
            Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().fillMaxWidth(p).background(C.armed.copy(alpha = .55f)))
            Text(stop, Modifier.clearAndSetSemantics {}, C.ink, 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        }
    }
    Meter(r.meter, Modifier.fillMaxWidth().height(20.dp))
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        listOf(R.string.recorder_power to charge(d.power), R.string.time_left to left(d.minutesLeft)).forEach { (id, v) -> Column { Text(stringResource(id), color = C.dim, fontSize = 13.sp); Text(v, color = C.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold) } }
    }
    if (!main) {
        val may = !m.recording
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Follow.REC to R.string.follows, Follow.ROLLS to R.string.rolls).forEach { (f, id) -> val t = stringResource(id)
                Choice(r.follow == f, may, t, Modifier.weight(1f), { m.follow(r.key, f) }) { Text(t, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) } }
        }
        Text(stringResource(if (!may) R.string.mate_locked else if (r.follow == Follow.ROLLS) R.string.rolls_help else R.string.follows_help), color = C.dim, fontSize = 14.sp, lineHeight = 19.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val hint = stringResource(R.string.mate_name); var text by remember(r.key) { mutableStateOf(r.name) }
            BasicTextField(text, { text = it.take(16); m.nameMate(r.key, text) }, Modifier.weight(1f).heightIn(min = 48.dp).border(1.dp, C.line, RoundedCornerShape(8.dp)).padding(10.dp, 13.dp).semantics { contentDescription = hint },
                textStyle = TextStyle(C.ink, 16.sp), singleLine = true, cursorBrush = SolidColor(C.ink)) { inner -> Box { if (text.isEmpty()) Text(hint, Modifier.clearAndSetSemantics {}, C.dim, 16.sp, maxLines = 1); inner() } }
            Mate.LABELS.forEach { l -> val t = stringResource(R.string.mate_letter, l)
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)).border(if (r.label == l) 3.dp else 1.dp, if (r.label == l) C.ink else C.line, RoundedCornerShape(8.dp)).press(may, t) { m.label(r.key, l) }.semantics { contentDescription = t; selected = r.label == l }.alpha(if (may) 1f else .4f), Alignment.Center) { Text(l, color = C.ink, fontSize = 18.sp, fontWeight = FontWeight.Black) } }
        }
        val remove = stringResource(R.string.mate_remove)
        Choice(false, may, remove, Modifier.fillMaxWidth(), { m.removeMate(r.key) }) { Text(remove, color = C.ink, fontSize = 15.sp) }
    }
}

/** The recorders of this session, and the ones that can be added. */
@Composable
fun RecordersSheet(m: UiModel) = Column(Modifier.fillMaxSize().background(C.bg).pointerInput(Unit) { detectTapGestures {} }.padding(4.dp).background(C.panel, RoundedCornerShape(10.dp)).verticalScroll(rememberScrollState()).padding(10.dp), Arrangement.spacedBy(8.dp)) {
    DisposableEffect(m.mayAddMate) { if (m.mayAddMate) m.links?.seek(true); onDispose { m.links?.seek(false) } }
    Head(stringResource(R.string.recorders)) { m.closePanel() }
    @Composable fun line(left: String, right: String, label: String, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).border(1.dp, C.line, RoundedCornerShape(8.dp)).press(label = label, onClick = onClick).semantics(mergeDescendants = true) {}.padding(12.dp, 6.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Text(left, Modifier.weight(1f), C.ink, 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(right, color = C.ink, fontSize = 14.sp) }
    m.crewView.members.forEach { r -> line(listOf(r.label, r.name.ifEmpty { r.model }).joinToString(" · "), stringResource(if (r.key.isEmpty()) R.string.mate_main else if (r.lost) R.string.mate_not_found else word(r.roll)), stringResource(R.string.mate_label, r.label)) { m.toggleMate(r.key) } }
    m.mateProblem?.let { Text(stringResource(it), color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold) }
    if (m.mayAddMate) {
        Text(stringResource(R.string.mate_add), color = C.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        m.offered.forEach { (k, n) -> val add = stringResource(R.string.mate_add_this); line(n, add, add) { m.offer(k, n) } }
        if (m.offered.isEmpty()) Text(stringResource(R.string.finding), color = C.dim, fontSize = 15.sp)
    }
    Text(stringResource(R.string.recorders_help), color = C.dim, fontSize = 14.sp, lineHeight = 19.sp)
}

/** "3 of 4": yellow only when somebody is missing, not while they are starting. */
@Composable
fun Count(m: UiModel, ink: Color) {
    val c = m.crewView; val n = c.members.size; val ready = c.members.count { !it.lost }
    val miss = (c.running || c.failed.isNotEmpty()) && !c.all && c.starting.isEmpty()
    val text = when {
        c.all && c.running -> stringResource(R.string.all_rolling, n)
        c.running || c.starting.isNotEmpty() || c.failed.isNotEmpty() -> stringResource(R.string.some_of, c.rolling, n)
        c.rolling > 0 -> stringResource(R.string.no_open_take)
        ready == n -> stringResource(R.string.all_ready, n)
        else -> stringResource(R.string.some_ready, ready, n)
    }
    val size = with(LocalDensity.current) { 14.dp.toSp() }
    Text(text, if (miss) Modifier.background(Yellow, RoundedCornerShape(4.dp)).padding(6.dp, 1.dp) else Modifier, if (miss) Color.Black else ink, size, lineHeight = size * 1.2f, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false)
}

/** What is wrong, and with which one. The one that loses sound comes first. */
@Composable
fun crewMessage(m: UiModel): Pair<String, Boolean>? {
    val c = m.crewView
    fun those(r: Roll) = c.members.filter { it.roll == r }.joinToString(", ") { it.label }.ifEmpty { null }
    val failed = those(Roll.NOT_CONFIRMED)
    return when {
        failed != null && !c.running -> stringResource(R.string.rec_not_confirmed) to true
        failed != null -> stringResource(R.string.did_not_start, failed) to true
        else -> those(Roll.MAY_BE_RECORDING)?.let { stringResource(R.string.lost_maybe, it) to true }
            ?: those(Roll.NOT_STOPPED)?.let { stringResource(R.string.did_not_stop, it) to true }
            ?: c.members.firstNotNullOfOrNull { x -> x.view.recorder.message?.let { "${x.label}: $it" } }?.let { it to true }
            ?: those(Roll.UNKNOWN)?.takeIf { c.running }?.let { stringResource(R.string.lost_one, it) to true }
            ?: c.members.filter { it.view.rec == Answer.WAITING || it.roll == Roll.STARTING && it.view.rec == Answer.NONE }.takeIf { it.isNotEmpty() && c.running }?.let { l -> stringResource(R.string.starting_those, l.joinToString(", ") { it.label }) to false }
            ?: if (c.members.any { it.view.rec == Answer.WAITING || it.view.stop == Answer.WAITING }) stringResource(R.string.rec_confirming) to false else null
    }
}

@Composable
fun partText(p: Part) = when (p.has) {
    Part.Has.MISSING -> stringResource(R.string.part_missing, p.label)
    Part.Has.LOST -> stringResource(R.string.part_lost, p.label)
    Part.Has.RECORDED -> p.from?.let { stringResource(R.string.part_from, p.label, Report.clockOf(it.toDouble())) } ?: "${p.label} ●"
}
