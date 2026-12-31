package io.github.f8ncontrol.core

import kotlin.test.*

class SmcMixerTest {
    private fun midi(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }

    @Test fun `controls are decoded`() {
        val p = SmcParser()
        assertEquals(listOf<SurfaceEvent>(SurfaceEvent.Fader(7, 127)), p.feed(midi(0xE7, 0, 0x7F)))
        assertEquals(listOf<SurfaceEvent>(SurfaceEvent.Encoder(0, 1), SurfaceEvent.Encoder(1, -1)),
            p.feed(midi(0xB0, 16, 1, 0xB0, 17, 65)))
        assertEquals(listOf<SurfaceEvent>(SurfaceEvent.Button(8)), p.feed(midi(0x90, 8, 127, 0x90, 8, 0)))
    }

    @Test fun `running status, split messages and sysex`() {
        val p = SmcParser()
        assertEquals(2, p.feed(midi(0x90, 0, 127, 1, 127)).size)
        assertEquals(0, p.feed(midi(0xE0, 0)).size)
        assertEquals(1, p.feed(midi(0xF8, 64)).size)
        assertEquals(0, p.feed(midi(0xF0, 1, 2, 3, 0xF7, 5, 6)).size)
    }

    @Test fun `raising waits until the fader meets the level`() {
        val k = Pickup()
        assertNull(k.move(0, 10, 80))
        assertNull(k.move(0, 60, 80))
        assertEquals(90, k.move(0, 90, 80), "crossed the level")
        assertEquals(20, k.move(0, 20, 90), "stays caught")
        k.release(0)
        assertNull(k.move(0, 21, 90))
        assertEquals(88, k.move(0, 88, 90), "close enough")
    }

    @Test fun `lowering works at once from any position and never raises`() {
        for (start in 1..127) for (level in 0..127) {
            val k = Pickup()
            k.move(0, start, level)
            if (k.isCaught(0)) continue
            var now = level
            for (p in start - 1 downTo 0) {
                val next = k.move(0, p, now)
                assertNotNull(next)
                assertTrue(next <= now, "start=$start level=$level p=$p: $now -> $next")
                now = next
            }
            assertEquals(0, now)
        }
    }

    @Test fun `one fast pull to the bottom silences the track`() {
        val k = Pickup()
        assertEquals(0, k.move(0, 0, 100))
        val m = Pickup()
        assertNull(m.move(0, 40, 100))
        assertEquals(50, m.move(0, 20, 100), "half the travel, half the level")
        assertNull(m.move(0, 25, 50), "raising waits again")
    }

    @Test fun `scaling covers the full range both ways`() {
        assertEquals(0 to 121, positionToValue(0, 121) to positionToValue(127, 121))
        for (v in 0..121) assertEquals(v, positionToValue(valueToPosition(v, 121), 121))
    }

    @Test fun `simulator applies controls`() {
        val s = Simulator()
        s.set(Param.FADER, 0, 500); s.toggleArm(7); s.toggleSolo(2); s.press(Key.REC); repeat(20) { s.step() }
        assertEquals(121, s.state.tracks[0].fader)
        assertEquals(true, s.state.tracks[7].armed)
        assertEquals(true, s.state.tracks[2].solo)
        assertEquals("00:00:02", s.state.counter)
    }

    @Test fun `named mixer comes first but unknown names are still tried`() {
        assertEquals(listOf(1, 0), mixerCandidates(listOf("Keyboard", "Jieli Technology SINCO")))
        assertEquals(listOf(1, 0), mixerCandidates(listOf("Keyboard", "SMC-Mixer")))
        assertEquals(listOf(0), mixerCandidates(listOf("USB MIDI")))
        assertEquals(emptyList(), mixerCandidates(emptyList()))
    }
}
