package app.liuku.core

import io.github.f8ncontrol.core.*

/**
 * The mixer's part in the app: the SMC-Mixer, or another controller through [MidiMap]. Fader 1 is always channel 1, whatever the screen shows, because the
 * user labels the mixer with tape. The faders have no motors: see [Pickup]. Use from one thread.
 */
class Surface(private val midi: (ByteArray) -> Unit) {
    private enum class Kind { FADER, PAN, TRIM }
    private class Own(val value: Int, val at: Long)

    private val pickup = Pickup()
    /** Knobs that stand somewhere, on controllers without endless ones: pan 0..7, trim 8..15. */
    private val knobs = Pickup(16, early = false)
    private val turnedTo = arrayOfNulls<Int>(16)
    /** What the mixer asked for lately. The recorder's answer lags, and must not be taken for a change made elsewhere. */
    private val own = HashMap<Pair<Kind, Int>, Own>()
    /** Level the faders are in step with. */
    private val known = arrayOfNulls<Int>(8)
    private val lights = HashMap<Int, Boolean>()
    private var plugged = false
    private var trim = false

    /** With several recorders REC and STOP go to all of them, and [recording] tells whether any take runs. Null with one recorder. */
    var rec: (() -> Unit)? = null
    var stop: (() -> Unit)? = null
    var recording: Boolean? = null

    /** Faders with motors stand where the recorder is, so there is nothing to meet. Never for the SMC-Mixer: see [Smc]. */
    var motors = false
    private val touched = BooleanArray(8)
    /** This controller tells about touches, so a fader that moves without one was moved by its motor. */
    private var feels = false
    private val movedAt = LongArray(8) { NEVER }
    private val drivenAt = LongArray(8) { NEVER }
    /** Where each motor was sent. */
    private val driven = arrayOfNulls<Int>(8)
    fun touch(i: Int, on: Boolean) { feels = true; touched[i] = on; if (!on) driven[i] = null }

    /** Positions 0..127 of faders that do not agree with the recorder, else null. */
    var ghosts: List<Int?> = List(8) { null }; private set

    /** The faders may be moved while the cable is out, so nothing is assumed about them afterwards. */
    fun plug(on: Boolean) {
        plugged = on; pickup.forgetAll(); knobs.forgetAll(); turnedTo.fill(null); own.clear(); known.fill(null); lights.clear()
        touched.fill(false); feels = false; movedAt.fill(NEVER); drivenAt.fill(NEVER); driven.fill(null)
        ghosts = List(8) { null }
    }

    private fun value(kind: Kind, i: Int, v: View, now: Long): Int? {
        own[kind to i]?.let { if (now - it.at < OWN_MS) return it.value }
        val c = v.recorder.channels.getOrNull(i) ?: return null // the F6 has six
        return when (kind) { Kind.FADER -> c.fader; Kind.PAN -> c.pan; Kind.TRIM -> c.trim }
    }

    fun event(e: SurfaceEvent, s: Session, now: Long) {
        val v = s.view
        when (e) {
            is SurfaceEvent.Fader -> {
                if (motors) {
                    if (if (feels) !touched[e.strip] else now - drivenAt[e.strip] < MOTOR_MS) return
                    movedAt[e.strip] = now; driven[e.strip] = null // it is to be answered when it comes to rest
                    if (!v.lost && e.strip + 1 !in v.muted) value(Kind.FADER, e.strip, v, now)?.let { set(Kind.FADER, e.strip, positionToValue(e.position, 121), it, s, now) }
                    return
                }
                if (e.strip + 1 in v.muted) { pickup.park(e.strip, e.position); return }
                val value = if (v.lost) null else value(Kind.FADER, e.strip, v, now)
                if (value == null) { pickup.park(e.strip, e.position); return }
                val current = valueToPosition(value, 121)
                val level = pickup.move(e.strip, e.position, current)
                if (level == null || level == current) return
                val next = positionToValue(level, 121)
                known[e.strip] = next; own[Kind.FADER to e.strip] = Own(next, now)
                if (next != value) s.send(Command.Fader(e.strip + 1, next))
            }
            is SurfaceEvent.Encoder -> {
                step(if (trim) Kind.TRIM else Kind.PAN, e.strip, e.steps, s, now)
            }
            is SurfaceEvent.Button -> when (e.note) {
                in Smc.ARM until Smc.ARM + 8 -> if (!v.recording && e.note - Smc.ARM < v.recorder.channels.size) s.send(Command.Arm(e.note - Smc.ARM + 1))
                in Smc.SOLO until Smc.SOLO + 8 -> if (e.note - Smc.SOLO < v.recorder.channels.size) s.send(Command.Pfl(e.note - Smc.SOLO + 1))
                in Smc.MUTE until Smc.MUTE + 8 -> {
                    val i = e.note - Smc.MUTE
                    s.mute(i + 1, value(Kind.FADER, i, v, now)); own.remove(Kind.FADER to i)
                }
                Smc.REC -> rec?.invoke() ?: s.rec()
                Smc.STOP -> stop?.invoke() ?: s.stop() // at once: unlike the phone's button, it is hard to press by mistake
                Smc.PLAY -> if (recording != true) s.play(Command.Play)
                Smc.REWIND, Smc.BACK -> if (recording != true) s.play(Command.Rewind)
                Smc.FORWARD, Smc.AHEAD -> if (recording != true) s.play(Command.Forward)
                Smc.UP -> { trim = true; knobs.forgetAll() }
                Smc.DOWN -> { trim = false; knobs.forgetAll() }
            }
        }
    }

    /** The same for a control that has been learned. */
    fun act(a: Act, s: Session, now: Long) {
        val i = a.target.strip
        val kind = when (a.target.role) {
            Role.FADER -> Kind.FADER
            Role.PAN -> if (trim) Kind.TRIM else Kind.PAN
            Role.TRIM -> Kind.TRIM
            else -> return event(SurfaceEvent.Button(a.target.note), s, now)
        }
        if (a.how.steps) step(kind, i, a.amount, s, now)
        else if (kind == Kind.FADER) event(SurfaceEvent.Fader(i, a.amount), s, now)
        else place(kind, i, a.amount, s, now)
    }

    private fun max(kind: Kind, s: Session) = when (kind) { Kind.FADER -> 121; Kind.PAN -> 200; Kind.TRIM -> s.driver.trims.run { last - first } }
    private fun set(kind: Kind, i: Int, next: Int, old: Int, s: Session, now: Long) {
        own[kind to i] = Own(next, now)
        if (next != old) s.send(when (kind) { Kind.FADER -> Command.Fader(i + 1, next); Kind.PAN -> Command.Pan(i + 1, next); Kind.TRIM -> Command.Trim(i + 1, next) })
    }

    private fun step(kind: Kind, i: Int, steps: Int, s: Session, now: Long) {
        val v = s.view
        if (v.lost || kind == Kind.FADER && i + 1 in v.muted) return
        val old = value(kind, i, v, now) ?: return
        val next = (old + if (kind == Kind.PAN) steps * 2 else steps).coerceIn(0, max(kind, s))
        if (kind == Kind.FADER) known[i] = next
        set(kind, i, next, old, s, now)
    }

    /** A knob with an end at each side does nothing until it meets the recorder's value. */
    private fun place(kind: Kind, i: Int, position: Int, s: Session, now: Long) {
        val k = if (kind == Kind.TRIM) i + 8 else i
        val old = if (s.view.lost) null else value(kind, i, s.view, now)
        if (old == null) { knobs.park(k, position); return }
        if (turnedTo[k] != old) knobs.release(k) // changed somewhere else
        val max = max(kind, s)
        val current = if (kind == Kind.PAN) panToPosition(old) else valueToPosition(old, max)
        val level = knobs.move(k, position, current) ?: return
        val next = if (level == current) old else if (kind == Kind.PAN) positionToPan(level) else positionToValue(level, max)
        turnedTo[k] = next
        set(kind, i, next, old, s, now)
    }

    /** Called about 20 times a second. */
    fun poll(s: Session, now: Long) {
        if (!plugged) return
        val v = s.view
        if (motors) { if (!v.lost) for (i in 0 until 8) drive(i, v, now) }
        else if (v.lost) pickup.releaseAll()
        else for (i in 0 until 8) {
            if (own[Kind.FADER to i]?.let { now - it.at < OWN_MS } == true) continue
            val value = v.recorder.channels.getOrNull(i)?.fader ?: continue
            if (known[i] != value) { known[i] = value; pickup.release(i); pickup.meet(i, valueToPosition(value, 121)) } // changed on the recorder or the phone
        }
        ghosts = List(8) { i -> pickup.position(i).takeIf { !motors && !v.lost && !pickup.isCaught(i) } }
        v.recorder.channels.forEachIndexed { i, c ->
            light(Smc.ARM + i, c.armed == true)
            light(Smc.SOLO + i, c.pfl == true)
            light(Smc.MUTE + i, i + 1 in v.muted)
            // Lit: 48 V on. Blinking: the fader is out of step. The lights have one colour each, and can only be on or off.
            // The mixer can blink its knob light by itself, but then blocks the fader.
            val out = ghosts[i] != null && i + 1 !in v.muted
            light(Smc.SELECT + i, if (out) now / BLINK_MS % 2 == 0L else !v.lost && c.phantom == true)
        }
        light(Smc.REC, recording ?: v.recording)
        light(Smc.PLAY, !v.lost && v.recorder.rolling == Rolling.PLAYING)
        light(Smc.STOP, recording?.not() ?: (!v.lost && v.recorder.rolling == Rolling.STOPPED))
    }

    private fun drive(i: Int, v: View, now: Long) {
        if (touched[i] || now - movedAt[i] < MOTOR_MS && !(feels && !touched[i])) return
        val to = valueToPosition(value(Kind.FADER, i, v, now) ?: return, 121)
        if (driven[i] == to) return
        driven[i] = to; drivenAt[i] = now
        midi(byteArrayOf((0xE0 or i).toByte(), 0, to.toByte()))
    }

    private fun light(note: Int, on: Boolean) { if (lights.put(note, on) != on) midi(Smc.led(note, on)) }

    private companion object { const val OWN_MS = 1000L; const val BLINK_MS = 600L; const val MOTOR_MS = 400L; const val NEVER = -1_000_000L }
}

/** 64 is the middle of a knob, and has to give the exact middle of the recorder's pan. */
internal fun positionToPan(p: Int) = if (p <= 64) p * 100 / 64 else 100 + (p - 64) * 100 / 63
internal fun panToPosition(v: Int) = if (v <= 100) (v * 64 + 99) / 100 else 64 + ((v - 100) * 63 + 99) / 100
