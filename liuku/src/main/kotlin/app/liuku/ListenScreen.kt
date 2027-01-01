package app.liuku

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import app.liuku.core.*

private fun ask(s: ListenStep): Pair<Int, Int> = when (s) {
    ListenStep.QUIET -> R.string.listen_quiet to R.string.listen_quiet_help
    ListenStep.REC -> R.string.listen_rec to R.string.listen_rec_help
    ListenStep.SOUND -> R.string.listen_sound to R.string.listen_sound_help
    ListenStep.STOP -> R.string.listen_stop to R.string.listen_stop_help
    ListenStep.KNOB -> R.string.listen_knob to R.string.listen_knob_help
}

@Composable
private fun Words(@StringRes id: Int, size: Int = 16, bold: Boolean = false, dim: Boolean = false) =
    Text(stringResource(id), color = if (dim) C.dim else C.ink, fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)

@Composable
private fun Big(text: String, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) =
    Box(modifier.heightIn(min = 60.dp).background(C.ink, RoundedCornerShape(10.dp)).press(label = text, onClick = onClick).padding(12.dp), Alignment.Center) { Text(text, color = C.bg, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }

@Composable
private fun Small(text: String, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) =
    Choice(false, true, text, modifier, onClick) { Text(text, color = C.ink, fontSize = 16.sp, textAlign = TextAlign.Center) }

@Composable
private fun Numbered(vararg ids: Int) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    ids.forEachIndexed { i, id -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Text("${i + 1}", Modifier.width(18.dp), C.ink, 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Black); Box(Modifier.weight(1f)) { Words(id) } } }
}

/** A screen of its own: nothing of the ordinary app can be reached while a stranger is connected. */
@Composable
fun ListenScreen(m: UiModel, l: Listen) {
    val at = l.at
    BackHandler { if (l.reading) l.reading = false else if (at is Listen.At.Doing) l.finish() else m.closeListening() }
    Column(Modifier.fillMaxSize().background(C.bg).windowInsetsPadding(WindowInsets.safeDrawing).imePadding().padding(16.dp, 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max = 560.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.listen_title), Modifier.weight(1f).semantics { heading() }, C.ink, 22.sp, fontWeight = FontWeight.Black)
            val close = stringResource(R.string.close)
            Box(Modifier.size(48.dp).press(label = close) { if (l.reading) l.reading = false else m.closeListening() }, Alignment.Center) { Sign(Glyph.CROSS, C.ink, label = close) }
        }
        if (l.reading) { Report(l.report); return@Column }
        Column(Modifier.widthIn(max = 560.dp).weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
            when (at) {
                is Listen.At.Start -> {
                    at.problem?.let { Words(it, 18, bold = true) }
                    Words(R.string.listen_intro); Words(R.string.listen_safe, bold = true)
                    Numbered(R.string.listen_before_card, R.string.listen_before_apps, R.string.listen_before_on, R.string.listen_before_near)
                    Big(stringResource(R.string.find)) { l.search() }
                    Words(R.string.listen_private, 14, dim = true)
                }
                Listen.At.Searching -> {
                    Words(R.string.listen_choose, 20, bold = true); Words(R.string.listen_own)
                    val (likely, others) = l.found.partition { Listening.likely(it.name) }
                    likely.forEach { f -> Big(f.name) { l.choose(f) } }
                    if (likely.isEmpty()) Words(R.string.listen_none, dim = true)
                    if (others.isNotEmpty()) { Words(R.string.listen_others, 14, dim = true); others.forEach { f -> Small(f.name) { l.choose(f) } } }
                }
                Listen.At.Opening -> { Words(R.string.connecting, 20, bold = true); Words(R.string.listen_opening) }
                is Listen.At.Doing -> {
                    val (title, help) = ask(at.step)
                    Text(stringResource(R.string.listen_step, at.step.ordinal + 1, ListenStep.entries.size), color = C.dim, fontSize = 15.sp)
                    Words(title, 26, bold = true); Words(help, 17)
                    Big(stringResource(R.string.listen_done)) { l.next(true) }
                    if (at.step != ListenStep.QUIET) Small(stringResource(R.string.listen_cannot)) { l.next(false) }
                    Text(stringResource(R.string.listen_count, l.messages), color = C.ink, fontSize = 15.sp)
                    Text(stringResource(R.string.seconds, "${l.seconds}"), color = C.dim, fontSize = 15.sp)
                }
                is Listen.At.Ready -> {
                    Words(R.string.listen_ready, 20, bold = true)
                    if (at.lost) Words(R.string.listen_lost, bold = true)
                    Words(if (l.messages == 0) R.string.listen_silent else R.string.listen_got); Words(R.string.listen_stopped)
                    val hint = stringResource(R.string.listen_words)
                    Text(hint, Modifier.clearAndSetSemantics {}, C.ink, 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
                    BasicTextField(l.words, { l.words = it.take(500) }, Modifier.fillMaxWidth().heightIn(min = 72.dp).border(1.dp, C.line, RoundedCornerShape(8.dp)).padding(12.dp).semantics { contentDescription = hint },
                        textStyle = TextStyle(C.ink, 16.sp), cursorBrush = SolidColor(C.ink))
                    Big(stringResource(R.string.listen_mail)) { l.sendMail() }
                    Text(stringResource(R.string.listen_mail_help, LISTENING_MAIL), color = C.ink, fontSize = 15.sp, lineHeight = 20.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Small(stringResource(R.string.listen_read), Modifier.weight(1f)) { l.reading = true }
                        Small(stringResource(R.string.listen_share), Modifier.weight(1f)) { l.shareReport() }
                    }
                    Small(stringResource(R.string.listen_again)) { l.search() }
                    Words(R.string.listen_private, 14, dim = true)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Report(text: String) {
    val lines = remember(text) { text.lines() }
    LazyColumn(Modifier.weight(1f).fillMaxWidth().border(1.dp, C.line, RoundedCornerShape(8.dp)).padding(8.dp)) {
        items(lines) { Text(it, color = C.ink, fontSize = 13.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace) }
    }
}
