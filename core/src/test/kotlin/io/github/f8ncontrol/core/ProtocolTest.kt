package io.github.f8ncontrol.core

import kotlin.test.*

private fun bytes(hex: String) = hex.split(" ").map { it.toInt(16).toByte() }.toByteArray()
private fun RecorderState.receive(hex: String) = FrameParser().feed(bytes(hex)).fold(this) { s, f -> s.reduce(f) }

class ProtocolTest {
    @Test fun `commands match the documented bytes`() {
        assertEquals("A1 03 05 02 64", ZoomProtocol.set(Param.FADER, 2, 100).toString())
        assertEquals("A1 03 05 0A 79", ZoomProtocol.set(Param.OUTPUT, 1, 999).toString())
        assertEquals("A1 04 03 07 41 00", ZoomProtocol.set(Param.TRIM, 7, 65).toString())
        assertEquals("A1 04 04 00 00 00", ZoomProtocol.set(Param.PAN, 0, 0).toString())
        assertEquals("A1 04 04 00 64 00", ZoomProtocol.set(Param.PAN, 0, ZoomProtocol.PAN_CENTRE).toString())
        assertEquals("A1 04 04 00 48 01", ZoomProtocol.set(Param.PAN, 0, 200).toString())
        assertEquals("80 01 00", ZoomProtocol.ACK.toString())
    }

    @Test fun `handshake is hello plus 38 frames that fit one notification`() {
        assertEquals(39, ZoomProtocol.HANDSHAKE.size)
        assertEquals("D1 12 32 2E 33 2E 31" + " 00".repeat(13), ZoomProtocol.HANDSHAKE[0].toString())
        assertTrue(ZoomProtocol.HANDSHAKE.all { it.toBytes().size <= 20 })
    }

    @Test fun `state dump is decoded`() {
        val s = RecorderState()
            .receive("A1 11 00 00 00 41 00 05 00 05 00 05 00 05 00 05 00 05 00")
            .receive("A1 11 01 00 00 48 01 64 00 64 00 64 00 64 00 64 00 64 00")
            .receive("A1 0F 02 00 79 03 04 05 06 07 08 6D 00 79 00 01 00")
        assertTrue(s.synced)
        assertEquals(listOf(0, 65), s.tracks.take(2).map { it.trim })
        assertEquals(listOf("L100", "R100", "C"), s.tracks.take(3).map { ZoomProtocol.panLabel(it.pan!!) })
        assertEquals(listOf(0, 121), s.tracks.take(2).map { it.fader })
        assertEquals(listOf<Int?>(109, 121, 1), s.outputs)
    }

    @Test fun `single parameter updates round trip`() {
        for (param in Param.entries) for (ch in 0 until if (param == Param.OUTPUT) 3 else 8) for (v in 0..param.max)
            assertEquals(v, RecorderState().reduce(ZoomProtocol.set(param, ch, v)).value(param, ch))
    }

    @Test fun `parser handles joined and split packets`() {
        val p = FrameParser()
        assertEquals(2, p.feed(bytes("80 01 00 92 01 01")).size)
        assertEquals(0, p.feed(bytes("A1 03 05")).size)
        assertEquals("A1 03 05 01 20", p.feed(bytes("01 20")).single().toString())
    }

    @Test fun `parser recovers from a lost fragment`() {
        val p = FrameParser()
        p.feed(bytes("A1 11 00 01"))
        assertEquals("92 01 01", p.feed(bytes("92 01 01")).single().toString())
    }

    @Test fun `malformed packets never throw or change the mix`() {
        val r = kotlin.random.Random(1)
        repeat(20_000) {
            val f = Frame(r.nextInt(128, 256), IntArray(r.nextInt(0, 20)) { r.nextInt(0, 256) })
            RecorderState().reduce(f)
        }
        assertEquals(RecorderState(), RecorderState().reduce(Frame.of(0xA1)))
    }

    @Test fun `status packets`() {
        val s = RecorderState().receive("92 01 01").receive("96 03 01 01 00")
        assertEquals(Transport.REC, s.transport)
        assertEquals(listOf<Int?>(null, 1), s.cards)
    }

    /** Packets recorded from an F8n Pro on firmware 1.00, on DC power, with no SD cards. */
    @Test fun `real recorder session`() {
        val s = listOf(
            "BB 12 5A 4F 4F 4D 20 46 38 6E 20 50 72 6F 00 00 00 00 00 00",
            "D3 12 30 31 2E 30 30 00 00 00 00 00 00 00 00 00 00 00 00 00",
            "A1 11 01 64 00 64 00 64 00 64 00 16 01 64 00 64 00 64 00",
            "96 03 00 00 00", "96 03 01 00 00", "92 01 00",
            "A5 11 00 31 00 00 00 32 00 00 00 33 00 00 00 34 00 00 00",
            "A5 11 01 35 00 00 00 36 00 00 00 37 00 00 00 38 00 00 00",
            "A5 11 02 4C 2F 52 00 00 00 00 00 53 55 42 00 00 00 00 00",
            "A5 11 03 4D 41 49 4E 00 00 00 00 00 00 00 00 00 00 00 00",
            "A1 12 32 00 4C 41 56 31 00 55 55 55 55 55 45 55 55 55 55 55",
            "A1 12 32 04 42 4F 4D 00 00 55 55 55 55 55 45 55 55 55 55 55",
            "A1 12 32 08 54 72 4C 00 00 00 00 00 00 00 00 00 00 00 00 00",
            "88 05 75 00 5C 00 00", "87 04 17 09 0E 04",
        ).fold(RecorderState()) { s, hex -> s.receive(hex) }
        assertEquals(listOf("LAV1", "2", "3", "4", "BOM", "6", "7", "8"), s.tracks.map { it.name })
        assertEquals("ZOOM F8n Pro" to "01.00", s.product to s.firmware)
        assertEquals(listOf("C", "R50"), listOf(0, 4).map { ZoomProtocol.panLabel(s.tracks[it].pan!!) })
        assertEquals(117, s.decivolts)
        assertEquals(true, s.onDc)
        assertEquals("04:14:09:23", s.timecode)
        assertEquals(listOf<Int?>(0, 0), s.cards)
        assertEquals(Transport.STOP, s.transport)
    }

    /** From an F8n Pro while tracks were switched, a take recorded and played back. */
    @Test fun `real track status`() {
        fun armed(hex: String) = RecorderState().receive(hex).tracks.withIndex().filter { it.value.armed == true }.map { it.index + 1 }
        assertEquals(emptyList(), armed("9C 03 00 00 14"))
        assertEquals(listOf(1), armed("9C 03 01 00 14"))
        assertEquals(listOf(2), armed("9C 03 04 00 14"))
        assertEquals(listOf(8), armed("9C 03 00 00 15"))
        assertEquals(listOf(1, 2, 3, 4, 5, 6, 7, 8), armed("9C 03 55 2A 15"))
        val playing = RecorderState().receive("9C 03 02 00 00").tracks
        assertEquals(listOf(true, false), playing.take(2).map { it.playing })
        assertEquals(false, playing[0].armed)
    }

    @Test fun `real recording and messages`() {
        val s = RecorderState().receive("89 06 00 13 15 0A 00 00").receive("89 06 01 09 32 0F 00 00")
            .receive("96 03 00 02 00").receive("96 03 01 03 00").receive("92 01 03").receive("86 06 00 00 0B 00 00 00")
            .receive("BF 0D 00 00 08 00 54 30 30 32 2E 57 41 56 00")
        assertEquals(listOf<String?>("10:21:19", "15:50:09"), s.remaining)
        assertEquals(listOf<Int?>(2, 3), s.cards)
        assertEquals(Transport.PLAY, s.transport)
        assertEquals("00:00:11", s.counter)
        assertEquals("T002.WAV", s.take)
        assertEquals("T001", s.receive("C0 09 00 00 04 00 54 30 30 31 00").take)
        val popup = s.receive("D4 12 00 00 4E 6F 20 52 45 43 20 54 72 61 63 6B 73 21 00 00")
        assertEquals("No REC Tracks!", popup.popup)
        assertNull(popup.receive("DE 00").popup)
    }

    @Test fun `arming matches the captured key press and reply`() {
        assertEquals(listOf("A2 01 11", "A3 01 11"), ZoomProtocol.keyPress(ZoomProtocol.armKey(5)).map { it.toString() })
        val s = RecorderState().receive("9C 03 00 08 14")
        assertEquals(listOf(6), s.tracks.withIndex().filter { it.value.armed == true }.map { it.index + 1 })
    }

    @Test fun `labels match the manual's ranges`() {
        assertEquals("Mute", ZoomProtocol.outputLabel(0))
        assertEquals("-48.0", ZoomProtocol.outputLabel(1))
        assertEquals("+12.0", ZoomProtocol.outputLabel(121))
        assertEquals("+10" to "+75", ZoomProtocol.trimLabel(0) to ZoomProtocol.trimLabel(65))
    }
}
