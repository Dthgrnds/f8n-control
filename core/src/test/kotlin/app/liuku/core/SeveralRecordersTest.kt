package app.liuku.core

import kotlin.test.*

/** One F8n Pro and three F2-BTs, each with a [Session] of its own. */
class SeveralRecordersTest {
    private val main = SimulatedDriver()
    private val f2 = List(3) { SimulatedF2(seed = it) }
    private val a = f2[0]
    private val sessions = (listOf<RecorderDriver>(main) + f2).map(::Session)
    private var t = 0L
    private fun run(ms: Long) { val end = t + ms; while (t < end) { t += 50; sessions.forEach { it.poll(t) } } }
    private fun rec() = sessions.forEach { it.rec() }
    private fun rolling() = sessions.map { it.view.recorder.device.rolling }
    private val all = List(4) { Rolling.RECORDING }

    @Test fun eachRecorderConfirmsForItself() {
        run(1000); rec()
        assertTrue(rolling().none { it == Rolling.RECORDING }, "a press is no proof")
        run(300); assertEquals<List<Rolling?>>(all, rolling())
        sessions.forEach { it.stop() }; run(300)
        assertEquals<List<Rolling?>>(List(4) { Rolling.STOPPED }, rolling())
    }

    @Test fun levelAndNameBelongToTheChannelAndTheRestToTheDevice() {
        run(1000)
        assertEquals(listOf(8, 1, 1, 1), sessions.map { it.view.recorder.channels.size })
        a.percent = 7; a.minutesLeft = 20; run(100)
        assertEquals(listOf<Int?>(82, 7, 90, 90), sessions.map { it.view.recorder.device.power?.percent })
        assertEquals(listOf<Int?>(754, 20, 600, 600), sessions.map { it.view.recorder.device.minutesLeft })
        assertEquals(3, sessions.drop(1).map { it.view.recorder.channels[0].meter }.toSet().size, "each its own level")
    }

    @Test fun aRefusedRecIsToldAndNeverSentAgain() {
        a.refuseRec = true; run(1000); rec(); run(1700)
        assertEquals(listOf(Answer.NONE, Answer.MISSING, Answer.NONE, Answer.NONE), sessions.map { it.view.rec })
        assertEquals(Rolling.STOPPED, rolling()[1])
        a.refuseRec = false; run(5000); assertEquals(0, a.takes)
    }

    @Test fun losingOneLeavesTheOthersAloneAndItGoesOnRecording() {
        run(1000); rec(); run(300)
        a.linkUp = false; run(100)
        assertEquals(listOf(Link.GOOD, Link.LOST, Link.GOOD, Link.GOOD), sessions.map { it.view.recorder.device.link })
        assertEquals(listOf(Rolling.RECORDING, null, Rolling.RECORDING, Rolling.RECORDING), rolling())
        assertNull(sessions[1].view.recorder.power); assertNull(sessions[1].view.recorder.channels[0].meter)
        sessions.forEach { it.stop() }; run(5000)
        assertEquals(Rolling.RECORDING, a.rolling, "STOP never reached it")
        a.linkUp = true; run(1000)
        assertEquals(Rolling.RECORDING, rolling()[1]); assertEquals(1, a.takes)
        assertTrue(sessions[1].view.recorder.elapsedSeconds!! >= 5, "the time went on")
    }

    @Test fun ifRecIsAToggleItIsNotSentUnlessItIsKnownToStandStill() {
        a.toggle = true; run(1000); a.pressRec(); run(100)
        rec(); run(1000); assertEquals(Rolling.RECORDING, a.rolling, "already recording: a REC would have stopped it")
        a.linkUp = false; run(200); rec(); a.linkUp = true
        run(200); assertNull(rolling()[1]); rec()
        run(2000); assertEquals(Rolling.RECORDING, a.rolling); assertEquals(1, a.takes)
    }

    @Test fun anEmptyBatteryEndsTheRecordingAndTheContact() {
        run(1000); rec(); run(300); a.percent = 3; run(100)
        assertEquals(Rolling.RECORDING, rolling()[1]); assertEquals(3, sessions[1].view.recorder.power?.percent)
        a.percent = 0; run(100)
        assertEquals(Link.LOST, sessions[1].view.link); assertNull(rolling()[1]); assertEquals(Rolling.STOPPED, a.rolling)
        assertEquals(Rolling.RECORDING, rolling()[0])
    }

    @Test fun aFullCardEndsOnlyItsOwnRecording() {
        run(1000); rec(); run(300); a.minutesLeft = 0; run(100)
        assertEquals(listOf<Rolling?>(Rolling.RECORDING, Rolling.STOPPED, Rolling.RECORDING, Rolling.RECORDING), rolling())
    }

    @Test fun itsOwnButtonsAreSeen() {
        run(1000); a.pressRec(); run(100); assertEquals(Rolling.RECORDING, rolling()[1]); assertEquals(Rolling.STOPPED, rolling()[0])
        a.pressStop(); run(100); assertEquals(Rolling.STOPPED, rolling()[1])
    }
}
