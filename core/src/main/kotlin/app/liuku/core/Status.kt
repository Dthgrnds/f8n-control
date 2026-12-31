package app.liuku.core

enum class Link { GOOD, WEAK, CRITICAL, LOST }

/** Gets worse at once and better slowly, so the symbol warns early and does not flicker. */
class LinkMonitor {
    private val samples = ArrayDeque<Pair<Long, Int>>()
    private var betterSince: Long? = null
    var link = Link.LOST; private set

    fun update(now: Long, connected: Boolean, rssi: Int?, lastFrameAt: Long?): Link {
        if (rssi != null && connected) samples += now to rssi
        while (samples.isNotEmpty() && now - samples.first().first > Tuning.RSSI_WINDOW_MS) samples.removeFirst()
        if (!connected) samples.clear()
        val age = lastFrameAt?.let { now - it }
        val actual = judge(connected, age, 0)
        val safe = judge(connected, age, Tuning.IMPROVE_DB)
        when {
            actual > link || link == Link.LOST -> { link = actual; betterSince = null }
            safe < link -> {
                val since = betterSince ?: now.also { betterSince = it }
                if (now - since >= Tuning.IMPROVE_MS) { link = safe; betterSince = null }
            }
            else -> betterSince = null
        }
        return link
    }

    private fun judge(connected: Boolean, age: Long?, margin: Int): Link {
        if (!connected || age == null || age >= Tuning.GAP_LOST_MS) return Link.LOST
        val best = samples.maxOfOrNull { it.second }
        val bySignal = when {
            best == null || best >= Tuning.RSSI_WEAK + margin -> Link.GOOD
            best >= Tuning.RSSI_CRITICAL + margin -> Link.WEAK
            else -> Link.CRITICAL
        }
        val byAge = if (age >= Tuning.GAP_CRITICAL_MS) Link.CRITICAL else if (age >= Tuning.GAP_WEAK_MS) Link.WEAK else Link.GOOD
        return maxOf(bySignal, byAge)
    }
}

/** 0 dim, 1 brighter, 2 bold, 3 bold red, 4 blinking. */
object Alert {
    private fun level(v: Int, vararg limits: Int) = limits.count { v <= it }
    fun timeLeft(minutes: Int) = level(minutes, 60, 30, 15, 5)
    fun recorder(percent: Int) = level(percent, 50, 25, 10, 5)
    fun phone(percent: Int) = level(percent, 50, 25, 15, 10)
}

/** Remembers which channels had signal lately, so an unarmed microphone is not called empty. */
class SignalWatch {
    private val seen = HashMap<Int, Long>()
    fun update(now: Long, channels: List<Channel>): Set<Int> {
        channels.forEach { if ((it.meter ?: 0) >= Tuning.SIGNAL_LEVEL) seen[it.number] = now }
        return seen.filterValues { now - it <= Tuning.SIGNAL_HOLD_MS }.keys.toSet()
    }
}
