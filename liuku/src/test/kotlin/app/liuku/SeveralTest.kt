package app.liuku

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import app.liuku.core.*
import io.github.f8ncontrol.core.*
import org.junit.Assert.*
import org.junit.Test
import org.robolectric.annotation.Config

/** Several recorders with one REC button: docs/design-brief/multi-recorder.html. */
abstract class SeveralBase : ScreenBase() {
    protected val f2 get() = listOf("simulated-1", "simulated-2", "simulated-3").map { m.simulatedMate(it)!! }
    protected fun four() { start(); repeat(3) { m.offered.first().let { (k, n) -> m.offer(k, n) } }; m.nameMate("simulated-1", "Anna"); m.nameMate("simulated-2", "Erik"); run(1000) }
    protected fun rolls() = m.crewView.members.map { it.roll }
    protected fun holdStop() { node("Stop").performTouchInput { down(center) }; run(1100); node("Stop").performTouchInput { up() }; run(500) }
    protected fun says(text: String) = rule.onNodeWithText(text, useUnmergedTree = true).assertIsDisplayed()
    /** Also when it is scrolled out of sight. Scrolling would wait for a clock that the test holds. */
    protected fun SemanticsNodeInteraction.hit() { performSemanticsAction(SemanticsActions.OnClick) }
    protected fun tapTile(l: String) { node("Recorder $l").performClick(); run(300) }
}

class SeveralTest : SeveralBase() {
    @Test fun oneRecorderLooksAsBefore() { start(); record(); assertFalse(m.several); rule.onAllNodesWithContentDescription("Recorder F8n").assertCountEquals(0); holdStop(); assertTrue(m.takes.last().parts.isEmpty()) }

    @Test fun everythingFits() {
        four()
        (listOf("F8n", "A", "B", "C").map { "Recorder $it" } + (1..8).map { "Channel $it" } + listOf("Record", "Stop", "False take", "Recording time left")).forEach { node(it).assertIsDisplayed() }
        node("Recorder A").assertWidthIsAtLeast(androidx.compose.ui.unit.Dp(48f)).assertHeightIsAtLeast(androidx.compose.ui.unit.Dp(48f))
        says("4 ready"); shot("several-ready")
        m.choose(Layout.GRID); run(200); shot("several-grid"); val top = { n: Int -> node("Channel $n").getUnclippedBoundsInRoot().top }
        assertEquals("one row when two do not fit", top(1), top(8)); m.removeMate("simulated-1"); m.removeMate("simulated-2"); m.removeMate("simulated-3"); run(200); assertTrue("two rows again", top(8) > top(1))
    }

    @Test fun oneRecStartsAll() {
        four(); node("Record").performClick(); run(250); assertEquals(1, m.crewView.rolling); shot("several-starting")
        run(500); assertTrue(m.crewView.all); says("All 4 rolling"); assertEquals("one buzz when all record", 1, buzzes); shot("several-rolling")
        m.choose(Theme.RED); shot("several-rolling-red"); m.choose(Theme.WHITE); shot("several-rolling-white")
        holdStop(); assertEquals(List(4) { Roll.STOPPED }, rolls()); assertEquals(2, buzzes); assertEquals(4, m.takes.last().parts.size)
    }

    @Test fun oneDoesNotStart() {
        four(); f2[0].refuseRec = true; tap("Record"); run(2500)
        says("3 of 4"); says("A did not start. Tap its tile to try again."); assertEquals("once for all, or twice for a missing one", 2, buzzes); shot("several-one-missing")
        m.choose(Theme.RED); shot("several-one-missing-red"); m.choose(Theme.BLACK)
        f2[0].refuseRec = false; run(3000); assertEquals(0, f2[0].takes)
        tapTile("A"); shot("several-one"); rule.onNodeWithText("Start only this").performClick(); run(500); assertTrue(m.crewView.all); node("Stop").assertIsDisplayed()
        tapTile("A"); holdStop(); assertEquals(0, m.crewView.rolling); assertEquals(Part.Has.RECORDED, m.takes.last().parts[1].has)
    }

    @Test fun lostContactWithOne() {
        four(); tap("Record"); run(1000); f2[1].linkUp = false; run(4000)
        says("No contact with B. It may still be recording."); says("3 of 4"); assertFalse(m.view.lost); shot("several-lost")
        holdStop(); assertEquals(listOf(Roll.STOPPED, Roll.STOPPED, Roll.MAY_BE_RECORDING, Roll.STOPPED), rolls()); assertEquals(Part.Has.LOST, m.takes.last().parts[2].has)
        assertFalse(m.recording); f2[1].linkUp = true; run(2000); assertEquals(Roll.ROLLING, rolls()[2]); assertTrue(m.canStop); holdStop(); assertEquals(Rolling.STOPPED, f2[1].rolling)
    }

    @Test fun lostContactWithTheMainRecorder() {
        four(); tap("Record"); run(1000); sim.linkUp = false; run(4000)
        assertTrue(m.view.lost); assertEquals(3, m.crewView.rolling); assertTrue(m.canStop); assertNull(m.elapsed); shot("several-main-lost")
        holdStop(); assertTrue(f2.all { it.rolling == Rolling.STOPPED }); assertEquals(1, m.takes.size); assertEquals(4, m.takes.last().number)
        tap("Record"); run(3000); assertEquals("the others can start without it", 3, m.crewView.rolling)
    }

    @Test fun nobodyStarts() {
        four(); sim.ignoreRec = true; f2.forEach { it.refuseRec = true }; tap("Record"); run(5000)
        says("REC not confirmed"); says("0 of 4"); assertTrue(m.canRec); assertFalse(m.recording); assertTrue(m.takes.isEmpty()); shot("several-none")
    }

    @Test fun withoutTheMainRecorderTheTakeIsStillKept() {
        four(); sim.ignoreRec = true; tap("Record"); run(5000)
        assertEquals(3, m.crewView.rolling); assertTrue(m.recording); assertTrue((m.elapsed ?: 0) >= 2); shot("several-without-main")
        assertEquals(1, m.takes.size); assertNull("the main recorder has no number for it", m.takes[0].number); assertEquals(Part.Has.MISSING, m.takes[0].parts[0].has)
    }

    @Test fun rollsAllTheTime() {
        four(); tapTile("C"); rule.onNodeWithText("Rolls continuously").hit(); run(100); rule.onNodeWithText("Start only this").hit(); run(3000); tapTile("C")
        says("No take"); assertFalse(m.recording); assertTrue(m.canRec); shot("several-continuous")
        tap("Record"); run(1000); assertTrue(m.crewView.all); assertEquals(3, m.takes.last().parts[3].from); holdStop(); assertEquals(Rolling.RECORDING, f2[2].rolling); assertEquals(1, f2[2].takes)
        tap("Notes"); tap("Notes"); tap("Record"); run(1000); holdStop(); tap("Notes"); shot("several-takes")
    }

    @Test fun oneDoesNotStop() { four(); tap("Record"); run(1000); f2[1].refuseStop = true; holdStop(); run(6000); says("B did not stop"); assertTrue(m.canStop); assertFalse(m.canRec); shot("several-no-stop") }

    @Test fun addNameAndRemove() {
        start(); tap("Settings"); rule.onNodeWithText("Add or change recorders").hit(); run(300); rule.onNodeWithText("Simulated F2-BT").performClick(); run(1000); assertTrue(m.several); shot("several-add")
        tapTile("A"); node("Letter C").hit(); run(300); assertEquals(listOf("F8n", "C"), m.crewView.members.map { it.label }); tapTile("C"); shot("several-two")
        tapTile("C"); rule.onNodeWithText("Remove from this session").hit(); run(300); assertFalse(m.several); node("Channel 1").assertIsDisplayed()
    }

    @Test fun lockedDuringATake() { four(); f2[0].refuseRec = true; tap("Record"); run(2500); m.toggle(Panel.RECORDERS); assertNull(m.panel); m.follow("simulated-2", Follow.ROLLS); m.removeMate("simulated-2"); assertEquals(4, m.crewView.members.size); assertEquals(Follow.REC, m.crewView.members[2].follow) }

    @Test fun theMixerStartsAll() {
        four(); m.plug("SMC-Mixer"); run(100); m.surface(SurfaceEvent.Button(Smc.REC)); run(1000); assertTrue(m.crewView.all)
        m.surface(SurfaceEvent.Button(Smc.PLAY)); run(300); assertTrue(m.crewView.all); m.surface(SurfaceEvent.Button(Smc.STOP)); run(1000); assertEquals(0, m.crewView.rolling)
    }

    @Test fun disturbanceOnASmallRecorder() {
        four(); f2[1].refuseRec = true; tap("Record"); run(4000); tap("Disturbances"); m.disturbNow(); run(100); m.picking = m.take!!.disturbances[0].id; run(300)
        node("Recorder A").let { } ; rule.onAllNodesWithContentDescription("Recorder A").onLast().performTouchInput { down(center); up() }; run(300)
        assertEquals(setOf(11), m.take!!.disturbances[0].channels); rule.onNodeWithText("OK").assertIsDisplayed(); shot("several-picker")
    }

    @Test fun theSlateSaysWhoIsMissing() {
        four(); m.mixer = false; f2[0].refuseRec = true; tap("Record"); run(2500); m.openSlate(); run(300); says("3 of 4, not A"); shot("several-slate-missing")
        f2[0].refuseRec = false; m.startOnly("simulated-1"); run(500); shot("several-slate"); says("● ALL 4 ROLLING")
    }
}

@Config(qualifiers = "w780dp-h360dp-land-420dpi")
class SeveralSidewaysTest : SeveralBase() {
    @Test fun everythingFits() { four(); tap("Record"); run(1000); (listOf("F8n", "A", "B", "C").map { "Recorder $it" } + listOf("Channel 1", "Channel 8", "Record", "Stop")).forEach { node(it).assertIsDisplayed() }; shot("several-sideways"); m.mixer = false; m.openSlate(); run(300); says("● ALL 4 ROLLING"); shot("several-slate-sideways") }
}

@Config(qualifiers = "sv-w360dp-h800dp-port-420dpi")
class SeveralSwedishTest : SeveralBase() {
    @Test fun textsFit() {
        start(); repeat(3) { m.offered.first().let { (k, n) -> m.offer(k, n) } }; run(1000); f2[0].refuseRec = true; m.rec(); run(1000); f2[1].linkUp = false; run(4000); shot("several-swedish")
        m.toggleMate("simulated-1"); shot("several-swedish-one")
    }
}
