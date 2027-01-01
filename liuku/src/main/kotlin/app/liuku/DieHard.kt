package app.liuku

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import app.liuku.core.*
import java.util.Locale

private fun f(pattern: String, vararg v: Any) = String.format(Locale.ROOT, pattern, *v)

/** What to measure next. */
private fun advice(c: DriftCurve): Int {
    val at = c.points.map { it.celsius }
    return when { at.isEmpty() -> R.string.hard_none; at.size == 1 -> R.string.hard_one; at.none { it < 15 } -> R.string.hard_cold; at.none { it > 30 } -> R.string.hard_warm; else -> R.string.hard_all }
}

/** For those who want to measure their own phone. As in Samtaka. */
@Composable
fun DieHard(m: UiModel) {
    val digits = TextStyle(fontFeatureSettings = "tnum"); val res = LocalContext.current.resources
    @Composable fun small(id: Int, vararg v: Any) = Text(if (v.isEmpty()) stringResource(id) else stringResource(id, *v), color = C.dim, fontSize = 14.sp, lineHeight = 19.sp)
    @Composable fun switch(on: Boolean, id: Int, change: (Boolean) -> Unit) { val t = stringResource(id); Choice(on, true, t, Modifier.fillMaxWidth(), { change(!on) }) { Text((if (on) "✓  " else "") + t, color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) } }
    small(R.string.hard_help)
    switch(m.dieHard, R.string.hard_title, m::chooseDieHard)
    if (!m.dieHard) return
    val curve = m.curve; var chosen by remember { mutableStateOf<Double?>(null) }
    val at = (chosen ?: m.celsius ?: 23.0).coerceIn(0.0, HOTTEST); val band = curve.at(at)
    if (curve.points.isNotEmpty()) {
        val words = stringResource(R.string.hard_says, f("%.0f", at), f("%+.1f", band.ppm), f("%+.1f", band.low), f("%+.1f", band.high))
        DriftChart(curve, at, C.ink, C.dim, C.bg, stringResource(R.string.hard_chart) + ". " + words, "ppm") { chosen = it }
        Text(words, color = C.ink, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        small(R.string.hard_legend)
    }
    m.celsius?.let { small(R.string.hard_now, f("%.1f", it)) }
    Text(stringResource(advice(curve)), color = C.ink, fontSize = 15.sp, lineHeight = 20.sp)
    switch(m.correcting, R.string.hard_correct, m::chooseCorrecting)
    small(R.string.hard_correct_help)
    val measured = m.drifts.filter { it.conditions != null }.take(20)
    measured.forEach { r ->
        val c = r.conditions!!; val used = m.onCurve(r) && CurvePoint.of(r.drift, c) != null
        val why = when { c.leftOut -> R.string.hard_left_out; used -> null; !m.onCurve(r) -> R.string.hard_other; !c.known -> R.string.hard_no_heat; r.drift.changed -> R.string.hard_changed; else -> R.string.hard_short }?.let { stringResource(it) }
        Row(Modifier.fillMaxWidth().border(1.dp, C.line, RoundedCornerShape(8.dp)).clickable { m.leaveOut(r) }.padding(10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            Text(f("%.0f °C", c.celsius), Modifier.width(52.dp), C.ink, 15.sp, fontWeight = FontWeight.Bold, style = digits, textDecoration = if (used) null else TextDecoration.LineThrough)
            Column(Modifier.weight(1f)) { Text(f("%+.1f ppm, ±%.1f", r.drift.ppm, r.drift.ppmUncertain), color = C.ink, fontSize = 15.sp, style = digits); Text(listOfNotNull(duration(res, r.drift.awayMs), r.endedAt, why).joinToString(", "), color = C.dim, fontSize = 13.sp, lineHeight = 17.sp) }
        }
    }
    if (measured.isNotEmpty()) small(R.string.hard_tap)
    Text(stringResource(R.string.hard_how), color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    small(R.string.hard_how_1); small(R.string.hard_how_2)
}
