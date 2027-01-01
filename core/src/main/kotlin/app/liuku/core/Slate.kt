package app.liuku.core

import kotlin.math.ceil

/** Where a driver delivers the recorder's clock. Times are ms on the phone's own steady clock. */
interface Timing {
    fun rate(rate: Rate)
    fun sample(at: Double, h: Int, m: Int, s: Int, f: Int)
    /** A question left the phone, and its answer came back. Shows how long the radio takes. */
    fun ping(at: Double)
    fun pong(at: Double)
}

data class Clap(val day: String, val timecode: String, val scene: String, val take: String, val error: String) {
    fun line() = listOf(day, timecode, scene, take, error).joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') }
    companion object { fun of(line: String) = line.split('\t').takeIf { it.size == 5 }?.let { Clap(it[0], it[1], it[2], it[3], it[4]) } }
}

enum class SlateState {
    /** No timecode has come from the recorder. */
    NONE,
    /** The recorder's timecode does not fit its frame rate, or the rate is not known. */
    RATE,
    /** The rate set by hand is not the recorder's. */
    DIFFERS, SYNCING, SYNCED,
    /** No contact: the phone keeps the time. */
    ALONE, FROZEN
}

/** The error in ms and in frames, rounded up so that it is never made smaller. */
fun errorFigure(ms: Double, rate: Rate): String {
    val part = ceil(ms / rate.ms * 100) / 100
    return "±${ceil(ms).toInt()} ms · " + (if (part >= 10) "%.0f".format(java.util.Locale.ROOT, ceil(part)) else "%.2f".format(java.util.Locale.ROOT, part)) + if (part > 1) " frames" else " frame"
}

/** One absence from the recorder. [estimateMs] is the error the slate itself claimed when contact came back. */
data class DriftReport(val endedAt: String, val drift: Drift, val estimateMs: Double, val conditions: Conditions? = null) {
    fun line() = listOf(endedAt, drift.rate.name, drift.awayMs, drift.driftMs, drift.uncertainMs, estimateMs, conditions?.line() ?: "-").joinToString("\t")
    companion object {
        fun of(line: String) = runCatching { line.split('\t').let { p -> DriftReport(p[0], Drift(Rate.valueOf(p[1]), p[2].toDouble(), p[3].toDouble(), p[4].toDouble()), p[5].toDouble(), Conditions.of(p.getOrNull(6))) } }.getOrNull()
    }
}

/** What the slate says at one moment. [trust]: 2 is within half a frame, 1 within a frame, 0 is worse or unknown. */
class Shown(val timecode: String, val state: SlateState, val error: String?, val trust: Int, val aloneMinutes: Int, val flash: Boolean)

/** The digital slate. Knows nothing about the kind of recorder, so that a second phone can feed it later. */
class Slate : Timing {
    /** What the recorder says. */
    var heard: Rate? = null; private set
    /** Set by hand; null follows the recorder. */
    var manual: Rate? = null; set(v) { if (v != field) { field = v; restart() } }
    val rate get() = manual ?: heard
    private var clock: TcClock? = null
    private var misfit = false
    /** Added by hand after filming the phone beside the recorder. Positive shows later timecode. */
    var calibrationMs = 0; set(v) { field = v; clock?.calibrationMs = v.toDouble() }
    var frozen: String? = null; private set
    private var frozenError: String? = null

    // When the recorder has been silent, the old clock is shown until a new one is ready. The difference is the drift.
    private var next: TcClock? = null
    private var renewing = false
    private var backAt = 0.0
    private var estimate = 0.0
    /** What [correct] had taken away when the recorder came back, and when the absence began and ended. */
    var correctedMs = 0.0; private set
    var absence = 0.0 to 0.0; private set
    /** Where the clock was when the recorder fell silent. */
    private var away: Anchor? = null
    /** The drift is about to be known. */
    val measuring get() = away != null && !resumed
    private var resumed = false
    /** Told once for each absence of at least a minute, about 12 s after the recorder is back. */
    var onDrift: (Drift, estimateMs: Double) -> Unit = { _, _ -> }
    /** For [resume], when the app has been closed. */
    fun anchor() = away ?: clock?.anchor()
    /** Goes on from an earlier run of the app, on the same steady clock. */
    fun resume(a: Anchor) {
        if (manual != null && manual != a.rate) return
        reset(); heard = a.rate; clock = TcClock.resume(a).also { it.calibrationMs = calibrationMs.toDouble() }; away = a; resumed = true
    }
    /** Takes away the phone's known drift while the recorder is silent. [make] gets the time of the last message; null corrects nothing. */
    fun correct(now: Double, make: ((Double) -> Correction)?) {
        val c = clock ?: return; val since = c.lastSampleAt ?: return
        if (make == null) c.correction = null else if (now - since > SILENCE_MS && (!renewing || c.correction != null)) c.correction = make(since)
    }
    private var pressedAt = -1e9
    private var soundAt = -1e9

    private fun restart() { clock = null; next = null; renewing = false; away = null; resumed = false; misfit = false }
    fun reset() { heard = null; restart(); frozen = null }

    override fun rate(rate: Rate) { val before = this.rate; heard = rate; if (this.rate != before) restart(); misfit = false }
    override fun ping(at: Double) { (next ?: clock)?.ping(at) }
    override fun pong(at: Double) { (next ?: clock)?.pong(at) }
    override fun sample(at: Double, h: Int, m: Int, s: Int, f: Int) {
        val r = rate ?: return
        if (f >= r.nominal) { misfit = true; return }
        val i = r.index(h, m, s, f)
        fun new() = TcClock(r).also { it.calibrationMs = calibrationMs.toDouble() }
        val last = (next ?: clock)?.lastSampleAt
        if (last != null && at - last > SILENCE_MS) {
            val c = clock!!
            away = away ?: c.anchor()
            estimate = c.error(at)?.total ?: 0.0; correctedMs = c.correctedMs(at); backAt = at; resumed = false; renewing = true; next = new()
        }
        if (renewing) {
            val n = next!!
            n.sample(at, i)
            if (n.settled(at)) { clock = n; next = null; renewing = false }
        } else (clock ?: new().also { clock = it }).sample(at, i)
        measure(at)
    }

    private fun measure(at: Double) {
        val before = away ?: return
        val c = clock?.takeIf { !renewing && !resumed && it.mature(at) } ?: return
        away = null; absence = before.at to backAt
        Drift.between(before, c.anchor() ?: return, backAt)?.takeIf { it.awayMs >= 60_000 }?.let { onDrift(it, estimate) }
    }

    /**
     * Freezes, or runs on if frozen. True if the sound is to be played, which is then heard [delay] ms later:
     * the frozen timecode and the flash belong to that moment, not to the press.
     */
    fun press(now: Double, delay: Double): Boolean {
        if (now - pressedAt < BOUNCE_MS) return false
        pressedAt = now
        if (frozen != null) { frozen = null; return false }
        frozenError = clock?.let { c -> c.error(now)?.let { errorFigure(it.total, c.rate) } }
        frozen = clock?.takeIf { it.locked }?.let { c -> c.index(now); c.rate.text(Math.floor(c.exact(now + delay) / c.rate.ms).toLong()) } ?: BLANK
        soundAt = now + delay
        return true
    }
    fun release() { frozen = null; pressedAt = -1e9 }

    fun shown(now: Double): Shown {
        val c = clock; val r = rate
        val e = c?.error(now)
        val gap = now - (c?.lastSampleAt ?: now)
        val state = when {
            frozen != null -> SlateState.FROZEN
            misfit -> SlateState.RATE
            manual != null && heard != null && manual != heard -> SlateState.DIFFERS
            e == null -> SlateState.NONE
            renewing && now - (next?.lastSampleAt ?: 0.0) < 2000 -> SlateState.SYNCING
            gap > 2000 -> SlateState.ALONE
            !c.settled(now) -> SlateState.SYNCING
            else -> SlateState.SYNCED
        }
        val trust = when { e == null || r == null || misfit || manual != null && heard != null && manual != heard || e.total > r.ms -> 0; e.total > r.ms / 2 || !c.settled(now) -> 1; else -> 2 }
        val running = c?.takeIf { it.locked }?.let { it.rate.text(it.index(now)) } ?: BLANK
        val error = if (frozen != null) frozenError else e?.let { errorFigure(it.total, c.rate) }
        return Shown(frozen ?: running, state, error, trust, (gap / 60_000).toInt(), now - soundAt + SCREEN_MS in 0.0..FLASH_MS)
    }

    companion object {
        const val BLANK = "--:--:--:--"
        const val BOUNCE_MS = 800.0
        /** The recorder sends its time many times a second, so this is lost contact. */
        const val SILENCE_MS = 5000.0
        /** Two frames of a camera at 25 frames a second. */
        const val FLASH_MS = 80.0
        /** The picture takes about this long to reach the glass, so it starts before the sound. */
        const val SCREEN_MS = 25.0
    }
}
