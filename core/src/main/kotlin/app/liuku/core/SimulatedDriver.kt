package app.liuku.core

import kotlin.math.sin

/** A pretend recorder with faults that can be switched on, so every screen can be tried without hardware. */
class SimulatedDriver : RecorderDriver {
    enum class Signal(val dbm: Int) { STRONG(-55), WEAK(-76), CRITICAL(-88) }

    // Faults
    var signal = Signal.STRONG
    var linkUp = true
    /** The recorder ignores REC, as it does without a card. */
    var ignoreRec = false
    var ignoreStop = false
    /** Answers take a second, as with a poor connection. */
    var slow = false
    var minutesLeft = 754
    var power = Power(82, 118, external = false)

    override val name = "Simulated recorder"
    override val simulated = true
    override val features = Feature.entries.toSet()
    override var connected = false; private set
    override var lastFrameAt: Long? = null; private set
    override var rssi: Int? = null; private set
    override var state = Recorder(); private set
    override var timing: Timing? = null
    override fun askTiming() { if (linkUp) timing?.run { ping(now.toDouble()); pong(now + 16.0) } }

    private var actual = Recorder(
        channels = listOf("Boom", "Lav Anna", "Lav Erik", "Lav Mia", "Plant", "Amb L", "Amb R", "").mapIndexed { i, n ->
            Channel(i + 1, n, listOf(97, 85, 82, 88, 73, 73, 73, 1)[i], listOf(100, 100, 100, 100, 100, 40, 160, 100)[i], 30, armed = i < 5, pfl = false, meter = 0, phantom = i in 4..6)
        },
        outputs = listOf(97, 97, 97), device = Device(rolling = Rolling.STOPPED, elapsedSeconds = 0, scene = "12A", take = 3, circled = false, note = ""),
    )
    private var now = 0L
    private var startedAt = 0L
    private val replies = ArrayDeque<Pair<Long, Command>>()

    override fun send(command: Command) { if (linkUp) replies += now + (if (slow) 1000L else REPLY_MS) to command }

    override fun poll(now: Long) {
        this.now = now
        while (replies.isNotEmpty() && replies.first().first <= now) apply(replies.removeFirst().second)
        val rolling = actual.rolling == Rolling.RECORDING
        val t = now / 1000.0
        actual = actual.copy(
            channels = actual.channels.map { c -> c.copy(meter = if (c.number == 8) 0 else (52 + 38 * sin(t * 2.1 + c.number * 1.7) + 14 * sin(t * 9 + c.number)).toInt().coerceIn(0, 127)) },
            device = actual.device.copy(elapsedSeconds = if (rolling) ((now - startedAt) / 1000).toInt() else actual.elapsedSeconds,
                timecode = timecode(now), minutesLeft = minutesLeft, card = 1, power = power),
        )
        connected = linkUp
        if (linkUp) {
            // The phone only knows what the recorder has sent; without a link the last state just gets old.
            state = actual
            lastFrameAt = now
            timing?.run { rate(Rate.F25); val f = now / 40; val s = f / 25; sample(now + 8.0, ((10 + s / 3600) % 24).toInt(), (s / 60 % 60).toInt(), (s % 60).toInt(), (f % 25).toInt()) }
            rssi = signal.dbm + (4 * sin(t * 3)).toInt()
        } else { rssi = null; replies.clear() }
    }

    private fun channel(n: Int, change: (Channel) -> Channel) {
        actual = actual.copy(channels = actual.channels.map { if (it.number == n) change(it) else it })
    }

    private fun device(change: (Device) -> Device) { actual = actual.device(change) }

    private fun apply(c: Command) {
        val rolling = actual.rolling == Rolling.RECORDING
        when (c) {
            Command.Rec -> if (!ignoreRec && !rolling) {
                startedAt = now
                device { it.copy(rolling = Rolling.RECORDING, elapsedSeconds = 0, take = (actual.take ?: 0) + 1, circled = false, note = "") }
            }
            Command.Stop -> if (!ignoreStop) device { it.copy(rolling = Rolling.STOPPED) }
            Command.Play -> if (!rolling) device { it.copy(rolling = if (actual.rolling == Rolling.PLAYING) Rolling.STOPPED else Rolling.PLAYING) }
            Command.Rewind -> if (!rolling) device { it.copy(take = ((actual.take ?: 1) - 1).coerceAtLeast(1)) }
            Command.Forward -> if (!rolling) device { it.copy(take = (actual.take ?: 0) + 1) }
            is Command.Arm -> if (!rolling) channel(c.channel) { it.copy(armed = it.armed != true) }
            is Command.Pfl -> { // one at a time, as on the recorder
                actual = actual.copy(channels = actual.channels.map { it.copy(pfl = it.number == c.channel && it.pfl != true) })
            }
            is Command.Fader -> channel(c.channel) { it.copy(fader = c.value.coerceIn(0, 121)) }
            is Command.Pan -> channel(c.channel) { it.copy(pan = c.value.coerceIn(0, 200)) }
            is Command.Trim -> channel(c.channel) { it.copy(trim = c.value.coerceIn(0, 65)) }
            is Command.Output -> actual = actual.copy(outputs = actual.outputs.mapIndexed { i, v -> if (i == c.index) c.value.coerceIn(0, 121) else v })
            is Command.Circle -> device { it.copy(circled = c.on) }
            is Command.Name -> if (!rolling) channel(c.channel) { it.copy(name = c.text) }
            is Command.Note -> device { it.copy(note = c.text.take(40)) }
            Command.FalseTake -> if (!rolling) device { it.copy(take = ((actual.take ?: 1) - 1).coerceAtLeast(1), circled = false, note = "", elapsedSeconds = 0) }
        }
    }

    private fun timecode(now: Long): String {
        val frames = now / 40 // 25 frames a second
        val s = frames / 25
        return "%02d:%02d:%02d:%02d".format(java.util.Locale.ROOT, (10 + s / 3600) % 24, s / 60 % 60, s % 60, frames % 25)
    }

    private companion object { const val REPLY_MS = 180L }
}
