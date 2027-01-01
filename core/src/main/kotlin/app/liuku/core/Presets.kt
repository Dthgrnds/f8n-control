package app.liuku.core

import io.github.f8ncontrol.core.Midi
import io.github.f8ncontrol.core.Smc
import io.github.f8ncontrol.core.isSmcMixer

/**
 * Ready-made layouts for controllers with factory settings. The numbers are facts from the makers' guides and from public maps, see docs/CONTROLLERS.md.
 * [motors]: the faders follow the recorder, and have to be answered, or they fall back when let go.
 * Motors also need the touch notes 104..111, which all of Mackie Control has.
 * [on] and [off] are the values that light a button and put it out. With [lights] false none are sent.
 */
enum class Preset(val title: String, val map: MidiMap, val motors: Boolean = false, val lights: Boolean = true, val on: Int = 127, val off: Int = 0,
    /** Which of the controller's USB ports it speaks on, counted from 0. */
    val port: Int = 0,
    /** Sent once when it is plugged in. */
    val hello: List<Int> = emptyList()) {
    MIDIMIX("Akai MIDImix", layout {
        val cc = listOf(16, 20, 24, 28, 46, 50, 54, 58)
        for (i in 0..7) {
            turn(0, cc[i], Role.TRIM, i); turn(0, cc[i] + 2, Role.PAN, i); turn(0, cc[i] + 3, Role.FADER, i)
            note(0, 3 * i + 1, Role.MUTE, i); note(0, 3 * i + 2, Role.PFL, i); note(0, 3 * i + 3, Role.ARM, i)
        }
    }),
    NANOKONTROL("Korg nanoKONTROL", layout {
        listOf(2, 3, 4, 5, 6, 8, 9, 12).forEachIndexed { i, n -> turn(0, n, Role.FADER, i) }
        for (i in 0..7) { turn(0, 14 + i, Role.PAN, i); cc(0, 23 + i, Role.PFL, i); cc(0, 33 + i, Role.ARM, i) }
        cc(0, 44, Role.REC); cc(0, 45, Role.PLAY); cc(0, 46, Role.STOP); cc(0, 47, Role.BACK); cc(0, 48, Role.AHEAD)
    }),
    NANOKONTROL2("Korg nanoKONTROL2", layout {
        for (i in 0..7) { turn(0, i, Role.FADER, i); turn(0, 16 + i, Role.PAN, i); cc(0, 32 + i, Role.PFL, i); cc(0, 48 + i, Role.MUTE, i); cc(0, 64 + i, Role.ARM, i) }
        cc(0, 41, Role.PLAY); cc(0, 42, Role.STOP); cc(0, 43, Role.BACK); cc(0, 44, Role.AHEAD); cc(0, 45, Role.REC)
    }),
    GRAPHITE_MF8("Samson Graphite MF8", mackie),
    LAUNCH_CONTROL("Novation Launch Control", layout {
        for (i in 0..7) { turn(8, 21 + i, Role.PAN, i); turn(8, 41 + i, Role.FADER, i); note(8, (if (i < 4) 9 else 21) + i, Role.ARM, i) }
    }, on = 15, off = 12),
    LAUNCH_CONTROL_XL("Novation Launch Control XL", layout {
        for (i in 0..7) {
            turn(8, 13 + i, Role.TRIM, i); turn(8, 49 + i, Role.PAN, i); turn(8, 77 + i, Role.FADER, i)
            note(8, (if (i < 4) 41 else 53) + i, Role.ARM, i); note(8, (if (i < 4) 73 else 85) + i, Role.MUTE, i)
        }
    }, on = 15, off = 12),
    LAUNCH_CONTROL_3("Novation Launch Control 3", layout {
        for (i in 0..7) { turn(0, 13 + i, Role.PAN, i); turn(0, 21 + i, Role.FADER, i); cc(0, 37 + i, Role.ARM, i) }
    }, lights = false),
    LAUNCH_CONTROL_XL_3("Novation Launch Control XL 3", layout {
        for (i in 0..7) { turn(0, 5 + i, Role.FADER, i); turn(0, 13 + i, Role.TRIM, i); turn(0, 29 + i, Role.PAN, i); cc(0, 37 + i, Role.ARM, i); cc(0, 45 + i, Role.MUTE, i) }
    }, lights = false),
    X_TOUCH("Behringer X-Touch", mackie, motors = true),
    X_TOUCH_COMPACT("Behringer X-Touch Compact", mackie, motors = true),
    X_TOUCH_MINI("Behringer X-Touch Mini", layout {
        // One fader only, so the knobs set the levels.
        listOf(89, 90, 40, 41, 42, 43, 44, 45).forEachIndexed { i, n -> note(0, n, Role.ARM, i) }
        for (i in 0..7) { put(Midi.Kind.CC, 0, 16 + i, Role.FADER, i, How.STEPS_SIGN); note(0, 32 + i, Role.PFL, i) }
        note(0, Smc.REWIND, Role.BACK); note(0, Smc.FORWARD, Role.AHEAD); note(0, Smc.STOP, Role.STOP); note(0, Smc.PLAY, Role.PLAY); note(0, Smc.REC, Role.REC)
    }),
    APC40("Akai APC40", apc { note(0, 92, Role.STOP) }, hello = apcHello(0x73)),
    /** It has no STOP, so "Stop all clips" is used. */
    APC40_MK2("Akai APC40 mkII", apc { note(0, 81, Role.STOP) }, hello = apcHello(0x29)),
    ICON_P1("Icon P1-M", mackie, motors = true),
    ICON_V1("Icon V1-M and V1-X", mackie, motors = true),
    FADERPORT_8("PreSonus FaderPort 8", mackie, motors = true),
    FADERPORT_16("PreSonus FaderPort 16", mackie, motors = true),
    FADERPORT("PreSonus FaderPort (2018)", mackie, motors = true),
    MIDIPLUS_UP("midiplus UP", mackie, motors = true),
    D700("Asparion D700 FT", mackie, motors = true),
    MIXFACE("Studiologic SL Mixface", mackie, port = 2);

    companion object {
        /** Which controller this is, by the name it gives over USB. Null when that is not certain. */
        fun of(name: String): Preset? {
            val n = name.lowercase().filter { it.isLetterOrDigit() }
            return when {
                isSmcMixer(name) -> null
                "midimix" in n -> MIDIMIX
                "nanokontrolstudio" in n -> null
                "nanokontrol2" in n -> NANOKONTROL2
                "nanokontrol" in n -> NANOKONTROL
                "mf8" in n -> GRAPHITE_MF8
                // The older ones end with a device number, so "Launch Control XL 3" is an old one with number 3.
                "lcxl3" in n -> LAUNCH_CONTROL_XL_3
                "lc3" in n -> LAUNCH_CONTROL_3
                "launchcontrolxl" in n -> LAUNCH_CONTROL_XL
                "launchcontrol" in n -> LAUNCH_CONTROL
                "apc40mkii" in n || "apc40mk2" in n || "apc40ii" in n -> APC40_MK2
                "apc40" in n -> APC40
                "P1-M" in name || "P1-X" in name -> ICON_P1
                "V1-M" in name || "V1-X" in name -> ICON_V1
                "presonusfp16" in n || "faderport16" in n -> FADERPORT_16
                "presonusfp8" in n || "faderport8" in n -> FADERPORT_8
                "presonusfp2" in n -> FADERPORT
                n == "up" || n == "midiplusup" -> MIDIPLUS_UP
                "D 700" in name || "asparion" in n -> D700
                "slmix" in n -> MIXFACE
                "xtouchone" in n -> null
                "xtouchmini" in n -> X_TOUCH_MINI
                "xtouchcompact" in n -> X_TOUCH_COMPACT
                "xtouch" in n -> X_TOUCH
                else -> null
            }
        }
        /** Motors are moved with Pitch Bend, which blocks the SMC-Mixer's faders, so never there. */
        fun motors(name: String, preset: Preset?, map: MidiMap?) = preset?.motors == true && map != null && !isSmcMixer(name) &&
            (0..7).all { map.uses[Knob(Midi.Kind.BEND, it, 0)]?.target == Target(Role.FADER, it) }
    }
}

/** Mackie Control on a full-size controller, where two of the SMC-Mixer's buttons mean "eight channels to the side" instead. */
private val mackie get() = MidiMap(MidiMap.standard.uses - Knob(Midi.Kind.NOTE, 0, Smc.BACK) - Knob(Midi.Kind.NOTE, 0, Smc.AHEAD))

/** Each channel strip on the APC40 has a MIDI channel of its own. */
private fun apc(stop: Layout.() -> Unit) = layout {
    for (i in 0..7) {
        turn(i, 7, Role.FADER, i); turn(0, 48 + i, Role.PAN, i)
        note(i, 48, Role.ARM, i); note(i, 49, Role.PFL, i); note(i, 50, Role.MUTE, i); note(i, 51, Role.OPEN, i)
    }
    note(0, 91, Role.PLAY); note(0, 93, Role.REC); stop()
}
/** Asks for the mode where the app decides what is lit. In its own mode, every other press would be missed. */
private fun apcHello(model: Int) = listOf(0xF0, 0x47, 0x7F, model, 0x60, 0, 4, 0x41, 1, 0, 0, 0xF7)

private class Layout {
    val uses = LinkedHashMap<Knob, Use>()
    fun put(kind: Midi.Kind, channel: Int, number: Int, role: Role, strip: Int, how: How) { check(uses.put(Knob(kind, channel, number), Use(Target(role, strip), how)) == null) { "$role $strip: used twice" } }
    fun turn(channel: Int, number: Int, role: Role, strip: Int) = put(Midi.Kind.CC, channel, number, role, strip, How.POSITION)
    fun cc(channel: Int, number: Int, role: Role, strip: Int = 0) = put(Midi.Kind.CC, channel, number, role, strip, How.PRESS)
    fun note(channel: Int, number: Int, role: Role, strip: Int = 0) = put(Midi.Kind.NOTE, channel, number, role, strip, How.PRESS)
}
private fun layout(fill: Layout.() -> Unit) = MidiMap(Layout().apply(fill).uses)
