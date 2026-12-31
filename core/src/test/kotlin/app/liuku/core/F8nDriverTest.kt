package app.liuku.core

import io.github.f8ncontrol.core.*
import kotlin.test.*

/** Answers as an F8n Pro is documented to do, with its known quirks as switches. */
private class FakeF8n : Wire {
    lateinit var driver: F8nDriver
    override var rssi: Int? = -55
    val sent = mutableListOf<Pair<Long, Frame>>()
    private val parser = FrameParser()
    private val replies = mutableListOf<Pair<Long, String>>()
    var now = 1000L
    // Quirks
    var tellsStop = false; var answersState = true; var dropsFirstArm = true; var sendsEndMark = true; var card = true; var on = true
    var takesNames = true
    var recording = false; var staleState = 0; var mask = 0; var startedAt = 0L; private var down = -1; private var counter = 0

    override fun write(bytes: ByteArray): Boolean {
        for (f in parser.feed(bytes)) { sent += now to f; if (on) answer(f) }
        return true
    }
    fun say(hex: String, after: Long = 20) { replies += now + after to hex }
    fun commands() = sent.map { it.second }.filter { it.command != 0x80 }.map { it.toString() }
    private fun maskFrame() = "9C 03 %02X %02X %02X".format(mask and 127, mask shr 7 and 127, mask shr 14)

    private fun answer(f: Frame) {
        when (f.command) {
            0xBA -> say("BB 0D 5A 4F 4F 4D 20 46 38 6E 20 50 72 6F 00")
            0xA7 -> {
                say("A1 11 00 1E 00 41 00 05 00 05 00 05 00 05 00 05 00 05 00"); say("A1 11 01 64 00 48 01 64 00 64 00 64 00 64 00 64 00 64 00", 60)
                say("A1 0F 02 61 50 03 04 05 06 07 08 0A 00 14 00 1E 00", 90); say("A1 12 32 00 42 6F 6F 6D 00 00 00 00 00 00 00 00 00 00 00 00", 120)
                if (sendsEndMark) say("82 00", 5700)
            }
            0x91 -> if (answersState) say("92 01 %02X".format(staleState))
            0x95 -> if (f.payload[0] == 0) say("96 03 00 01 00") else say("96 03 01 00 00")
            0x9B -> say(maskFrame())
            0xE5 -> if (takesNames && f.payload[2] == 0) say("A1 12 32 %02X ".format((f.payload[0] - 0x50) / 2) + f.payload.drop(3).joinToString(" ") { "%02X".format(it) } + " 00")
            0xAE -> say("BF 0E 00 05 0C 00 31 32 41 2D 54 30 30 33 2E 57 41 56".replace("BF 0E", "BF 10"))
            0x90 -> { say("89 06 00 00 22 0C 00 00"); say("89 06 01 00 00 00 00 00") }
            0x8F -> say("88 05 75 00 52 00 02")
            0xA2 -> down = f.payload[0]
            0xA3 -> if (down == f.payload[0]) key(down)
        }
    }
    private fun key(k: Int) {
        when (k) {
            0 -> if (!card) say("D4 0B 00 00 4E 6F 20 43 61 72 64 20 21") else if (!recording) { recording = true; staleState = 1; startedAt = now; counter = 0; say("86 06 00 00 00 00 00 00"); say("92 01 01", 120) }
            2 -> if (recording) stop()
            in 4..11 -> say("C7 02 %02X 01".format(k - 4))
            in 12..19 -> if (dropsFirstArm) dropsFirstArm = false else { mask = mask xor (1 shl 2 * (k - 12)); say(maskFrame(), 90) }
        }
    }
    fun stop() { recording = false; if (tellsStop) { staleState = 0; say("92 01 00") } }

    fun run(ms: Long) {
        val end = now + ms
        while (now < end) {
            now += 10
            if (!on) replies.clear()
            val due = replies.filter { it.first <= now }; replies.removeAll(due)
            due.forEach { (_, h) -> driver.received(h.split(" ").map { it.toInt(16).toByte() }.toByteArray(), now) }
            if (on && now % 80 == 0L) say("83 0E 40 00 00 00 00 00 00 00 00 00 00 00 00 00", 0)
            if (on && recording && (now - startedAt) / 1000 > counter) { counter++; say("86 06 00 00 %02X 00 00 00".format(counter), 0) }
            if (now % 50 == 0L) driver.poll(now)
        }
    }
}

class F8nDriverTest {
    private val f8n = FakeF8n()
    private val d = F8nDriver(f8n).also { f8n.driver = it }
    private fun live() { d.opened(f8n.now); f8n.run(13_000); assertTrue(d.connected); f8n.sent.clear() }

    @Test fun greetingWaitsForTheSettingsAndIsComplete() {
        d.opened(f8n.now); f8n.run(5000)
        assertFalse(d.connected); assertEquals("A7 00", f8n.commands().last(), "nothing may follow before the settings are complete")
        f8n.run(8000); assertTrue(d.connected)
        val c = f8n.commands(); assertEquals(38, c.size)
        assertEquals("B6 00", c.first()); assertEquals("CA 00", c.last())
        assertTrue(f8n.sent.filter { it.second.command != 0x80 }.zipWithNext().all { (a, b) -> b.first - a.first >= 120 })
        assertTrue(f8n.sent.any { it.second == ZoomProtocol.ACK })
    }

    @Test fun missingEndMarkDoesNotHang() { f8n.sendsEndMark = false; d.opened(f8n.now); f8n.run(15_500); assertTrue(d.connected) }

    @Test fun settingsAreShown() {
        live(); f8n.run(3000); val r = d.state
        assertEquals("Boom", r.channels[0].name); assertEquals("", r.channels[1].name)
        assertEquals(listOf<Int?>(97, 80), r.channels.take(2).map { it.fader }); assertEquals(200, r.channels[1].pan); assertEquals(30, r.channels[0].trim)
        assertEquals(listOf<Int?>(10, 30, 20), r.outputs, "MAIN is the last one on the wire")
        assertEquals(64, r.channels[0].meter); assertEquals("12A" to 3, r.scene to r.take)
        assertEquals(Power(82, 117, false), r.power); assertEquals(12 * 60 + 34, r.minutesLeft, "the empty slot does not count")
        assertEquals(Rolling.STOPPED, r.rolling); assertEquals(false, r.channels[0].armed)
    }

    @Test fun phantomPowerIsReadAndNeverSent() {
        live(); assertNull(d.state.channels[0].phantom)
        f8n.say("A1 09 0C 00 00 00 00 01 01 01 01"); f8n.run(200); assertEquals(listOf(false, false, false, false, true, true, true, true), d.state.channels.map { it.phantom })
        f8n.say("A1 03 0D 00 01"); f8n.run(200); assertEquals(true, d.state.channels[0].phantom)
        assertTrue(f8n.commands().none { it.startsWith("A1") })
        d.closed(); d.opened(f8n.now); f8n.run(13_000); assertNull(d.state.channels[4].phantom, "it may have been changed meanwhile")
    }

    @Test fun clockForTheSlate() {
        val seen = mutableListOf<String>()
        d.timing = object : Timing {
            override fun rate(rate: Rate) { seen += rate.label }
            override fun sample(at: Double, h: Int, m: Int, s: Int, f: Int) { seen += "$h:$m:$s:$f" }
            override fun ping(at: Double) { seen += "ping" }
            override fun pong(at: Double) { seen += "pong" }
        }
        live(); seen.clear(); d.askTiming(); f8n.say("94 02 01 02", 60); f8n.run(300)
        f8n.say("87 04 04 32 04 09"); f8n.say("87 04 7F 7F 7F 7F", 40); f8n.run(200)
        assertEquals(listOf("ping", "pong", "25", "9:4:50:4"), seen)
        d.closed(); seen.clear(); d.askTiming(); f8n.run(200); assertEquals(emptyList<String>(), seen.toList())
    }

    @Test fun recordingAndStopWithoutAStopMessage() {
        live(); d.send(Command.Rec); f8n.run(400)
        assertEquals(listOf("A2 01 00", "A3 01 00"), f8n.commands().take(2)); assertEquals(Rolling.RECORDING, d.state.rolling)
        f8n.run(20_000); assertEquals(Rolling.RECORDING, d.state.rolling); assertEquals(20, d.state.elapsedSeconds)
        d.send(Command.Stop); assertEquals("A2 01 02", f8n.commands().last { it.startsWith("A2") })
        f8n.run(2700); assertEquals(Rolling.STOPPED, d.state.rolling, "the old answer '1' must not hide the stop")
        f8n.run(10_000); assertEquals(Rolling.STOPPED, d.state.rolling)
        d.send(Command.Rec); f8n.run(400); assertEquals(Rolling.RECORDING, d.state.rolling)
    }

    @Test fun honestStopIsFast() {
        f8n.tellsStop = true; live(); d.send(Command.Rec); f8n.run(5000); d.send(Command.Stop); f8n.run(300)
        assertEquals(Rolling.STOPPED, d.state.rolling)
    }

    @Test fun startedAndStoppedOnTheRecorderItself() {
        live(); f8n.recording = true; f8n.staleState = 1; f8n.startedAt = f8n.now; f8n.say("92 01 01"); f8n.run(500)
        assertEquals(Rolling.RECORDING, d.state.rolling)
        f8n.run(4000); f8n.stop(); f8n.run(2700); assertEquals(Rolling.STOPPED, d.state.rolling)
    }

    @Test fun oldStateAtConnectionIsNotBelieved() {
        f8n.staleState = 1; live(); f8n.run(3000); assertEquals(Rolling.STOPPED, d.state.rolling)
    }

    @Test fun connectingDuringATakeShowsIt() {
        f8n.recording = true; f8n.staleState = 1; f8n.startedAt = f8n.now; live(); f8n.run(1500); assertEquals(Rolling.RECORDING, d.state.rolling)
    }

    @Test fun silenceOnTheLinkIsNotAStop() {
        live(); d.send(Command.Rec); f8n.run(3000); f8n.on = false; f8n.run(4000); f8n.on = true
        assertEquals(Rolling.RECORDING, d.state.rolling); f8n.run(5000); assertEquals(Rolling.RECORDING, d.state.rolling)
    }

    @Test fun refusalIsShownInTheRecordersOwnWords() {
        f8n.card = false; live(); d.send(Command.Rec); f8n.run(300)
        assertEquals("No Card !", d.state.message); assertEquals(Rolling.STOPPED, d.state.rolling)
        f8n.run(7000); assertNull(d.state.message)
    }

    @Test fun droppedArmKeyIsRepeatedOnce() {
        live(); d.send(Command.Arm(3)); f8n.run(2000)
        assertEquals(listOf(3), d.state.channels.filter { it.armed == true }.map { it.number })
        assertEquals(2, f8n.commands().count { it == "A2 01 0E" })
        f8n.sent.clear(); d.send(Command.Arm(3)); f8n.run(3000)
        assertEquals(1, f8n.commands().count { it == "A2 01 0E" }); assertTrue(d.state.channels.none { it.armed == true })
    }

    @Test fun armingIsNeverSentDuringATake() {
        live(); d.send(Command.Rec); f8n.run(1000); f8n.sent.clear(); d.send(Command.Arm(1)); f8n.run(1000)
        assertTrue(f8n.commands().none { it.startsWith("A2") })
    }

    @Test fun levelsSendOnlyTheLatestValue() {
        live(); for (v in 50..90) d.send(Command.Fader(1, v)); d.send(Command.Output(1, 97)); f8n.run(1000)
        val a = f8n.commands().filter { it.startsWith("A1") }
        assertTrue(a.size <= 3, a.toString()); assertTrue("A1 03 05 00 5A" in a); assertTrue("A1 03 05 0C 61" in a, "MAIN is 0C")
        assertEquals(90, d.state.channels[0].fader); assertEquals(97, d.state.outputs[1])
    }

    /** Seen on a real F8n Pro: a level is never repeated, so the shown value must not wait for the finger to stop. */
    @Test fun shownLevelFollowsAMovingFinger() {
        live(); for (v in 40..80) { d.send(Command.Fader(1, v)); f8n.run(50) }
        assertTrue(d.state.channels[0].fader!! in 74..80, "${d.state.channels[0].fader}")
    }

    /** Walk test on a real F8n Pro: a weak link kept trickling, and nothing told that the recorder no longer heard us. */
    @Test fun oneWayContactIsLost() {
        live(); val s = Session(d); s.poll(f8n.now); assertFalse(s.view.lost)
        f8n.rssi = -85; f8n.answersState = false
        repeat(80) { f8n.say("83 0E 00 00 00 00 00 00 00 00 00 00 00 00 00 00"); f8n.run(50); s.poll(f8n.now) }
        assertTrue(s.view.lost)
        f8n.answersState = true; repeat(60) { f8n.say("83 0E 00 00 00 00 00 00 00 00 00 00 00 00 00 00"); f8n.run(50); s.poll(f8n.now) }
        assertFalse(s.view.lost)
    }

    @Test fun weakButWorkingLinkIsNotLost() {
        live(); val s = Session(d); f8n.rssi = -85; d.send(Command.Rec)
        repeat(400) { f8n.say("83 0E 00 00 00 00 00 00 00 00 00 00 00 00 00 00"); f8n.run(50); s.poll(f8n.now); assertFalse(s.view.lost) }
        assertTrue(s.view.recording); assertTrue(f8n.commands().count { it == "91 00" } < 20)
    }

    /** Seen on a real F8n Pro: it answers 81, refused, unless a file is chosen in its file browser. */
    @Test fun circleIsNotOffered() {
        live(); f8n.sent.clear(); f8n.say("C0 09 00 00 04 00 54 30 30 35 00"); f8n.run(500)
        assertFalse(Feature.CIRCLE in d.features); assertTrue(f8n.commands().none { it.startsWith("A1 01 23") })
    }

    /** Seen on a real F8n Pro: 92 01 02 when a take is paused on the recorder. */
    @Test fun pausedTakeIsNotStopped() {
        live(); d.send(Command.Rec); f8n.run(3000); f8n.recording = false; f8n.staleState = 2; f8n.say("92 01 02"); f8n.run(8000)
        assertEquals("PAUSED", d.state.rolling.toString())
        f8n.staleState = 0; f8n.say("92 01 00"); f8n.run(500); assertEquals(Rolling.STOPPED, d.state.rolling)
    }

    @Test fun trackNames() {
        live(); f8n.sent.clear(); d.send(Command.Name(3, "Anna")); f8n.run(500)
        assertTrue("E5 12 54 00 00 41 6E 6E 61 00 00 00 00 00 00 00 00 00 00 00" in f8n.commands()); assertEquals("Anna", d.state.channels[2].name)
        f8n.sent.clear(); f8n.takesNames = false; d.send(Command.Name(8, "ABCDEFGHIJKLMNOP")); f8n.run(500)
        val sent = f8n.commands().filter { it.startsWith("E5") }; assertEquals(2, sent.size); assertTrue(sent[1].startsWith("E5 12 5E 00 01 50 00"))
        assertNotEquals("ABCDEFGHIJKLMNOP", d.state.channels[7].name, "only shown when confirmed")
    }

    @Test fun transportKeysAndCard() {
        live(); f8n.sent.clear(); listOf(Command.Play, Command.Rewind, Command.Forward).forEach { d.send(it) }; f8n.run(1000)
        assertEquals(listOf("A2 01 01", "A3 01 01", "A2 01 15", "A3 01 15", "A2 01 14", "A3 01 14"), f8n.commands().filter { it.startsWith("A2") || it.startsWith("A3") })
        assertEquals(1, d.state.card)
        f8n.say("96 03 01 01 00"); f8n.say("89 06 01 00 05 00 00 00"); f8n.run(500); assertEquals(2, d.state.card); assertEquals(5, d.state.minutesLeft)
    }

    @Test fun stopGoesAheadOfEverything() {
        live(); d.send(Command.Rec); f8n.run(2000); f8n.sent.clear()
        repeat(8) { d.send(Command.Fader(it + 1, 40)); d.send(Command.Pfl(it + 1)) }; d.send(Command.Stop); f8n.run(150)
        assertTrue(f8n.commands().indexOf("A3 01 02") in 1..3, f8n.commands().toString())
    }

    @Test fun nothingIsSentWithoutALink() { d.send(Command.Rec); d.poll(5); assertTrue(f8n.sent.isEmpty()); live(); d.closed(); d.send(Command.Stop); f8n.run(500); assertTrue(f8n.sent.isEmpty()) }

    @Test fun takeNames() {
        assertEquals(TakeName("260608", 1, false), TakeName.parse("260608-T001.WAV")); assertEquals(TakeName(null, 1, false), TakeName.parse("T001"))
        assertEquals(TakeName("My-Scene", 12, true), TakeName.parse("@My-Scene-T012.WAV")); assertEquals(TakeName("Wild", null, false), TakeName.parse("Wild.WAV")); assertNull(TakeName.parse(""))
    }

    @Test fun garbageNeverThrows() {
        live(); val r = kotlin.random.Random(1)
        repeat(20_000) { d.received(ByteArray(r.nextInt(1, 21)) { r.nextInt().toByte() }, f8n.now); if (it % 50 == 0) d.poll(f8n.now) }
    }
}
