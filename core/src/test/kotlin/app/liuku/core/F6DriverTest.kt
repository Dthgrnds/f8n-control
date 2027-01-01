package app.liuku.core

import io.github.f8ncontrol.core.*
import kotlin.test.*

/** Answers as an F6 with firmware 2.20 was measured to do by LifoSuello/F6-Remote. We have not had one ourselves. */
private class FakeF6 : Wire {
    lateinit var driver: F8nDriver
    override var rssi: Int? = -55
    val sent = mutableListOf<Pair<Long, Frame>>()
    private val parser = FrameParser()
    private val replies = mutableListOf<Pair<Long, String>>()
    var now = 1000L; var recording = false; var mask = 0; var float = true; var file = "Train_002.WAV"; private var down = -1; private var downAt = 0L

    override fun write(bytes: ByteArray): Boolean {
        assertTrue(bytes.size <= 20, "a longer packet blocks the F6")
        for (f in parser.feed(bytes)) { sent += now to f; answer(f) }
        return true
    }
    fun say(hex: String, after: Long = 20) { replies += now + after to hex }
    fun commands() = sent.map { it.second }.filter { it.command != 0x80 }.map { it.toString() }
    /** Four characters in the first part and five in each that follows. */
    fun text(command: Int, s: String, after: Long = 20) {
        fun three(c: Char) = "%02X %02X %02X".format(c.code and 127, c.code shr 7 and 127, c.code shr 14)
        fun out(body: String, at: Long) = say("%02X %02X %s".format(command, body.split(" ").size, body), at)
        out("00 00 %02X 00 ".format(s.length * 3) + s.take(4).map(::three).joinToString(" "), after)
        s.drop(4).chunked(5).forEachIndexed { i, part -> out("%02X ".format(i + 1) + part.map(::three).joinToString(" "), after + 20 * (i + 1)) }
    }

    private fun answer(f: Frame) {
        when (f.command) {
            0xBA -> say("BB 08 5A 4F 4F 4D 20 46 36 00")
            0xD1 -> say("80 01 00"); 0xD2 -> say("D3 05 30 31 2E 30 30")
            0xA7 -> {
                say("A1 11 00 1E 00 41 00 05 00 05 00 05 00 05 00 05 00 05 00"); say("A1 11 01 64 00 48 01 64 00 64 00 64 00 64 00 64 00 64 00", 40)
                // The byte after the main output belongs to another one here.
                say("A1 0F 02 61 50 03 04 05 06 07 08 0A 33 14 00 1E 00", 60); say("A1 09 0C 01 00 00 00 00 00 00 00", 70); say("A1 02 0E 01", 75)
                if (float) (0..5).forEach { say("A1 04 35 %02X %02X 00".format(it, 0x3D + it), 80L + it) }
                say("82 00", 700)
            }
            0x91 -> say("92 01 0%d".format(if (recording) 1 else 0)); 0x93 -> say("94 02 01 02"); 0x97 -> say("98 04 00 01 03 0%d".format(if (float) 2 else 1))
            0x9B -> say("9C 03 %02X 00 14".format(mask)); 0xAB -> Unit; 0xAE -> text(0xEC, file)
            0x90 -> { say("89 06 00 00 22 0C 00 00"); say("88 05 53 00 50 00 02") }
            0xA1 -> if (f.payload[0] == 0x35) say(f.toString(), 40)
            0xA2 -> { down = f.payload[0]; downAt = now }
            0xA3 -> if (down == f.payload[0] && now - downAt >= 100) when (down) {
                0 -> if (!recording) { recording = true; file = "Train_003.WAV"; say("92 01 01"); text(0xED, "Train_003", 40) }
                2 -> if (recording) { recording = false; say("92 01 00", 300); text(0xED, "Train_004", 320) }
                in 4..11 -> say("C7 02 %02X 01".format(down - 4))
                in 12..17 -> { mask = mask xor (1 shl 2 * (down - 12)); say("9C 03 %02X 00 14".format(mask)) }
            }
        }
    }

    fun run(ms: Long) {
        val end = now + ms
        while (now < end) {
            now += 10
            val due = replies.filter { it.first <= now }; replies.removeAll(due)
            due.forEach { (_, h) -> driver.received(h.split(" ").map { it.toInt(16).toByte() }.toByteArray(), now) }
            if (now % 120 == 0L) say("83 0E 40 00 00 00 00 00 7F 7F 00 00 00 00 00 00", 0)
            if (now % 50 == 0L) driver.poll(now)
        }
    }
}

class F6DriverTest {
    private val f6 = FakeF6()
    private val d = F8nDriver(f6).also { f6.driver = it }
    private fun live() { d.opened(f6.now); f6.run(12_000); assertTrue(d.connected); f6.sent.clear() }

    @Test fun greetingIsTheOneOfItsOwnApp() {
        d.opened(f6.now); f6.run(12_000); assertTrue(d.connected); val c = f6.commands()
        assertEquals("ZOOM F6", d.name); assertTrue("D1 12 31 2E 33 2E 30 2E 34 30 00 00 00 00 00 00 00 00 00 00" in c); assertEquals("CA 00", c.last())
        assertTrue(c.none { it.startsWith("E0") || it.startsWith("E8") }, "these are places in the F8n's menu")
        f6.sent.clear(); f6.run(5000); assertEquals(emptyList(), f6.sent.map { it.second.toString() }, "meters are not answered")
    }

    @Test fun sixChannelsWithWideFaders() {
        live(); val r = d.state
        assertEquals(6, r.channels.size); assertEquals(listOf<Int?>(61, 62), r.channels.take(2).map { it.fader }); assertTrue(r.wideFaders)
        assertEquals(listOf<Int?>(10), r.outputs); assertEquals(200, r.channels[1].pan); assertEquals(true, r.channels[0].phantom); assertEquals(64, r.channels[0].meter)
        assertEquals("Train" to 2, r.scene to r.take); assertEquals(Power(80, 83, false), r.power); assertEquals(12 * 60 + 34, r.minutesLeft); assertNull(r.card); assertEquals(12..75, d.trims)
        d.send(Command.Fader(1, 41)); f6.run(300); assertEquals("A1 04 35 00 29 00", f6.commands().single()); assertEquals(41, d.state.channels[0].fader)
        f6.say("A1 03 05 00 30"); f6.run(200); assertEquals(41, d.state.channels[0].fader, "the ordinary scale is told as well, and must not be mixed in")
        f6.sent.clear(); d.send(Command.Trim(1, 90)); d.send(Command.Fader(1, 41)); f6.run(300); assertTrue("A1 04 03 00 3F 00" in f6.commands())
        assertEquals("0.0", wideFaderDb(61)); assertEquals("-60.0", wideFaderDb(1)); assertEquals("+60.0", wideFaderDb(121)); assertEquals("Mute", wideFaderDb(0))
    }

    @Test fun ordinaryFadersWithout32Bits() {
        f6.float = false; live(); assertFalse(d.state.wideFaders); assertEquals(97, d.state.channels[0].fader)
        d.send(Command.Fader(1, 50)); f6.run(200); assertEquals("A1 03 05 00 32", f6.commands().single()); assertEquals(50, d.state.channels[0].fader)
        f6.say("98 04 00 01 03 02"); f6.say("A1 04 35 00 3D 00", 40); f6.run(200); assertTrue(d.state.wideFaders); assertEquals(61, d.state.channels[0].fader)
        f6.say("98 04 00 01 03 01"); f6.run(200); assertFalse(d.state.wideFaders); assertEquals(50, d.state.channels[0].fader)
    }

    @Test fun recordingWithoutACounter() {
        live(); d.send(Command.Rec); f6.run(600); assertEquals(Rolling.RECORDING, d.state.rolling); assertEquals("Train" to 3, d.state.scene to d.state.take)
        f6.run(20_000); assertEquals(Rolling.RECORDING, d.state.rolling, "no counter does not mean stopped"); assertEquals(20, d.state.elapsedSeconds!!, 1)
        d.send(Command.Stop); f6.run(2000); assertEquals(Rolling.STOPPED, d.state.rolling); assertEquals(3, d.state.take, "not the next take, which it also names")
        d.send(Command.Rec); f6.run(1500); assertEquals(1, d.state.elapsedSeconds!!, 1)
    }

    @Test fun lengthIsUnknownWhenTheStartWasNotSeen() { f6.recording = true; live(); assertEquals(Rolling.RECORDING, d.state.rolling); assertNull(d.state.elapsedSeconds) }

    @Test fun armAndPfl() {
        live(); d.send(Command.Arm(3)); f6.run(1500); assertEquals(listOf(3), d.state.channels.filter { it.armed == true }.map { it.number }); assertEquals(1, f6.commands().count { it == "A2 01 0E" })
        d.send(Command.Pfl(2)); f6.run(500); assertEquals(true, d.state.channels[1].pfl); f6.sent.clear()
        d.send(Command.Arm(7)); d.send(Command.Output(2, 50)); d.send(Command.Name(1, "Boom")); f6.run(500); assertEquals(emptyList(), f6.commands())
    }

    @Test fun names() {
        assertEquals(TakeName("Train", 2, false), TakeName.f6("Train_002.WAV")); assertEquals(TakeName(null, 7, false), TakeName.f6("007")); assertEquals(TakeName("12A", 3, true), TakeName.f6("@12A-T003.WAV"))
        assertEquals(TakeName("261231", 1, false), TakeName.f6("261231_001"))
    }
    private fun assertEquals(expected: Int, actual: Int, off: Int) = assertTrue(kotlin.math.abs(expected - actual) <= off, "$actual is not $expected")

    /** What a stranger behind a BTA-1 hears from us, and whether it was refused. */
    private fun stranger(answer: String?): Triple<F8nDriver, List<String>, Long> {
        val heard = mutableListOf<String>(); var t = 1000L; lateinit var d: F8nDriver; val later = mutableListOf<String>()
        d = F8nDriver(object : Wire { override val rssi = -50; override fun write(bytes: ByteArray): Boolean { heard += bytes.joinToString(" ") { "%02X".format(it) }; if (bytes[0] == 0xBA.toByte() && answer != null) later += answer; return true } })
        d.opened(t, adapter = true)
        while (t < 9000 && !d.refused) { t += 20; while (later.isNotEmpty()) d.received(later.removeFirst().split(" ").map { it.toInt(16).toByte() }.toByteArray(), t); d.poll(t) }
        val until = t; while (t < until + 3000) { t += 20; d.poll(t); d.send(Command.Rec) }
        return Triple(d, heard, until)
    }

    @Test fun anotherRecorderBehindTheAdapterGetsNothingButTheQuestionOfItsName() {
        val (d, heard, _) = stranger("BB 08 48 36 73 74 75 64 69 6F") // H6studio
        assertTrue(d.refused); assertFalse(d.connected); assertEquals(listOf("B6 00", "BA 00"), heard)
        val (silent, asked, at) = stranger(null); assertTrue(silent.refused); assertEquals(listOf("B6 00", "BA 00"), asked); assertTrue(at in 5900..6200)
        silent.closed(); assertFalse(silent.refused, "another try is allowed")
    }

    @Test fun theF6IsGreetedAsBeforeBehindTheAdapter() {
        fun greeting(adapter: Boolean): List<String> {
            val r = FakeF6(); val d = F8nDriver(r); r.driver = d; d.opened(r.now, adapter)
            r.run(12_000)
            assertTrue(d.connected); assertFalse(d.refused); return r.commands().filter { !it.startsWith("93") }
        }
        assertEquals(greeting(false), greeting(true))
    }

    @Test fun namesOfOtherRecordersAreKnown() {
        for (n in listOf("H6studio", "H4essential", "ZOOM H5studio", "F2-BT", "F3", "R20", "L-20R", "L12next", "LiveTrak L-20", "Q8n-4K")) assertFalse(F8nDriver.supports(n), n)
        for (n in listOf("F8n Pro", "F8n", "F8", "F6", "ZOOM F6", "Zoom", "Anna")) assertTrue(F8nDriver.supports(n), n)
    }
}
