package io.github.f8ncontrol.core

/** Connects the SMC-Mixer to the recorder state. Not thread safe: use from one thread. */
class SurfaceMapper(private val host: Host) {
    interface Host {
        val state: RecorderState
        fun set(param: Param, channel: Int, value: Int)
        fun toggleArm(track: Int)
        fun toggleSolo(track: Int)
        fun press(key: Key)
        fun sendMidi(message: ByteArray)
    }

    enum class Bank { TRACKS, OUTPUTS }
    enum class Knobs { PAN, TRIM }

    var bank = Bank.TRACKS; private set
    var knobs = Knobs.PAN; private set
    private val pickup = Pickup()
    /** Values the faders are in step with; a different one means it was changed elsewhere. */
    private val known = arrayOfNulls<Int>(8)
    private val leds = mutableMapOf<Int, Boolean>()

    private fun param() = if (bank == Bank.TRACKS) Param.FADER else Param.OUTPUT
    private fun strips() = if (bank == Bank.TRACKS) 8 else 3

    /** Mixer plugged in or recorder changed: resend everything. */
    fun reset() {
        pickup.releaseAll()
        known.fill(null)
        leds.clear()
        refresh()
    }

    fun selectBank(b: Bank) {
        if (b == bank) return
        bank = b
        pickup.releaseAll()
        known.fill(null)
        refresh()
    }

    fun selectKnobs(k: Knobs) { knobs = k }

    fun onEvent(e: SurfaceEvent) {
        when (e) {
            is SurfaceEvent.Fader -> onFader(e.strip, e.position)
            is SurfaceEvent.Encoder -> {
                val (p, step) = if (knobs == Knobs.PAN) Param.PAN to 2 else Param.TRIM to 1
                host.state.value(p, e.strip)?.let { host.set(p, e.strip, (it + e.steps * step).coerceIn(0, p.max)) }
            }
            is SurfaceEvent.Button -> when (e.note) {
                in Smc.ARM until Smc.ARM + 8 -> host.toggleArm(e.note - Smc.ARM)
                in Smc.SOLO until Smc.SOLO + 8 -> host.toggleSolo(e.note - Smc.SOLO)
                Smc.REC -> host.press(Key.REC)
                Smc.PLAY -> host.press(Key.PLAY)
                Smc.STOP -> host.press(Key.STOP)
                Smc.LEFT -> selectBank(Bank.TRACKS)
                Smc.RIGHT -> selectBank(Bank.OUTPUTS)
                Smc.UP -> selectKnobs(Knobs.TRIM)
                Smc.DOWN -> selectKnobs(Knobs.PAN)
            }
        }
    }

    private fun onFader(strip: Int, position: Int) {
        if (strip >= strips()) return
        val p = param()
        val value = host.state.value(p, strip) ?: return
        val current = valueToPosition(value, p.max)
        val level = pickup.move(strip, position, current)
        if (level != null && level != current) {
            val next = positionToValue(level, p.max)
            known[strip] = next // our own move, so it must not release the fader
            if (next != value) host.set(p, strip, next)
        }
        refresh()
    }

    /** Call after any state change; sends only what differs. */
    fun refresh() {
        val s = host.state
        for (strip in 0 until strips()) {
            val value = s.value(param(), strip) ?: continue
            if (known[strip] != value) {
                known[strip] = value
                pickup.release(strip)
            }
        }
        // SELECT is lit while a fader is out of step with the recorder.
        for (strip in 0 until 8) led(Smc.SELECT + strip, strip < strips() && s.value(param(), strip) != null && !pickup.isCaught(strip))
        s.tracks.forEachIndexed { i, t ->
            led(Smc.ARM + i, t.armed == true)
            led(Smc.SOLO + i, t.solo == true)
        }
        led(Smc.REC, s.transport == Transport.REC || s.transport == Transport.REC_PAUSE)
        led(Smc.PLAY, s.transport == Transport.PLAY || s.transport == Transport.PLAY_PAUSE)
        led(Smc.STOP, s.transport == Transport.STOP)
    }

    private fun led(note: Int, on: Boolean) {
        if (leds.put(note, on) != on) host.sendMidi(Smc.led(note, on))
    }
}
