package app.liuku

import android.content.Intent
import androidx.compose.ui.test.*
import app.liuku.core.*
import io.github.f8ncontrol.core.Midi
import org.junit.Assert.*
import org.junit.Test

/** Våg may only run beside a simulator that stands still, and nothing may reach a recorder meanwhile. */
class BreakTest : ScreenBase() {
    private var idle = true; private var left = 0; private var opened = 0; private var closed = 0
    private fun begin() {
        m.links = object : Links {
            override val idle get() = this@BreakTest.idle
            override fun find() = Unit
            override fun connect(address: String) = Unit
            override fun simulate() = Unit
            override fun leave() { left++ }
            override fun letGo() = Unit
            override fun seek(on: Boolean) = Unit
            override fun add(address: String, name: String) = Unit
            override fun forget(address: String) = Unit
            override fun shareLog() = Intent()
            override fun shareReport(csv: String) = Intent()
            override fun shareText(text: String) = Intent()
        }
        m.openBreak = { opened++ }; m.closeBreak = { closed++ }; start()
    }
    private fun ask() { m.rest() }
    private fun toTheEnd() { rule.onAllNodes(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.ScrollBy)).onLast().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 9000f) }; run(1000) }
    private fun press() { rule.onNodeWithText("on a break?").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); run(100) }

    @Test fun theWayInIsAtTheBottomOfSettings() {
        begin(); tap("Settings")
        toTheEnd(); rule.onNodeWithText("on a break?").assertIsDisplayed(); shot("break-entry")
        press()
        assertEquals(1, opened); assertTrue(m.resting)
        m.breakOver(); run(100)
        assertFalse(m.resting); assertNull(m.panel); assertEquals(1, left); assertEquals(0, closed)
    }
    @Test fun saysWhyWhenItMayNotOpen() {
        begin(); idle = false; tap("Settings")
        toTheEnd(); press()
        rule.onNodeWithText("Try without a recorder", substring = true).assertExists()
        assertEquals(0, opened); assertEquals(0, left)
    }
    @Test fun refusedWhenAnythingIsInTheWayOrUnknown() {
        begin(); assertTrue(m.mayRest)
        fun no(why: String) { assertFalse(why, m.mayRest); ask(); assertFalse(why, m.resting) }
        idle = false; no("a real recorder is looked for"); idle = true
        m.setup = Setup.Start; no("start"); m.setup = Setup.Connecting; no("connecting"); m.setup = null
        sim.linkUp = false; run(4000); no("lost contact"); sim.linkUp = true; run(1000); assertTrue(m.mayRest)
        m.session.play(Command.Play); run(400); no("playing"); m.session.play(Command.Play); run(400); assertTrue(m.mayRest)
        m.rec(); no("REC pressed"); run(400); no("recording"); m.stop(); no("STOP pressed"); run(400); assertTrue(m.mayRest)
        m.openSlate(); no("slate"); m.closeSlate()
        m.links = null; no("unknown"); assertEquals(0, opened)
    }
    @Test fun aRealDriverIsNeverEnough() {
        begin(); m.use(object : RecorderDriver by SimulatedDriver() { override val simulated = false }); run(1000)
        assertFalse(m.mayRest); ask(); assertEquals(0, opened)
    }
    @Test fun nothingIsSentDuringABreak() {
        begin(); ask(); val fader = m.view.recorder.channels[0].fader
        m.rec(); m.receive(Midi(Midi.Kind.NOTE, 0, 95, 127)); m.receive(Midi(Midi.Kind.BEND, 0, 0, 100)); run(1000)
        assertFalse(m.view.recording); assertEquals(fader, m.view.recorder.channels[0].fader); assertTrue(m.resting)
        m.breakOver(); m.rec(); run(400); assertTrue(m.view.recording)
    }
    @Test fun anyChangeEndsTheBreakAtOnce() {
        begin()
        listOf<Pair<() -> Unit, () -> Unit>>({ sim.send(Command.Rec) } to { sim.send(Command.Stop) }, { sim.linkUp = false } to { sim.linkUp = true },
            { idle = false } to { idle = true }, { m.setup = Setup.Connecting } to { m.setup = null }).forEachIndexed { i, (change, back) ->
            run(4000); ask(); assertTrue("$i", m.resting); change(); run(4000)
            assertFalse("$i", m.resting); assertEquals(i + 1, closed); back(); run(4000)
            assertFalse("never opens again by itself", m.resting)
        }
        assertEquals(0, left)
    }
}
