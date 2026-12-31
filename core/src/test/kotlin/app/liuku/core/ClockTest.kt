package app.liuku.core

import kotlin.math.abs
import kotlin.test.*

class ClockTest {
    /** Runs phone and recorder together. [check] gets time, actual error and estimated error. */
    private class Rig(rate: Rate, seed: Int, start: Long = rate.index(10, 0, 0, 0)) {
        val sim = SimRecorder(rate, seed, start)
        val clock = TcClock(rate)
        var now = 0.0; var linked = true
        private var nextPing = 500.0; private var pong: Double? = null
        fun run(ms: Double, check: (Double, Double, Double) -> Unit = { _, _, _ -> }) {
            val end = now + ms
            while (now < end) {
                now += 8.3
                sim.arrivals(now).forEach { (at, i) -> if (linked) clock.sample(at, i) }
                if (linked) {
                    pong?.let { if (it <= now) { clock.pong(it); pong = null } }
                    if (now >= nextPing) { clock.ping(now); pong = now + sim.delay() + sim.delay(); nextPing = now + 1000 }
                }
                if (clock.locked) {
                    clock.index(now)
                    // Compare in ms, not whole frames.
                    val lo = clock.exact(now); val day = clock.rate.perDay * clock.rate.ms
                    var e = (lo - sim.truthMs(now)) % day
                    if (e > day / 2) e -= day; if (e < -day / 2) e += day
                    check(now, e, clock.error(now)!!.total)
                }
            }
        }
    }

    @Test fun estimatedErrorCoversTheActualOne() {
        var worst = 0.0; var n = 0; var outside = 0; var sum = 0.0
        for (rate in Rate.entries) for (seed in 1..6) Rig(rate, seed).apply {
            sim.jitter = 10.0 * seed; sim.loss = .04 * seed; sim.ppm = (seed - 3) * 10.0
            run(4000.0)
            run(60_000.0) { _, actual, estimate -> n++; sum += estimate; worst = maxOf(worst, abs(actual)); if (abs(actual) > estimate) outside++ }
        }
        println("worst actual %.1f ms, mean estimate %.1f ms, outside %.3f %%".format(worst, sum / n, 100.0 * outside / n))
        assertTrue(outside < n * .01, "$outside of $n outside the estimate")
        assertTrue(worst < 25, "worst $worst")
    }

    @Test fun unmeasuredRoundTripIsAdmitted() {
        val c = TcClock(Rate.F25)
        assertNull(c.error(0.0))
        repeat(50) { c.sample(it * 70.0 + 10, (it * 70 / 40).toLong()) }
        val e = c.error(3600.0)!!
        assertFalse(e.radioMeasured); assertEquals(15.0, e.radio)
    }

    @Test fun neverRunsBackwardsOrSkipsOnceSettled() = Rig(Rate.F2997D, 4).run {
        sim.jitter = 60.0; sim.loss = .3; run(3500.0)
        var last = clock.index(now)
        run(60_000.0) { t, _, _ -> val i = clock.index(t); assertTrue(i - last in 0..1, "step ${i - last}"); last = i }
    }

    @Test fun withoutContactTheErrorGrowsButStillCovers() = Rig(Rate.F25, 2).run {
        sim.ppm = 20.0; run(20_000.0)
        val before = clock.error(now)!!.total; linked = false
        run(30 * 60_000.0) { _, actual, estimate -> assertTrue(abs(actual) <= estimate, "$actual > $estimate") }
        val after = clock.error(now)!!.total
        assertTrue(after - before in 50.0..58.0, "grew ${after - before}")
    }

    @Test fun followsAChangedTimecode() {
        for (jump in listOf(3_600_000.0, -3_600_000.0, 400.0, -400.0)) Rig(Rate.F25, 3).run {
            run(10_000.0); sim.jam(jump); run(6000.0)
            var ok = true; run(1000.0) { _, a, e -> if (abs(a) > e) ok = false }
            assertTrue(ok, "jump $jump"); assertEquals(1, clock.jumps, "jump $jump")
        }
    }

    @Test fun badLinkIsNotTakenForAChangedTimecode() = Rig(Rate.F25, 5).run { sim.loss = .6; run(60_000.0); assertEquals(0, clock.jumps) }

    @Test fun passesMidnight() = Rig(Rate.F2997D, 1, Rate.F2997D.index(23, 59, 50, 0)).run {
        run(5000.0); run(20_000.0) { _, a, e -> assertTrue(abs(a) <= e + 5) }
        assertEquals(0, clock.jumps); assertTrue(clock.rate.text(clock.index(now)).startsWith("00:00:1"))
    }

    @Test fun dropFrameNumbers() {
        val d = Rate.F2997D
        assertEquals("00:01:00;02", d.text(d.index(0, 0, 59, 29) + 1))
        assertEquals("00:10:00;00", d.text(d.index(0, 9, 59, 29) + 1))
        for (r in Rate.entries) for (i in 0 until r.perDay step 997) {
            val p = r.text(i).split(':', ';').map { it.toInt() }
            assertEquals(i, r.index(p[0], p[1], p[2], p[3]))
        }
    }

    @Test fun calibrationMovesTheTimecode() = Rig(Rate.F25, 1).run {
        run(5000.0); val i = clock.index(now); clock.calibrationMs = 80.0; assertEquals(i + 2, clock.index(now))
    }
}
