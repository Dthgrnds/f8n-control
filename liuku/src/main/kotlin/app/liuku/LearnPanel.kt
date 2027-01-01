package app.liuku

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import app.liuku.core.*
import app.liuku.core.Role
import app.liuku.core.Target
import io.github.f8ncontrol.core.Midi

private val Role.label get() = when (this) {
    Role.FADER -> R.string.fader; Role.PAN -> R.string.pan; Role.TRIM -> R.string.trim
    Role.ARM -> R.string.learn_arm; Role.PFL -> R.string.learn_pfl; Role.MUTE -> R.string.learn_mute; Role.OPEN -> R.string.learn_open
    Role.REC -> R.string.rec_button; Role.STOP -> R.string.stop_button; Role.PLAY -> R.string.learn_play
    Role.BACK -> R.string.learn_back; Role.AHEAD -> R.string.learn_ahead
    Role.KNOBS_TRIM -> R.string.learn_knobs_trim; Role.KNOBS_PAN -> R.string.learn_knobs_pan
}

private val Preset.hint get() = when (this) {
    Preset.MIDIMIX -> R.string.preset_midimix; Preset.NANOKONTROL -> R.string.preset_nano; Preset.NANOKONTROL2 -> R.string.preset_nano2; Preset.GRAPHITE_MF8 -> R.string.preset_mf8
    Preset.LAUNCH_CONTROL -> R.string.preset_lc; Preset.LAUNCH_CONTROL_XL -> R.string.preset_lcxl; Preset.LAUNCH_CONTROL_3 -> R.string.preset_lc3; Preset.LAUNCH_CONTROL_XL_3 -> R.string.preset_lcxl3
    Preset.X_TOUCH -> R.string.preset_xtouch; Preset.X_TOUCH_COMPACT -> R.string.preset_xcompact; Preset.X_TOUCH_MINI -> R.string.preset_xmini
    Preset.APC40 -> R.string.preset_apc; Preset.APC40_MK2 -> R.string.preset_apc2; Preset.ICON_P1 -> R.string.preset_p1; Preset.ICON_V1 -> R.string.preset_v1
    Preset.FADERPORT_8, Preset.FADERPORT_16 -> R.string.preset_fp8; Preset.FADERPORT -> R.string.preset_fp; Preset.MIDIPLUS_UP -> R.string.preset_up; Preset.D700 -> R.string.preset_d700; Preset.MIXFACE -> R.string.preset_mixface
}

@Composable
private fun name(t: Target) = stringResource(t.role.label).let { if (t.role.each) "$it ${t.strip + 1}" else it }

/** In Settings: the way in. */
@Composable
fun LearnEntry(m: UiModel) {
    val go = stringResource(R.string.learn); val who = m.controller
    Choice(false, who != null, go, Modifier.fillMaxWidth(), { m.openLearn() }) {
        Text(go, color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(who?.let { w -> w + (io.github.f8ncontrol.core.isSmcMixer(w) || Preset.of(w) == null).let { if (it) "" else "\n" + stringResource(R.string.preset_known) } } ?: stringResource(R.string.learn_none), color = C.dim, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Teaches the app what the controls on a MIDI controller do. */
@Composable
fun LearnPanel(m: UiModel) {
    val l = m.learning ?: return
    val wanted = l.wanted
    Column(Modifier.fillMaxSize().background(C.bg).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, null) {}.padding(8.dp), Arrangement.spacedBy(8.dp)) {
    // What to do now, and what has just happened. It does not scroll, and its height is fixed, so nothing moves under the finger.
    Column(Modifier.fillMaxWidth().height(148.dp).border(2.dp, if (wanted != null) C.ink else C.line, RoundedCornerShape(10.dp)).padding(10.dp, 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(wanted?.let { name(it) } ?: m.controller.orEmpty(), Modifier.weight(1f), C.ink, 20.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val done = stringResource(R.string.learn_done)
            Box(Modifier.height(48.dp).clip(RoundedCornerShape(8.dp)).background(C.ink).press(true, done) { m.closePanel() }.padding(horizontal = 16.dp), Alignment.Center) { Text(done, color = C.bg, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        }
        val news = said(l)
        if (wanted != null) Text(stringResource(when { wanted.role == Role.FADER -> R.string.learn_move; wanted.role.turns -> R.string.learn_turn; else -> R.string.learn_press }), color = C.ink, fontSize = 15.sp, lineHeight = 19.sp)
        else if (news == null) {
            val p = l.preset.takeIf { !l.own }
            if (p != null) { Text(p.title, color = C.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold); Text(stringResource(p.hint), color = C.ink, fontSize = 13.sp, lineHeight = 16.sp) }
            else Text(stringResource(if (l.standard) R.string.learn_start_standard else R.string.learn_start), color = C.ink, fontSize = 14.sp, lineHeight = 17.sp)
        }
        if (news != null) Text(news, color = if (l.say == Learner.Say.NOT_A_BUTTON) C.high else C.ink, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.weight(1f))
        l.heard?.let { h -> Text(sign(h) + (l.map.act(h.copy(value = if (h.value == 0) 1 else h.value))?.let { "  →  " + name(it.target) } ?: ""), color = C.dim, fontSize = 13.sp, maxLines = 1) }
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
    Role.entries.filter { it.each }.forEach { r ->
        Text(stringResource(r.label), color = C.dim, fontSize = 14.sp, lineHeight = 16.sp)
        Row(Modifier.fillMaxWidth().offset(y = (-6).dp), Arrangement.spacedBy(4.dp)) { for (i in 0..7) Cell(m, l, Target(r, i), "${i + 1}", Modifier.weight(1f)) }
    }
    Role.entries.filter { !it.each }.let { listOf(it.take(5), it.drop(5)) }.forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) { row.forEach { r -> Cell(m, l, Target(r), when (r) { Role.BACK -> "<<"; Role.AHEAD -> ">>"; else -> stringResource(r.label) }, Modifier.weight(1f)) } }
    }
    Text(stringResource(R.string.learn_help), color = C.dim, fontSize = 13.sp, lineHeight = 17.sp)
    if (wanted != null && l.map.has(wanted)) {
        val off = stringResource(R.string.learn_remove, name(wanted))
        Choice(false, true, off, Modifier.fillMaxWidth(), { m.unlearn(wanted) }) { Text(off, color = C.ink, fontSize = 15.sp) }
    }
    Text(stringResource(R.string.preset_title), color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Text(stringResource(R.string.preset_help), color = C.dim, fontSize = 13.sp, lineHeight = 17.sp)
    Preset.entries.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        pair.forEach { p -> Sure(p.title, l.own || l.preset != p, Modifier.weight(1f), chosen = !l.own && l.preset == p) { m.take(p) } }
        if (pair.size == 1) Spacer(Modifier.weight(1f))
    } }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Sure(stringResource(R.string.learn_standard), !l.standard, Modifier.weight(1f)) { m.layout(true) }
        Sure(stringResource(R.string.learn_clear), l.map.uses.isNotEmpty(), Modifier.weight(1f)) { m.layout(false) }
    }
    }
    }
}

@Composable
private fun said(l: Learning) = l.learned?.takeIf { l.say == Learner.Say.LEARNED }.let { t -> when {
    l.say == Learner.Say.NOT_A_BUTTON -> stringResource(R.string.learn_not_button)
    t != null -> stringResource(R.string.learn_learned, name(t)) + l.before?.let { " " + stringResource(R.string.learn_before, name(it)) }.orEmpty()
    else -> null
} }

private fun sign(h: Midi) = when (h.kind) { Midi.Kind.NOTE -> "Note ${h.number}"; Midi.Kind.CC -> "CC ${h.number}"; Midi.Kind.BEND -> "Pitch bend"; Midi.Kind.PROGRAM -> "Program ${h.number}" } + ", ch ${h.channel + 1}: ${h.value}"

@Composable
private fun Cell(m: UiModel, l: Learning, t: Target, text: String, modifier: Modifier) {
    val on = l.map.has(t); val now = l.wanted == t; val label = name(t)
    val state = stringResource(if (on) R.string.learn_has else R.string.learn_has_not)
    val shape = RoundedCornerShape(7.dp)
    Box(modifier.height(48.dp).clip(shape).background(if (now) C.ink else if (on) C.panel else C.bg).border(if (on || now) 2.dp else 1.dp, if (on || now) C.ink else C.line, shape)
        .press(true, label) { m.learn(t) }.semantics { contentDescription = label; stateDescription = state; selected = now }, Alignment.Center) {
        Text(text, color = if (now) C.bg else if (on) C.ink else C.dim, fontSize = if (text.length > 6) 12.sp else 15.sp, lineHeight = 14.sp, fontWeight = if (on || now) FontWeight.Black else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** Taught controls are lost, so it takes a second tap. */
@Composable
private fun Sure(text: String, enabled: Boolean, modifier: Modifier, chosen: Boolean = false, onClick: () -> Unit) {
    var asked by remember { mutableStateOf(false) }
    LaunchedEffect(asked) { if (asked) { kotlinx.coroutines.delay(3000); asked = false } }
    val shown = if (asked) stringResource(R.string.learn_sure) else text
    Choice(asked || chosen, enabled || chosen, shown, modifier, { if (chosen) Unit else if (asked) { asked = false; onClick() } else asked = true }) { Text(shown, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) }
}
