package app.liuku.core

import io.github.f8ncontrol.core.*
import kotlin.test.*

class SurfaceTest {
    private val sim = SimulatedDriver()
    private val s = Session(sim)
    private val lit = HashMap<Int, Boolean>()
    private val x = Surface { lit[it[1].toInt()] = it[2] != 0.toByte() }
    private var now = 0L
    private fun run(ms: Long) = repeat((ms / 50).toInt()) { now += 50; s.poll(now); x.poll(s, now) }
    private fun fader(ch: Int, p: Int) = x.event(SurfaceEvent.Fader(ch - 1, p), s, now)
    private fun level(ch: Int) = s.view.recorder.channels[ch - 1].fader!!
    private fun press(n: Int) = x.event(SurfaceEvent.Button(n), s, now)
    @BeforeTest fun begin() { x.plug(true); run(1000) }

    @Test fun faderFollowsAllTheWayOnceCaught() {
        val p = valueToPosition(level(2), 121)
        fader(2, p); for (n in p..127) { fader(2, n); run(50) }; run(1500)
        assertEquals(121, level(2)); assertNull(x.ghosts[1]); assertEquals(false, lit[Smc.SELECT + 1])
        for (n in 126 downTo 0) { fader(2, n); run(50) }; run(500); assertEquals(0, level(2))
    }

    @Test fun pushingUpNeverJumps() {
        val before = level(1); for (n in 5..40) { fader(1, n); run(50) }; run(500)
        assertEquals(before, level(1)); assertEquals(40, x.ghosts[0]); 
        fader(1, 20); run(500); assertTrue(level(1) in 1 until before, "down works at once")
    }

    @Test fun movedWhileUnpluggedDoesNotJump() {
        val p = valueToPosition(level(1), 121); fader(1, p); fader(1, 20); run(1500); val low = level(1)
        x.plug(false); run(500); x.plug(true); run(500)
        fader(1, 110); run(500); fader(1, 112); run(500); assertEquals(low, level(1))
    }

    @Test fun movedWithoutContactDoesNotJump() {
        val p = valueToPosition(level(1), 121); fader(1, p); fader(1, 20); run(1500); val low = level(1)
        sim.linkUp = false; run(8000); assertTrue(s.view.lost); fader(1, 110); sim.linkUp = true; run(8000); assertFalse(s.view.lost)
        fader(1, 112); run(500); assertEquals(low, level(1))
    }

    @Test fun changeElsewhereReleasesTheFader() {
        fader(1, valueToPosition(level(1), 121)); run(1500); assertNull(x.ghosts[0])
        s.send(Command.Fader(1, 30)); run(2000); assertNotNull(x.ghosts[0])
    }

    @Test fun stopActsAtOnce() {
        press(Smc.REC); run(1000); assertTrue(s.view.recording); assertEquals(true, lit[Smc.REC])
        press(Smc.ARM + 5); press(Smc.PLAY); press(Smc.REWIND); run(500)
        assertTrue(s.view.recording); assertEquals(4, s.view.recorder.take); assertEquals(false, s.view.recorder.channels[5].armed, "locked during a take")
        press(Smc.STOP); run(400); assertFalse(s.view.recording); assertEquals(true, lit[Smc.STOP])
    }

    @Test fun playAndSkip() {
        press(Smc.REWIND); run(400); assertEquals(2, s.view.recorder.take); press(Smc.FORWARD); run(400); assertEquals(3, s.view.recorder.take)
        press(Smc.PLAY); run(400); assertEquals(Rolling.PLAYING, s.view.recorder.rolling); assertEquals(true, lit[Smc.PLAY]); assertFalse(s.view.canRec)
        press(Smc.STOP); run(400); assertEquals(Rolling.STOPPED, s.view.recorder.rolling)
    }

    @Test fun squareLightShowsPhantomPower() {
        assertEquals(listOf(false, false, false, false, true, true, true, false), (0..7).map { lit[Smc.SELECT + it] })
        fader(5, 5); val seen = mutableListOf<Boolean?>(); repeat(50) { run(50); seen += lit[Smc.SELECT + 4] }; assertTrue(false in seen)
        fader(5, valueToPosition(level(5), 121)); run(100); assertEquals(true, lit[Smc.SELECT + 4])
        val before = sim.state.channels.map { it.phantom }; press(Smc.SELECT + 4); run(500); assertEquals(before, sim.state.channels.map { it.phantom })
        sim.linkUp = false; run(8000); assertEquals(false, lit[Smc.SELECT + 4], "nothing old may look live")
    }

    @Test fun squareLightBlinksWhileOutOfStep() {
        fader(1, 10); val seen = mutableListOf<Boolean?>(); repeat(50) { run(50); seen += lit[Smc.SELECT] }
        assertTrue(seen.zipWithNext().count { it.first != it.second } in 3..5, "$seen")
        fader(1, valueToPosition(level(1), 121)); run(100); repeat(30) { run(50); assertEquals(false, lit[Smc.SELECT]) }
    }

    @Test fun muteGoesToZeroAndBack() {
        val p = valueToPosition(level(1), 121); fader(1, p); run(1500); val before = level(1)
        press(Smc.MUTE); run(500); assertEquals(0, level(1)); assertEquals(setOf(1), s.view.muted); assertEquals(true, lit[Smc.MUTE]); assertEquals(false, lit[Smc.SELECT])
        run(2000); assertEquals(setOf(1), s.view.muted)
        press(Smc.MUTE); run(1500); assertEquals(before, level(1)); assertEquals(false, lit[Smc.MUTE]); assertNull(x.ghosts[0], "the fader still stands at the level")
        press(Smc.MUTE); run(500); fader(1, p - 30); fader(1, p - 40); run(1500); assertEquals(0, level(1), "a muted channel stays silent")
        press(Smc.MUTE); run(1500); assertEquals(before, level(1)); assertEquals(p - 40, x.ghosts[0])
        press(Smc.MUTE); run(1500); s.send(Command.Fader(1, 50)); run(1500); assertEquals(emptySet(), s.view.muted); assertEquals(50, level(1))
    }

    @Test fun names() {
        assertEquals("Ragnar Aa oe", TrackName.clean(" Rägnar. Åå: öe/")); assertEquals(16, TrackName.clean("x".repeat(30)).length)
        s.rename(1, "Anna Ö"); run(500); assertEquals("Anna O", s.view.recorder.channels[0].name); assertEquals(Answer.NONE, s.view.name)
        s.rec(); run(500); s.rename(1, "Other"); run(500); assertEquals("Anna O", s.view.recorder.channels[0].name)
    }

    @Test fun knobsAndButtons() {
        repeat(5) { x.event(SurfaceEvent.Encoder(0, 1), s, now) }; run(500); assertEquals(110, s.view.recorder.channels[0].pan)
        val t = s.view.recorder.channels[0].trim!!; press(Smc.UP); x.event(SurfaceEvent.Encoder(0, -3), s, now); run(500); assertEquals(t - 3, s.view.recorder.channels[0].trim)
        press(Smc.DOWN); x.event(SurfaceEvent.Encoder(0, -5), s, now); run(500); assertEquals(100, s.view.recorder.channels[0].pan)
        press(Smc.ARM + 5); run(500); assertEquals(true, s.view.recorder.channels[5].armed); assertEquals(true, lit[5])
        press(Smc.SOLO + 2); run(500); assertEquals(true, s.view.recorder.channels[2].pfl); assertEquals(true, lit[Smc.SOLO + 2])
    }
}
