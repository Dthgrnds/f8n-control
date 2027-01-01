package app.liuku

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.liuku.core.*

private val figures = TextStyle(fontFeatureSettings = "tnum")
private val trustColours = listOf(Color(0xFFFF4A3D), Color(0xFFFFC02E), Color(0xFF39C463))

/** Lies over everything. REC and STOP are not here. */
@Composable
fun SlateLayer(m: UiModel) = when {
    m.slating == Slating.UNPLUG -> Unplug(m)
    m.slateText -> SlateText(m)
    else -> SlateScreen(m)
}

/** The cable is pulled out, over and over, until it happens. A tap opens the slate with the cable still in. */
@Composable
private fun Unplug(m: UiModel) {
    BackHandler { m.closeSlate() }
    val label = stringResource(R.string.unplug)
    val t by rememberInfiniteTransition(label = "unplug").animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "unplug")
    val phone = remember { PathParser().parsePathString("M35 8h50a7 7 0 0 1 7 7v80a7 7 0 0 1-7 7H35a7 7 0 0 1-7-7V15a7 7 0 0 1 7-7zM54 95h12").toPath() }
    val plug = remember { PathParser().parsePathString("M55 104h10v9H55z").toPath() }
    val cable = remember { PathParser().parsePathString("M52 113h16v12H52zM60 125v40").toPath() }
    val done = remember { PathParser().parsePathString("M44 55l12 12 21-25").toPath() }
    val ink = C.ink
    Box(Modifier.fillMaxSize().background(C.bg).press(label = label) { m.skipUnplug() }.semantics { contentDescription = label }, Alignment.Center) {
        Canvas(Modifier.size(240.dp, 420.dp)) {
            val k = size.width / 120f; val line = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            scale(k, k, androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(phone, ink, style = line)
                translate(top = 46f * ((t - .2f) / .4f).coerceIn(0f, 1f)) { drawPath(plug, ink); drawPath(cable, ink, style = line) }
                drawPath(done, trustColours[2], alpha = ((t - .6f) / .12f).coerceIn(0f, 1f), style = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

@Composable
private fun SlateScreen(m: UiModel) {
    BackHandler {} // only the BACK button leaves the slate
    val shown by produceState(m.slate.shown(m.time()), m) { while (true) withFrameNanos { value = m.slate.shown(m.time()) } }
    val dark = m.slateDark != shown.flash
    val bg = if (dark) Color.Black else Color.White
    val ink = if (dark) Color.White else Color.Black
    BoxWithConstraints(Modifier.fillMaxSize().background(bg).windowInsetsPadding(WindowInsets.displayCutout)) {
        if (maxWidth > maxHeight) Column {
            Zebra(ink, Modifier.fillMaxWidth().height(34.dp))
            Row(Modifier.weight(1f)) {
                Column(Modifier.width(76.dp).fillMaxHeight()) { Spacer(Modifier.height(40.dp)); BackArea(m, ink, Modifier.weight(1f).fillMaxWidth()); Box(Modifier.height(40.dp).padding(start = 8.dp)) { Logo(ink, 20.sp) } }
                Content(m, shown, ink, true, Modifier.weight(1f).fillMaxHeight())
                ClapArea(m, ink, Modifier.width(150.dp).fillMaxHeight())
            }
            Zebra(ink, Modifier.fillMaxWidth().height(34.dp))
        } else Row {
            Zebra(ink, Modifier.width(30.dp).fillMaxHeight())
            Column(Modifier.weight(1f)) {
                BackArea(m, ink, Modifier.fillMaxWidth().height(72.dp))
                Content(m, shown, ink, false, Modifier.weight(1f).fillMaxWidth())
                ClapArea(m, ink, Modifier.fillMaxWidth().height(180.dp))
                Row(Modifier.height(46.dp).padding(start = 8.dp)) { Logo(ink, 22.sp) }
            }
            Zebra(ink, Modifier.width(30.dp).fillMaxHeight())
        }
    }
}

/** Room for the fingers. Touching it does nothing. */
@Composable
private fun Zebra(ink: Color, modifier: Modifier) = Canvas(modifier.clipToBounds()) {
    val lean = minOf(size.width, size.height); val w = lean * 1.1f
    val wide = size.width > size.height
    var at = -lean
    while (at < maxOf(size.width, size.height)) {
        drawPath(Path().apply {
            if (wide) { moveTo(at, size.height); lineTo(at + lean, 0f); lineTo(at + lean + w, 0f); lineTo(at + w, size.height) }
            else { moveTo(0f, at + lean); lineTo(size.width, at); lineTo(size.width, at + w); lineTo(0f, at + lean + w) }
            close()
        }, ink)
        at += 2 * w
    }
}

@Composable
private fun BackArea(m: UiModel, ink: Color, modifier: Modifier) = Box(modifier, Alignment.Center) {
    val back = stringResource(R.string.back)
    Box(Modifier.size(64.dp, 48.dp).border(1.dp, ink.copy(alpha = .5f), RoundedCornerShape(8.dp)).press(label = back) { m.closeSlate() }.semantics { contentDescription = back }, Alignment.Center) {
        Text(back, Modifier.clearAndSetSemantics {}, color = ink.copy(alpha = .65f), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Reacts when the finger lands, not when it lifts. */
@Composable
private fun ClapArea(m: UiModel, ink: Color, modifier: Modifier) {
    val text = stringResource(if (m.frozen) R.string.run_on else R.string.clap)
    Box(modifier.padding(8.dp).border(2.dp, ink.copy(alpha = .6f), RoundedCornerShape(14.dp))
        .semantics { contentDescription = text; role = Role.Button; onClick { m.clap(); true } }
        .pointerInput(m) { awaitEachGesture { awaitFirstDown(); m.clap() } }, Alignment.Center) {
        Text(text, Modifier.clearAndSetSemantics {}, ink.copy(alpha = .65f), 32.sp, fontWeight = FontWeight.Black, maxLines = 1)
    }
}

@Composable
private fun Content(m: UiModel, v: Shown, ink: Color, wide: Boolean, modifier: Modifier) = BoxWithConstraints(modifier) {
    // Larger text on a tablet; a phone keeps the ordinary size.
    val k = minOf(maxWidth / 520.dp, maxHeight / 300.dp).coerceIn(1f, 2.4f)
    CompositionLocalProvider(LocalDensity provides LocalDensity.current.let { Density(it.density * k, it.fontScale.coerceAtMost(1.15f)) }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 8.dp), Arrangement.SpaceEvenly) {
            Fields(m, v.state, ink, wide)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val size = with(LocalDensity.current) { (maxWidth / 5.75f).toSp() }
                Text(v.timecode, Modifier.fillMaxWidth(), ink, size, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, textAlign = TextAlign.Center, style = figures, lineHeight = size)
            }
            Row(Modifier.fillMaxWidth().height(46.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Column(Modifier.background(trustColours[v.trust], RoundedCornerShape(8.dp)).padding(8.dp, 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val parts = (v.error ?: "– ms").split(" · ")
                    Text(parts[0], color = Color.Black, fontSize = 20.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black, maxLines = 1, style = figures)
                    parts.getOrNull(1)?.let { Text(it, color = Color.Black, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, style = figures) }
                }
                Text(when (v.state) {
                    SlateState.NONE -> stringResource(R.string.slate_none)
                    SlateState.RATE -> stringResource(R.string.slate_rate)
                    SlateState.DIFFERS -> stringResource(R.string.slate_differs, m.slate.heard?.label.orEmpty())
                    SlateState.SYNCING -> stringResource(R.string.slate_syncing)
                    SlateState.SYNCED -> stringResource(R.string.slate_synced)
                    SlateState.ALONE -> stringResource(R.string.slate_alone, v.aloneMinutes)
                    SlateState.FROZEN -> stringResource(R.string.slate_frozen)
                }, Modifier.weight(1f), ink, 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, lineHeight = 17.sp, overflow = TextOverflow.Ellipsis)
                if (m.view.lost) Sign(Glyph.BLUETOOTH_OFF, ink, 26.dp, stringResource(R.string.link_lost))
                // "All rolling" only when every recorder has confirmed. Else another shape, not only another colour.
                if (m.several) m.crewView.let { c -> if (c.running) Text(if (c.all) "● " + stringResource(R.string.all_rolling, c.members.size).uppercase() else stringResource(R.string.slate_missing, c.rolling, c.members.size, c.missing.joinToString(" ") { it.label }),
                    (if (c.all) Modifier.background(Color(0xFFD3231A), RoundedCornerShape(6.dp)) else Modifier.border(2.dp, ink, RoundedCornerShape(6.dp))).padding(8.dp, 3.dp), if (c.all) Color.White else ink, 15.sp, lineHeight = 17.sp, fontWeight = FontWeight.Black, maxLines = 2) }
                else if (m.view.recording && !m.view.paused) Text("REC", Modifier.background(Color(0xFFD3231A), RoundedCornerShape(6.dp)).padding(8.dp, 3.dp), Color.White, 17.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}

@Composable
private fun Fields(m: UiModel, state: SlateState, ink: Color, wide: Boolean) {
    val r = m.view.recorder; val change = stringResource(R.string.slate_text)
    @Composable fun RowScope.cell(name: Int, value: String?, big: Boolean = false) = Column(Modifier.weight(1f)) {
        Text(stringResource(name), color = ink.copy(alpha = .7f), fontSize = 13.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value.orEmpty().ifEmpty { "–" }, color = ink, fontSize = if (big) 30.sp else 15.sp, lineHeight = if (big) 34.sp else 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    @Composable fun RowScope.rate() = Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.field_rate), color = ink.copy(alpha = .7f), fontSize = 13.sp, lineHeight = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        RateBadge(m, state, ink)
    }
    @Composable fun line(cells: @Composable RowScope.() -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp), content = cells)
    Column(Modifier.fillMaxWidth().press(label = change) { m.slateText = true }.semantics { contentDescription = change }, Arrangement.spacedBy(6.dp)) {
        line { cell(R.string.field_scene, r.scene, true); cell(R.string.field_take, r.take?.toString(), true); cell(R.string.field_roll, m.slateFields[SlateField.ROLL], true) }
        val date = m.today()
        line {
            cell(R.string.field_production, m.slateFields[SlateField.PRODUCTION]); cell(R.string.field_director, m.slateFields[SlateField.DIRECTOR]); cell(R.string.field_camera, m.slateFields[SlateField.CAMERA])
            if (wide) { cell(R.string.field_date, date); rate() }
        }
        if (!wide) line { cell(R.string.field_date, date); rate(); Spacer(Modifier.weight(1f)) }
    }
}

/** What stands on the slate, the fine adjustment, and the claps so far. */
@Composable
private fun SlateText(m: UiModel) {
    BackHandler { m.slateText = false }
    @Composable fun title(id: Int) = Text(stringResource(id), color = C.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    @Composable fun dim(text: String) = Text(text, color = C.dim, fontSize = 14.sp, lineHeight = 19.sp)
    Column(Modifier.fillMaxSize().background(C.bg).safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(14.dp), Arrangement.spacedBy(10.dp)) {
        val ok = stringResource(R.string.ok)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { title(R.string.slate_text) }
            Box(Modifier.size(88.dp, 48.dp).background(C.ink, RoundedCornerShape(10.dp)).press(label = ok) { m.slateText = false }, Alignment.Center) { Text(ok, color = C.bg, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
        dim(stringResource(R.string.slate_text_help))
        listOf(SlateField.PRODUCTION to R.string.field_production, SlateField.ROLL to R.string.field_roll, SlateField.DIRECTOR to R.string.field_director, SlateField.CAMERA to R.string.field_camera).forEach { (f, id) ->
            val name = stringResource(id)
            Text(name, Modifier.clearAndSetSemantics {}, C.dim, 14.sp)
            BasicTextField(m.slateFields[f].orEmpty(), { m.setSlateField(f, it.take(40)) }, Modifier.fillMaxWidth().heightIn(min = 48.dp).border(1.dp, C.dim, RoundedCornerShape(6.dp)).padding(10.dp, 13.dp).semantics { contentDescription = name },
                textStyle = TextStyle(C.ink, 17.sp, FontWeight.Bold), singleLine = true, cursorBrush = SolidColor(C.ink), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Triple(true, Glyph.BLACK, R.string.slate_dark), Triple(false, Glyph.WHITE, R.string.slate_light)).forEach { (dark, g, id) ->
                Option(g, stringResource(id), m.slateDark == dark, true, Modifier.weight(1f)) { m.chooseSlateDark(dark) }
            }
        }
        title(R.string.field_rate)
        dim(stringResource(R.string.rate_help))
        (listOf<Rate?>(null) + Rate.entries).chunked(4).forEach { list ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                list.forEach { r -> val text = r?.label ?: stringResource(R.string.rate_follow); Choice(m.slateRate == r, true, text, Modifier.weight(1f), { m.chooseSlateRate(r) }) { Text(text, color = C.ink, fontSize = 13.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2) } }
            }
        }
        title(R.string.slate_adjust)
        dim(stringResource(R.string.slate_adjust_help))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(-5, 5).forEach { step ->
                val text = "%+d ms".format(java.util.Locale.ROOT, step)
                Choice(false, true, text, Modifier.width(96.dp), { m.calibrateSlate(step) }) { Text(text, color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            }
            Text("%+d ms".format(java.util.Locale.ROOT, m.slateCalibration), color = C.ink, fontSize = 18.sp, fontWeight = FontWeight.Black, style = figures)
        }
        title(R.string.drift)
        DriftArea(m)
        title(R.string.claps)
        if (m.claps.isEmpty()) dim(stringResource(R.string.no_claps))
        m.claps.takeLast(30).reversed().forEach { c ->
            Text("${c.timecode}   ${listOf(c.scene, c.take).filter { it.isNotEmpty() }.joinToString(" / ")}   ${c.error}   ${c.day}", color = C.ink, fontSize = 14.sp, style = figures)
        }
    }
}
