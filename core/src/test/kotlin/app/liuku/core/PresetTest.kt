package app.liuku.core

import io.github.f8ncontrol.core.*
import kotlin.test.*

class PresetTest {
    private fun act(p: Preset, kind: Midi.Kind, ch: Int, n: Int, v: Int = 127) = p.map.act(Midi(kind, ch - 1, n, v))?.target
    private val cc = Midi.Kind.CC; private val note = Midi.Kind.NOTE

    @Test fun knownByName() {
        mapOf("MIDI Mix" to Preset.MIDIMIX, "AKAI MIDIMIX" to Preset.MIDIMIX, "nanoKONTROL" to Preset.NANOKONTROL, "nanoKONTROL2" to Preset.NANOKONTROL2, "KORG INC. nanoKONTROL2" to Preset.NANOKONTROL2,
            "nanoKONTROL Studio" to null, "Samson Graphite MF8" to Preset.GRAPHITE_MF8, "Launch Control" to Preset.LAUNCH_CONTROL, "Launch Control 2" to Preset.LAUNCH_CONTROL,
            "Launch Control XL" to Preset.LAUNCH_CONTROL_XL, "Launch Control XL 3" to Preset.LAUNCH_CONTROL_XL, "LCXL3 1" to Preset.LAUNCH_CONTROL_XL_3, "LC3 1" to Preset.LAUNCH_CONTROL_3,
            "X-Touch" to Preset.X_TOUCH, "X-TOUCH COMPACT" to Preset.X_TOUCH_COMPACT, "X-TOUCH MINI" to Preset.X_TOUCH_MINI, "X-Touch One" to null, "Akai APC40" to Preset.APC40, "APC40 mkII" to Preset.APC40_MK2, "iCON P1-M V1.02" to Preset.ICON_P1, "iCON V1-X1 V1.01" to Preset.ICON_V1, "PreSonus FP8" to Preset.FADERPORT_8, "PreSonus FP16" to Preset.FADERPORT_16, "PreSonus FP2" to Preset.FADERPORT,
            "MIDIPLUS UP" to Preset.MIDIPLUS_UP, "UP" to Preset.MIDIPLUS_UP, "USB Keyboard UPM" to null, "D 700" to Preset.D700, "SLMIX USB" to Preset.MIXFACE, "SL STUDIO" to null, "SINCO" to null, "Test Controller" to null
        ).forEach { (name, p) -> assertEquals(p, Preset.of(name), name) }
    }

    @Test fun everyLayoutReachesAllEightLevelsAndArms() = Preset.entries.forEach { p ->
        for (i in 0..7) { assertTrue(p.map.has(Target(Role.FADER, i)), "$p fader $i"); assertTrue(p.map.has(Target(Role.ARM, i)), "$p arm $i") }
        assertEquals(p.map.uses.size, p.map.uses.values.map { it.target }.toSet().size, "$p: one control for each thing")
        assertEquals(p.map, MidiMap.of(p.map.save()), "$p survives being saved")
    }

    /** Values written out from the sources, not computed the way the code does it. */
    @Test fun theNumbers() {
        listOf(19, 23, 27, 31, 49, 53, 57, 61).forEachIndexed { i, n -> assertEquals(Target(Role.FADER, i), act(Preset.MIDIMIX, cc, 1, n)) }
        assertEquals(Target(Role.TRIM, 4), act(Preset.MIDIMIX, cc, 1, 46)); assertEquals(Target(Role.PAN, 7), act(Preset.MIDIMIX, cc, 1, 60))
        assertEquals(Target(Role.MUTE, 7), act(Preset.MIDIMIX, note, 1, 22)); assertEquals(Target(Role.PFL, 1), act(Preset.MIDIMIX, note, 1, 5)); assertEquals(Target(Role.ARM, 7), act(Preset.MIDIMIX, note, 1, 24))
        listOf(2, 3, 4, 5, 6, 8, 9, 12).forEachIndexed { i, n -> assertEquals(Target(Role.FADER, i), act(Preset.NANOKONTROL, cc, 1, n)) }
        assertEquals(Target(Role.REC), act(Preset.NANOKONTROL, cc, 1, 44)); assertEquals(Target(Role.STOP), act(Preset.NANOKONTROL, cc, 1, 46)); assertNull(act(Preset.NANOKONTROL, cc, 1, 13))
        assertEquals(Target(Role.REC), act(Preset.NANOKONTROL2, cc, 1, 45)); assertEquals(Target(Role.STOP), act(Preset.NANOKONTROL2, cc, 1, 42)); assertEquals(Target(Role.ARM, 7), act(Preset.NANOKONTROL2, cc, 1, 71))
        listOf(9, 10, 11, 12, 25, 26, 27, 28).forEachIndexed { i, n -> assertEquals(Target(Role.ARM, i), act(Preset.LAUNCH_CONTROL, note, 9, n)) }
        listOf(41, 42, 43, 44, 57, 58, 59, 60).forEachIndexed { i, n -> assertEquals(Target(Role.ARM, i), act(Preset.LAUNCH_CONTROL_XL, note, 9, n)) }
        listOf(73, 74, 75, 76, 89, 90, 91, 92).forEachIndexed { i, n -> assertEquals(Target(Role.MUTE, i), act(Preset.LAUNCH_CONTROL_XL, note, 9, n)) }
        assertEquals(Target(Role.FADER, 7), act(Preset.LAUNCH_CONTROL_XL, cc, 9, 84)); assertNull(act(Preset.LAUNCH_CONTROL_XL, cc, 1, 84))
        assertEquals(Target(Role.FADER, 0), act(Preset.LAUNCH_CONTROL_XL_3, cc, 1, 5)); assertEquals(Target(Role.MUTE, 7), act(Preset.LAUNCH_CONTROL_XL_3, cc, 1, 52)); assertEquals(Target(Role.PAN, 7), act(Preset.LAUNCH_CONTROL_XL_3, cc, 1, 36))
        assertEquals(Target(Role.FADER, 7), act(Preset.LAUNCH_CONTROL_3, cc, 1, 28))
        assertEquals(Target(Role.REC), act(Preset.X_TOUCH, note, 1, 95)); assertEquals(Target(Role.ARM, 2), act(Preset.X_TOUCH_MINI, note, 1, 40)); assertEquals(Act(Target(Role.FADER, 3), How.STEPS_SIGN, -2), Preset.X_TOUCH_MINI.map.act(Midi(cc, 0, 19, 66)))
        for (p in listOf(Preset.X_TOUCH, Preset.X_TOUCH_COMPACT, Preset.GRAPHITE_MF8)) { assertNull(act(p, note, 1, 46)); assertNull(act(p, note, 1, 47)); assertEquals(Target(Role.BACK), act(p, note, 1, 91)) }
    }

    /** The designer's table of controllers is made from this file, so it cannot differ from the app. */
    @Test fun writesTheTable() {
        val maps = listOf(Triple("M-VAVE SMC-Mixer", MidiMap.standard, false)) + Preset.entries.map { Triple(it.title, it.map, it.motors) }
        java.io.File("build/controllers.csv").apply { parentFile.mkdirs() }.writeText("controller,message,channel,number,function,strip,how,motors\n" + maps.joinToString("") { (t, m, motors) ->
            m.uses.entries.joinToString("") { (k, u) -> "$t,${k.kind},${k.channel + 1},${k.number},${u.target.role},${if (u.target.role.each) u.target.strip + 1 else ""},${u.how},$motors\n" } })
    }

    @Test fun apc40() {
        for (p in listOf(Preset.APC40, Preset.APC40_MK2)) {
            for (i in 0..7) { assertEquals(Target(Role.FADER, i), act(p, cc, i + 1, 7)); assertEquals(Target(Role.PAN, i), act(p, cc, 1, 0x30 + i)); assertEquals(Target(Role.ARM, i), act(p, note, i + 1, 0x30)); assertEquals(Target(Role.MUTE, i), act(p, note, i + 1, 0x32)) }
            assertEquals(Target(Role.REC), act(p, note, 1, 0x5D)); assertEquals(12, p.hello.size)
        }
        assertEquals(Target(Role.STOP), act(Preset.APC40, note, 1, 0x5C)); assertEquals(Target(Role.STOP), act(Preset.APC40_MK2, note, 1, 0x51)); assertEquals(0x73, Preset.APC40.hello[3]); assertEquals(0x29, Preset.APC40_MK2.hello[3])
        assertEquals(2, Preset.MIXFACE.port); assertTrue(Preset.entries.all { it.port == 0 || it == Preset.MIXFACE })
    }

    @Test fun motorsOnlyWhereTheyExist() {
        assertTrue(Preset.motors("X-Touch", Preset.X_TOUCH, Preset.X_TOUCH.map)); assertFalse(Preset.motors("SINCO", Preset.X_TOUCH, Preset.X_TOUCH.map), "it would block the SMC-Mixer's faders")
        assertFalse(Preset.motors("X-Touch", Preset.X_TOUCH, MidiMap())); assertEquals(setOf(Preset.X_TOUCH, Preset.X_TOUCH_COMPACT, Preset.ICON_P1, Preset.ICON_V1, Preset.FADERPORT_8, Preset.FADERPORT_16, Preset.FADERPORT, Preset.MIDIPLUS_UP, Preset.D700), Preset.entries.filter { it.motors }.toSet())
    }

    private val sim = SimulatedDriver(); private val s = Session(sim); private var now = 0L; private val out = mutableListOf<List<Int>>()
    private val x = Surface { m -> if (m[0].toInt() and 0xF0 == 0xE0) out += m.map { it.toInt() and 0xFF } }
    private fun run(ms: Long) = repeat((ms / 50).toInt()) { now += 50; s.poll(now); x.poll(s, now) }
    private fun level(i: Int) = s.view.recorder.channels[i].fader!!
    private fun fader(i: Int, p: Int) = x.event(SurfaceEvent.Fader(i, p), s, now)

    @Test fun motorsFollowAndAnswer() {
        x.motors = true; x.plug(true); run(1000)
        for (i in 0..7) assertEquals(listOf(0xE0 + i, 0, valueToPosition(level(i), 121)), out.last { it[0] == 0xE0 + i }); run(2000); assertEquals(8, out.size, "said once")
        out.clear(); s.send(Command.Fader(1, 30)); run(1500); assertEquals(listOf(listOf(0xE0, 0, valueToPosition(30, 121))), out)
        // Moved by the motor itself: not the user.
        x.touch(0, true); x.touch(0, false); fader(0, 0); run(300); assertEquals(30, level(0))
        // By hand: no meeting is needed, nothing fights the finger, and the answer comes when it is let go.
        out.clear(); x.touch(0, true); for (p in 40..100) { fader(0, p); run(50) }; run(2000); assertEquals(positionToValue(100, 121), level(0)); assertTrue(out.isEmpty())
        x.touch(0, false); run(50); assertEquals(listOf(listOf(0xE0, 0, 100)), out); assertTrue(x.ghosts.all { it == null })
    }

    @Test fun motorsWithoutTouch() {
        x.motors = true; x.plug(true); run(2000); out.clear()
        for (p in 50..80) { fader(2, p); run(50) }; assertTrue(out.isEmpty()); run(500); assertEquals(positionToValue(80, 121), level(2)); assertEquals(listOf(listOf(0xE2, 0, 80)), out)
        fader(2, 0); assertEquals(positionToValue(80, 121), level(2)); run(1000); assertEquals(positionToValue(80, 121), level(2), "the motor's own movement")
    }

    @Test fun motorsRestWithoutContact() {
        x.motors = true; x.plug(true); run(2000); val before = level(0); sim.linkUp = false; run(8000); assertTrue(s.view.lost); out.clear()
        x.touch(0, true); fader(0, 5); x.touch(0, false); run(1000); assertTrue(out.isEmpty()); sim.linkUp = true; run(8000); assertEquals(before, level(0)); assertEquals(valueToPosition(before, 121), out.last { it[0] == 0xE0 }[2])
    }

    @Test fun withoutMotorsNothingIsSent() { x.plug(true); run(3000); fader(0, 50); run(1000); assertTrue(out.isEmpty()) }
}
