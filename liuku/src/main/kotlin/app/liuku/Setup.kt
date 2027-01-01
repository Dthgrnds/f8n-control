package app.liuku

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.*
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

/** What the user can do about the connection. */
interface Links {
    /** No recorder is connected, looked for or waited for. */
    val idle: Boolean
    fun find()
    fun connect(address: String)
    fun simulate()
    /** Ends the connection and shows the start again. */
    fun leave()
    /** Ends the connection for a while, so that the recorder's menu can be used. */
    fun letGo()
    /** Looks for more recorders, or stops looking. */
    fun seek(on: Boolean)
    fun add(address: String, name: String)
    fun forget(address: String)
    fun shareLog(): Intent
    fun shareReport(csv: String): Intent
    fun shareText(text: String): Intent
}

/** Shown in place of the channels until there is a recorder. */
sealed interface Setup {
    data object Start : Setup
    /** Pairs of address and name. */
    data class Finding(val found: List<Pair<String, String>>, val known: Boolean) : Setup
    data object Connecting : Setup
    data class Released(val simulated: Boolean) : Setup
    data class Problem(@StringRes val text: Int) : Setup
}

@Composable
fun SetupArea(m: UiModel, s: Setup, modifier: Modifier) {
    @Composable fun words(id: Int, size: Int = 16, bold: Boolean = false) =
        Text(stringResource(id), color = C.ink, fontSize = size.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, lineHeight = (size * 1.35f).sp)
    @Composable fun big(text: String, onClick: () -> Unit) = Box(Modifier.fillMaxWidth().heightIn(min = 60.dp).background(C.ink, RoundedCornerShape(10.dp)).press(label = text, onClick = onClick).padding(12.dp), Alignment.Center) {
        Text(text, color = C.bg, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
    @Composable fun small(id: Int, onClick: () -> Unit) { val t = stringResource(id); Choice(false, true, t, Modifier.fillMaxWidth(), onClick) { Text(t, color = C.ink, fontSize = 16.sp, textAlign = TextAlign.Center) } }
    Column(modifier.background(C.panel, RoundedCornerShape(8.dp)).verticalScroll(rememberScrollState()).padding(16.dp), Arrangement.spacedBy(14.dp)) {
        when (s) {
            Setup.Start, is Setup.Problem -> {
                if (s is Setup.Problem) words(s.text, 18, true) else words(R.string.connect_title, 22, true)
                words(R.string.connect_help)
                big(stringResource(R.string.find)) { m.links?.find() }
                small(R.string.simulate) { m.links?.simulate() }
            }
            is Setup.Finding -> {
                words(R.string.finding, 22, true)
                if (s.known) words(R.string.finding_known)
                s.found.forEach { (address, name) -> big(name) { m.links?.connect(address) } }
                if (s.found.isEmpty()) words(R.string.connect_help)
                small(R.string.cancel) { m.links?.leave() }
            }
            is Setup.Released -> {
                words(R.string.released, 22, true)
                words(R.string.released_help)
                big(stringResource(R.string.connect_again)) { if (s.simulated) m.links?.simulate() else m.links?.find() }
            }
            Setup.Connecting -> {
                words(R.string.connecting, 22, true)
                words(R.string.connecting_help)
                small(R.string.cancel) { m.links?.leave() }
            }
        }
    }
}
