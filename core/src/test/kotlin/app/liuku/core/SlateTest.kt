package app.liuku.core

import kotlin.test.*

class SlateTest {
    private val slate = Slate()
    private val f8n = SimRecorder(Rate.F25)
    private var now = 0.0
    private fun run(ms: Double, linked: Boolean = true) {
        val end = now + ms; var ask = now
        while (now < end) {
            now += 10
            f8n.arrivals(now).forEach { (at, i) -> if (linked) i.toInt().let { slate.sample(at, it / 90_000, it / 1500 % 60, it / 25 % 60, it % 25) } }
            if (linked && now >= ask) { ask += 1000; slate.ping(now); slate.pong(now + 20) }
            slate.shown(now)
        }
    }

    @Test fun nothingIsShownBeforeTheRateIsKnown() { run(5000.0); assertEquals(Slate.BLANK, slate.shown(now).timecode); assertEquals(SlateState.NONE, slate.shown(now).state) }

    @Test fun followsTheRecorder() {
        slate.rate(Rate.F25); run(1000.0); assertEquals(SlateState.SYNCING, slate.shown(now).state); run(19_000.0)
        val s = slate.shown(now); assertEquals(SlateState.SYNCED, s.state)
        val parts = s.timecode.split(':').map { it.toInt() }
        assertTrue(kotlin.math.abs(Rate.F25.index(parts[0], parts[1], parts[2], parts[3]) - f8n.truth(now)) <= 1, s.timecode); assertTrue(s.error!!.matches(Regex("""±[12]?\d ms · 0\.\d\d frame""")), s.error)
    }

    @Test fun clapFreezesTheMomentOfTheSound() {
        slate.rate(Rate.F25); run(10_000.0); val before = slate.shown(now)
        assertTrue(slate.press(now, 100.0)); val at = now; val still = slate.frozen
        assertNotEquals(before.timecode, still); assertFalse(slate.shown(at).flash); assertTrue(slate.shown(at + 90).flash); assertFalse(slate.shown(at + 160).flash)
        run(500.0); assertFalse(slate.press(now, 100.0)); assertEquals(still, slate.shown(now).timecode, "a bounce does not start it again")
        run(500.0); assertFalse(slate.press(now, 100.0), "no sound when it runs on"); assertNull(slate.frozen); assertNotEquals(still, slate.shown(now).timecode)
    }

    @Test fun runsOnWithoutContactAndSurvivesReconnection() {
        slate.rate(Rate.F25); run(10_000.0); run(120_000.0, linked = false)
        val s = slate.shown(now); assertEquals(SlateState.ALONE, s.state); assertEquals(2, s.aloneMinutes)
        slate.rate(Rate.F25); run(500.0); assertEquals(SlateState.SYNCING, slate.shown(now).state); run(3500.0); assertEquals(SlateState.SYNCED, slate.shown(now).state)
    }

    @Test fun wrongRateIsAdmitted() { slate.rate(Rate.F24); run(5000.0); assertEquals(SlateState.RATE, slate.shown(now).state); assertEquals(0, slate.shown(now).trust) }

    private val told = mutableListOf<Pair<Drift, Double>>()
    private fun alone(ms: Double) { now += ms; f8n.silent(now) }

    @Test fun driftIsToldAfterAnAbsence() {
        f8n.ppm = 10.0; slate.onDrift = { d, e -> told += d to e }; slate.rate(Rate.F25); run(20_000.0); alone(2 * 3_600_000.0)
        assertEquals(SlateState.ALONE, slate.shown(now).state); val before = slate.shown(now).timecode; run(1000.0); assertTrue(slate.measuring)
        assertEquals(before.take(5), slate.shown(now).timecode.take(5), "runs on meanwhile"); run(15_000.0); assertFalse(slate.measuring)
        val (d, estimate) = told.single(); assertEquals(-72.0, d.driftMs, d.uncertainMs); assertEquals(-10.0, d.ppm, 2.0); assertTrue(estimate > 216)
        val r = DriftReport("2026-12-31 10:00", d, estimate); assertEquals(r, DriftReport.of(r.line())); assertNull(DriftReport.of(""))
        alone(20_000.0); run(20_000.0); assertEquals(1, told.size, "a short silence is not worth a report")
    }

    @Test fun driftSurvivesThatTheAppIsClosed() {
        slate.rate(Rate.F25); run(20_000.0); val a = slate.anchor()!!; alone(3_600_000.0); val shown = slate.shown(now).timecode
        val again = Slate(); again.onDrift = { d, e -> told += d to e }; again.resume(a); assertEquals(shown, again.shown(now).timecode); assertEquals(SlateState.ALONE, again.shown(now).state); assertFalse(again.measuring)
        val until = now + 16_000; var ask = now
        while (now < until) { now += 10; f8n.arrivals(now).forEach { (at, i) -> i.toInt().let { again.sample(at, it / 90_000, it / 1500 % 60, it / 25 % 60, it % 25) } }; if (now >= ask) { ask += 1000; again.ping(now); again.pong(now + 20) } }
        assertEquals(3_600_000.0, told.single().first.awayMs, 2000.0)
    }

    @Test fun aKnownDriftIsTakenAway() {
        val curve = DriftCurve(List(3) { CurvePoint(22.0 + it, 0.0, -20.0, 1.0) }); val start = now
        f8n.ppm = 20.0; slate.onDrift = { d, e -> told += d to e }; slate.rate(Rate.F25); run(20_000.0); slate.correct(now) { error("not while there is contact") }; alone(4 * 3_600_000.0)
        fun off() = slate.shown(now).timecode.split(':').map { it.toInt() }.let { Rate.F25.index(it[0], it[1], it[2], it[3]) - f8n.truth(now) }
        assertTrue(off() <= -6, "${off()}"); val wide = slate.shown(now).error!!
        slate.correct(now) { since -> Correction(curve, (0..24).map { Reading(since + it * 600_000, 23.0, 0.0) }, since) }
        assertTrue(kotlin.math.abs(off()) <= 1, "${off()}"); assertNotEquals(wide, slate.shown(now).error)
        run(16_000.0); val (d, estimate) = told.single(); assertEquals(-20.0, d.ppm, 2.0, "measured as before"); assertEquals(-288.0, slate.correctedMs, 8.0); assertTrue(kotlin.math.abs(d.driftMs - slate.correctedMs) < estimate); assertEquals(d.awayMs, slate.absence.second - slate.absence.first, 1e-6)
        assertTrue(start < now)
    }

    @Test fun anotherRateOrRecorderGivesNoReport() {
        slate.onDrift = { d, e -> told += d to e }; slate.rate(Rate.F25); run(20_000.0); alone(3_600_000.0); slate.reset(); slate.rate(Rate.F25); run(20_000.0); assertTrue(told.isEmpty())
        alone(3_600_000.0); slate.rate(Rate.F24); slate.rate(Rate.F25); run(20_000.0); assertTrue(told.isEmpty())
    }

    @Test fun rateSetByHand() {
        slate.rate(Rate.F25); slate.manual = Rate.F2997; run(5000.0); assertEquals(SlateState.DIFFERS, slate.shown(now).state); assertEquals(0, slate.shown(now).trust)
        slate.manual = null; run(5000.0); assertEquals(SlateState.SYNCED, slate.shown(now).state)
        val alone = Slate(); alone.manual = Rate.F25; alone.sample(0.0, 10, 0, 0, 0); assertEquals("10:00:00:00", alone.shown(0.0).timecode.take(11).let { if (it.startsWith("10:00:00") || it.startsWith("09:59")) "10:00:00:00" else it })
    }

    @Test fun clapsCanBeStored() { val c = Clap("2026-12-31", "10:00:00:00", "12A", "4", "±12 ms"); assertEquals(c, Clap.of(c.line())); assertNull(Clap.of("")) }
}
