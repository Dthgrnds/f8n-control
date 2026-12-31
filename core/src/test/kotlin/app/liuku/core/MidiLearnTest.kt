package app.liuku.core

import io.github.f8ncontrol.core.*
import kotlin.random.Random
import kotlin.test.*

class MidiLearnTest {
    private fun cc(n: Int, v: Int, ch: Int = 0) = Midi(Midi.Kind.CC, ch, n, v)
    private fun note(n: Int, v: Int, ch: Int = 0) = Midi(Midi.Kind.NOTE, ch, n, v)
    private val x = Learner(MidiMap())
    private fun use(m: Midi) = x.map.uses[Knob(m)]

    @Test fun parserKeepsWhatOtherControllersSend() {
        val b = byteArrayOf(0x82.toByte(), 60, 64, 0xC1.toByte(), 5, 6, 0xB3.toByte(), 7, 100, 0xF8.toByte(), 7, 101, 0xF0.toByte(), 1, 2, 0xF7.toByte(), 0x95.toByte(), 1, 0)
        val all = MidiParser().feed(b); val p = MidiParser(); assertEquals(all, b.indices.flatMap { p.feed(b, it, 1) })
        assertEquals(listOf(note(60, 0, 2), Midi(Midi.Kind.PROGRAM, 1, 5, 127), Midi(Midi.Kind.PROGRAM, 1, 6, 127), cc(7, 100, 3), cc(7, 101, 3), note(1, 0, 5)), all)
    }

    @Test fun eightFadersInOneGo() {
        x.ask(Target(Role.FADER, 0))
        for (i in 0..7) {
            assertEquals(Target(Role.FADER, i), x.wanted)
            x.feed(note(104 + i, 127), 0) // the finger is felt
            for (v in 0..127 step 3) x.feed(cc(20 + i, v), 0) // moves on after it was learned
        }
        assertNull(x.wanted); assertEquals(8, x.map.uses.size)
        assertEquals(Act(Target(Role.FADER, 5), How.POSITION, 77), x.map.act(cc(25, 77)))
    }

    @Test fun aLittleMovementIsNotEnough() {
        x.ask(Target(Role.FADER)); for (v in 60..70) assertFalse(x.feed(cc(1, v), 0)); for (v in 0..40) x.feed(cc(2, v), 0)
        assertNotNull(use(cc(2, 0))); assertNull(use(cc(1, 0)))
    }

    @Test fun fineHalfIsNotTakenForTheFader() {
        x.ask(Target(Role.FADER)); var fine = 0
        for (v in 0..60) { x.feed(cc(3, v), 0); fine = (fine + 9) % 128; x.feed(cc(35, fine), 0) }
        assertEquals(setOf(Knob(cc(3, 0))), x.map.uses.keys)
    }

    @Test fun everyMessageTwiceIsStillAFader() {
        x.ask(Target(Role.FADER)); for (v in 0..60) repeat(2) { x.feed(cc(3, v), 0) }; assertEquals(How.POSITION, use(cc(3, 0))?.how)
    }

    @Test fun endlessKnobs() {
        fun learn(vararg v: Int): MidiMap { val l = Learner(MidiMap()); l.ask(Target(Role.PAN)); v.forEach { l.feed(cc(9, it), 0) }; return l.map }
        fun MidiMap.steps(v: Int) = act(cc(9, v))?.amount
        val a = learn(1, 1, 1, 1, 1, 1); assertEquals(listOf(1, 3, -1, -1, null), listOf(1, 3, 127, 65, 64).map(a::steps))
        val b = learn(65, 65, 65, 65, 65, 65); assertEquals(listOf(1, 3, -1, null, null), listOf(65, 67, 63, 64, 1).map(b::steps))
        assertEquals(1, learn(1, 1, 2, 1, 1, 3, 1, 1, 1, 1, 1, 1).uses.size)
        assertEquals(How.POSITION, learn(*(0..40).toList().toIntArray()).uses.values.single().how)
    }

    @Test fun buttons() {
        x.ask(Target(Role.REC)); x.feed(note(36, 90), 0); assertFalse(x.poll(1000)); assertTrue(x.feed(note(36, 0), 1100)); assertEquals(How.PRESS, use(note(36, 0))?.how)
        assertNotNull(x.map.act(note(36, 1))); assertNull(x.map.act(note(36, 0)))
        // On at one press, off at the next: both are presses.
        x.ask(Target(Role.STOP)); x.feed(cc(50, 127), 0); assertTrue(x.poll(1600)); assertNotNull(x.map.act(cc(50, 0))); assertNotNull(x.map.act(cc(50, 127)))
        x.ask(Target(Role.PLAY)); assertTrue(x.feed(Midi(Midi.Kind.PROGRAM, 0, 4, 127), 0))
    }

    @Test fun aFaderIsNeverLearnedAsAButton() {
        x.ask(Target(Role.REC)); for (v in 60..127) x.feed(cc(7, v), 0); for (v in 127 downTo 0) x.feed(cc(7, v), 0)
        assertFalse(x.poll(9000)); assertEquals(Learner.Say.NOT_A_BUTTON, x.say); assertTrue(x.map.uses.isEmpty())
        x.ask(Target(Role.REC)); x.feed(cc(7, 80), 0); assertFalse(x.poll(9000)); assertTrue(x.map.uses.isEmpty())
        x.feed(cc(8, 127), 9100); assertTrue(x.feed(cc(8, 0), 9200))
    }

    @Test fun oneControlDoesOneThing() {
        x.ask(Target(Role.MUTE, 2)); x.feed(note(5, 127), 0); x.feed(note(5, 0), 0); assertEquals(Target(Role.MUTE, 3), x.wanted)
        x.feed(note(5, 127), 0); x.feed(note(5, 0), 0); assertEquals(Target(Role.MUTE, 3), x.wanted, "the same button again")
        x.ask(Target(Role.STOP)); x.feed(note(5, 127), 0); x.feed(note(5, 0), 0)
        assertEquals(Target(Role.MUTE, 2), x.before); assertFalse(x.map.has(Target(Role.MUTE, 2))); assertEquals(1, x.map.uses.size)
        x.ask(Target(Role.STOP)); x.feed(note(6, 127), 0); x.feed(note(6, 0), 0); assertNull(use(note(5, 0)))
        assertFalse(x.map.without(Target(Role.STOP)).has(Target(Role.STOP)))
    }

    @Test fun savedAndRead() {
        assertEquals(MidiMap.standard, MidiMap.of(MidiMap.standard.save()))
        assertEquals(1, MidiMap.of("rubbish\nNOTE 0 5 REC 0 PRESS\nNOTE 0 6 ARM 9 PRESS\nCC 0 7 REC 0 POSITION\nNOTE 99 5 REC 0 PRESS\nCC 0 1 LATER 0 PRESS").uses.size)
        assertEquals(MidiMap(), MidiMap.of(""))
    }

    /** The mixer that has been tried on hardware must work the same after its layout has been touched. */
    @Test fun standardIsTheSameAsBefore() {
        val r = Random(4)
        repeat(20_000) {
            val m = Midi(Midi.Kind.entries[r.nextInt(3)], if (r.nextInt(4) > 0) r.nextInt(8) else r.nextInt(16), 0, r.nextInt(128)).let { if (it.kind == Midi.Kind.BEND) it else it.copy(number = r.nextInt(128), channel = 0) }
            val a = MidiMap.standard.act(m)
            when (val e = smcEvent(m)) {
                is SurfaceEvent.Fader -> assertEquals(Act(Target(Role.FADER, e.strip), How.POSITION, e.position), a)
                is SurfaceEvent.Encoder -> assertEquals(Act(Target(Role.PAN, e.strip), How.STEPS_SIGN, e.steps), a)
                is SurfaceEvent.Button -> { val n = when (e.note) { Smc.REWIND -> Smc.BACK; Smc.FORWARD -> Smc.AHEAD; else -> e.note }; if (a != null) assertEquals(n, a.target.note) else assertTrue(e.note !in 0..31 && e.note !in 91..97 && e.note !in 46..47, "$e") }
                null -> assertNull(a)
            }
        }
    }

    @Test fun lights() {
        val m = MidiMap.of("NOTE 2 40 ARM 1 PRESS\nCC 3 41 REC 0 EACH\nPROGRAM 0 1 STOP 0 EACH\nCC 0 7 FADER 0 POSITION")
        assertContentEquals(byteArrayOf(0x92.toByte(), 40, 127), m.light(Smc.ARM + 1, true).single()); assertContentEquals(byteArrayOf(0xB3.toByte(), 41, 0), m.light(Smc.REC, false).single())
        assertTrue(m.light(Smc.STOP, true).isEmpty()); assertTrue(m.light(Smc.PLAY, true).isEmpty())
        assertTrue((-1..127).none { n -> m.light(n, true).any { it[1] == 7.toByte() } }, "never sent to a fader")
    }

    // --- What learned controls do with the recorder ---
    private val sim = SimulatedDriver(); private val s = Session(sim); private val f = Surface {}; private var now = 0L
    private fun run(ms: Long) = repeat((ms / 50).toInt()) { now += 50; s.poll(now); f.poll(s, now) }
    private fun act(r: Role, i: Int, how: How, n: Int) = f.act(Act(Target(r, i), how, n), s, now)
    private fun ch(i: Int) = s.view.recorder.channels[i]
    @BeforeTest fun begin() { f.plug(true); run(1000) }

    @Test fun trimKnobNeverJumps() {
        val t = ch(0).trim!!; val max = sim.trims.run { last - first }; val p = valueToPosition(t, max)
        val far = if (p > 64) 0 else 127
        act(Role.TRIM, 0, How.POSITION, far); run(500); assertEquals(t, ch(0).trim)
        val way = if (far == 0) 0..p else 127 downTo p
        for (n in way) { act(Role.TRIM, 0, How.POSITION, n); run(50); assertTrue(kotlin.math.abs(ch(0).trim!! - t) <= 2, "$n") }
        for (n in p..100) { act(Role.TRIM, 0, How.POSITION, n); run(50) }; run(500); assertEquals(positionToValue(100, max), ch(0).trim)
        run(1500); s.send(Command.Trim(1, 3)); run(1500); act(Role.TRIM, 0, How.POSITION, 101); run(500); assertEquals(3, ch(0).trim, "changed on the recorder")
    }

    @Test fun panKnobFindsTheMiddle() {
        assertEquals(100, positionToPan(64)); assertEquals(0, positionToPan(0)); assertEquals(200, positionToPan(127)); assertEquals(64, panToPosition(100))
        for (p in 0..127) assertEquals(p, panToPosition(positionToPan(p)))
        val p = panToPosition(ch(0).pan!!); for (n in p..127) { act(Role.PAN, 0, How.POSITION, n); run(50) }; run(500); assertEquals(200, ch(0).pan)
        for (n in 127 downTo 64) { act(Role.PAN, 0, How.POSITION, n); run(50) }; run(500); assertEquals(100, ch(0).pan)
    }

    @Test fun knobsCanSetTrim() {
        val t = ch(1).trim!!; act(Role.KNOBS_TRIM, 0, How.PRESS, 0); act(Role.PAN, 1, How.STEPS, 2); run(500); assertEquals(t + 2, ch(1).trim)
    }

    @Test fun endlessKnobAsFader() {
        val a = ch(0).fader!!; repeat(4) { act(Role.FADER, 0, How.STEPS, -1) }; run(500); assertEquals(a - 4, ch(0).fader); run(1500); assertNull(f.ghosts[0])
        act(Role.MUTE, 0, How.PRESS, 0); run(1500); act(Role.FADER, 0, How.STEPS, 5); run(500); assertEquals(0, ch(0).fader, "a muted channel stays silent")
    }

    @Test fun nothingWithoutContactOrOnAMissingChannel() {
        sim.linkUp = false; run(8000); for (r in Role.entries) act(r, 0, if (r.turns) How.POSITION else How.PRESS, 90); assertFalse(s.view.recording)
        for (r in Role.entries.filter { it.turns }) { act(r, 7, How.STEPS, 1); act(r, 7, How.POSITION, 9) }
    }
}
