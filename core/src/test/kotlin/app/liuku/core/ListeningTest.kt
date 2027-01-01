package app.liuku.core

import io.github.f8ncontrol.core.*
import kotlin.test.*

class ListeningTest {
    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun theReportTellsWhatWasHeard() {
        val l = Listening("Liuku 1, Android 15, Phone"); l.begin(1000, "F2-BT")
        l.fact("service 1234"); l.fact("service 1234"); l.event(1500, "REC pressed"); l.heard(2250, "aaaabbbb-1", b(0x92, 1, 1)); l.heard(2300, "aaaabbbb-1", b(5, 6))
        val r = l.report(" F2-BT, firmware 1.10 ")
        listOf("Name over Bluetooth: F2-BT", "own words: F2-BT, firmware 1.10\n", "Messages: 2, of which 1 have", "aaaabbbb-1: 2", "05 x 1, 92 x 1", "   0.500 -- REC pressed", "   1.250 aaaabbbb 92 01 01").forEach { assertContains(r, it) }
        assertEquals(1, Regex("service 1234").findAll(r).count())
    }

    @Test fun addressesAreLeftOut() {
        val l = Listening("x"); l.begin(0, "My AA:BB:CC:DD:EE:0F"); l.fact("from 01-23-45-67-89-ab"); l.event(0, "peer 11:22:33:44:55:66 left")
        val r = l.report(); assertFalse(Regex("([0-9A-Fa-f]{2}[:-]){5}").containsMatchIn(r), r); assertEquals(3, Regex("address left out").findAll(r).count())
    }

    @Test fun aLongSessionStaysSmall() {
        val l = Listening("x"); l.begin(0, "F2"); repeat(Listening.MAX + 500) { l.heard(it.toLong(), "s", b(0x83, 1, 9)) }
        val r = l.report(); assertContains(r, "Messages: ${Listening.MAX + 500}"); assertTrue(r.lines().size < Listening.MAX + 30)
    }

    @Test fun shape() {
        assertTrue(Listening.zoomShaped(b(0x92, 1, 0, 0x91, 0))); assertFalse(Listening.zoomShaped(b(0x92, 2, 0))); assertFalse(Listening.zoomShaped(b(0x92, 1, 0x80))); assertFalse(Listening.zoomShaped(b(1, 2))); assertFalse(Listening.zoomShaped(b()))
        listOf("F2-BT_1234", "ZOOM H6studio", "BTA-1", "F8n Pro").forEach { assertTrue(Listening.likely(it), it) }; listOf("Anna's watch", "Headphones", "TV").forEach { assertFalse(Listening.likely(it), it) }
    }
}

/** The guess at the F2-BT, against a pretend one that is built on the same guess. It proves nothing about a real one. */
class F2DriverTest {
    private val sent = ArrayList<Frame>()
    private val wire = object : Wire { override val rssi = -50; override fun write(bytes: ByteArray): Boolean { sent += FrameParser().feed(bytes); return true } }
    private val d = F2Driver(wire); private var t = 0L
    private fun run(ms: Int) = repeat(ms / 10) { t += 10; d.poll(t) }
    private fun says(vararg v: Int) = d.received(ByteArray(v.size) { v[it].toByte() }, t)
    private fun live() { d.opened(t); run(1500); says(0x92, 1, 0); run(100); assertTrue(d.connected); sent.clear() }
    private val recs get() = sent.count { it == Frame.of(0xA2, 0) }

    @Test fun readsWhatIsLikelyTheSame() {
        live(); says(0x92, 1, 1, 0x86, 6, 0, 0, 5, 2, 1, 0); says(0x89, 6, 0, 0, 30, 2, 0, 0); says(0xFE, 3, 0, 40, 90)
        assertEquals(Rolling.RECORDING, d.state.rolling); assertEquals(3725, d.state.elapsedSeconds); assertEquals(150, d.state.minutesLeft); assertEquals(90, d.state.channels[0].meter)
    }
    @Test fun recIsNeverSentInDoubtOrTwice() {
        d.opened(t); d.send(Command.Rec); run(2000); d.send(Command.Rec); run(200); assertEquals(0, recs)
        says(0x92, 1, 0); d.send(Command.Rec); d.send(Command.Rec); run(300); assertEquals(1, recs)
        says(0x92, 1, 1); d.send(Command.Rec); run(300); assertEquals(1, recs); says(0x92, 1, 9); d.send(Command.Rec); run(300); assertEquals(1, recs)
    }
    @Test fun anotherLanguageSilencesIt() { live(); says(1, 2, 3); assertTrue(d.refused); d.send(Command.Rec); d.send(Command.Stop); run(500); assertTrue(sent.isEmpty()) }
    @Test fun theAppDoesNotUseIt() {
        val root = generateSequence(java.io.File("").absoluteFile) { it.parentFile }.first { java.io.File(it, "liuku/src/main").exists() }
        java.io.File(root, "liuku/src/main").walk().filter { it.extension == "kt" }.forEach { assertFalse("F2Driver" in it.readText(), it.name) }
        assertFalse(F8nDriver.supports("F2-BT"))
    }
}
