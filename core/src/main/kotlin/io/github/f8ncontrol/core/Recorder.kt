package io.github.f8ncontrol.core

/** What the connected link can do. Solo and transport stay off until their key codes are known. */
data class Capabilities(val arm: Boolean = false, val solo: Boolean = false, val transport: Boolean = false)

/** Stand-in recorder for trying the app and the mixer without hardware. */
class Simulator {
    private var tick = 0
    var state = RecorderState(
        tracks = List(8) { i ->
            Track(listOf("Boom", "Lav A", "Lav B", "Lav C", "Plant", "Amb L", "Amb R", "Spare")[i],
                fader = 80, pan = ZoomProtocol.PAN_CENTRE, trim = 30, armed = i < 5, solo = false)
        },
        outputs = listOf(97, 97, 97), product = "Simulated F8n Pro", transport = Transport.STOP,
        decivolts = 118, onDc = true, timecode = "10:00:00:00", cards = listOf(1, 1), counter = "00:00:00", remaining = listOf("12:34:56", "10:21:19"), take = "T001",
    )
        private set

    fun set(param: Param, channel: Int, value: Int) { state = state.with(param, channel, value.coerceIn(0, param.max)) }
    fun toggleArm(t: Int) { state = state.track(t) { it.copy(armed = it.armed != true) } }
    fun toggleSolo(t: Int) { state = state.track(t) { it.copy(solo = it.solo != true) } }

    fun press(key: Key) {
        if (key == Key.STOP || state.transport == Transport.STOP) tick = 0
        state = state.copy(transport = when (key) {
            Key.REC -> Transport.REC; Key.PLAY -> Transport.PLAY; Key.STOP -> Transport.STOP
        })
    }

    /** Call ten times a second. */
    fun step() {
        tick++
        val s = tick / 10
        state = state.copy(
            tracks = state.tracks.mapIndexed { i, t ->
                val wave = (kotlin.math.sin(tick * 0.21 + i * 1.7) + 1) / 2
                t.copy(meter = if (t.armed == true) (wave * 60 + 30 + (t.trim ?: 0) / 2).toInt().coerceIn(0, 127) else 0)
            },
            counter = if (state.transport == Transport.STOP) "00:00:00"
                else "%02d:%02d:%02d".format(java.util.Locale.ROOT, s / 3600, s / 60 % 60, s % 60),
        )
    }
}
