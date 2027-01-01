package app.liuku.core

import kotlin.math.sin

/**
 * A pretend F2-BT: one channel, and nothing that can be set. It follows what is known of Zoom's own app (REC, STOP, level, battery,
 * elapsed and remaining time). How a real one answers is not known yet, so each doubt is a switch here.
 *
 * It lives its own life: a lost connection, or a closed app, never changes [rolling].
 */
class SimulatedF2(override val name: String = "Simulated F2-BT", private val seed: Int = 0) : RecorderDriver {
    // Faults
    var linkUp = true
    /** REC does nothing and says nothing, as without a card. */
    var refuseRec = false
    var refuseStop = false
    /** REC while recording stops it. Unknown for the real one. */
    var toggle = false
    /** At 0 it switches itself off. */
    var percent = 90
    /** At 0 the recording ends, and no new one can begin. */
    var minutesLeft = 600

    /** What it really does, also when nobody can hear it. Only for tests and the fault panel. */
    var rolling = Rolling.STOPPED; private set
    /** How many recordings have begun, so that a doubled REC shows. */
    var takes = 0; private set

    override val simulated = true
    override val features = emptySet<Feature>()
    override var connected = false; private set
    override var lastFrameAt: Long? = null; private set
    override var rssi: Int? = null; private set
    override var state = Recorder(channels = listOf(Channel(1)), outputs = emptyList()); private set
    /** It is not assumed to have a timecode while remote controlled. */
    override var timing: Timing? = null
    override fun askTiming() = Unit

    private var now = 0L
    private var startedAt = 0L
    private var seconds = 0
    private var greetedAt: Long? = null
    private val inbox = ArrayDeque<Pair<Long, Command>>()

    override fun send(command: Command) { if (connected) inbox += now + REPLY_MS to command }

    /** The buttons on the recorder itself. */
    fun pressRec() {
        if (rolling == Rolling.RECORDING) { if (toggle) pressStop() }
        else if (!refuseRec && percent > 0 && minutesLeft > 0) { rolling = Rolling.RECORDING; startedAt = now; takes++ }
    }
    fun pressStop() { if (!refuseStop) rolling = Rolling.STOPPED }

    override fun poll(now: Long) {
        this.now = now
        while (inbox.isNotEmpty() && inbox.first().first <= now) when (inbox.removeFirst().second) {
            Command.Rec -> pressRec()
            Command.Stop -> pressStop()
            else -> Unit
        }
        if (percent <= 0 || minutesLeft <= 0) rolling = Rolling.STOPPED
        if (rolling == Rolling.RECORDING) seconds = ((now - startedAt) / 1000).toInt()
        connected = linkUp && percent > 0
        if (!connected) { inbox.clear(); greetedAt = null; rssi = null; return } // the last state just gets old
        // After connecting it takes a moment before the state is known.
        val known = now - (greetedAt ?: now.also { greetedAt = it }) >= GREETING_MS
        val t = now / 1000.0 + seed
        lastFrameAt = now; rssi = -60 + (4 * sin(t * 3)).toInt()
        state = Recorder(
            Device(rolling = rolling.takeIf { known }, elapsedSeconds = seconds.takeIf { known }, power = Power(percent, null, external = false), minutesLeft = minutesLeft),
            listOf(Channel(1, meter = (50 + 30 * sin(t * 2.3) + 14 * sin(t * 9)).toInt().coerceIn(0, 127))), emptyList(),
        )
    }

    private companion object { const val REPLY_MS = 180L; const val GREETING_MS = 500L }
}
