package app.liuku.core

import io.github.f8ncontrol.core.*

/**
 * A GUESS at the F2-BT, and not used by the app. Nobody has captured what an F2-BT says: this assumes that it has in common what
 * the F8n Pro and the H6studio have in common (docs/PROTOCOL-COMPARE.md). It exists so that little remains to be done if a capture agrees.
 *
 * Do not connect it to a real recorder before the capture has shown each message in [HELLO] and the keys. It has card formatting in
 * Zoom's app, and which message that is, is not known. When something is confirmed, say so here and in docs/PROTOCOL-COMPARE.md.
 *
 * REC may be a toggle. It is therefore only sent when the recorder itself has said that it stands still, and never twice for one answer.
 */
class F2Driver(private val wire: Wire) : RecorderDriver {
    override val name = "F2-BT"
    override val simulated = false
    override val features = emptySet<Feature>()
    override var state = Recorder(channels = listOf(Channel(1)), outputs = emptyList()); private set
    override val connected get() = open && greeted && state.rolling != null
    override var lastFrameAt: Long? = null; private set
    override val rssi get() = wire.rssi
    /** No timecode is expected from it. */
    override var timing: Timing? = null
    override fun askTiming() = Unit
    /** It speaks in another way than guessed. Nothing more is sent. */
    var refused = false; private set

    private val parser = FrameParser()
    private val queue = ArrayDeque<Frame>()
    private var open = false
    private var greeted = false
    private var nextAt = 0L
    private var recSent = false

    fun opened(now: Long) { closed(); open = true; lastFrameAt = now; queue += HELLO }
    fun closed() { open = false; greeted = false; refused = false; recSent = false; queue.clear(); parser.reset(); state = Recorder(channels = listOf(Channel(1)), outputs = emptyList()) }

    override fun send(command: Command) {
        if (!connected || refused) return
        when (command) {
            Command.Rec -> if (state.rolling == Rolling.STOPPED && !recSent) { recSent = true; queue += ZoomProtocol.keyPress(Key.REC.code) }
            Command.Stop -> if (state.rolling == Rolling.RECORDING || state.rolling == Rolling.PAUSED) queue += ZoomProtocol.keyPress(Key.STOP.code)
            else -> Unit
        }
    }

    override fun poll(now: Long) {
        if (!open || refused || now < nextAt) return
        val f = queue.firstOrNull() ?: run { greeted = true; return }
        if (wire.write(f.toBytes())) { queue.removeFirst(); nextAt = now + if (greeted) 40 else 150 }
    }

    fun received(bytes: ByteArray, now: Long) {
        if (!open || refused) return
        if (!Listening.zoomShaped(bytes)) { refused = true; queue.clear(); return }
        lastFrameAt = now
        parser.feed(bytes).forEach(::take)
    }

    private fun take(f: Frame) {
        val p = f.payload; fun device(change: (Device) -> Device) { state = state.device(change) }
        when (f.command) {
            0x92 -> p.firstOrNull()?.let { ROLLING[it] }.let { r -> recSent = false; device { it.copy(rolling = r) } }
            0x86 -> if (p.size >= 6) device { it.copy(elapsedSeconds = p[2] + p[3] * 60 + (p[4] + (p[5] shl 7)) * 3600) }
            0x89 -> if (p.size >= 5) device { it.copy(minutesLeft = p[2] + (p[3] + (p[4] shl 7)) * 60) }
            // As on the F8n Pro, or in four steps as on the H6studio.
            0x88 -> device { it.copy(power = if (p.size >= 5) Power(null, p[0] + (p[1] shl 7), false) else if (p.size == 3 && p[0] in 1..4) Power((p[0] - 1) * 33, null, p[1] == 1) else null) }
            0x83 -> p.maxOrNull()?.let(::level)
            0xFE -> if (p.size >= 3) level(p.drop(1).max())
        }
    }
    private fun level(v: Int) { state = state.copy(channels = listOf(Channel(1, meter = v.coerceIn(0, 127)))) }

    companion object {
        val HELLO = listOf(Frame.of(0xB6), Frame.of(0x91), Frame.of(0x8D, 1), Frame.of(0x8E, 1), Frame.of(0x8F, 1), Frame.of(0x90, 1), Frame.of(0xCA))
        private val ROLLING = mapOf(0 to Rolling.STOPPED, 1 to Rolling.RECORDING, 2 to Rolling.PAUSED, 3 to Rolling.PLAYING)
    }
}
