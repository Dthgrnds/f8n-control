package app.liuku.core

import io.github.f8ncontrol.core.*

/** Carries bytes to and from the recorder. All calls come from one thread. */
interface Wire {
    val rssi: Int?
    /** False when the radio is busy; the same bytes are then offered again. */
    fun write(bytes: ByteArray): Boolean
}

/**
 * The F8n Pro over Bluetooth, and the F6 with a BTA-1 adapter, which speaks the same language with a few differences.
 * Message formats: docs/PROTOCOL.md, Ashtry197/zoom-f8-ble-protocol (CC BY 4.0) and, for the F6, LifoSuello/F6-Remote (MIT).
 * The F6 part follows measurements by others and has not been tried by us: search for `f6`.
 *
 * Three quirks of the recorder shape this class:
 * - It announces that a recording has started, but not reliably that it has stopped, and may repeat an old answer.
 *   So the running counter decides, and the announced state only says what kind of running it is.
 * - It refuses commands silently if the greeting is sent too fast or without waiting for its settings.
 * - The first arm key after connecting can be dropped.
 */
class F8nDriver(private val wire: Wire, private val log: (String, String) -> Unit = { _, _ -> }) : RecorderDriver {
    override val name get() = raw.product ?: "F8n Pro"
    override val simulated = false
    /**
     * Circle is left out: the recorder refuses it unless the take is chosen in its file browser, and how to get there is unknown.
     * Notes and False take are left out: the recorder's note belongs to the next take, and no command for False take is known.
     */
    override val features get() = if (f6) F6_FEATURES else F8N_FEATURES

    /** Known once the recorder has told its name, early in the greeting. */
    private val f6 get() = raw.product?.contains("F6") == true
    override val trims get() = if (f6) 12..75 else 10..75
    // F6 only. With 32-bit float it has a second, wider fader scale, and still reports the ordinary one.
    private var float = false
    private val wide = arrayOfNulls<Int>(8)
    private val fileName = WideText(4)
    private val takeName = WideText(4)
    private var f6Take: String? = null
    private var runMs = 0L
    /** The start of the take was seen, so its length is known. */
    private var counted = false

    private enum class Phase { OFFLINE, HELLO, SETTINGS, REST, LIVE }
    private var phase = Phase.OFFLINE
    override val connected get() = phase == Phase.LIVE
    private var frameAt: Long? = null
    /** When two-way contact was last proven. Data alone is no proof: a weak link can work in one direction only. */
    override val lastFrameAt get() = questionAt?.let { q -> frameAt?.let { minOf(it, q) } } ?: frameAt
    /** The first question on a weak link that is still unanswered. */
    private var questionAt: Long? = null
    private var checkedAt = 0L
    override val rssi get() = wire.rssi
    override var state = Recorder(); private set
    override var timing: Timing? = null
    override fun askTiming() { if (connected) ask(ASK_RATE) }

    private var now = 0L
    private var polledAt: Long? = null
    private val parser = FrameParser()
    private var raw = RecorderState()
    private var metersSeen = false
    private var percent: Int? = null
    private var external = true
    private var timecode: String? = null
    private var circled: Boolean? = null
    private var pfl: Int? = null
    private var phantom = arrayOfNulls<Boolean>(8)
    private var phantomVolts: Int? = null
    private var message: String? = null
    private var messageAt = 0L

    // --- Sending ---
    private class Out(val frame: Frame, val gapAfter: Long)
    private val urgent = ArrayDeque<Out>()
    private val queue = ArrayDeque<Out>()
    /** The latest value per control, so fast fader moves never queue up. */
    private val levels = LinkedHashMap<Pair<Param, Int>, Int>()
    /** Sent levels, oldest first. The recorder never repeats them, so each counts as set on its own, soon after it was sent. */
    private class Sent(val key: Pair<Param, Int>, val value: Int, val at: Long)
    private val unanswered = ArrayDeque<Sent>()
    private var acks = 0
    private var nextAt = 0L
    private var settingsAskedAt = 0L

    /** It is some other recorder. Nothing more is sent to it. */
    var refused = false; private set
    /** Set while it is not yet known what sits behind a BTA-1 adapter. */
    private var strangerSince: Long? = null

    /**
     * The radio link is up; the greeting starts. A BTA-1 adapter fits many recorders that this greeting was not made for,
     * so behind an [adapter] nothing but the question of its name is sent, until it has said that it is an F6 or F8.
     */
    fun opened(now: Long, adapter: Boolean = false) {
        reset(); this.now = now; frameAt = now
        phase = Phase.HELLO
        strangerSince = now.takeIf { adapter }
        (if (adapter) HELLO.take(2) else HELLO).forEach { queue += Out(it, 150) }
        pump(now)
    }

    fun closed() { reset() }

    private fun reset() {
        phase = Phase.OFFLINE; refused = false; strangerSince = null
        questionAt = null; checkedAt = 0
        float = false; wide.fill(null); f6Take = null; fileName.reset(); takeName.reset(); runMs = 0; counted = false; rereadAt = null
        parser.reset(); urgent.clear(); queue.clear(); levels.clear(); unanswered.clear()
        acks = 0; nextAt = 0
        raw = RecorderState(); metersSeen = false; percent = null; timecode = null; circled = null; pfl = null; message = null; phantom.fill(null); phantomVolts = null
        rolling = null; claimed = null; askedAt = null; lastTick = null; ticks = 0; quiet = 0; arm = null
    }

    /** Called when the radio can take more, and from [poll]. */
    fun pump(now: Long) {
        this.now = now
        if (phase == Phase.OFFLINE) return
        if (now >= nextAt) urgent.firstOrNull()?.let { if (transmit(it)) urgent.removeFirst(); return }
        if (acks > 0) { if (wire.write(ZoomProtocol.ACK.toBytes())) acks--; return }
        if (now < nextAt) return
        val next = queue.firstOrNull()
        if (next != null) {
            if (!transmit(next)) return
            queue.removeFirst()
            if (phase == Phase.HELLO && queue.isEmpty() && strangerSince == null) { phase = Phase.SETTINGS; settingsAskedAt = now }
            else if (phase == Phase.REST && queue.isEmpty()) { phase = Phase.LIVE; quiet = 0 }
            return
        }
        val (key, value) = levels.entries.firstOrNull() ?: return
        val frame = if (float && key.first == Param.FADER) Frame.of(0xA1, 0x35, key.second, value and 0x7F, value shr 7) else ZoomProtocol.set(key.first, key.second, value)
        if (transmit(Out(frame, if (f6) 30 else 20))) {
            levels.remove(key); unanswered += Sent(key, value, now)
        }
    }

    private fun transmit(o: Out): Boolean {
        if (!wire.write(o.frame.toBytes())) return false
        log("TX", o.frame.toString()); nextAt = now + o.gapAfter
        if (o.frame.command == ASK_RATE) timing?.ping(now.toDouble())
        return true
    }

    /** The F6 has been seen to miss a REC of 38 ms, so its keys are held longer. */
    private fun key(code: Int, to: ArrayDeque<Out> = queue) = ZoomProtocol.keyPress(code).forEach { to += Out(it, if (f6) 130 else 40) }
    private fun ask(command: Int) { if (queue.none { it.frame.command == command }) queue += Out(Frame.of(command), 40) }

    override fun send(command: Command) {
        if (!connected) return
        when (command) {
            Command.Rec -> if (rolling == Rolling.STOPPED) { askedAt = null; message = null; key(Key.REC.code, urgent) }
            // STOP goes ahead of everything, and is always allowed.
            Command.Stop -> { key(Key.STOP.code, urgent); stopAskAt = now + 200 }
            Command.Play -> key(Key.PLAY.code)
            Command.Rewind -> key(REWIND_KEY)
            Command.Forward -> key(FORWARD_KEY)
            is Command.Arm -> if (rolling == Rolling.STOPPED && arm == null && command.channel <= channels) {
                key(ZoomProtocol.armKey(command.channel - 1))
                arm = Arming(command.channel - 1, raw.tracks[command.channel - 1].armed != true, now)
            }
            is Command.Pfl -> key(PFL_KEY + command.channel - 1)
            is Command.Fader -> levels[Param.FADER to command.channel - 1] = command.value.coerceIn(0, 121)
            is Command.Pan -> levels[Param.PAN to command.channel - 1] = command.value.coerceIn(0, 200)
            is Command.Trim -> levels[Param.TRIM to command.channel - 1] = command.value.coerceIn(0, trims.last - trims.first)
            is Command.Output -> if (!f6 || command.index == 0) levels[Param.OUTPUT to OUTPUT_ORDER[command.index]] = command.value.coerceIn(0, 121)
            is Command.Name -> if (rolling == Rolling.STOPPED && !f6) command.text.chunked(15).forEachIndexed { i, part ->
                queue += Out(Frame(0xE5, intArrayOf(TRACK_NAME + 2 * (command.channel - 1), 0, i) + IntArray(15) { part.getOrNull(it)?.code ?: 0 }), 60)
            }
            is Command.Circle, is Command.Note, Command.FalseTake -> Unit
        }
        pump(now)
    }

    // --- Is it running? ---
    private var rolling: Rolling? = null
    /** The last state the recorder announced, which may be out of date. */
    private var claimed: Int? = null
    private var askedAt: Long? = null
    private var stopAskAt: Long? = null
    /** The F6 is asked for the name of the finished take. */
    private var rereadAt: Long? = null
    private var lastTick: Long? = null
    private var ticks = 0
    /** Time without a tick while other data kept arriving, so a poor link is not taken for a stop. */
    private var quiet = 0L

    private fun kind(state: Int) = when (state) { 1 -> Rolling.RECORDING; 2 -> Rolling.PAUSED; 3 -> Rolling.PLAYING; else -> Rolling.STOPPED }

    private fun announced(state: Int) {
        val answer = askedAt?.let { now - it < 1000 } == true
        askedAt = null; claimed = state
        val k = kind(state)
        if (f6) { // it tells both start and stop, and is always believed
            if (k == Rolling.RECORDING && rolling == Rolling.STOPPED) { runMs = 0; counted = true }
            if (k == Rolling.STOPPED && rolling != null && rolling != Rolling.STOPPED) rereadAt = now + 800
            rolling = k; return
        }
        if (k == Rolling.STOPPED || k == Rolling.PAUSED) { rolling = k; ticks = 0; quiet = 0 }
        else if (!answer && connected) { rolling = k; quiet = 0 } // news, not a repeated old answer
    }

    private fun ticked() {
        if (f6) { lastTick = now; return }
        val steady = lastTick?.let { now - it < 1600 } == true
        lastTick = now; ticks = if (steady) ticks + 1 else 1
        val k = claimed?.let(::kind)
        if (rolling == Rolling.RECORDING || rolling == Rolling.PLAYING) quiet = 0
        else if (k != null && k != Rolling.STOPPED) { rolling = k; quiet = 0 }
        else if (ticks >= 4) rolling = null // something runs, but the recorder does not say what
        else if (steady) askState()
    }

    private fun askState() { if (askedAt?.let { now - it < 1000 } != true) { askedAt = now; ask(0x91) } }

    private fun watch(step: Long) {
        stopAskAt?.let { if (now >= it) { stopAskAt = null; askState() } }
        if (f6) {
            if (rolling == Rolling.RECORDING) runMs += step
            rereadAt?.let { if (now >= it) { rereadAt = null; ask(0xAE) } }
            return
        }
        val fresh = frameAt?.let { now - it < 300 } == true
        if (fresh) quiet += step.coerceAtMost(200)
        val running = claimed?.let(::kind).let { it != null && it != Rolling.STOPPED }
        // The counter stands still in a pause as well, so only the recorder can say that it is over.
        if (rolling == Rolling.PAUSED) { if (quiet >= STILL_MS) { quiet = 0; askState() } }
        else if (rolling != Rolling.STOPPED && (running || rolling == null)) {
            if (quiet in 1200..1400) askState()
            if (quiet >= STILL_MS && claimed != null) { rolling = Rolling.STOPPED; claimed = 0; ticks = 0 }
        }
    }

    /** On a weak link, asks for the state every 2 s, to know that the recorder still hears us. It answers within 0.1 s. */
    private fun checkContact() {
        val weak = (wire.rssi ?: 0) < Tuning.RSSI_WEAK || frameAt?.let { now - it >= Tuning.GAP_WEAK_MS } == true
        if (!weak && questionAt == null || now - checkedAt < 2000) return
        checkedAt = now
        if (questionAt == null) questionAt = now
        askedAt = now; ask(0x91)
    }

    // --- Arming: read back, and pressed once more only if the recorder says nothing changed. ---
    private class Arming(val track: Int, val wanted: Boolean, var since: Long, var asked: Boolean = false, var again: Boolean = false)
    private var arm: Arming? = null

    private fun watchArming() {
        val a = arm ?: return
        if (raw.tracks[a.track].armed == a.wanted || rolling != Rolling.STOPPED || now - a.since > 2500) { arm = null; return }
        if (!a.asked && now - a.since > 500) { a.asked = true; ask(0x9B) }
    }

    private fun maskArrived() {
        val a = arm ?: return
        if (raw.tracks[a.track].armed == a.wanted) arm = null
        else if (a.asked && !a.again) { key(ZoomProtocol.armKey(a.track)); a.again = true; a.asked = false; a.since = now }
    }

    // --- Receiving ---
    fun received(bytes: ByteArray, now: Long) {
        if (phase == Phase.OFFLINE) return
        this.now = now
        log("RX", bytes.hex())
        frameAt = now
        val frames = parser.feed(bytes)
        // Unanswered data can make the recorder stop sending. An answer is not answered.
        // The F6 is answered during the greeting only, as its own app does.
        if (!(f6 && (phase == Phase.REST || phase == Phase.LIVE)) && (frames.isEmpty() || frames.any { it.command != 0x80 })) acks = (acks + 1).coerceAtMost(20)
        frames.forEach(::frame)
        pump(now)
    }

    private fun frame(f: Frame) {
        val p = f.payload
        val before = raw
        raw = raw.reduce(f)
        when (f.command) {
            0x82 -> if (phase == Phase.SETTINGS) rest()
            0xBB -> if (strangerSince != null && !known(raw.product)) { refused = true; queue.clear(); urgent.clear(); acks = 0; phase = Phase.OFFLINE }
            else if (strangerSince != null) { strangerSince = null; queue.clear(); HELLO.drop(2).forEach { queue += if (f6 && it.command == 0xD1) Out(F6_VERSION, 300) else Out(it, if (f6) 300 else 150) } }
            else if (f6 && phase == Phase.HELLO) {
                // What is left of the greeting: the version its own app gives, and more time for each answer.
                val left = queue.map { if (it.frame.command == 0xD1) Out(F6_VERSION, 300) else Out(it.frame, 300) }
                queue.clear(); queue += left
            }
            0x98 -> if (f6 && p.size >= 4 && p[0] == 0) { val on = p[3] == 2; if (on != float) { float = on; levels.keys.removeAll { it.first == Param.FADER }; unanswered.removeAll { it.key.first == Param.FADER } } }
            0xEC -> if (f6) fileName.feed(p, now)?.let(::fileNamed)
            // At the start this names the take that begins. When stopped it is the next one.
            0xED -> if (f6) takeName.feed(p, now)?.let(::takeNamed)
            0x83 -> metersSeen = true
            0x86 -> if (before.counter != null && raw.counter != before.counter) ticked()
            0x87 -> {
                timecode = if (p.take(4).any { it == 0x7F }) null else raw.timecode
                if (p.size >= 4 && p[0] < 30 && p[1] < 60 && p[2] < 60 && p[3] < 24) timing?.sample(now.toDouble(), p[3], p[2], p[1], p[0])
            }
            0x94 -> { timing?.pong(now.toDouble()); p.getOrNull(1)?.let { Rate.entries.getOrNull(it) }?.let { timing?.rate(it) } }
            0x88 -> if (p.size >= 5) { percent = p[2].takeIf { it in 0..100 }; external = p[4] != 2 }
            0x92 -> { questionAt = null; p.firstOrNull()?.let(::announced) }
            0x9C -> maskArrived()
            0xA1 -> {
                if (p.size == 2 && p[0] == 0x22) circled = p[1] == 1
                if (f6 && p.size >= 10 && p[0] == 0x02) raw = raw.with(Param.OUTPUT, 0, p[9]) // the next byte is another output here
                if (f6 && p.size >= 4 && p[0] == 0x35 && p[1] in 0..7) { float = true; wide[p[1]] = p[2] + (p[3] shl 7); unanswered.removeAll { it.key == Param.FADER to p[1] } }
                if (p.size >= 9 && p[0] == 0x0C) for (i in 0..7) phantom[i] = p[1 + i] == 1
                if (p.size >= 2 && p[0] == 0x0E) phantomVolts = if (p[1] == 0) 24 else 48
                if (p.size >= 3 && p[0] == 0x0D && p[1] in 0..7) phantom[p[1]] = p[2] == 1
                if (p.isNotEmpty() && p[0] in 0..5) unanswered.removeAll { raw.value(it.key.first, it.key.second) != before.value(it.key.first, it.key.second) }
            }
            0xBF, 0xC0 -> if (raw.take != before.take) circled = null
            0xC7 -> if (p.size >= 2 && p[0] in 0..7) pfl = if (p[1] == 1) p[0] else -1
            0xD4 -> { message = raw.popup; messageAt = now }
        }
    }

    private fun fileNamed(name: String) { if (rolling != Rolling.RECORDING) f6Take = name }
    private fun takeNamed(name: String) { if (rolling == Rolling.RECORDING || rolling == Rolling.PAUSED) f6Take = name }
    private fun rest() { phase = Phase.REST; if (f6) F6_REST.forEach { queue += Out(it, 200) } else REST.forEach { queue += Out(it, 120) } }
    private val channels get() = if (f6) 6 else 8

    override fun poll(now: Long) {
        val step = polledAt?.let { now - it } ?: 0
        polledAt = now; this.now = now
        strangerSince?.let { if (now - it > 5000) { refused = true; phase = Phase.OFFLINE } }
        if (phase == Phase.SETTINGS && now - settingsAskedAt > 8000) rest() // the end mark can be missing
        if (phase == Phase.LIVE) { watch(step); watchArming(); checkContact() }
        if (f6) { fileName.late(now)?.let(::fileNamed); takeName.late(now)?.let(::takeNamed) }
        if (message != null && now - messageAt > 6000) message = null
        // Set once data has arrived after it was sent, so a dead link never moves the shown level.
        while (true) {
            val s = unanswered.firstOrNull() ?: break
            if (now - s.at < LEVEL_SETTLE_MS || (frameAt ?: 0) <= s.at) break
            if (float && s.key.first == Param.FADER) wide[s.key.second] = s.value else raw = raw.with(s.key.first, s.key.second, s.value)
            unanswered.removeFirst()
        }
        pump(now)
        if (connected) state = recorder() // until then the last known state just gets old
    }

    private fun recorder(): Recorder {
        val name = if (f6) TakeName.f6(f6Take) else TakeName.parse(raw.take)
        // The card that runs out first.
        val left = raw.remaining.mapIndexedNotNull { i, r -> r?.takeIf { raw.cards[i] == 1 || f6 && i == 0 }?.let { i to seconds(it) / 60 } }.filter { it.second < 16_383 * 60 }.minByOrNull { it.second }
        return Recorder(
            channels = raw.tracks.take(channels).mapIndexed { i, t ->
                Channel(i + 1, t.name.takeIf { it != "${i + 1}" }.orEmpty(), if (float) wide[i] else t.fader, t.pan, t.trim, t.armed, pfl?.let { it == i }, if (metersSeen) t.meter else null, phantom[i])
            },
            outputs = if (f6) raw.outputs.take(1) else OUTPUT_ORDER.map { raw.outputs[it] }, wideFaders = float,
            device = Device(
                rolling = rolling, elapsedSeconds = if (f6 && lastTick?.let { now - it < 2500 } != true) (if (rolling == Rolling.STOPPED || counted) (runMs / 1000).toInt() else null) else raw.counter?.let(::seconds),
                scene = name?.scene, take = name?.take, timecode = timecode,
                power = if (raw.decivolts == null && percent == null) null else Power(percent, raw.decivolts, external),
                minutesLeft = left?.second, phantomVolts = phantomVolts, card = if (f6) null else left?.first?.plus(1),
                circled = if (name?.circled == true) true else circled, message = message,
            ),
        )
    }

    private fun seconds(hms: String) = hms.split(":").fold(0) { sum, part -> sum * 60 + part.toInt() }

    companion object {
        const val PFL_KEY = 0x04
        private fun known(product: String?) = product != null && ("F6" in product || "F8" in product)
        private val OTHERS = Regex("(H|R|Q)\\d.*|F[1-5].*|L-?\\d.*|LiveTrak.*|M\\d.*", RegexOption.IGNORE_CASE)
        /** By the name it advertises. A name that says nothing is not refused here, but when it has answered. */
        fun supports(name: String) = !OTHERS.matches(name.removePrefix("ZOOM").trim())
        private val F8N_FEATURES = setOf(Feature.ARM, Feature.PFL, Feature.TRIM, Feature.OUTPUTS, Feature.NAMES)
        /** Names are left out: the F8n's place for them in the menu is not the F6's. */
        private val F6_FEATURES = setOf(Feature.ARM, Feature.PFL, Feature.TRIM, Feature.OUTPUTS)
        private val F6_VERSION = Frame(0xD1, IntArray(18).also { p -> "1.3.0.40".forEachIndexed { i, c -> p[i] = c.code } })
        private val F6_REST = listOf(Frame.of(0x91), Frame.of(0x93), Frame.of(0x95, 0), Frame.of(0x97, 0), Frame.of(0x99, 0), Frame.of(0x9B), Frame.of(0x9D),
            Frame.of(0xC5), Frame.of(0xCE), Frame.of(0xC8), Frame.of(0xAB), Frame.of(0xAE)) + (0x8A..0x90).map { Frame.of(it, 1) } + Frame.of(0xCA)
        private const val TRACK_NAME = 0x50
        private const val ASK_RATE = 0x93
        // Tried on an F8n Pro on 2026-12-31. The protocol source has them the other way round.
        private const val REWIND_KEY = 0x15
        private const val FORWARD_KEY = 0x14
        private const val LEVEL_SETTLE_MS = 60L
        /** The counter ticks every second while running. */
        private const val STILL_MS = 2200L
        /** Our order is L/R, MAIN, SUB. On the wire SUB (0A) comes before MAIN (0C). */
        private val OUTPUT_ORDER = listOf(0, 2, 1)
        private val HELLO = listOf(Frame.of(0xB6), Frame.of(0xBA), Frame(0xD1, IntArray(18).also { p -> "1.2.0.38".forEachIndexed { i, c -> p[i] = c.code } }), Frame.of(0xD2), Frame.of(0xA7))
        private val REST = listOf(
            Frame.of(0x91), Frame.of(0x93), Frame.of(0x95, 0), Frame.of(0x95, 1), Frame.of(0x97, 0), Frame.of(0x97, 1), Frame.of(0x99, 0), Frame.of(0x99, 1),
            Frame.of(0x9B), Frame.of(0x9D), Frame.of(0xC5), Frame.of(0xCE), Frame.of(0xC8), Frame.of(0xAB), Frame.of(0xAE),
        ) + (0x8A..0x90).map { Frame.of(it, 1) } +
            listOf(0x00, 0x01, 0x02, 0x41, 0x69, 0x78).map { Frame.of(0xE0, it, 0) } +
            listOf(Frame.of(0xE0, 0x14, 1), Frame.of(0xE8, 0x16, 1), Frame.of(0xE0, 0x17, 1), Frame.of(0xE0, 0x18, 1), Frame.of(0xCA))
    }
}

/**
 * Text from an F6: three bytes for each character, in parts of at most 20 bytes. The first part has a head,
 * after which the text begins at [first]. A part that is not full, or a zero, ends it.
 */
class WideText(private val first: Int) {
    private val text = StringBuilder()
    private var waiting: Long? = null
    fun reset() { text.setLength(0); waiting = null }
    /** A text that happens to fill its last part has no visible end, so it counts as whole when nothing more comes. */
    fun late(now: Long): String? = waiting?.takeIf { now - it > 250 }?.let { waiting = null; text.toString() }
    fun feed(p: IntArray, now: Long): String? {
        if (p.isEmpty()) return null
        waiting = null
        if (p[0] == 0) reset()
        var i = if (p[0] == 0) first else 1
        while (i + 2 < p.size) {
            val c = p[i] or (p[i + 1] shl 7) or ((p[i + 2] and 3) shl 14)
            if (c == 0) return text.toString()
            if (text.length < 200) text.append(c.toChar())
            i += 3
        }
        if (p.size < 16 || text.endsWith(".WAV", ignoreCase = true)) return text.toString()
        waiting = now; return null
    }
}

/** `@12A-T003.WAV`: circled, scene 12A, take 3. */
data class TakeName(val scene: String?, val take: Int?, val circled: Boolean) {
    companion object {
        private val pattern = Regex("(@)?(?:(.*)-)?T?(\\d{3})(?:[-_].*)?(?:\\.WAV)?", RegexOption.IGNORE_CASE)
        private val f6Pattern = Regex("(@)?(.*?)[-_ ]?T?(\\d{3,4})(?:\\.WAV)?", RegexOption.IGNORE_CASE)
        /** `Train_002.WAV`: scene Train, take 2. */
        fun f6(name: String?): TakeName? {
            if (name.isNullOrBlank()) return null
            val m = f6Pattern.matchEntire(name) ?: return parse(name)
            return TakeName(m.groupValues[2].ifEmpty { null }, m.groupValues[3].toInt(), m.groupValues[1].isNotEmpty())
        }
        fun parse(name: String?): TakeName? {
            if (name.isNullOrBlank()) return null
            val m = pattern.matchEntire(name) ?: return TakeName(name.removePrefix("@").substringBeforeLast('.'), null, name.startsWith("@"))
            return TakeName(m.groupValues[2].ifEmpty { null }, m.groupValues[3].toInt(), m.groupValues[1].isNotEmpty())
        }
    }
}
