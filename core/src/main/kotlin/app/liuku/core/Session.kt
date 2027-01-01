package app.liuku.core

/** What has become of a pressed REC or STOP. */
enum class Answer {
    NONE,
    /** Sent; no answer yet. */
    PRESSED,
    /** The same, for so long that the user must be told. */
    WAITING,
    /** The recorder has not done it. Never sent again automatically. */
    MISSING;
    val pending get() = this == PRESSED || this == WAITING
}

/** What the screens show and may do. All rules about trust in the data live here. */
data class View(
    val recorder: Recorder = Recorder(),
    /** Channels with signal during the last seconds. */
    val signal: Set<Int> = emptySet(),
    val rec: Answer = Answer.NONE,
    val stop: Answer = Answer.NONE,
    val features: Set<Feature> = emptySet(),
    /** Channels whose fader was set to 0 by [Session.mute]. */
    val muted: Set<Int> = emptySet(),
    val name: Answer = Answer.NONE,
) {
    val link get() = recorder.device.link
    val lost get() = link == Link.LOST
    val paused get() = !lost && recorder.rolling == Rolling.PAUSED
    /** A take is open, also while it is paused: STOP works and settings stay locked. */
    val recording get() = !lost && recorder.rolling == Rolling.RECORDING || paused
    val canRec get() = !lost && recorder.rolling == Rolling.STOPPED
    val canFalseTake get() = canRec && Feature.FALSE_TAKE in features && (recorder.take ?: 0) > 0
    val canRename get() = !lost && !recording && Feature.NAMES in features
    val canStop get() = recording || !lost && recorder.rolling == Rolling.PLAYING
    fun marked(m: NoteMark) = m.text in recorder.note.orEmpty().split(NoteMark.SEPARATOR)
}

/** Marks kept as text in the take's note, which allows no full stop, slash, colon or quotation mark. */
enum class NoteMark(val text: String) {
    NG("NG"), ROOM_TONE("ROOM TONE");
    companion object { const val SEPARATOR = ", " }
}

class Session(val driver: RecorderDriver) {
    private val monitor = LinkMonitor()
    private val watch = SignalWatch()
    private var recAt: Long? = null
    private var stopAt: Long? = null
    private var now = 0L
    private class Mute(val level: Int, val at: Long)
    private val mutes = HashMap<Int, Mute>()
    private var naming: Command.Name? = null
    private var namedAt: Long? = null
    var view = View(); private set

    fun poll(now: Long): View {
        this.now = now
        driver.poll(now)
        val link = monitor.update(now, driver.connected, driver.rssi, driver.lastFrameAt)
        val r = driver.state
        // Old values must never look live.
        val shown = if (link != Link.LOST) r.device { it.copy(link = link) } else Recorder(
            r.device.copy(link = link, rolling = null, elapsedSeconds = null, timecode = null, power = null, minutesLeft = null),
            r.channels.map { it.copy(meter = null, armed = null, pfl = null) }, r.outputs, r.wideFaders)
        if (shown.rolling != Rolling.STOPPED) recAt = null
        if (shown.rolling == null || shown.rolling == Rolling.STOPPED) stopAt = null
        // Raised somewhere else, so no longer muted.
        if (link != Link.LOST) mutes.entries.removeAll { (n, m) -> now - m.at > 1000 && (shown.channels[n - 1].fader ?: 0) != 0 }
        naming?.let { n ->
            val name = shown.channels[n.channel - 1].name
            if (name == n.text || name.isEmpty() && n.text == "${n.channel}" || now - namedAt!! > Tuning.STOP_CONFIRM_MS + 6000) { naming = null; namedAt = null }
        }
        view = View(shown, watch.update(now, shown.channels), answer(recAt, Tuning.REC_CONFIRM_MS), answer(stopAt, Tuning.STOP_CONFIRM_MS), driver.features, mutes.keys.toSet(), answer(namedAt, Tuning.STOP_CONFIRM_MS))
        return view
    }

    /** Sent once; never repeated automatically, nor by a second tap while waiting for the answer. */
    fun rec() {
        if (!view.canRec || view.rec.pending) return
        driver.send(Command.Rec); recAt = now
        view = view.copy(rec = Answer.PRESSED)
    }
    /** An old "not confirmed" is no longer news. */
    fun forget() { if (view.rec == Answer.MISSING) { recAt = null; view = view.copy(rec = Answer.NONE) } }
    private fun answer(at: Long?, limit: Long) = when {
        at == null -> Answer.NONE
        now - at >= limit -> Answer.MISSING
        now - at >= Tuning.WAIT_MS -> Answer.WAITING
        else -> Answer.PRESSED
    }
    fun stop() {
        if (!view.canStop || view.stop.pending) return
        driver.send(Command.Stop); stopAt = now
        view = view.copy(stop = Answer.PRESSED)
    }
    /** Playing and skipping never happen during a take. */
    fun play(c: Command) { if (!view.lost && (view.recorder.rolling == Rolling.STOPPED || view.recorder.rolling == Rolling.PLAYING)) driver.send(c) }
    /**
     * The recorder has no mute, so the fader goes to 0 and back. The channel's own track is still recorded.
     * [level] is what to go back to, if it is newer than what the recorder has told.
     */
    fun mute(channel: Int, level: Int? = null) {
        if (view.lost) return
        val old = mutes.remove(channel)
        if (old != null) driver.send(Command.Fader(channel, old.level))
        else {
            val from = level ?: view.recorder.channels.getOrNull(channel - 1)?.fader ?: return
            if (from == 0) return
            mutes[channel] = Mute(from, now); driver.send(Command.Fader(channel, 0))
        }
        view = view.copy(muted = mutes.keys.toSet())
    }
    fun rename(channel: Int, text: String) {
        val name = TrackName.clean(text).trimEnd()
        if (!view.canRename || name.isEmpty() || name == view.recorder.channels[channel - 1].name) return
        Command.Name(channel, name).let { driver.send(it); naming = it; namedAt = now }
    }
    fun falseTake() { if (view.canFalseTake) driver.send(Command.FalseTake) }
    fun send(c: Command) { if (!view.lost) driver.send(c) }
    fun circle() = send(Command.Circle(view.recorder.circled != true))
    fun mark(m: NoteMark) {
        val parts = view.recorder.note.orEmpty().split(NoteMark.SEPARATOR).filter { it.isNotBlank() }
        send(Command.Note((if (m.text in parts) parts - m.text else parts + m.text).joinToString(NoteMark.SEPARATOR)))
    }
}
