package app.liuku.core

import io.github.f8ncontrol.core.Midi
import io.github.f8ncontrol.core.Smc
import kotlin.math.abs

/** What a control on a MIDI controller can do. [note] is the SMC-Mixer's button for the same thing, whose light it shares. */
enum class Role(val note: Int, val each: Boolean = true, val turns: Boolean = false) {
    FADER(-1, turns = true), PAN(-1, turns = true), TRIM(-1, turns = true),
    ARM(Smc.ARM), PFL(Smc.SOLO), MUTE(Smc.MUTE), OPEN(Smc.SELECT),
    REC(Smc.REC, false), STOP(Smc.STOP, false), PLAY(Smc.PLAY, false), BACK(Smc.BACK, false), AHEAD(Smc.AHEAD, false),
    /** Lets the pan knobs set trim, and pan again. */
    KNOBS_TRIM(Smc.UP, false), KNOBS_PAN(Smc.DOWN, false)
}

/** [strip] is 0..7, or 0 for what is not one per channel. */
data class Target(val role: Role, val strip: Int = 0) { val note get() = role.note + strip }

/** Which control on the controller. */
data class Knob(val kind: Midi.Kind, val channel: Int, val number: Int) { constructor(m: Midi) : this(m.kind, m.channel, m.number) }

enum class How {
    /** The control tells where it stands. */
    POSITION,
    /** Endless knobs tell how far they were turned, in one of three ways. STEPS takes both 127 and 65 as one step back. */
    STEPS, STEPS_SIGN, STEPS_64,
    /** A button that tells when it is pressed and when it is let go. */
    PRESS,
    /** A button that sends one message for each press. */
    EACH;
    val steps get() = this == STEPS || this == STEPS_SIGN || this == STEPS_64
}

data class Use(val target: Target, val how: How)

/** One thing the controller asks for. [amount] is a position 0..127 or a number of steps, and nothing for a button. */
data class Act(val target: Target, val how: How, val amount: Int)

data class MidiMap(val uses: Map<Knob, Use> = emptyMap()) {
    /** A control does one thing, and a thing has one control. */
    fun with(s: Knob, u: Use) = MidiMap(uses.filterValues { it.target != u.target } + (s to u))
    fun without(t: Target) = MidiMap(uses.filterValues { it.target != t })
    fun has(t: Target) = uses.values.any { it.target == t }

    fun act(m: Midi): Act? {
        val u = uses[Knob(m)] ?: return null
        val v = m.value
        val amount = when (u.how) {
            How.POSITION -> v
            How.STEPS_SIGN -> if (v and 0x40 != 0) -(v and 0x3F) else v
            How.STEPS -> if (v >= 96) v - 128 else if (v > 64) 64 - v else if (v < 64) v else 0
            // Outside this range it is not that kind of knob, and guessing could make a large jump.
            How.STEPS_64 -> if (v in 32..96) v - 64 else 0
            How.PRESS -> if (v == 0) return null else 0
            How.EACH -> 0
        }
        if (u.how.steps && amount == 0) return null
        return Act(u.target, u.how, if (u.how == How.STEPS || u.how == How.STEPS_64) amount.coerceIn(-16, 16) else amount)
    }

    /** The messages that turn a button's light on or off, sent the way the button itself sends. */
    fun light(note: Int, on: Boolean): List<ByteArray> = uses.filter { (s, u) -> !u.target.role.turns && u.target.note == note && s.kind != Midi.Kind.PROGRAM }
        .map { (s, _) -> byteArrayOf(((if (s.kind == Midi.Kind.NOTE) 0x90 else 0xB0) or s.channel).toByte(), s.number.toByte(), if (on) 127 else 0) }

    fun save() = uses.entries.joinToString("\n") { (s, u) -> "${s.kind} ${s.channel} ${s.number} ${u.target.role} ${u.target.strip} ${u.how}" }

    companion object {
        /** Lines that cannot be read are left out. */
        fun of(text: String) = MidiMap(text.lines().mapNotNull { line ->
            val p = line.split(' '); if (p.size != 6) return@mapNotNull null
            runCatching {
                val s = Knob(Midi.Kind.valueOf(p[0]), p[1].toInt(), p[2].toInt()); val t = Target(Role.valueOf(p[3]), p[4].toInt()); val h = How.valueOf(p[5])
                require(s.channel in 0..15 && s.number in 0..127 && t.strip in 0..(if (t.role.each) 7 else 0))
                require(t.role.turns == (h == How.POSITION || h.steps))
                s to Use(t, h)
            }.getOrNull()
        }.toMap())

        /** Mackie Control, as the SMC-Mixer sends it. */
        val standard = MidiMap(buildMap {
            fun button(n: Int, t: Target) = put(Knob(Midi.Kind.NOTE, 0, n), Use(t, How.PRESS))
            for (i in 0..7) {
                put(Knob(Midi.Kind.BEND, i, 0), Use(Target(Role.FADER, i), How.POSITION))
                put(Knob(Midi.Kind.CC, 0, 16 + i), Use(Target(Role.PAN, i), How.STEPS_SIGN))
            }
            Role.entries.filter { !it.turns }.forEach { r -> for (i in 0..(if (r.each) 7 else 0)) button(r.note + i, Target(r, i)) }
            button(Smc.REWIND, Target(Role.BACK)); button(Smc.FORWARD, Target(Role.AHEAD))
        })
    }
}

/**
 * Finds out which control the user means, and how it speaks. One channel after another is asked for,
 * so eight faders take one tap. Nothing here reaches the recorder.
 */
class Learner(var map: MidiMap) {
    enum class Say { NOTHING, LEARNED, NOT_A_BUTTON }

    /** What is being asked for now. */
    var wanted: Target? = null; private set
    var say = Say.NOTHING; private set
    /** What was learned last, and what that control did before. */
    var learned: Target? = null; private set
    var before: Target? = null; private set
    /** The newest message, so the user sees that something arrives. */
    var heard: Midi? = null; private set

    private val values = HashMap<Knob, MutableList<Int>>()
    /** Already learned in this row. A fader still moving must not be taken for the next one. */
    private val done = HashSet<Knob>()
    private val notButtons = HashSet<Knob>()
    private var pressed: Midi? = null
    private var pressedAt = 0L

    fun ask(t: Target?) { wanted = t; say = Say.NOTHING; done.clear(); next() }
    private fun next() { values.clear(); notButtons.clear(); pressed = null }

    /** True when the map has changed. */
    fun feed(m: Midi, now: Long): Boolean {
        heard = m
        val t = wanted ?: return false
        val s = Knob(m)
        // Numbers that belong to longer messages, or that have a fixed meaning.
        if (s in done || m.kind == Midi.Kind.CC && (m.number in 98..101 || m.number >= 120)) return false
        return if (t.role.turns) turned(s, m, t) else button(s, m, t, now)
    }

    /** A button that never tells it was let go is found by waiting. */
    fun poll(now: Long): Boolean {
        val m = pressed ?: return false; val t = wanted ?: return false
        if (now - pressedAt < WAIT_MS) return false
        // A knob touched by chance rarely stops at the very end.
        if (m.kind == Midi.Kind.CC && m.value != 127 && m.value != 0) { pressed = null; return false }
        return learn(Knob(m), t, How.EACH)
    }

    private fun turned(s: Knob, m: Midi, t: Target): Boolean {
        if (m.kind != Midi.Kind.CC && m.kind != Midi.Kind.BEND) return false // for example a fader that feels the finger
        val list = values.getOrPut(s) { mutableListOf() }
        if (list.isNotEmpty() && abs(list.last() - m.value) > 48) list.clear()
        list += m.value
        // The fine half of a fader that sends two numbers.
        if (s.kind == Midi.Kind.CC && s.number in 32..63 && Knob(s.kind, s.channel, s.number - 32).let { it in values || it in done }) return false
        val different = list.distinct().size
        val same = list.zipWithNext().count { it.first == it.second }
        if (s.kind == Midi.Kind.CC && same >= 4 && different * 3 <= same + 2) {
            val v = list.last()
            return if (v in 1..16 || v >= 112) learn(s, t, How.STEPS) else if (v in 48..80) learn(s, t, How.STEPS_64) else false
        }
        return different >= 5 && list.max() - list.min() >= 24 && learn(s, t, How.POSITION)
    }

    private fun button(s: Knob, m: Midi, t: Target, now: Long): Boolean {
        if (m.kind == Midi.Kind.BEND) { say = Say.NOT_A_BUTTON; return false }
        if (m.kind == Midi.Kind.PROGRAM) return learn(s, t, How.EACH)
        if (s in notButtons) return false
        if (m.kind == Midi.Kind.CC && m.value != 0) {
            val list = values.getOrPut(s) { mutableListOf() }; list += m.value
            if (list.distinct().size > 1) { notButtons += s; say = Say.NOT_A_BUTTON; if (pressed?.let(::Knob) == s) pressed = null; return false }
        }
        val p = pressed
        if (m.value == 0 && p != null && Knob(p) == s && p.value != 0) return learn(s, t, How.PRESS)
        if (p == null || Knob(p) == s) { if (p == null || p.value == 0) pressedAt = now; pressed = m }
        return false
    }

    private fun learn(s: Knob, t: Target, how: How): Boolean {
        before = map.uses[s]?.target?.takeIf { it != t }
        map = map.with(s, Use(t, how)); done += s; learned = t; say = Say.LEARNED
        wanted = if (t.role.each && t.strip < 7) t.copy(strip = t.strip + 1) else null
        next(); return true
    }

    private companion object { const val WAIT_MS = 1500L }
}
