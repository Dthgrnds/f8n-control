package app.liuku.core

import kotlin.random.Random
import kotlin.test.*

class CrewTest {
    private val f8 = SimulatedDriver()
    private val f2 = List(3) { SimulatedF2(seed = it) }
    private val a = f2[0]
    private val crew = Crew(listOf(Member("F8n", Session(f8))) + f2.mapIndexed { i, d -> Member("ABC"[i].toString(), Session(d)) })
    private val memberA = crew.members[1]
    private var t = 0L
    private fun run(ms: Long) { val end = t + ms; while (t < end) { t += 50; crew.poll(t) } }
    private fun rolls() = crew.members.map { it.roll }

    @Test fun mainStartsFirstAndEachConfirms() {
        run(1000); crew.rec(); assertEquals(List(4) { Roll.STARTING }, rolls()); assertEquals(0, crew.rolling)
        run(200); assertEquals(Roll.ROLLING, crew.main.roll); assertEquals(1, crew.rolling); assertFalse(crew.allRolling)
        run(300); assertTrue(crew.allRolling); assertEquals(setOf("F8n", "A", "B", "C"), crew.take!!.started)
        crew.stop(); run(300); assertEquals(List(4) { Roll.STOPPED }, rolls()); assertNull(crew.take)
    }

    @Test fun threeOfFour() {
        a.refuseRec = true; run(1000); crew.rec(); run(2500)
        assertEquals(3, crew.rolling); assertEquals(Roll.NOT_CONFIRMED, memberA.roll); assertEquals(setOf("F8n", "B", "C"), crew.take!!.started)
        a.refuseRec = false; run(5000); assertEquals(0, a.takes, "never by itself"); crew.start(memberA); run(300); assertTrue(crew.allRolling)
    }

    @Test fun aMainRecorderThatRefusesDoesNotHoldTheOthersBack() {
        f8.ignoreRec = true; run(1000); crew.rec(); run(1000); assertEquals(0, crew.rolling); run(1000); assertEquals(3, crew.rolling); assertEquals(Roll.NOT_CONFIRMED, crew.main.roll)
    }

    @Test fun recIsReadyAgainWhenNobodyStarted() {
        f8.ignoreRec = true; f2.forEach { it.refuseRec = true }; run(1000); crew.rec(); run(500); assertNotNull(crew.take)
        run(4000); assertNull(crew.take); assertEquals(List(4) { Roll.NOT_CONFIRMED }, rolls())
        f8.ignoreRec = false; f2.forEach { it.refuseRec = false }; run(2000); assertEquals(0, crew.rolling, "never by itself")
        crew.rec(); run(1000); assertTrue(crew.allRolling)
    }

    @Test fun stopWhileTheOthersAreAnswering() {
        run(1000); crew.rec(); run(250); assertEquals(Roll.STARTING, memberA.roll); crew.stop(); run(3000)
        assertEquals(listOf(1, 1, 1), f2.map { it.takes }); assertEquals(List(4) { Roll.STOPPED }, rolls()); assertFalse(crew.canStop); assertTrue(crew.canRec)
    }

    @Test fun oneDoesNotStop() {
        run(1000); crew.rec(); run(1000); a.refuseStop = true; crew.stop(); run(100); assertEquals(Roll.STOPPING, memberA.roll)
        run(6000); assertEquals(Roll.NOT_STOPPED, memberA.roll); assertTrue(crew.running); assertFalse(crew.canRec); assertTrue(crew.canStop)
        a.refuseStop = false; run(2000); assertEquals(Roll.NOT_STOPPED, memberA.roll, "never by itself"); crew.stop(); run(500); assertFalse(crew.running); assertTrue(crew.canRec)
    }

    @Test fun whoHasTheTake() {
        crew.members[3].follow = Follow.ROLLS; a.refuseRec = true; run(1000); crew.start(crew.members[3]); run(3000); crew.rec(); run(2500)
        f2[1].linkUp = false; run(4000)
        assertEquals(listOf(Part("F8n", Part.Has.RECORDED), Part("A", Part.Has.MISSING), Part("B", Part.Has.LOST), Part("C", Part.Has.RECORDED, 2)), crew.parts())
        assertEquals(2, crew.view().rolling); crew.stop(); run(500)
        assertEquals(Roll.STOPPED, memberA.roll, "the old warning is gone"); assertFalse(crew.running, "B is unknown, but the take is over"); assertEquals(Roll.MAY_BE_RECORDING, crew.members[2].roll)
    }

    @Test fun recOnTheRecorderItself() {
        run(1000); a.pressRec(); run(200); assertTrue(crew.running); assertTrue(crew.canRec); crew.rec(); run(1000); assertTrue(crew.allRolling); assertEquals(1, a.takes)
        crew.stop(); run(500); assertFalse(crew.running)
    }

    @Test fun stopBeforeTheOthersHaveStarted() {
        f8.slow = true; run(1000); crew.rec(); run(300); crew.stop(); run(5000)
        assertEquals(listOf(0, 0, 0), f2.map { it.takes }, "nobody starts after STOP")
    }

    @Test fun lostContactSaysThatItMayBeRecording() {
        run(1000); f2[1].linkUp = false; run(100); assertEquals(Roll.UNKNOWN, crew.members[2].roll)
        crew.rec(); run(500); assertEquals(3, crew.rolling)
        a.linkUp = false; run(100); assertEquals(Roll.MAY_BE_RECORDING, memberA.roll); assertEquals(Roll.ROLLING, crew.main.roll); assertEquals(2, crew.rolling)
        f2[1].linkUp = true; a.linkUp = true; run(2000); assertEquals(Roll.ROLLING, memberA.roll); assertEquals(1, a.takes)
        assertEquals(0, f2[1].takes, "a late REC is never sent when contact returns"); assertEquals(Roll.STOPPED, crew.members[2].roll)
    }

    @Test fun oneThatRollsAllTheTimeIsOnlyMarked() {
        memberA.follow = Follow.ROLLS; run(1000); crew.start(memberA); run(5000)
        crew.rec(); run(1000); assertTrue(crew.allRolling); assertEquals(mapOf("A" to 4), crew.take!!.marks); assertEquals(setOf("F8n", "B", "C"), crew.take!!.started)
        crew.stop(); run(1000); assertEquals(Rolling.RECORDING, a.rolling); assertEquals(1, a.takes)
        crew.rec(); assertEquals(mapOf("A" to 6), crew.take!!.marks); crew.stop(); run(300); crew.end(memberA); run(300); assertEquals(Rolling.STOPPED, a.rolling)
    }

    @Test fun aToggleIsNeverPressedByMistake() {
        f2.forEach { it.toggle = true }; run(1000); a.pressRec(); run(100)
        crew.rec(); crew.rec(); run(1000); assertTrue(crew.allRolling); assertEquals(listOf(1, 1, 1), f2.map { it.takes })
    }

    /** The acceptance test, with pretend recorders: no wrong state for more than 2 s with a working link. */
    @Test fun fiftyTakesWithBadLuck() {
        val r = Random(4); val wrong = IntArray(4)
        fun actual(i: Int) = if (i == 0) f8.state.rolling == Rolling.RECORDING else f2[i - 1].rolling == Rolling.RECORDING
        fun step(ms: Long) { val end = t + ms; while (t < end) { run(50); crew.members.forEachIndexed { i, m -> val ok = !m.session.driver.connected || m.roll == Roll.UNKNOWN || (m.roll == Roll.ROLLING) == actual(i); wrong[i] = if (ok) 0 else wrong[i] + 50; assertTrue(wrong[i] <= 2000, "recorder $i at $t") } } }
        step(1000)
        repeat(50) {
            crew.rec(); step(r.nextLong(300, 4000))
            if (r.nextInt(4) == 0) f2[r.nextInt(3)].let { d -> d.linkUp = false; step(r.nextLong(100, 3000)); d.linkUp = true; step(1000) }
            if (r.nextInt(5) == 0) { f2[r.nextInt(3)].pressStop(); step(300) }
            crew.stop(); step(r.nextLong(500, 1500))
            assertEquals(0, crew.rolling, "after take $it"); assertTrue(f2.none { d -> d.rolling == Rolling.RECORDING })
        }
        assertTrue(f2.all { it.takes in 40..50 })
    }
}
