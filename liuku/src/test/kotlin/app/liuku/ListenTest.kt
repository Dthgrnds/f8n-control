package app.liuku

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import app.liuku.core.*
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config

/** Listening to a recorder that the app does not know. */
abstract class ListenBase : ScreenBase() {
    protected var clock = 0L; protected var opened: String? = null; protected var closes = 0; protected var trouble: Int? = null
    protected val sent = ArrayList<Pair<String, String>>(); protected val shared = ArrayList<String>()
    private val ear = object : Ear { override fun problem() = trouble; override fun search() = Unit; override fun open(address: String) { opened = address }; override fun close() { closes++ } }
    protected val l = Listen(ear, "Liuku test, Android 15, Phone") { clock }.also { it.mail = { s, r -> sent += s to r }; it.share = { r -> shared += r } }
    protected fun pass(ms: Long) { clock += ms; l.tick(); run(200) }
    protected fun hit(text: String) { rule.onNodeWithText(text).performSemanticsAction(SemanticsActions.OnClick); pass(50) }
    protected fun open() { m.listen = l; start(); tap("Settings"); hit(title); assertTrue(m.listening) }
    protected open val title = "Listen to a recorder"
    protected fun says(vararg v: Int) = l.heard("aaaabbbb-0000-0000-0000-000000000000", ByteArray(v.size) { v[it].toByte() })
    protected fun connect(find: String) { hit(find); l.found("11:22:33:44:55:66", "Neighbour TV", listOf("advertised service tv")); l.found("AA:BB:CC:DD:EE:FF", "F2-BT", listOf("advertised service rec")); pass(50) }
}

class ListenTest : ListenBase() {
    @Test fun fromSettingsToEmail() {
        open(); shot("listen-start"); connect("Find recorder"); shot("listen-choose")
        hit("F2-BT"); assertEquals("AA:BB:CC:DD:EE:FF", opened); l.fact("service 1234"); l.listening(); pass(3000); shot("listen-quiet"); rule.onAllNodesWithText("Not possible").assertCountEquals(0)
        hit("Done"); says(0x92, 1, 1); pass(50); rule.onNodeWithText("Messages heard: 1").assertExists(); shot("listen-rec"); hit("Done"); hit("Done"); hit("Done"); hit("Not possible")
        assertEquals(Listen.At.Ready(false), l.at); assertTrue("the link ends by itself", closes > 0); l.words = "F2-BT 1.10"; pass(50); shot("listen-ready")
        hit("Send by email"); val (subject, r) = sent.single(); assertEquals("Liuku listening report: F2-BT", subject)
        listOf("service rec", "service 1234", "REC pressed on the recorder", "KNOB: not possible", "aaaabbbb 92 01 01", "F2-BT 1.10").forEach { assertTrue(it, it in r) }
        listOf("Neighbour", "AA:BB", "service tv").forEach { assertFalse(it, it in r) }
        hit("Read the report"); shot("listen-report"); tap("Close"); assertFalse(l.reading); hit("Save or share"); assertEquals(1, shared.size); tap("Close"); assertFalse(m.listening)
    }
    @Test fun aSilentRecorderIsStillWelcome() { open(); connect("Find recorder"); hit("F2-BT"); l.listening(); l.gone("disconnected, code 8"); pass(50); rule.onNodeWithText("The recorder said nothing.", substring = true).assertExists(); rule.onNodeWithText("Contact was lost before the last step.").assertExists(); shot("listen-silent") }
    @Test fun problems() {
        open(); trouble = R.string.bluetooth_off; hit("Find recorder"); rule.onNodeWithText("Bluetooth is off. Turn it on in the phone.").assertExists(); trouble = null
        connect("Find recorder"); hit("F2-BT"); pass(31_000); rule.onNodeWithText("Could not connect. Check the recorder and try again.").assertExists(); assertTrue(closes > 0)
        connect("Find recorder"); hit("F2-BT"); l.gone("x"); pass(50); assertTrue(l.at is Listen.At.Start)
        l.permit = { l.denied() }; hit("Find recorder"); rule.onNodeWithText("Liuku may not use Bluetooth.", substring = true).assertExists()
    }
    @Test fun notDuringATake() { m.listen = l; start(); record(); m.openListening(); assertFalse(m.listening) }
    @Test fun theRadioCannotSendCommands() {
        val code = java.io.File("src/main/kotlin/app/liuku/Ear.kt").readText()
        listOf("writeCharacteristic", "PROPERTY_WRITE", "import app.liuku.core", "ZoomProtocol", "Serial", "short(\"2a25\")", "short(\"2a23\")").forEach { assertFalse(it, it in code) }
    }
}

@Config(qualifiers = "w800dp-h360dp-land-420dpi")
class ListenSidewaysTest : ListenBase() { @Test fun sideways() { open(); connect("Find recorder"); hit("F2-BT"); l.listening(); pass(50); rule.onNodeWithText("Done").assertIsDisplayed(); shot("listen-sideways") } }

@Config(qualifiers = "sv-w360dp-h800dp-port-420dpi")
class ListenSwedishTest : ListenBase() {
    override val title = "Lyssna på en inspelare"
    @Test fun swedish() { m.listen = l; start(); m.openListening(); pass(50); shot("listen-swedish"); connect("Sök inspelare"); hit("F2-BT"); l.listening(); pass(50); repeat(5) { hit("Klart") }; shot("listen-swedish-ready") }
}
