package app.liuku.core

import io.github.f8ncontrol.core.*

/**
 * The SMC-Mixer's part in the app. Fader 1 is always channel 1, whatever the screen shows, because the
 * user labels the mixer with tape. The faders have no motors: see [Pickup]. Use from one thread.
 */
class Surface(private val midi: (ByteArray) -> Unit) {
    private enum class Kind { FADER, PAN, TRIM }
    private class Own(val value: Int, val at: Long)

    private val pickup = Pickup()
    /** What the mixer asked for lately. The recorder's answer lags, and must not be taken for a change made elsewhere. */
    private val own = HashMap<Pair<Kind, Int>, Own>()
    /** Level the faders are in step with. */
    private val known = arrayOfNulls<Int>(8)
    private val lights = HashMap<Int, Boolean>()
    private var plugged = false
    private var trim = false

    /** Positions 0..127 of faders that do not agree with the recorder, else null. */
    var ghosts: List<Int?> = List(8) { null }; private set

    /** The faders may be moved while the cable is out, so nothing is assumed about them afterwards. */
    fun plug(on: Boolean) {
        plugged = on; pickup.forgetAll(); own.clear(); known.fill(null); lights.clear()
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
                if (v.lost) return
                val kind = if (trim) Kind.TRIM else Kind.PAN
                val old = value(kind, e.strip, v, now) ?: return
                val next = if (trim) (old + e.steps).coerceIn(0, s.driver.trims.run { last - first }) else (old + e.steps * 2).coerceIn(0, 200)
                own[kind to e.strip] = Own(next, now)
                if (next != old) s.send(if (trim) Command.Trim(e.strip + 1, next) else Command.Pan(e.strip + 1, next))
            }
            is SurfaceEvent.Button -> when (e.note) {
                in Smc.ARM until Smc.ARM + 8 -> if (!v.recording && e.note - Smc.ARM < v.recorder.channels.size) s.send(Command.Arm(e.note - Smc.ARM + 1))
                in Smc.SOLO until Smc.SOLO + 8 -> if (e.note - Smc.SOLO < v.recorder.channels.size) s.send(Command.Pfl(e.note - Smc.SOLO + 1))
                in Smc.MUTE until Smc.MUTE + 8 -> {
                    val i = e.note - Smc.MUTE
                    s.mute(i + 1, value(Kind.FADER, i, v, now)); own.remove(Kind.FADER to i)
                }
                Smc.REC -> s.rec()
                Smc.STOP -> s.stop() // at once: unlike the phone's button, it is hard to press by mistake
                Smc.PLAY -> s.play(Command.Play)
                Smc.REWIND, Smc.BACK -> s.play(Command.Rewind)
                Smc.FORWARD, Smc.AHEAD -> s.play(Command.Forward)
                Smc.UP -> trim = true
                Smc.DOWN -> trim = false
            }
        }
    }

    /** Called about 20 times a second. */
    fun poll(s: Session, now: Long) {
        if (!plugged) return
        val v = s.view
        if (v.lost) pickup.releaseAll()
        else for (i in 0 until 8) {
            if (own[Kind.FADER to i]?.let { now - it.at < OWN_MS } == true) continue
            val value = v.recorder.channels.getOrNull(i)?.fader ?: continue
            if (known[i] != value) { known[i] = value; pickup.release(i); pickup.meet(i, valueToPosition(value, 121)) } // changed on the recorder or the phone
        }
        ghosts = List(8) { i -> pickup.position(i).takeIf { !v.lost && !pickup.isCaught(i) } }
        v.recorder.channels.forEachIndexed { i, c ->
            light(Smc.ARM + i, c.armed == true)
            light(Smc.SOLO + i, c.pfl == true)
            light(Smc.MUTE + i, i + 1 in v.muted)
            // Lit: 48 V on. Blinking: the fader is out of step. The lights have one colour each, and can only be on or off.
            // The mixer can blink its knob light by itself, but then blocks the fader.
            val out = ghosts[i] != null && i + 1 !in v.muted
            light(Smc.SELECT + i, if (out) now / BLINK_MS % 2 == 0L else !v.lost && c.phantom == true)
        }
        light(Smc.REC, v.recording)
        light(Smc.PLAY, !v.lost && v.recorder.rolling == Rolling.PLAYING)
        light(Smc.STOP, !v.lost && v.recorder.rolling == Rolling.STOPPED)
    }

    private fun light(note: Int, on: Boolean) { if (lights.put(note, on) != on) midi(Smc.led(note, on)) }

    private companion object { const val OWN_MS = 1000L; const val BLINK_MS = 600L }
}
