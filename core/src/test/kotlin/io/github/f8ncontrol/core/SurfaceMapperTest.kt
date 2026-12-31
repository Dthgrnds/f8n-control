package io.github.f8ncontrol.core

import kotlin.test.*

class SurfaceMapperTest {
    private val sim = Simulator()
    private val midi = mutableListOf<String>()
    private var writes = 0
    private val host = object : SurfaceMapper.Host {
        override val state get() = sim.state
        override fun set(param: Param, channel: Int, value: Int) { writes++; sim.set(param, channel, value); mapper.refresh() }
        override fun toggleArm(track: Int) { sim.toggleArm(track); mapper.refresh() }
        override fun toggleSolo(track: Int) { sim.toggleSolo(track); mapper.refresh() }
        override fun press(key: Key) { sim.press(key); mapper.refresh() }
        override fun sendMidi(message: ByteArray) { midi += message.hex() }
    }
    private val mapper: SurfaceMapper = SurfaceMapper(host)

    @BeforeTest fun start() { mapper.reset(); midi.clear() }

    @Test fun `buttons toggle and light their led`() {
        mapper.onEvent(SurfaceEvent.Button(Smc.ARM + 7))
        mapper.onEvent(SurfaceEvent.Button(Smc.SOLO + 1))
        assertEquals(listOf("90 07 7F", "90 09 7F"), midi)
    }

    @Test fun `fader waits for pickup when raising`() {
        mapper.onEvent(SurfaceEvent.Fader(0, 10))
        mapper.onEvent(SurfaceEvent.Fader(0, 40))
        assertEquals(0, writes)
        assertTrue(midi.isEmpty())
        for (p in 84..127) mapper.onEvent(SurfaceEvent.Fader(0, p))
        assertEquals(121, sim.state.tracks[0].fader)
        assertEquals(listOf("90 18 00"), midi, "SELECT goes dark once")
    }

    @Test fun `lowering an unmatched fader works at once and stays unmatched`() {
        mapper.onEvent(SurfaceEvent.Fader(0, 120))
        mapper.onEvent(SurfaceEvent.Fader(0, 100)) // still above the level, 84 becomes 70
        val lowered = positionToValue(70, 121)
        assertEquals(lowered, sim.state.tracks[0].fader)
        mapper.onEvent(SurfaceEvent.Fader(0, 110))
        assertEquals(lowered, sim.state.tracks[0].fader, "raising waits")
        mapper.onEvent(SurfaceEvent.Fader(0, 0))
        assertEquals(0, sim.state.tracks[0].fader)
        mapper.onEvent(SurfaceEvent.Fader(0, 30))
        assertEquals(positionToValue(30, 121), sim.state.tracks[0].fader, "matched at the bottom")
    }

    @Test fun `change on the recorder releases the fader`() {
        mapper.onEvent(SurfaceEvent.Fader(0, 84))
        sim.set(Param.FADER, 0, 20); mapper.refresh()
        assertEquals(listOf("90 18 00", "90 18 7F"), midi)
        mapper.onEvent(SurfaceEvent.Fader(0, 86))
        assertEquals(20, sim.state.tracks[0].fader)
    }

    @Test fun `output bank controls three outputs only`() {
        mapper.onEvent(SurfaceEvent.Button(Smc.RIGHT))
        mapper.onEvent(SurfaceEvent.Fader(5, 84))
        assertEquals(0, writes)
        mapper.onEvent(SurfaceEvent.Fader(2, 102)); mapper.onEvent(SurfaceEvent.Fader(2, 127))
        assertEquals(121, sim.state.outputs[2])
        assertEquals(80, sim.state.tracks[2].fader)
        assertTrue(midi.none { it.startsWith("E") }, "Pitch Bend would block the fader in the mixer")
    }

    @Test fun `encoders set pan or trim within range`() {
        mapper.onEvent(SurfaceEvent.Encoder(0, -1))
        assertEquals(98, sim.state.tracks[0].pan)
        mapper.onEvent(SurfaceEvent.Button(Smc.UP))
        repeat(100) { mapper.onEvent(SurfaceEvent.Encoder(0, 1)) }
        assertEquals(65, sim.state.tracks[0].trim)
    }
}
