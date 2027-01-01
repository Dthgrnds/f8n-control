package app.liuku

import android.content.res.Resources
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.liuku.core.*
import java.util.Locale
import kotlin.math.*

private val figures = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")

/** The words of a drift report, for the screen and for sharing. */
class DriftText(private val r: Resources, private val report: DriftReport) {
    private val d = report.drift
    private fun f(pattern: String, vararg v: Any) = String.format(Locale.ROOT, pattern, *v)

    val headline get() = when {
        d.changed -> r.getString(R.string.drift_changed)
        !d.clear -> r.getString(R.string.drift_small, f("%.0f", ceil(d.uncertainMs)))
        else -> r.getString(if (d.driftMs > 0) R.string.drift_ahead else R.string.drift_behind, f("%.1f", abs(d.driftMs)))
    }
    fun rows(): List<Pair<String, String>> = buildList {
        add(r.getString(R.string.drift_away) to duration(r, d.awayMs))
        if (d.changed) return@buildList
        add(r.getString(R.string.drift_ms) to f("%+.1f ms, ±%.1f", d.driftMs, d.uncertainMs))
        add(r.getString(R.string.drift_frames, d.rate.label) to f("%+.2f, ±%.2f", d.frames, d.uncertainMs / d.rate.ms))
        add(r.getString(R.string.drift_rate) to f("%+.2f ppm, ±%.2f", d.ppm, d.ppmUncertain))
        add(r.getString(R.string.drift_hour) to f("%+.1f ms, %+.3f frame", d.msPerHour, d.framesPerHour))
        if (d.clear) add(r.getString(R.string.drift_one) to duration(r, d.msPerFrame))
        add(r.getString(R.string.drift_estimate) to f("±%.0f ms, ", ceil(report.estimateMs)) + r.getString(if (abs(d.driftMs - (report.conditions?.correctedMs ?: 0.0)) <= report.estimateMs) R.string.drift_enough else R.string.drift_too_low))
        report.conditions?.let { c ->
            if (c.correctedMs != 0.0) add(r.getString(R.string.drift_corrected) to f("%+.1f ms", c.correctedMs))
            add(r.getString(R.string.drift_celsius) to if (c.known) f("%.1f °C (%.0f–%.0f)", c.celsius, c.low, c.high) else r.getString(R.string.drift_unknown))
            add(r.getString(R.string.drift_asleep) to f("%.0f %%", c.asleep * 100))
        }
    }
    val advice get() = if (!d.changed && d.ppmUncertain > 2) r.getString(R.string.drift_advice, duration(r, d.msForGoodResult)) else null
    fun text() = (listOf(report.endedAt, headline) + rows().map { "${it.first}: ${it.second}" } + listOfNotNull(advice)).joinToString("\n")
}

fun duration(r: Resources, ms: Double): String {
    val s = (ms / 1000).toLong()
    return when {
        s < 60 -> "$s s"
        s < 3600 -> "${s / 60} min"
        s < 86_400 -> "${s / 3600} h ${s / 60 % 60} min"
        else -> r.getString(R.string.days, s / 86_400, s / 3600 % 24)
    }
}

@Composable
fun DriftArea(m: UiModel) {
    val res = LocalContext.current.resources
    @Composable fun dim(text: String) = Text(text, color = C.dim, fontSize = 14.sp, lineHeight = 19.sp)
    if (m.slate.measuring) Text(stringResource(R.string.drift_measuring), color = C.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    val last = m.drifts.firstOrNull() ?: return dim(stringResource(R.string.drift_none))
    val t = DriftText(res, last)
    Column(Modifier.fillMaxWidth().border(1.dp, C.line, RoundedCornerShape(10.dp)).padding(12.dp), Arrangement.spacedBy(5.dp)) {
        dim(last.endedAt)
        Text(t.headline, color = C.ink, fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold)
        t.rows().forEach { (n, v) ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(n, Modifier.weight(1f), C.dim, 14.sp, lineHeight = 18.sp); Text(v, Modifier.weight(1.15f), C.ink, 14.sp, lineHeight = 18.sp, textAlign = TextAlign.End, style = figures)
            }
        }
        t.advice?.let { dim(it) }
        dim(stringResource(R.string.drift_note))
    }
    m.links?.let { links ->
        val share = stringResource(R.string.drift_share)
        Choice(false, true, share, Modifier.fillMaxWidth(), {
            links.shareText("Liuku ${BuildConfig.VERSION_NAME}, ${android.os.Build.MODEL}\n${res.getString(R.string.drift_note)}\n\n" + m.drifts.joinToString("\n\n") { DriftText(res, it).text() })
        }) { Text(share, color = C.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
    }
}

/** The name as on the demo page, and the version. */
@Composable
fun Logo(ink: Color, size: TextUnit) = Column(Modifier.semantics(mergeDescendants = true) {}) {
    val high = with(androidx.compose.ui.platform.LocalDensity.current) { (size * .78f).toDp() }
    Image(androidx.compose.ui.res.painterResource(R.drawable.wordmark), "liuku", Modifier.height(high), colorFilter = ColorFilter.tint(ink))
    Spacer(Modifier.height(2.dp))
    Text(BuildConfig.VERSION_NAME, color = ink.copy(alpha = .7f), fontSize = 11.sp, lineHeight = 12.sp, maxLines = 1)
}

/** The frame rate inside a frame of film, and a sign for where it comes from: a chain for the recorder, a broken chain when it is away, a person when set by hand. */
@Composable
fun RateBadge(m: UiModel, state: SlateState, ink: Color) {
    val by = when { m.slateRate != null -> R.string.rate_by_you; m.slate.heard == null -> R.string.rate_unknown; m.view.lost || state == SlateState.ALONE || m.setup != null -> R.string.rate_held; else -> R.string.rate_by_recorder }
    val label = m.slate.rate?.label ?: "–"; val c = if (state == SlateState.RATE || state == SlateState.DIFFERS || by == R.string.rate_unknown) Color(0xFFFF4A3D) else ink
    val say = stringResource(R.string.rate_says, label, stringResource(by))
    Row(Modifier.height(34.dp).clearAndSetSemantics { contentDescription = say }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Box(Modifier.height(30.dp).drawBehind {
            val hole = 3.dp.toPx(); val n = (size.width / (hole * 2.4f)).toInt(); val step = size.width / n
            drawRoundRect(ink, style = Stroke(1.6.dp.toPx()), cornerRadius = CornerRadius(3.dp.toPx()))
            for (i in 0 until n) for (y in listOf(hole * .9f, size.height - hole * 1.9f)) drawRect(ink, Offset(step * (i + .5f) - hole / 2, y), Size(hole, hole))
        }.padding(horizontal = 6.dp), Alignment.Center) { Text(label, color = ink, fontSize = 13.sp, lineHeight = 14.sp, fontWeight = FontWeight.Black, maxLines = 1, softWrap = false, style = figures) }
        if (by == R.string.rate_unknown) Text("?", color = c, fontSize = 18.sp, fontWeight = FontWeight.Black)
        else Canvas(Modifier.size(18.dp)) {
            val u = size.width / 24; val pen = Stroke(2.2f * u, cap = StrokeCap.Round); val held = by == R.string.rate_held
            if (by == R.string.rate_by_you) {
                drawCircle(c, 4.2f * u, Offset(12 * u, 7.5f * u), style = pen)
                drawArc(c, 180f, 180f, false, Offset(4 * u, 14.5f * u), Size(16 * u, 13 * u), style = pen)
            } else rotate(-45f) {
                val gap = if (held) 2.5f * u else 0f
                for (x in listOf(.5f * u - gap / 2, 11.5f * u + gap / 2)) drawRoundRect(c, Offset(x, 8 * u), Size(12 * u, 8 * u), CornerRadius(4 * u), pen)
                if (held) drawLine(c, Offset(12 * u, u), Offset(12 * u, 23 * u), 2.2f * u, StrokeCap.Round)
            }
        }
    }
}
