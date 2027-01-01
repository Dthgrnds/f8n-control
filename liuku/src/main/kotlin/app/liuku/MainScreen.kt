package app.liuku

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import app.liuku.core.*

private val Dark = Color(0xFF060708)
private val RecRed = Color(0xFFD3231A)
private val digits = TextStyle(fontFeatureSettings = "tnum")

@Composable
fun LiukuApp(m: UiModel) {
    androidx.compose.ui.platform.LocalConfiguration.current.let { m.sideways = it.screenWidthDp > it.screenHeightDp }
    val c = palettes.getValue(m.theme)
    CompositionLocalProvider(LocalColours provides c, LocalTextStyle provides TextStyle.Default) {
        if (m.slating != Slating.NONE) { SlateLayer(m); return@CompositionLocalProvider }
        m.listen?.takeIf { m.listening }?.let { ListenScreen(m, it); return@CompositionLocalProvider }
        BackHandler(m.panel != null || m.open != null || m.renaming != null || m.mate != null) { if (m.mate != null) m.mate = null else if (m.renaming != null) m.renaming = null else if (m.panel != null) m.closePanel() else m.open = null }
        Column(Modifier.fillMaxSize().background(c.bg)) {
            BoxWithConstraints(Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f)) { RecordingBar(m); if (m.several) RecorderRow(m, true); Work(m, Modifier.weight(1f)) }
                    // Marks may scroll on a very low screen; REC and STOP never do.
                    Column(Modifier.width(272.dp)) {
                        IconRow(m)
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), Arrangement.Center) { Marks(m, 2) }
                        TransportZone(m)
                    }
                } else Column(Modifier.fillMaxSize()) {
                    IconRow(m); RecordingBar(m); if (m.several) RecorderRow(m, false); Work(m, Modifier.weight(1f)); if (m.panel != Panel.LEARN) Marks(m, 4) // room for the controls
                    // The taller the phone, the higher the buttons, so the thumb reaches them without a new grip.
                    // 94 dp is 15 mm, asked for after the second test on a phone.
                    val high = this@BoxWithConstraints.maxHeight
                    TransportZone(m, ((high - 640.dp) * .2f).coerceIn(0.dp, 60.dp) + ((high - 580.dp) * .9f).coerceIn(0.dp, 94.dp))
                }
            }
            InfoRow(m)
        }
    }
}

/** The channels, with any open panel on top. REC and STOP are never covered. */
@Composable
private fun Work(m: UiModel, modifier: Modifier) = Box(modifier.fillMaxWidth()) {
    val setup = m.setup
    if (setup != null) SetupArea(m, setup, Modifier.fillMaxSize().padding(4.dp)) else ChannelArea(m, Modifier.fillMaxSize().padding(4.dp))
    if (m.panel == Panel.DISTURBANCES) Disturbances(m) else if (m.panel == Panel.NOTES) Notes(m) else if (m.panel == Panel.LEARN) LearnPanel(m) else if (m.panel == Panel.RECORDERS) RecordersSheet(m) else m.panel?.let { p ->
        // The tap that closes a panel must not also reach what is underneath.
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).clickable(remember { MutableInteractionSource() }, null) { m.closePanel() }) {
            val scroll = key(p) { rememberScrollState() }
            Box(Modifier.align(Alignment.TopCenter).padding(8.dp)) {
            Column(Modifier.widthIn(max = 520.dp).clip(RoundedCornerShape(14.dp)).background(C.bg)
                .border(1.dp, C.line, RoundedCornerShape(14.dp)).clickable(remember { MutableInteractionSource() }, null) {}
                .verticalScroll(scroll).padding(14.dp), Arrangement.spacedBy(12.dp)) { PanelContent(m, p) }
            // Otherwise nobody knows that there is more below.
            if (scroll.canScrollForward) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp).size(64.dp, 24.dp).background(C.bg, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)), Alignment.Center) { Sign(Glyph.ARROW, C.ink, 20.dp, modifier = Modifier.rotate(90f)) }
            }
        }
    }
    if (m.several && m.panel == null) m.mateView?.let { key(it.key) { MateSheet(m, it) } }
}

@Composable
private fun IconRow(m: UiModel) {
    val locked = m.recording
    Row(Modifier.fillMaxWidth().height(52.dp)) {
        listOf(Triple(Panel.DISTURBANCES, Glyph.EAR, R.string.disturbances), Triple(Panel.NOTES, Glyph.PEN, R.string.notes),
            Triple(Panel.FOLDERS, Glyph.FOLDER, R.string.folders), null,
            Triple(Panel.SETTINGS, Glyph.GEAR, if (locked) R.string.settings_recording else R.string.settings),
            Triple(Panel.SLATE, Glyph.SLATE, R.string.slate)).forEach { item ->
            val p = item?.first; val g = item?.second ?: Glyph.OUTPUTS // null stands for the outputs, which are a page and no panel
            val news = p == Panel.SETTINGS && !locked && m.updates?.found != null
            val label = stringResource(if (news) R.string.settings_update else item?.third ?: R.string.view_outputs)
            val lock = p == Panel.FOLDERS && locked
            val grey = lock || p == Panel.FOLDERS // under construction
            val on = if (p == null) m.layout == Layout.OUTPUTS else m.panel == p
            Box(Modifier.weight(1f).fillMaxHeight().background(if (on) C.panel else Color.Transparent).press(!lock && (p != null || m.setup == null), label) { if (p == null) m.toggleOutputs() else if (p == Panel.SLATE) m.openSlate() else m.toggle(p) }
                .semantics { contentDescription = label }, Alignment.Center) {
                Sign(g, C.ink.copy(alpha = if (grey) .35f else 1f), if (p == null) 27.dp else 30.dp, modifier = if (p == null) Modifier.offset(y = 7.dp) else Modifier)
                if (p == null) Text("OUT", Modifier.offset((-6).dp, (-14).dp).clearAndSetSemantics {}, C.ink, with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.toSp() }, fontWeight = FontWeight.Black)
                val open = if (p == Panel.DISTURBANCES) m.latestTake?.withoutSource ?: 0 else 0
                if (open > 0) Text("$open", Modifier.offset(13.dp, (-13).dp).background(C.armed, CircleShape).padding(horizontal = 5.dp).clearAndSetSemantics {}, C.onMark, 12.sp, fontWeight = FontWeight.Black, lineHeight = 17.sp)
                if (news) Box(Modifier.offset(13.dp, (-12).dp).size(11.dp).background(Color(0xFF4C9BFF), CircleShape))
                if (lock) Sign(Glyph.LOCK, C.ink, 17.dp, modifier = Modifier.offset(15.dp, 11.dp).background(C.bg, CircleShape))
            }
        }
    }
}

@Composable
private fun RecordingBar(m: UiModel) {
    val v = m.view; val r = v.recorder; val several = m.several
    val on = if (several) m.crewView.running else v.recording
    val ink = if (on) Color.White else C.ink
    val state = stringResource(when { v.paused -> R.string.paused; on -> R.string.recording; r.rolling == null -> R.string.unknown; r.rolling == Rolling.PLAYING -> R.string.playing; else -> R.string.stopped })
    BoxWithConstraints(Modifier.fillMaxWidth().height(60.dp).background(if (on) RecRed else C.panel)) {
        val wide = maxWidth >= 480.dp // held sideways, or a tablet
        val size = if (wide) (maxWidth.value * .062f).coerceIn(30f, 38f).sp else (maxWidth.value * .072f).coerceIn(24f, 32f).sp
        val gap = if (wide) 12.dp else 8.dp
        Row(Modifier.fillMaxSize().padding(start = 12.dp), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
            if (v.paused) Row(Modifier.size(14.dp, 18.dp), Arrangement.SpaceBetween) { repeat(2) { Box(Modifier.size(5.dp, 18.dp).background(Color.White)) } }
            else if (on) Box(Modifier.size(14.dp).background(Color.White, CircleShape))
            // The same form as on the recorder.
            Text(m.elapsed?.let { "%03d:%02d:%02d".format(it / 3600, it / 60 % 60, it % 60) } ?: "---:--:--",
                Modifier.semantics { stateDescription = state }, ink, size, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, style = digits)
            Column(Modifier.weight(1f)) {
                Text(state, color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                val take = r.take?.toString() ?: "–"
                val text = r.scene?.let { stringResource(R.string.scene_take, it, take) } ?: stringResource(R.string.take_only, take)
                Text(text, color = ink, fontSize = if (text.length > 11) 12.sp else 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.fillMaxHeight().then(if (m.simulator != null) Modifier.press { m.toggle(Panel.SIMULATOR) } else Modifier).padding(horizontal = if (wide) 10.dp else 8.dp),
                Arrangement.Center, Alignment.End) {
                if (several) Count(m, ink)
                // Thin where the timer is heavy, so that the two are not confused.
                Text(r.timecode ?: "--:--:--:--", color = ink, fontSize = if (several) 12.sp else if (wide) size else 13.sp, lineHeight = if (several) 14.sp else if (wide) size else 16.sp,
                    fontWeight = if (wide) FontWeight.Light else FontWeight.Normal, maxLines = 1, softWrap = false, style = digits)
                if (m.simulator != null) Text(stringResource(R.string.simulated), Modifier.padding(top = 2.dp).border(1.dp, ink, RoundedCornerShape(4.dp)).padding(4.dp, 1.dp), ink, 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Marks(m: UiModel, columns: Int) {
    val v = m.view
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(hint) { if (hint) { kotlinx.coroutines.delay(1500); hint = false } }
    val shape = RoundedCornerShape(8.dp)
    val marks = m.latestTake?.marks.orEmpty()
    @Composable fun toggle(g: Glyph, text: String, on: Boolean, needs: Feature?, modifier: Modifier, onClick: () -> Unit) {
        // NG and Room tone are kept in the app, so they work without contact too.
        val can = if (needs == null) m.canNote else !v.lost && needs in v.features
        Face(g, text, on, can, modifier.clip(shape).press(can, text, onClick).semantics { selected = on })
    }
    val cells: List<@Composable (Modifier) -> Unit> = listOf(
        { toggle(Glyph.CIRCLE, stringResource(R.string.circle), v.recorder.circled == true, Feature.CIRCLE, it) { m.session.circle() } },
        { toggle(Glyph.CROSS, stringResource(R.string.ng), NoteMark.NG in marks, null, it) { m.mark(NoteMark.NG) } },
        { toggle(Glyph.QUIET, stringResource(R.string.room_tone), NoteMark.ROOM_TONE in marks, null, it) { m.mark(NoteMark.ROOM_TONE) } },
        { mod ->
            val text = stringResource(R.string.false_take)
            Hold(Tuning.FALSE_TAKE_HOLD_MS, v.canFalseTake && !m.recording, text, { hint = true }, { m.falseTake(); m.held() }, mod.clip(shape)) { p ->
                Face(Glyph.FALSE_TAKE, if (hint) stringResource(R.string.hold_seconds, "3") else text, false, v.canFalseTake && !m.recording, Modifier.fillMaxSize())
                Box(Modifier.matchParentSize().wrapContentWidth(Alignment.Start).fillMaxHeight().fillMaxWidth(p).background(C.armed.copy(alpha = .55f)))
            }
        })
    Column(Modifier.fillMaxWidth().padding(6.dp, 3.dp), Arrangement.spacedBy(6.dp)) {
        cells.chunked(columns).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { row.forEach { it(Modifier.weight(1f).height(54.dp)) } } }
    }
}

@Composable
private fun Face(g: Glyph, text: String, on: Boolean, enabled: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(8.dp)
    val ink = if (on) C.bg else C.ink
    Column(modifier.alpha(if (enabled) 1f else .4f).background(if (on) C.ink else C.panel, shape).border(1.dp, if (on) C.ink else C.line, shape), Arrangement.Center, Alignment.CenterHorizontally) {
        Sign(g, ink, 22.dp)
        Text(text, color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private val ButtonSize = 72.dp

/** Text on a transport button. Its size does not follow the phone's text size, as it must fit inside. */
@Composable
private fun OnButton(text: String, size: Dp, colour: Color, italic: Boolean = false) {
    val fixed = with(androidx.compose.ui.platform.LocalDensity.current) { size.toSp() }
    Text(text, Modifier.clearAndSetSemantics {}, colour, fixed, fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal, lineHeight = fixed * 1.15f,
        fontWeight = if (italic) FontWeight.Medium else FontWeight.Black, maxLines = 1, softWrap = false)
}

/**
 * Dark in every theme. Only the two shapes react; all space around them is dead, at least 30 dp on
 * every side. The buttons are larger than Android's 48 dp minimum, so it does not widen them.
 */
@Composable
private fun TransportZone(m: UiModel, lift: Dp = 0.dp) {
    val v = m.view; val several = m.several; val canRec = m.canRec; val canStop = m.canStop
    val recWaits = if (several) m.crewView.starting.isNotEmpty() else v.rec.pending; val stopWaits = if (several) m.crewView.members.any { it.roll == Roll.STOPPING } else v.stop.pending
    val seconds = (m.stopHold / 1000.0).let { if (it % 1 == 0.0) "${it.toInt()}" else "$it" }
    Row(Modifier.fillMaxWidth().background(Dark).padding(bottom = lift).height(132.dp).padding(30.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val rec = stringResource(R.string.rec)
        Box(Modifier.size(ButtonSize).clip(CircleShape).then(if (canRec) Modifier.background(Color(0xFFE5281E)) else Modifier.border(3.dp, Color(0xFF5E1A16), CircleShape))
            .then(if (recWaits) Modifier.border(5.dp, Color.White, CircleShape) else Modifier)
            .press(canRec, rec) { m.rec() }.semantics { contentDescription = rec }, Alignment.Center) {
            OnButton(stringResource(R.string.rec_button), 21.dp, if (canRec) Color.White else Color(0xFF9A5A54))
        }
        val waiting = v.rec == Answer.WAITING || v.stop == Answer.WAITING
        val warning = listOfNotNull(when { v.rec == Answer.MISSING -> stringResource(R.string.rec_not_confirmed); v.stop == Answer.MISSING -> stringResource(R.string.stop_not_confirmed); v.name == Answer.MISSING -> stringResource(R.string.name_not_confirmed); else -> null },
            v.recorder.message).joinToString("\n") // the recorder's own words, such as "No Card !"
        val crew = if (several) crewMessage(m) else null
        if (several) Text(crew?.first.orEmpty(), Modifier.weight(1f).padding(horizontal = 10.dp).wrapContentHeight(unbounded = true), if (crew?.second == true) Color(0xFFFFC52E) else Color.White, 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        else Text(when { m.setup != null -> ""; v.lost -> stringResource(R.string.rec_inactive); warning.isNotEmpty() -> warning; waiting -> stringResource(R.string.rec_confirming); else -> "" },
            Modifier.weight(1f).padding(horizontal = 12.dp).wrapContentHeight(unbounded = true), if (v.lost) Color(0xFFA9B0BA) else if (warning.isNotEmpty()) Color(0xFFFFC52E) else Color.White,
            if (v.lost) 14.sp else if (v.recorder.message != null) 15.sp else 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Hold(m.stopHold, canStop, stringResource(R.string.stop), {}, { m.stop() }, Modifier.size(ButtonSize)) { p ->
            val shape = RoundedCornerShape(5.dp)
            Box(Modifier.fillMaxSize().clip(shape).then(if (canStop) Modifier.background(Color(0xFFE9EDF2)) else Modifier.border(3.dp, Color(0xFF4A5059), shape))
                .then(if (stopWaits) Modifier.border(5.dp, RecRed, shape) else Modifier), Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().fillMaxHeight(p).background(Color(0xFFFF8A80))) // light, so the text stays readable
                Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                    val stop = stringResource(R.string.stop_button)
                    OnButton(stop, if (stop.length > 4) 17.dp else 20.dp, if (canStop) Color.Black else Color(0xFF8B929C))
                    if (canStop && m.stopHold > 0) OnButton(stringResource(R.string.hold_for, seconds), 11.5.dp, Color.Black, italic = true)
                }
            }
        }
    }
}

/** Information only: this row lies in Android's gesture area, so nothing here reacts to touch. */
@Composable
private fun InfoRow(m: UiModel) {
    val v = m.view; val r = v.recorder
    val screen = androidx.compose.ui.platform.LocalConfiguration.current
    val upright = screen.screenHeightDp > screen.screenWidthDp
    // As large as the width allows. It does not follow the phone's text size, as all five must fit.
    val size = if (upright) (screen.screenWidthDp / 21f).coerceIn(15f, 22f).dp else 17.dp
    Row(Modifier.fillMaxWidth().background(Color.Black).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
        .padding(bottom = if (upright) 8.dp else 0.dp).height(if (upright) 44.dp else 34.dp).padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        val left = r.minutesLeft
        Item(size, when (r.card) { 1 -> Glyph.SD_CARD_1; 2 -> Glyph.SD_CARD_2; else -> Glyph.SD_CARD }, stringResource(R.string.time_left), left?.let { if (it >= 60) "%d:%02d h".format(it / 60, it % 60) else "$it min" } ?: "–", left?.let(Alert::timeLeft) ?: 0, m.blink)
        Item(size, if (m.mixer) Glyph.MIXER else Glyph.MIXER_OFF, stringResource(if (m.mixer) R.string.mixer_on else R.string.mixer_off), "", if (m.mixer) 1 else if (m.simulator != null || m.mixerGone) 3 else 0, m.blink)
        val (label, colour) = when (v.link) {
            Link.GOOD -> R.string.link_good to Color(0xFF4C9BFF)
            Link.WEAK -> R.string.link_weak to Color(0xFFFFB02E)
            Link.CRITICAL -> R.string.link_critical to Color(0xFFFF4438)
            Link.LOST -> R.string.link_lost to Color(0xFFFF4438)
        }
        val invert = v.link == Link.CRITICAL && m.blink
        Box(Modifier.background(if (invert) colour else Color.Transparent, RoundedCornerShape(4.dp)).padding(5.dp, 1.dp)) {
            Sign(if (v.lost) Glyph.BLUETOOTH_OFF else Glyph.BLUETOOTH, if (invert) Color.Black else colour, size * 1.4f, stringResource(label))
        }
        val power = r.power
        val volts = power?.decivolts?.let { "%.1f V".format(java.util.Locale.ROOT, it / 10.0) }
        Item(size, Glyph.BATTERY, stringResource(R.string.recorder_power), if (power == null) "–" else if (power.external) volts ?: "–" else power.percent?.let { "$it %" } ?: volts ?: "–",
            power?.percent?.takeIf { !power.external }?.let(Alert::recorder) ?: if (power == null) 0 else 1, m.blink)
        val phone = m.phonePercent
        val calm = m.charging && !m.drainingOnCharger
        Item(size, Glyph.PHONE, stringResource(R.string.phone_battery), phone?.let { "$it %" } ?: "–", if (calm) 1 else phone?.let(Alert::phone) ?: 0, m.blink, if (calm) Color(0xFF4CCB6A) else null)
    }
}

@Composable
private fun Item(size: Dp, g: Glyph, label: String, text: String, level: Int, blink: Boolean, own: Color? = null) {
    val red = Color(0xFFFF4438)
    val invert = level == 4 && blink
    val ink = own ?: when { invert -> Color.Black; level >= 3 -> red; level >= 1 -> Color(0xFFF1F3F6); else -> Color(0xFF8B929C) }
    Row(Modifier.background(if (invert) red else Color.Transparent, RoundedCornerShape(4.dp)).padding(5.dp, 1.dp)
        .semantics(mergeDescendants = true) { contentDescription = label }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Sign(g, ink, size * 1.3f)
        if (text.isNotEmpty()) Text(text, color = ink, fontSize = with(androidx.compose.ui.platform.LocalDensity.current) { size.toSp() }, fontWeight = if (level >= 2) FontWeight.Black else FontWeight.Normal, maxLines = 1, style = digits)
    }
}

@Composable
private fun PanelContent(m: UiModel, p: Panel) {
    @Composable fun title(id: Int) = Text(stringResource(id), color = C.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    when (p) {
        // Nothing here works yet. Which commands the recorder has for it is not known (docs/CAPTURE-CARD.md).
        Panel.FOLDERS -> {
            title(R.string.folders_title)
            Text(stringResource(R.string.under_construction), color = C.ink, fontSize = 20.sp, fontWeight = FontWeight.Black)
            listOf(R.string.folders_browse, R.string.folders_play, R.string.folders_rename_take, R.string.folders_new, R.string.folders_rename, R.string.folders_delete, R.string.folders_mark).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { id -> val t = stringResource(id); Choice(false, false, t, Modifier.weight(1f), {}) { Text(t, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) } }
                }
            }
            Text(stringResource(R.string.folders_help), color = C.dim, fontSize = 14.sp, lineHeight = 19.sp)
        }
        Panel.SETTINGS -> {
            if (!m.recording) { m.updates?.found?.let { NewVersion(it) }; m.updates?.takeIf { !it.answered }?.let { UpdateQuestion(it) } }
            Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { title(R.string.appearance) }; Logo(C.ink, 20.sp) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple(Theme.BLACK, Glyph.BLACK, R.string.theme_black), Triple(Theme.WHITE, Glyph.WHITE, R.string.theme_white), Triple(Theme.RED, Glyph.MOON, R.string.theme_red)).forEach { (t, g, id) ->
                    Option(g, stringResource(id), m.theme == t, true, Modifier.weight(1f)) { m.choose(t) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple(Layout.ROW, Glyph.ROW, R.string.view_row), Triple(Layout.GRID, Glyph.GRID, R.string.view_grid),
                    Triple(Layout.ARMED, Glyph.ARMED, R.string.view_armed)).forEach { (l, g, id) ->
                    Option(g, stringResource(id), m.layout == l, m.mayChoose(l), Modifier.weight(1f)) { m.choose(l) }
                }
            }
            // A test tone would end up in the take.
            if (m.recording) { Text(stringResource(R.string.settings_rest_locked), color = C.dim, fontSize = 14.sp, lineHeight = 19.sp); return }
            title(R.string.stop_hold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tuning.STOP_HOLD_MS.forEach { ms ->
                    val text = if (ms == 0) stringResource(R.string.instant) else stringResource(R.string.seconds, if (ms % 1000 == 0) "${ms / 1000}" else "${ms / 1000.0}")
                    Choice(m.stopHold == ms, true, text, Modifier.weight(1f), { m.chooseStopHold(ms) }) { Text(text, color = C.ink, maxLines = 1, softWrap = false, fontSize = if (ms == 0) 15.sp else 20.sp, fontWeight = FontWeight.Bold) }
                }
            }
            m.links?.let { links ->
                title(R.string.connection)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val end = stringResource(if (m.simulator != null) R.string.to_recorder else R.string.disconnect)
                    Choice(false, true, end, Modifier.weight(1f), { m.closePanel(); links.leave() }) { Text(end, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) }
                    val share = stringResource(R.string.share_log)
                    Choice(false, true, share, Modifier.weight(1f), { links.shareLog() }) { Text(share, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) }
                }
            }
            title(R.string.slate_sound)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(Triple(ClapSound.TONE_1K, Glyph.SINE_LOW, R.string.sound_1k), Triple(ClapSound.TONE_3K, Glyph.SINE, R.string.sound_3k), Triple(ClapSound.SWEEP, Glyph.SWEEP, R.string.sound_sweep), Triple(ClapSound.CLAPPER, Glyph.SLATE, R.string.sound_clapper)).forEach { (s, g, id) ->
                    Option(g, stringResource(id), m.tone.sound == s, true, Modifier.weight(1f)) { m.choose(m.tone.copy(sound = s)) }
                }
            }
            // Length to the left, volume to the right: both are understood without words.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tone.LENGTHS.forEach { ms -> ToneStep(m.tone.ms == ms, "$ms", "ms", stringResource(R.string.tone_length, ms)) { m.choose(m.tone.copy(ms = ms)) } }
                Spacer(Modifier.width(6.dp))
                Tone.VOLUMES.forEach { v -> ToneStep(m.tone.percent == v, "$v", "%", stringResource(R.string.tone_volume, v)) { m.choose(m.tone.copy(percent = v)) } }
            }
            if (m.setup == null) {
                title(R.string.recorders)
                val more = stringResource(R.string.recorders_open)
                Choice(false, true, more, Modifier.fillMaxWidth(), { m.toggle(Panel.RECORDERS) }) { Text(more, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) }
            }
            title(R.string.learn_title); LearnEntry(m)
            if (m.listen != null) {
                title(R.string.listen_settings); val open = stringResource(R.string.listen_title)
                Choice(false, true, open, Modifier.fillMaxWidth(), { m.openListening() }) { Text(open, color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold); Text(stringResource(R.string.listen_settings_help), color = C.dim, fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.Center) }
            }
            title(R.string.hard_title); val hard = stringResource(R.string.hard_open)
            Choice(m.dieHard, true, hard, Modifier.fillMaxWidth(), { m.toggle(Panel.DIEHARD) }) { Text(hard, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) }
            title(R.string.language)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LANGUAGES.forEach { (code, name) -> Choice(m.language == code, true, name, Modifier.weight(1f), { m.chooseLanguage(code) }) { Text(name, color = C.ink, fontSize = 15.sp) } }
            }
            m.updates?.let { u -> title(R.string.updates); UpdateArea(u) }
            BreakEntry(m)
        }
        Panel.DIEHARD -> { title(R.string.hard_title); DieHard(m) }
        Panel.PHANTOM -> m.open?.let { n ->
            val on = m.view.recorder.channels[n - 1].phantom; val volts = m.view.recorder.phantomVolts ?: 48
            Text(stringResource(R.string.channel, n) + ": " + stringResource(when (on) { true -> R.string.phantom_on; false -> R.string.phantom_off; null -> R.string.phantom_unknown }, volts),
                color = if (on == true) C.high else C.ink, fontSize = 20.sp, fontWeight = FontWeight.Black)
            Text(stringResource(R.string.phantom_help), color = C.ink, fontSize = 16.sp, lineHeight = 22.sp)
            m.links?.let { links ->
                val change = stringResource(R.string.phantom_change)
                Choice(false, !m.recording, change, Modifier.fillMaxWidth(), { m.closePanel(); links.letGo() }) { Text(change, color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
            if (m.recording) Text(stringResource(R.string.phantom_not_now), color = C.dim, fontSize = 14.sp)
        }
        Panel.SIMULATOR -> m.simulator?.let { s ->
            title(R.string.sim_title)
            // The simulator is plain Kotlin, so this counter tells the panel to read it again.
            var changes by remember { mutableIntStateOf(0) }
            key(changes) {
                fun signal(x: SimulatedDriver.Signal) { s.signal = if (s.signal == x) SimulatedDriver.Signal.STRONG else x }
                listOf<Triple<Int, Boolean, () -> Unit>>(
                    Triple(R.string.sim_weak, s.signal == SimulatedDriver.Signal.WEAK) { signal(SimulatedDriver.Signal.WEAK) },
                    Triple(R.string.sim_critical, s.signal == SimulatedDriver.Signal.CRITICAL) { signal(SimulatedDriver.Signal.CRITICAL) },
                    Triple(R.string.sim_lost, !s.linkUp) { s.linkUp = !s.linkUp },
                    Triple(R.string.sim_slow, s.slow) { s.slow = !s.slow },
                    Triple(R.string.sim_ignore, s.ignoreRec) { s.ignoreRec = !s.ignoreRec },
                    Triple(R.string.sim_low, s.minutesLeft < 60) { val low = s.minutesLeft >= 60; s.minutesLeft = if (low) 4 else 754; s.power = s.power.copy(percent = if (low) 9 else 82) },
                    Triple(R.string.sim_dc, s.power.external) { s.power = s.power.copy(external = !s.power.external) },
                    Triple(R.string.sim_mixer, m.mixer) { m.mixer = !m.mixer },
                ).map { (id, on, act) -> Triple(stringResource(id), on, act) }.plus(m.crewView.members.mapNotNull { r -> m.simulatedMate(r.key)?.let { r.label to it } }.flatMap { (l, d) -> listOf<Triple<String, Boolean, () -> Unit>>(
                    Triple("$l: " + stringResource(R.string.sim_lost), !d.linkUp) { d.linkUp = !d.linkUp }, Triple("$l: " + stringResource(R.string.sim_ignore), d.refuseRec) { d.refuseRec = !d.refuseRec }) }).chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (text, on, act) ->
                            Choice(on, true, text, Modifier.weight(1f), { act(); changes++ }) { Text(text, color = C.ink, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        else -> Unit // drawn elsewhere
    }
}

@Composable
fun Option(g: Glyph, text: String, on: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) =
    Choice(on, enabled, text, modifier, onClick) {
        Sign(g, C.ink, 30.dp)
        Text(text, color = C.ink, fontSize = 13.sp, maxLines = 1)
    }

@Composable
private fun RowScope.ToneStep(on: Boolean, value: String, unit: String, label: String, onClick: () -> Unit) = Choice(on, true, label, Modifier.weight(1f).semantics { contentDescription = label }, onClick) {
    Text(value, color = C.ink, fontSize = 17.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    Text(unit, color = C.ink, fontSize = 13.sp, lineHeight = 15.sp, maxLines = 1)
}

/** The hidden way to Våg, for breaks. */
@Composable
private fun BreakEntry(m: UiModel) {
    var why by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (why && !m.mayRest) Text(stringResource(R.string.break_not_now), color = C.dim, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
        Box(Modifier.heightIn(min = 48.dp).press { if (m.mayRest) m.rest() else why = true }.padding(horizontal = 16.dp), Alignment.Center) { Text("on a break?", color = C.dim, fontSize = 13.sp) }
    }
}

/** Tells about a newer version. The browser downloads it, and Android asks before it installs. */
@Composable
private fun NewVersion(r: Release) {
    val browser = androidx.compose.ui.platform.LocalUriHandler.current; val get = stringResource(R.string.update_get)
    var failed by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().border(2.dp, Color(0xFF4C9BFF), RoundedCornerShape(10.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.update_found, r.version), color = C.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        if (r.news.isNotEmpty()) Text(r.news, color = C.ink, fontSize = 15.sp, lineHeight = 20.sp)
        Choice(false, true, get, Modifier.fillMaxWidth(), { failed = runCatching { browser.openUri(r.url) }.isFailure }) { Text(get, color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        Text(if (failed) r.url else stringResource(R.string.update_help), color = C.dim, fontSize = 14.sp, lineHeight = 19.sp)
    }
}

/** Asked once. Until there is an answer, the app looks for nothing by itself. */
@Composable
private fun UpdateQuestion(u: Updates) {
    val yes = stringResource(R.string.update_yes); val no = stringResource(R.string.update_no)
    Column(Modifier.fillMaxWidth().border(2.dp, C.dim, RoundedCornerShape(10.dp)).padding(12.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.update_question), color = C.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.update_question_text), color = C.ink, fontSize = 15.sp, lineHeight = 20.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice(false, true, yes, Modifier.weight(1f), { u.chooseAutomatic(true); u.daily() }) { Text(yes, color = C.ink, fontSize = 15.sp) }
            Choice(false, true, no, Modifier.weight(1f), { u.chooseAutomatic(false) }) { Text(no, color = C.ink, fontSize = 15.sp) }
        }
    }
}

@Composable
private fun UpdateArea(u: Updates) {
    val ask = stringResource(R.string.update_ask); val auto = stringResource(R.string.update_auto)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(false, u.state != Updates.State.CHECKING, ask, Modifier.weight(1f), { u.ask() }) { Text(ask, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) }
        Choice(u.automatic, true, auto, Modifier.weight(1f), { u.chooseAutomatic(!u.automatic) }) { Text(auto, color = C.ink, fontSize = 15.sp, textAlign = TextAlign.Center) }
    }
    val state = when (u.state) {
        Updates.State.CHECKING -> R.string.update_checking
        Updates.State.NEWEST -> R.string.update_newest
        Updates.State.FAILED -> R.string.update_failed
        else -> if (u.found != null) R.string.update_above else R.string.update_what
    }
    Text(stringResource(state), color = C.dim, fontSize = 14.sp, lineHeight = 19.sp)
}
