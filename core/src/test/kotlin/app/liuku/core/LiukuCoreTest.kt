package app.liuku.core

import kotlin.test.*

class LiukuCoreTest {
    private val sim = SimulatedDriver()
    private val session = Session(sim)
    private var t = 0L
    private fun run(ms: Long): View { val end = t + ms; while (t < end) { t += 50; session.poll(t) }; return session.view }

    @Test fun recordingIsShownOnlyAfterTheRecorderConfirms() {
        run(500); session.rec()
        assertFalse(session.view.recording)
        assertFalse(run(100).recording)
        val v = run(200)
        assertTrue(v.recording); assertEquals(4, v.recorder.take); assertEquals(Answer.NONE, v.rec)
    }

    @Test fun slowAnswerIsShownAsWaiting() {
        sim.slow = true
        run(500); session.rec(); assertEquals(Answer.PRESSED, session.view.rec)
        assertEquals(Answer.PRESSED, run(50).rec)
        val v = run(100); assertEquals(Answer.WAITING, v.rec); assertFalse(v.recording)
        session.rec() // an impatient second tap sends nothing
        val done = run(1000); assertTrue(done.recording); assertEquals(Answer.NONE, done.rec)
        assertEquals(4, run(1000).recorder.take)
        session.stop(); assertEquals(Answer.WAITING, run(150).stop)
        val stopped = run(1000); assertFalse(stopped.recording); assertEquals(Answer.NONE, stopped.stop)
    }

    @Test fun unconfirmedStopWarnsWhileItGoesOnShowingTheRecording() {
        run(500); session.rec(); run(500); sim.ignoreStop = true; session.stop()
        assertEquals(Answer.WAITING, run(2900).stop)
        val v = run(200); assertEquals(Answer.MISSING, v.stop); assertTrue(v.recording)
        sim.ignoreStop = false; assertTrue(run(3000).recording, "STOP must not be sent again by itself")
        session.stop(); assertFalse(run(500).recording)
    }

    @Test fun unconfirmedRecWarnsAndIsNotResent() {
        sim.ignoreRec = true
        run(500); session.rec()
        assertEquals(Answer.WAITING, run(1400).rec)
        assertEquals(Answer.MISSING, run(200).rec)
        sim.ignoreRec = false
        assertFalse(run(5000).recording, "REC must not be sent again")
    }

    @Test fun lostLinkHidesLiveValuesAndBlocksCommands() {
        run(500); session.rec(); run(500)
        sim.linkUp = false
        val v = run(100)
        assertTrue(v.lost); assertFalse(v.recording); assertFalse(v.canRec)
        assertNull(v.recorder.minutesLeft); assertNull(v.recorder.power); assertTrue(v.recorder.channels.all { it.meter == null })
        session.stop(); sim.linkUp = true
        assertTrue(run(500).recording, "recording went on without the phone")
    }

    @Test fun linkWarnsBeforeItIsLostAndRecoversSlowly() {
        val m = LinkMonitor()
        assertEquals(Link.GOOD, m.update(0, true, -60, 0))
        assertEquals(Link.GOOD, m.update(1000, true, -90, 1000), "one bad reading is not enough")
        assertEquals(Link.CRITICAL, m.update(3100, true, -90, 3100))
        assertEquals(Link.CRITICAL, m.update(3200, true, -60, 3200))
        assertEquals(Link.CRITICAL, m.update(6100, true, -60, 6100))
        assertEquals(Link.GOOD, m.update(6200, true, -60, 6200))
        assertEquals(Link.WEAK, m.update(6700, true, -60, 6200), "gap")
        assertEquals(Link.CRITICAL, m.update(7200, true, -60, 6200))
        assertEquals(Link.LOST, m.update(11200, true, -60, 6200))
    }

    @Test fun signalNearTheLimitDoesNotImproveTheState() {
        val m = LinkMonitor()
        m.update(0, true, -75, 0); assertEquals(Link.WEAK, m.link)
        for (at in 100L..9000L step 100) m.update(at, true, -68, at)
        assertEquals(Link.WEAK, m.link)
        for (at in 9100L..13000L step 100) m.update(at, true, -64, at)
        assertEquals(Link.GOOD, m.link)
    }

    @Test fun alertLevelsFollowTheTable() {
        assertEquals(listOf(0, 1, 1, 2, 3, 4), listOf(61, 60, 31, 30, 15, 5).map(Alert::timeLeft))
        assertEquals(listOf(0, 1, 2, 3, 4), listOf(51, 50, 25, 10, 5).map(Alert::recorder))
        assertEquals(listOf(0, 1, 2, 3, 4), listOf(51, 50, 25, 15, 10).map(Alert::phone))
    }

    @Test fun marksCanBeUndoneAndShareTheNote() {
        run(100); session.mark(NoteMark.NG); run(300); session.mark(NoteMark.ROOM_TONE)
        assertEquals("NG, ROOM TONE", run(300).recorder.note)
        session.mark(NoteMark.NG)
        val v = run(300)
        assertFalse(v.marked(NoteMark.NG)); assertTrue(v.marked(NoteMark.ROOM_TONE))
    }

    @Test fun falseTakeNeedsStop() {
        run(100); session.rec(); run(500); session.falseTake()
        assertEquals(4, run(500).recorder.take)
        session.stop(); run(500); session.falseTake()
        assertEquals(3, run(500).recorder.take)
    }

    @Test fun unarmedChannelWithSignalIsNotEmpty() {
        val v = run(5000)
        assertTrue(6 in v.signal); assertFalse(8 in v.signal)
    }

    @Test fun faderScale() = assertEquals(listOf("Mute", "-48.0", "0.0", "+1.0", "+24.0"), listOf(0, 1, 97, 98, 121).map(::faderDb))
}
