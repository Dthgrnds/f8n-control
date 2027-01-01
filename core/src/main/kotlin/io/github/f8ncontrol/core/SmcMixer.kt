package io.github.f8ncontrol.core

/** Input from an M-Vave SMC-Mixer in DAW (Mackie Control) mode. */
sealed interface SurfaceEvent {
    data class Fader(val strip: Int, val position: Int) : SurfaceEvent
    data class Encoder(val strip: Int, val steps: Int) : SurfaceEvent
    data class Button(val note: Int) : SurfaceEvent
}

/**
 * Never send Pitch Bend to the mixer: its firmware then blocks that fader, in both directions, until
 * it meets the value. [Pickup] has to let a fader turn down at once.
 */
object Smc {
    const val ARM = 0; const val SOLO = 8; const val MUTE = 16; const val SELECT = 24
    const val REWIND = 91; const val FORWARD = 92; const val STOP = 93; const val PLAY = 94; const val REC = 95
    const val UP = 96; const val DOWN = 97; const val LEFT = 98; const val RIGHT = 99
    /** The << and >> buttons beside the arrows. */
    const val BACK = 46; const val AHEAD = 47

    fun led(note: Int, on: Boolean) = byteArrayOf(0x90.toByte(), note.toByte(), if (on) 127 else 0)
}

/** One message from a control. [number] is the note, controller or program; for BEND it is 0. [value] is 0 for a note let go. */
data class Midi(val kind: Kind, val channel: Int, val number: Int, val value: Int) { enum class Kind { NOTE, CC, BEND, PROGRAM } }

/** Streaming MIDI parser: handles running status, split messages and SysEx. */
class MidiParser {
    private var status = 0
    private var first = -1
    private var sysex = false

    fun feed(data: ByteArray, offset: Int = 0, count: Int = data.size): List<Midi> {
        val out = mutableListOf<Midi>()
        for (i in offset until offset + count) {
            val b = data[i].toInt() and 0xFF
            when {
                b >= 0xF8 -> Unit
                b == 0xF0 -> { sysex = true; status = 0 }
                b >= 0xF0 -> { sysex = false; status = 0 }
                b >= 0x80 -> { sysex = false; status = b; first = -1 }
                sysex || status == 0 -> Unit
                status and 0xF0 == 0xC0 -> out += Midi(Midi.Kind.PROGRAM, status and 0x0F, b, 127)
                status and 0xF0 == 0xD0 -> Unit
                first < 0 -> first = b
                else -> { decode(status, first, b)?.let(out::add); first = -1 }
            }
        }
        return out
    }

    private fun decode(status: Int, a: Int, b: Int): Midi? {
        val channel = status and 0x0F
        return when (status and 0xF0) {
            0xE0 -> Midi(Midi.Kind.BEND, channel, 0, b)
            0xB0 -> Midi(Midi.Kind.CC, channel, a, b)
            0x90 -> Midi(Midi.Kind.NOTE, channel, a, b)
            0x80 -> Midi(Midi.Kind.NOTE, channel, a, 0)
            else -> null
        }
    }
}

/** What a message means in Mackie Control. */
fun smcEvent(m: Midi): SurfaceEvent? = when (m.kind) {
    Midi.Kind.BEND -> if (m.channel < 8) SurfaceEvent.Fader(m.channel, m.value) else null
    Midi.Kind.CC -> if (m.number in 16..23 && m.value and 0x3F != 0)
        SurfaceEvent.Encoder(m.number - 16, if (m.value and 0x40 != 0) -(m.value and 0x3F) else m.value and 0x3F) else null
    Midi.Kind.NOTE -> if (m.value != 0) SurfaceEvent.Button(m.number) else null
    Midi.Kind.PROGRAM -> null
}

class SmcParser {
    private val parser = MidiParser()
    fun feed(data: ByteArray, offset: Int = 0, count: Int = data.size): List<SurfaceEvent> = parser.feed(data, offset, count).mapNotNull(::smcEvent)
}

/**
 * Soft takeover for faders without motors, in fader positions 0..127. Until a fader meets the
 * recorder's level, moving it up does nothing and moving it down lowers the level in proportion,
 * reaching zero together with the fader. The level therefore never jumps up.
 * With [early] false nothing happens in either direction until they meet, as for pan and trim.
 */
class Pickup(strips: Int = 8, private val tolerance: Int = 3, private val early: Boolean = true) {
    private val caught = BooleanArray(strips)
    private val last = IntArray(strips) { -1 }
    /** Keeps the fraction, so slow moves are not lost to rounding. */
    private val level = DoubleArray(strips) { -1.0 }

    fun release(strip: Int) { caught[strip] = false }
    /** Bank or connection changed: forget what the faders controlled, keep where they are. */
    fun releaseAll() = caught.fill(false)
    fun isCaught(strip: Int) = caught[strip]
    /** Where the fader stands, if known. */
    fun position(strip: Int) = last[strip].takeIf { it >= 0 }
    /** Takes over a fader that already stands at the level. */
    fun meet(strip: Int, current: Int) { if (last[strip] >= 0 && kotlin.math.abs(last[strip] - current) <= tolerance) caught[strip] = true }
    /** Notes where the fader stands while there is no level to compare with. */
    fun park(strip: Int, position: Int) { last[strip] = position; caught[strip] = false; level[strip] = -1.0 }
    /** The faders may have been moved unseen. */
    fun forgetAll() { caught.fill(false); last.fill(-1); level.fill(-1.0) }

    /** Returns the new level, or null to leave it alone. [current] is the recorder's level. */
    fun move(strip: Int, position: Int, current: Int): Int? {
        val previous = last[strip]
        last[strip] = position
        if (!caught[strip]) {
            val down = previous > position
            val crossed = previous >= 0 && current in minOf(previous, position)..maxOf(previous, position)
            val near = kotlin.math.abs(position - current) <= tolerance && !(early && down && position > current)
            caught[strip] = early && position == 0 || crossed || near
            if (!caught[strip]) {
                if (!down || !early) { level[strip] = -1.0; return null }
                val from = level[strip].takeIf { Math.round(it).toInt() == current } ?: current.toDouble()
                level[strip] = from * position / previous
                return Math.round(level[strip]).toInt()
            }
        }
        level[strip] = -1.0
        return position
    }
}

fun positionToValue(position: Int, max: Int) = (position * max + 63) / 127
fun valueToPosition(value: Int, max: Int) = (value * 127 + max / 2) / max

/** Over USB the SMC-Mixer calls itself "SINCO" (seen on Android 16, USB ID 4353:4B4D). */
fun isSmcMixer(name: String) = listOf("SINCO", "SMC").any { name.contains(it, ignoreCase = true) }

/** Order in which to try external MIDI devices, as indices into [names]: known mixer names first. */
fun mixerCandidates(names: List<String>, known: (String) -> Boolean = { false }): List<Int> =
    names.indices.sortedByDescending { if (isSmcMixer(names[it])) 2 else if (known(names[it])) 1 else 0 }
