package app.liuku

import android.app.Application
import android.content.Context
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.liuku.core.*
import app.liuku.core.Role
import app.liuku.core.Target
import io.github.f8ncontrol.core.*
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-port-420dpi")
abstract class ScreenBase {
    @get:Rule val rule = createComposeRule()
    protected val sim = SimulatedDriver()
    protected var buzzes = 0
    protected val m by lazy {
        UiModel(sim, ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("t", Context.MODE_PRIVATE)) { buzzes++ }.apply { phone(64, false) }
    }
    private var t = 0L

    protected fun start(own: Boolean = false) { if (!own) { m.choose(Layout.ROW); m.chooseStopHold(1000) }; run(6000, frames = false); rule.mainClock.autoAdvance = false; rule.setContent { LiukuApp(m) }; run(100) }
    /** Moves the recorder's clock and the screen's clock together. */
    protected fun run(ms: Long, frames: Boolean = true) {
        repeat((ms / 50).toInt()) { 
            t += 50; m.tick(t)
            Snapshot.sendApplyNotifications() // the app's main loop does this by itself
            if (frames) rule.mainClock.advanceTimeBy(50)
        }
    }
    protected fun shot(name: String) { run(100); rule.onRoot().captureRoboImage("build/screens/$name.png") }
    protected fun node(label: String) = rule.onNodeWithContentDescription(label)
    protected fun tap(label: String) { node(label).performClick(); run(300) }
    /** Scrolls the open panel. performScrollTo waits for a clock that stands still here. */
    protected fun scroll(dp: Int) { rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollBy)).onLast().performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dp * 2.625f) }; run(600) }
    protected fun record() { tap("Record"); run(300); assertTrue(m.view.recording) }
}

class PortraitTest : ScreenBase() {
    @Test fun everythingFitsWithoutScrolling() {
        start()
        listOf("Disturbances", "Notes", "SD card folders, under construction", "Settings", "Digital slate", "False take", "Record", "Stop",
            "Recording time left", "Phone battery").forEach { node(it).assertIsDisplayed() }
        (1..8).forEach { node("Channel $it").assertIsDisplayed() }
        listOf("Disturbances", "Settings", "Digital slate").forEach { node(it).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp) }
        rule.onNodeWithText("Empty", useUnmergedTree = true).assertExists()
        assertEquals(2, rule.onAllNodesWithText("Not armed", useUnmergedTree = true).fetchSemanticsNodes().size)
        shot("row-black")
    }

    @Test fun themesAndViews() {
        start()
        tap("Settings"); shot("appearance")
        rule.onNodeWithText("White").performClick(); run(100)
        rule.onNodeWithText("2 x 4").performClick(); run(100)
        tap("Settings"); shot("grid-white")
        m.choose(Layout.ARMED); shot("armed-white")
        rule.onNodeWithText("Signal on hidden channel 6, 7").assertIsDisplayed()
        m.choose(Theme.RED); m.choose(Layout.ROW); shot("row-red")
        m.choose(Theme.BLACK); m.choose(Layout.OUTPUTS); shot("outputs")
    }

    @Test fun stopMustBeHeld() {
        start(); record(); rule.onAllNodesWithText("REC").assertCountEquals(9) /* the bar and eight channels */; rule.onNodeWithText("12A Take 4").assertIsDisplayed(); shot("recording")
        node("Stop").performTouchInput { down(center) }; run(600); shot("stop-half")
        node("Stop").performTouchInput { up() }; run(1500)
        assertTrue("early release cancels", m.view.recording)
        node("Stop").performTouchInput { down(center) }; run(1100)
        node("Stop").performTouchInput { up() }; run(400)
        assertFalse(m.view.recording)
        assertEquals("one buzz at start, one at stop", 2, buzzes)
    }

    @Test fun deadZoneDoesNothing() {
        start()
        val root = rule.onRoot()
        val rec = node("Record").fetchSemanticsNode().boundsInRoot
        val stop = node("Stop").fetchSemanticsNode().boundsInRoot
        val margin = with(rule.density) { 29.dp.toPx() }
        val r = Random(1)
        fun poke(times: Int) = repeat(times) {
            var p: Offset
            do p = Offset(r.nextFloat() * root.fetchSemanticsNode().size.width, rec.top - margin + r.nextFloat() * (rec.height + 2 * margin))
            while (rec.contains(p) || stop.contains(p))
            root.performTouchInput { down(p); up() }
        }
        poke(100); run(600); assertFalse(m.view.recording)
        record(); poke(100); run(600)
        assertTrue(m.view.recording); assertNull(m.panel); assertNull(m.open)
    }

    @Test fun falseTakeNeedsThreeSeconds() {
        start(); record(); node("Stop").performTouchInput { down(center) }; run(1100); node("Stop").performTouchInput { up() }; run(400)
        assertEquals(4, m.view.recorder.take)
        tap("False take"); rule.onNodeWithText("Hold 3 s", useUnmergedTree = true).assertExists(); run(500)
        assertEquals(4, m.view.recorder.take)
        node("False take").performTouchInput { down(center) }; run(3100); node("False take").performTouchInput { up() }; run(400)
        assertEquals(3, m.view.recorder.take)
    }

    @Test fun lostLink() {
        start(); record(); sim.linkUp = false; run(200); shot("lost")
        rule.onNodeWithText("No contact. The recorder may still be recording.").assertIsDisplayed()
        node("Bluetooth lost").assertIsDisplayed()
        node("Record").assertIsNotEnabled(); node("Stop").assertIsNotEnabled()
        sim.linkUp = true; run(200)
        assertTrue(m.view.recording)
    }

    @Test fun recSaysThatItIsWaiting() {
        start(); sim.slow = true; tap("Record")
        rule.onNodeWithText("Confirming connection…").assertIsDisplayed(); shot("confirming")
        run(1000); assertTrue(m.view.recording); rule.onNodeWithText("Confirming connection…").assertDoesNotExist()
    }

    @Test fun stopSaysThatItIsWaitingAndWarns() {
        start(); record(); sim.ignoreStop = true
        node("Stop").performTouchInput { down(center) }; run(1200); node("Stop").performTouchInput { up() }
        rule.onNodeWithText("Confirming connection…").assertIsDisplayed(); shot("confirming-stop")
        run(3200); rule.onNodeWithText("STOP not confirmed", substring = true).assertIsDisplayed(); assertTrue(m.view.recording); shot("stop-missing")
    }

    @Test fun connectingToARecorder() {
        var asked = ""
        m.links = object : Links {
            override val idle = true
            override fun find() { asked = "find" }
            override fun connect(address: String) { asked = address }
            override fun simulate() { asked = "sim" }
            override fun leave() { asked = "leave" }
            override fun letGo() { asked = "letGo" }; override fun seek(on: Boolean) {}; override fun add(address: String, name: String) {}; override fun forget(address: String) {}
            override fun shareLog() = android.content.Intent()
            override fun shareReport(csv: String) = android.content.Intent()
            override fun shareText(text: String) = android.content.Intent()
        }
        // Without a recorder nothing may look live.
        val none = F8nDriver(object : Wire { override val rssi: Int? = null; override fun write(bytes: ByteArray) = false })
        m.use(none); m.setup = Setup.Start; start(); shot("connect")
        node("Record").assertIsNotEnabled(); node("Stop").assertIsNotEnabled(); rule.onNodeWithText("---:--:--").assertIsDisplayed()
        rule.onNodeWithText("Find recorder").performClick(); assertEquals("find", asked)
        m.setup = Setup.Finding(listOf("AA" to "F8n Pro"), false); run(100); shot("connect-found")
        rule.onNodeWithText("F8n Pro").performClick(); assertEquals("AA", asked)
        m.setup = Setup.Problem(R.string.no_permission); run(100); shot("connect-problem"); rule.onNodeWithText("Try without a recorder").assertExists()
        m.use(sim); m.setup = null; run(200); tap("Settings"); shot("settings"); scroll(150); shot("settings-more"); rule.onNodeWithText("Share Bluetooth log").assertIsDisplayed()
    }

    /** The first movement once sent level 0, which mutes the channel. */
    @Test fun draggingStartsFromThePresentLevel() {
        val sent = mutableListOf<Int>()
        m.use(object : RecorderDriver by sim { override fun send(command: Command) { if (command is Command.Fader) sent += command.value; sim.send(command) } })
        start(); node("Channel 2").performClick(); run(200)
        val before = m.view.recorder.channels[1].fader!!
        node("Channel 2 Fader").performTouchInput { down(center); repeat(6) { moveBy(Offset(-12f, 0f)) } }
        run(100); shot("dragging")
        node("Channel 2 Fader").performTouchInput { up() }
        assertTrue("$before: $sent", sent.isNotEmpty() && sent.all { it in before - 30..before })
    }

    @Test fun outputsHaveTheirOwnButton() {
        start(); tap("Outputs"); rule.onNodeWithText("MAIN").assertIsDisplayed(); shot("outputs")
        tap("Close"); node("Channel 1").assertIsDisplayed()
        tap("Outputs"); tap("Outputs"); node("Channel 1").assertIsDisplayed()
        record(); tap("Outputs"); rule.onNodeWithText("SUB").assertIsDisplayed()
    }

    @Test fun stopTakesHalfASecondOrNone() {
        start(own = true); assertEquals(500, m.stopHold); record(); shot("recording-default")
        node("Stop").performTouchInput { down(center) }; run(300); node("Stop").performTouchInput { up() }; run(500); assertTrue(m.view.recording)
        node("Stop").performTouchInput { down(center) }; run(700); node("Stop").performTouchInput { up() }; run(300); assertFalse(m.view.recording)
        tap("Settings"); rule.onNodeWithText("Instant").performClick(); run(100); shot("settings-instant"); tap("Settings"); record()
        node("Stop").performTouchInput { down(center) }; run(300); assertFalse(m.view.recording); node("Stop").performTouchInput { up() }
    }

    @Test fun twoRowsUprightByDefault() {
        start(own = true); assertEquals(Layout.GRID, m.layout); shot("default-upright"); tap("Outputs"); tap("Outputs"); assertEquals(Layout.GRID, m.layout)
        m.sideways = true; assertEquals(Layout.ROW, m.layout); m.choose(Layout.ARMED); m.sideways = false; assertEquals(Layout.GRID, m.layout)
    }

    @Test fun clapSoundIsHeardWhenChosen() {
        val played = mutableListOf<Tone>(); m.play = { played += it }
        start(); assertEquals(ClapSound.TONE_1K, m.tone.sound); tap("Settings"); scroll(250); rule.onNodeWithText("2–4 kHz").assertIsDisplayed(); shot("settings-sound")
        rule.onNodeWithText("Clapper").performClick(); run(100); assertEquals(listOf(Tone(ClapSound.CLAPPER)), played)
        tap("Length of the sound: 160 milliseconds"); tap("Volume of the sound: 50 percent"); assertEquals(Tone(ClapSound.CLAPPER, 160, 50), m.tone); assertEquals(m.tone, played.last()); shot("settings-tone")
        tap("Settings"); record(); m.choose(Tone(ClapSound.SWEEP)); assertEquals(3, played.size)
    }

    @Test fun slateClapsAndFreezes() {
        var sounds = 0; m.play = { sounds++ }; m.soundDelay = { 60.0 }
        start(); tap("Digital slate"); assertEquals(Slating.UNPLUG, m.slating); shot("slate-unplug")
        rule.onNodeWithContentDescription("Pull out the cable", substring = true).performClick(); run(4000); assertEquals(Slating.OPEN, m.slating)
        m.setSlateField(SlateField.PRODUCTION, "The Long Winter"); m.setSlateField(SlateField.ROLL, "A012"); m.setSlateField(SlateField.DIRECTOR, "R. Holm"); m.setSlateField(SlateField.CAMERA, "A")
        rule.onNodeWithText("In sync").assertIsDisplayed(); rule.onNodeWithText("REC").assertDoesNotExist(); shot("slate")
        m.session.rec(); run(1000); rule.onNodeWithText("REC").assertIsDisplayed()
        // The finger landing is enough.
        node("CLAP").performTouchInput { down(center) }; assertEquals(1, sounds); assertTrue(m.frozen)
        run(100); node("RUN").performTouchInput { up() }; run(900)
        rule.onNodeWithText("Frozen").assertIsDisplayed(); rule.onNodeWithText(m.claps.last().timecode).assertIsDisplayed(); shot("slate-frozen")
        assertEquals("12A" to "4", m.claps.last().run { scene to take })
        m.clap(); assertFalse(m.frozen); assertEquals(1, sounds)
        // Stripes, and the space around BACK, are dead.
        rule.onRoot().performTouchInput { click(Offset(20f, height / 2f)); click(Offset(width - 20f, height * .9f)); click(Offset(width * .2f, 60f)) }; run(100)
        assertEquals(Slating.OPEN, m.slating); assertEquals(1, sounds)
        sim.linkUp = false; run(8000); rule.onNodeWithText("Runs by itself", substring = true).assertIsDisplayed(); node("Bluetooth lost").assertIsDisplayed(); shot("slate-alone"); sim.linkUp = true
        node("Slate text").performClick(); run(300); node("Production").assertIsDisplayed(); m.clap(); assertEquals(1, sounds); shot("slate-text")
        rule.onNodeWithText("OK").performClick(); run(300); node("BACK").performClick(); run(300)
        assertEquals(Slating.NONE, m.slating); node("Record").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w360dp-h1900dp-port-420dpi") fun driftIsReported() = drift("drift")
    @Test @Config(qualifiers = "sv-w360dp-h1900dp-port-420dpi") fun driftIsReportedInSwedish() = drift("drift-swedish")
    private fun drift(name: String) {
        start(); m.mixer = false; m.openSlate(); run(15_000); sim.linkUp = false; run(3000)
        m.drifts.add(0, DriftReport("2026-12-31 10:00", Drift(Rate.F25, 7_200_000.0, 144.2, 8.3), 228.0))
        m.slateText = true; run(300); rule.onNodeWithText("+20.03 ppm, ±1.15").assertIsDisplayed(); rule.onNodeWithText("2 h 0 min").assertIsDisplayed(); rule.onNodeWithText("33 min").assertIsDisplayed(); shot(name)
    }

    @Test @Config(qualifiers = "w360dp-h1700dp-port-420dpi") fun dieHard() = hard("die-hard", "Settings", "Measure how your phone drifts", "Die hard mode", "left out")
    @Test @Config(qualifiers = "sv-w360dp-h1700dp-port-420dpi") fun dieHardInSwedish() = hard("die-hard-swedish", "Inställningar", "Mät hur din telefon drar sig", "Entusiastläge", "utelämnad")
    private fun hard(name: String, settings: String, open: String, mode: String, out: String) {
        start(); tap(settings); rule.onNodeWithText(open).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); run(200); assertEquals(Panel.DIEHARD, m.panel); assertFalse(m.dieHard)
        rule.onAllNodesWithText(mode).onLast().performClick(); run(200); assertTrue(m.dieHard); shot("$name-empty"); m.celsius = 24.0; val key = Integer.toHexString("none".hashCode())
        listOf(8.2 to 8.4, 22.5 to 19.2, 34.1 to 15.8).forEachIndexed { i, (c, p) -> m.drifts.add(0, DriftReport("2027-01-0${i + 2} 15:01", Drift(Rate.F25, 7_200_000.0, p * 7.2, 9.0), 230.0, Conditions(c, 1.0, c - 2, c + 1, 10.0, .8, 0.0, key))) }
        run(200); assertEquals(3, m.curve.points.size); shot(name); m.leaveOut(m.drifts[0]); run(200); assertEquals(2, m.curve.points.size); rule.onNodeWithText(out, substring = true).assertExists()
        m.session.rec(); run(1000); assertNull(m.panel); m.toggle(Panel.DIEHARD); assertNull("not during a take", m.panel); m.chooseDieHard(false); assertTrue(m.dieHard)
    }

    @Test fun rateShowsWhereItComesFrom() {
        start(); m.mixer = false; m.openSlate(); run(4000); node("25 frames per second, from the recorder").assertIsDisplayed(); rule.onNodeWithText("frame", substring = true).assertIsDisplayed()
        m.chooseSlateRate(Rate.F24); run(4000); node("24 frames per second, set by you").assertIsDisplayed(); shot("slate-rate-by-hand")
        m.chooseSlateRate(null); run(4000); sim.linkUp = false; run(6000); node("25 frames per second, from the recorder, which is not connected now").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "w360dp-h1500dp-port-420dpi") fun updates() = updates("update", "Settings", "Check for updates", "Could not check", "Version 9.9.0 is available", "Settings, there is a new version", "Settings. While recording, only the appearance", "Check for updates?", "No")
    @Test @Config(qualifiers = "sv-w360dp-h1500dp-port-420dpi") fun updatesInSwedish() = updates("update-swedish", "Inställningar", "Sök uppdatering", "Det gick inte", "Version 9.9.0 finns", "Inställningar, det finns en ny version", null, "Söka efter uppdateringar?", "Nej")
    private fun updates(name: String, settings: String, ask: String, failed: String, found: String, news: String, locked: String?, question: String, no: String) {
        var answer: String? = null
        m.updates = Updates(ApplicationProvider.getApplicationContext<Application>().getSharedPreferences("u", Context.MODE_PRIVATE), 1, "Liuku", "liuku.app", { answer }, { 9 * Updates.DAY_MS }, { it() }, { it() })
        start(); tap(settings); rule.onNodeWithText(question).assertIsDisplayed(); shot("$name-question"); rule.onNodeWithText(no).performClick(); run(200); rule.onNodeWithText(question).assertDoesNotExist()
        rule.onNodeWithText(ask).performClick(); run(200); rule.onNodeWithText(failed, substring = true).assertIsDisplayed()
        answer = """{"versionCode":2,"version":"9.9.0","url":"https://liuku.app/app/x.apk","news":{"en":"Something useful.","sv":"Något nyttigt."}}"""
        rule.onNodeWithText(ask).performClick(); run(200); rule.onNodeWithText(found).assertIsDisplayed(); node(news).assertIsDisplayed(); shot(name)
        if (locked != null) { m.closePanel(); m.session.rec(); run(1000); node(locked).assertIsDisplayed() }
    }

    @Test fun slateOpensWhenTheCableIsOut() {
        start(); m.mixer = false; m.openSlate(); assertEquals(Slating.OPEN, m.slating); m.closeSlate()
        m.plug(true); m.openSlate(); assertEquals(Slating.UNPLUG, m.slating); m.plug(false); run(100)
        assertEquals(Slating.OPEN, m.slating); m.closeSlate(); assertFalse("no alarm for a cable pulled out on request", m.mixerGone)
        m.plug(true); m.plug(false); assertTrue(m.mixerGone)
    }

    @Test fun phantomPowerIsShownAndChangedOnTheRecorder() {
        var asked = ""
        m.links = object : Links {
            override val idle = true
            override fun find() { asked = "find" }
            override fun connect(address: String) {}
            override fun simulate() {}
            override fun leave() {}
            override fun letGo() { asked = "letGo"; m.setup = Setup.Released(false) }; override fun seek(on: Boolean) {}; override fun add(address: String, name: String) {}; override fun forget(address: String) {}
            override fun shareLog() = android.content.Intent()
            override fun shareReport(csv: String) = android.content.Intent()
            override fun shareText(text: String) = android.content.Intent()
        }
        start(); rule.onAllNodesWithText("48V", useUnmergedTree = true).assertCountEquals(3); shot("phantom-row")
        m.surface(SurfaceEvent.Button(Smc.SELECT + 4)); run(300); assertEquals(5, m.open); node("48 V is ON").assertIsDisplayed(); shot("phantom-large")
        m.surface(SurfaceEvent.Button(Smc.SELECT + 4)); assertNull(m.open)
        record(); m.surface(SurfaceEvent.Button(Smc.SELECT + 0)); run(300); node("48 V is off").performClick(); run(200)
        rule.onNodeWithText("Let go of the recorder").performClick(); run(100); shot("phantom-panel"); assertEquals("a take is never cut off", "", asked)
        m.session.stop(); run(1000); rule.onNodeWithText("Let go of the recorder").performClick(); run(300); assertEquals("letGo", asked); shot("phantom-released")
        rule.onNodeWithText("Connect again").performClick(); assertEquals("find", asked)
    }

    @Test fun disturbancesAreMarkedAndDescribed() {
        start(); tap("Disturbances"); rule.onNodeWithText("No take yet", substring = true).assertIsDisplayed(); tap("Disturbances")
        record(); run(20_000, frames = false); tap("Disturbances")
        node("Stop").assertIsDisplayed()
        val line = "Timeline. Tap for a point, drag for a range."
        node(line).performTouchInput { click(Offset(width * .1f, height / 2f)) }; run(200)
        var d = m.take!!.disturbances.single(); assertEquals(6.0, d.from, .5); assertEquals(d.from, d.to, .01); rule.onNodeWithText("1 without source").assertIsDisplayed()
        node(line).performTouchInput { down(Offset(width * .2f, 40f)); moveTo(Offset(width * .25f, 40f)); moveTo(Offset(width * .3f, 40f)); up() }; run(200)
        d = m.take!!.disturbances.last(); assertEquals(12.0, d.from, .6); assertEquals(18.0, d.to, .8)
        rule.onNodeWithText("Mark now").performClick(); run(200); assertEquals(m.take!!.length - 2, m.take!!.disturbances.last().from, 1.0); shot("disturbances")
        val n = m.unfolded!!
        rule.onAllNodesWithContentDescription("Wind")[0].performClick(); run(200); assertEquals(Source.WIND, m.take!!.disturbances.last().source)
        rule.onAllNodesWithContentDescription("Choose channels")[0].performClick(); run(200); assertEquals(n, m.picking)
        // Sliding over two channels chooses both; one that is not armed cannot be chosen.
        val two = rule.onAllNodesWithContentDescription("Channel 2"); two[two.fetchSemanticsNodes().lastIndex].performTouchInput { down(center); moveBy(Offset(width * .6f, 0f)); moveBy(Offset(width * .6f, 0f)); up() }; run(200)
        assertEquals(setOf(2, 3), m.take!!.disturbances.last().channels)
        val six = rule.onAllNodesWithContentDescription("Channel 6"); six[six.fetchSemanticsNodes().lastIndex].performTouchInput { click() }; run(200); assertEquals(setOf(2, 3), m.take!!.disturbances.last().channels); assertNotNull(m.picking); shot("channel-picker")
        rule.onNodeWithText("OK").performClick(); run(200); assertNull(m.picking); assertNull(m.unfolded)
        m.describe(n, "Gust at the door"); m.change(1) { it.copy(source = Source.PLANE, channels = setOf(1, 4, 5)) }; shot("disturbances-folded")
        assertEquals("nothing but STOP touched the recorder", true, m.view.recording)
        m.session.stop(); run(1000); assertFalse(m.rolling); rule.onNodeWithText("Mark now").assertIsNotEnabled()
        // The next take gets its own list, and the earlier one can still be described.
        m.session.rec(); run(2000); assertTrue(m.take!!.disturbances.isEmpty()); node("Earlier take").performClick(); run(200); assertEquals(3, m.take!!.disturbances.size)
        node("Later take").performClick(); run(200); assertEquals(5, m.take!!.number)
    }

    @Test fun notesAndMarksFollowTheTake() {
        start(); rule.onNodeWithText("NG").performClick(); run(300); assertEquals(3 to setOf(NoteMark.NG), m.latestTake!!.run { number to marks })
        record(); assertTrue(m.latestTake!!.marks.isEmpty()); rule.onNodeWithText("Room tone").performClick(); tap("Notes")
        node("Note for this take").performTextInput("Hum from the fridge"); run(300); assertEquals("Hum from the fridge", m.take!!.text); shot("notes")
        assertEquals("ROOM TONE, Hum from the fridge", m.take!!.note)
        rule.onNodeWithText("12A Take 3").performClick(); run(300); assertEquals(3, m.take!!.number); node("Note for this take").performTextInput("Late"); run(200)
        assertEquals("Late", m.takes.first().text); assertEquals("Hum from the fridge", m.takes.last().text)
        val csv = m.report { it.name }; assertTrue(csv, "NG, Late" in csv && "12A,4" in csv)
        sim.linkUp = false; run(6000); assertTrue(m.view.lost); tap("Notes"); rule.onNodeWithText("NG").performClick(); run(100); assertTrue("works without contact", NoteMark.NG in m.latestTake!!.marks)
    }

    @Test fun sixChannelsOfAnF6() {
        start()
        m.use(object : RecorderDriver by sim {
            override val features = setOf(Feature.ARM, Feature.PFL, Feature.TRIM, Feature.OUTPUTS)
            override val trims = 12..75
            override val state get() = sim.state.copy(channels = sim.state.channels.take(6), outputs = listOf(97), wideFaders = true)
        }); m.plug(true); run(200)
        rule.onAllNodesWithContentDescription("Channel 7").assertCountEquals(0); shot("f6-row"); m.choose(Layout.GRID); run(200); shot("f6-grid")
        // The mixer's strips 7 and 8 have nothing to do.
        for (n in listOf(Smc.ARM, Smc.SOLO, Smc.MUTE, Smc.SELECT)) m.surface(SurfaceEvent.Button(n + 7))
        m.surface(SurfaceEvent.Fader(7, 100)); m.surface(SurfaceEvent.Encoder(7, 1)); run(300); assertNull(m.open)
        m.open = 2; run(200); rule.onNodeWithText("+24.0 dB").assertIsDisplayed(); rule.onNodeWithText("+42 dB").assertIsDisplayed(); shot("f6-large")
        m.choose(Layout.OUTPUTS); run(200); rule.onNodeWithText("SUB").assertDoesNotExist()
        m.session.rec(); run(10_000); m.toggle(Panel.DISTURBANCES); m.disturb(1.0); m.picking = m.unfolded; run(200); shot("f6-picker")
    }

    @Test fun renameAndMute() {
        start(); tap("Channel 2"); tap("Change name of channel 2"); shot("name-editor")
        node("Change name of channel 2").performTextReplacement("Björn. K"); run(100); tap("Save"); run(400)
        assertEquals("Bjorn K", m.view.recorder.channels[1].name); rule.onNodeWithText("Bjorn K").assertIsDisplayed(); shot("name-large"); tap("Close")
        m.choose(Layout.GRID); run(100); m.surface(SurfaceEvent.Button(Smc.MUTE + 1)); run(1200); rule.onNodeWithText("MUTE", useUnmergedTree = true).assertIsDisplayed(); shot("grid-names")
        m.choose(Layout.ROW); shot("row-mute"); m.choose(Layout.GRID); run(100)
        tap("Change name of channel 1"); m.session.rec(); run(500); assertNull(m.renaming); node("Change name of channel 1").assertDoesNotExist()
    }

    @Test fun mixerFadersAndStop() {
        start(); m.plug(true); run(100)
        for (p in 5..40) { m.surface(SurfaceEvent.Fader(0, p)); run(50) }
        assertEquals(40, m.ghosts[0]); shot("mixer-ghost")
        m.surface(SurfaceEvent.Button(Smc.REC)); run(1000); assertTrue(m.view.recording)
        m.surface(SurfaceEvent.Button(Smc.STOP)); run(400); assertFalse(m.view.recording)
        m.surface(SurfaceEvent.Button(Smc.PLAY)); run(400); rule.onNodeWithText("Playing").assertIsDisplayed(); node("Stop").assertIsEnabled(); shot("playing")
        m.plug(false); run(100); node("Mixer not connected").assertIsDisplayed()
    }

    private fun cc(n: Int, v: Int) = m.receive(Midi(Midi.Kind.CC, 0, n, v))
    private fun note(n: Int) { m.receive(Midi(Midi.Kind.NOTE, 0, n, 100)); m.receive(Midi(Midi.Kind.NOTE, 0, n, 0)) }

    @Test @Config(qualifiers = "w360dp-h2300dp-port-420dpi") fun learnsAnotherController() = learns("learn", "Settings", "Teach the controls", "Fader 1", "Done", "Clear all", "Tap again to do it")
    @Test @Config(qualifiers = "sv-w360dp-h2300dp-port-420dpi") fun learnsAnotherControllerInSwedish() = learns("learn-swedish", "Inställningar", "Lär in reglagen", "Regel 1", "Klar", "Rensa allt", "Tryck igen för att göra det")
    private fun learns(name: String, settings: String, teach: String, fader: String, done: String, clear: String, sure: String) {
        val lights = mutableListOf<List<Int>>(); m.midi = { b -> lights += b.map { it.toInt() and 0xFF } }
        start(); tap(settings); rule.onNodeWithText(teach).assertIsNotEnabled(); m.plug("Test Controller"); run(100)
        rule.onNodeWithText(teach).performClick(); run(200); assertEquals(Panel.LEARN, m.panel); shot("$name-start")
        val before = m.view.recorder.channels.map { it.fader }
        tap(fader); shot("$name-fader")
        for (i in 0..7) for (v in 0..127 step 4) cc(70 + i, v)
        assertNull(m.learning!!.wanted); assertEquals(8, m.learning!!.map.uses.size); assertEquals("nothing reaches the recorder", before, m.view.recorder.channels.map { it.fader })
        m.learn(Target(Role.REC)); cc(70, 50); cc(70, 51); run(100); assertEquals(Learner.Say.NOT_A_BUTTON, m.learning!!.say); shot("$name-wrong"); note(40); assertFalse(m.view.recording)
        m.learn(Target(Role.STOP)); note(41); m.learn(Target(Role.ARM)); for (i in 0..7) note(50 + i); run(100); shot(name)
        rule.onNodeWithText(done).performClick(); run(200); assertNull(m.panel); assertNull(m.learning)
        for (p in 127 downTo 30) { cc(70, p); run(50) }; run(500); assertEquals(positionToValue(30, 121), m.view.recorder.channels[0].fader)
        m.receive(Midi(Midi.Kind.NOTE, 0, Smc.REC, 127)); run(500); assertFalse("only learned controls work", m.view.recording)
        lights.clear(); note(40); run(1000); assertTrue(m.view.recording); assertTrue(listOf(0x90, 40, 127) in lights)
        note(41); run(1000); assertFalse(m.view.recording)
        // Another controller has its own layout, and this one is remembered.
        m.plug("Other"); m.receive(Midi(Midi.Kind.NOTE, 0, Smc.REC, 127)); run(500); assertTrue(m.view.recording); m.session.stop(); run(500)
        m.plug("Test Controller"); note(40); run(500); assertTrue(m.view.recording); m.session.stop(); run(500)
        m.openLearn(); run(100); rule.onNodeWithText(clear).performClick(); run(100); assertEquals(18, m.learning!!.map.uses.size)
        rule.onNodeWithText(sure).performClick(); run(100); assertEquals(0, m.learning!!.map.uses.size)
        m.session.rec(); run(500); assertTrue(m.view.recording); assertNull("closed when a take begins", m.panel); assertNull(m.learning)
    }

    @Test fun aKnownControllerWorksAtOnce() {
        val sent = mutableListOf<List<Int>>(); m.midi = { b -> sent += b.map { it.toInt() and 0xFF } }
        start(); m.plug("nanoKONTROL2"); cc(45, 127); cc(45, 0); run(1000); assertTrue(m.view.recording); assertTrue(listOf(0xB0, 45, 127) in sent); cc(42, 127); run(1000); assertFalse(m.view.recording)
        tap("Settings"); rule.onNodeWithText("Recognised. Its layout is ready.", substring = true).assertExists(); shot("preset-settings"); m.openLearn(); run(100); assertEquals(Preset.NANOKONTROL2, m.learning!!.preset); shot("preset-known")
        // Taught on top of it, remembered, and back again.
        m.learn(Target(Role.STOP)); cc(60, 127); cc(60, 0); run(100); assertTrue(m.learning!!.own); m.closePanel(); run(100); m.plug(null); m.plug("nanoKONTROL2"); cc(45, 127); run(500); assertTrue(m.view.recording); cc(42, 127); run(500); assertTrue(m.view.recording); cc(60, 127); run(500); assertFalse(m.view.recording)
        m.openLearn(); m.take(Preset.NANOKONTROL2); m.closePanel(); run(100); cc(45, 0); cc(45, 127); run(500); cc(42, 127); run(500); assertFalse(m.view.recording)
        assertTrue("no motors", sent.none { it[0] and 0xF0 == 0xE0 })
    }
    @Test fun aLayoutCanBeChosen() {
        val sent = mutableListOf<List<Int>>(); m.midi = { b -> sent += b.map { it.toInt() and 0xFF } }
        start(); m.plug("USB MIDI"); m.openLearn(); run(100)
        rule.onNodeWithText("Novation Launch Control XL").performSemanticsAction(SemanticsActions.OnClick); run(100); assertNull(m.learning!!.preset)
        rule.onNodeWithText("Tap again to do it").performSemanticsAction(SemanticsActions.OnClick); run(100); assertEquals(Preset.LAUNCH_CONTROL_XL, m.learning!!.preset); shot("preset-chosen"); m.closePanel(); run(300)
        assertTrue("its red light", sent.any { it[0] == 0x98 && it[2] == 15 }); m.plug(null); m.plug("USB MIDI"); m.openLearn(); assertEquals(Preset.LAUNCH_CONTROL_XL, m.learning!!.preset)
        m.layout(true); m.plug(null); m.plug("USB MIDI"); m.openLearn(); assertTrue(m.learning!!.standard)
    }
    @Test fun apc40IsAskedForItsMode() {
        val sent = mutableListOf<List<Int>>(); m.midi = { b -> sent += b.map { it.toInt() and 0xFF } }
        start(); m.plug("Akai APC40"); assertEquals(listOf(0xF0, 0x47, 0x7F, 0x73), sent.first().take(4)); run(300)
        m.receive(Midi(Midi.Kind.NOTE, 2, 50, 127)); run(300); assertTrue(3 in m.view.muted); assertTrue(listOf(0x92, 50, 127) in sent); m.plug("Other"); assertEquals(1, sent.count { it[0] == 0xF0 })
        for (p in Preset.entries) { m.plug(p.name); m.openLearn(); m.take(p); run(50); assertEquals(p, m.learning!!.preset); m.closePanel(); run(50) }
    }
    @Test fun motorFadersFollow() {
        val sent = mutableListOf<List<Int>>(); m.midi = { b -> sent += b.map { it.toInt() and 0xFF } }
        start(); m.plug("X-Touch"); run(500); assertEquals(8, sent.count { it[0] and 0xF0 == 0xE0 }); val before = m.view.recorder.channels[0].fader
        m.receive(Midi(Midi.Kind.NOTE, 0, 104, 127)); m.receive(Midi(Midi.Kind.BEND, 0, 0, 100)); m.receive(Midi(Midi.Kind.NOTE, 0, 104, 0)); run(500); assertNotEquals(before, m.view.recorder.channels[0].fader); assertEquals(listOf(0xE0, 0, 100), sent.last { it[0] == 0xE0 })
        sent.clear(); m.plug("SINCO"); m.openLearn(); m.take(Preset.X_TOUCH); m.closePanel(); run(2000); assertTrue("never to the SMC-Mixer", sent.none { it[0] and 0xF0 == 0xE0 })
    }
    @Test @Config(qualifiers = "sv-w360dp-h2300dp-port-420dpi") fun presetsInSwedish() { start(); m.plug("X-TOUCH MINI"); m.openLearn(); run(100); shot("preset-swedish") }

    @Test fun learnOnAnOrdinaryPhone() {
        start(); m.plug("Test Controller"); m.openLearn(); shot("learn-phone-start"); m.learn(Target(Role.FADER)); for (i in 0..2) for (v in 0..127 step 4) cc(70 + i, v)
        listOf("Fader 1", "Pan 8", "Record", "Stop").forEach { node(it).assertIsDisplayed() }; rule.onNodeWithText("Done").assertIsDisplayed(); shot("learn-phone")
    }

    @Test fun aControllerThatSendsItsLightsBackPlaysNothing() {
        val back = mutableListOf<Midi>(); val p = MidiParser(); m.midi = { b -> back += p.feed(b) }
        start(); m.plug("Echo"); m.openLearn(); m.learn(Target(Role.ARM)); for (i in 0..7) note(i); m.learn(Target(Role.REC)); note(30); m.closePanel(); run(100)
        val armed = m.view.recorder.channels.map { it.armed }; m.plug("None"); m.plug("Echo")
        repeat(40) { run(50); back.toList().also { back.clear() }.forEach(m::receive) }
        assertEquals(armed, m.view.recorder.channels.map { it.armed }); assertFalse(m.view.recording)
    }

    @Test fun oneButtonOnTheKnownMixerCanBeChanged() {
        start(); m.plug("SINCO"); m.openLearn(); assertTrue(m.learning!!.standard); m.learn(Target(Role.REC)); note(Smc.PLAY); m.closePanel(); run(100)
        note(Smc.PLAY); run(500); assertTrue("the changed button", m.view.recording); note(Smc.STOP); run(500); assertFalse("the others as before", m.view.recording)
        m.openLearn(); m.layout(true); m.closePanel(); run(100); note(Smc.REC); run(500); assertTrue(m.view.recording)
    }

    @Test @Config(qualifiers = "w780dp-h360dp-land-420dpi") fun learnSideways() { start(); m.plug("Test Controller"); m.openLearn(); m.learn(Target(Role.PAN, 2)); shot("learn-sideways") }

    @Test fun pausedTakeCanBeStopped() {
        m.use(object : RecorderDriver by sim { override val state get() = sim.state.device { it.copy(rolling = Rolling.PAUSED) } }); start()
        rule.onNodeWithText("REC paused").assertIsDisplayed(); node("Stop").assertIsEnabled(); node("Record").assertIsNotEnabled(); shot("paused")
    }

    /** What the recorder answers when nothing is armed, together with our own warning. */
    @Test fun refusalFits() {
        val card = object : RecorderDriver by sim { override val state get() = sim.state.device { it.copy(message = "No REC Tracks!") } }
        m.use(card); start(); sim.ignoreRec = true; tap("Record"); run(1600)
        rule.onNodeWithText("No REC Tracks!", substring = true).assertIsDisplayed(); shot("refused")
    }

    @Test fun lostContactCountsDown() {
        start(); sim.linkUp = false; m.lostAt = m.now; run(200); rule.onNodeWithText("Trying to reconnect", substring = true).assertIsDisplayed()
        m.lostAt = m.now - 301_000; run(100); rule.onNodeWithText("Turn on F8 Control", substring = true).assertIsDisplayed(); shot("reconnect-help")
    }

    /** The longest contents must not push each other out of the information row. */
    @Test fun informationRowFits() {
        start(); sim.power = Power(100, 118, false); m.phone(100, false); run(100)
        val right = node("Phone battery").fetchSemanticsNode().boundsInRoot
        assertTrue(right.right <= rule.onRoot().fetchSemanticsNode().size.width)
        assertEquals(1, rule.onAllNodesWithText("100 %", useUnmergedTree = true).fetchSemanticsNodes().map { it.size.height }.toSet().size)
        rule.onAllNodesWithText("100 %", useUnmergedTree = true).fetchSemanticsNodes().forEach { assertTrue(it.size.width > with(rule.density) { 40.dp.toPx() }) }
        shot("info-full")
    }

    @Test fun warnings() {
        start(); sim.ignoreRec = true; sim.minutesLeft = 4; sim.power = Power(9, 60, false); sim.signal = SimulatedDriver.Signal.CRITICAL; m.mixer = false; m.phone(14, false)
        tap("Record"); run(3500)
        rule.onNodeWithText("REC not confirmed").assertIsDisplayed()
        node("Bluetooth critical").assertExists()
        shot("warnings")
    }

    @Test fun settingsAreLockedAndChannelsStayPutDuringATake() {
        start(); record()
        node("SD card folders, under construction").assertIsNotEnabled()
        tap("Settings. While recording, only the appearance"); shot("settings-recording")
        rule.onNodeWithText("The other settings are locked while recording.").assertExists()
        rule.onNodeWithText("How long to hold STOP").assertDoesNotExist(); rule.onNodeWithText("on a break?").assertDoesNotExist()
        rule.onNodeWithText("Red").performClick(); run(100); assertEquals(Theme.RED, m.theme); assertTrue(m.view.recording)
        m.closePanel()
        m.choose(Layout.GRID); assertEquals(Layout.ROW, m.layout)
        m.choose(Layout.OUTPUTS); m.choose(Layout.ROW); assertEquals(Layout.ROW, m.layout)
    }

    @Test fun largeChannel() {
        start(); tap("Channel 2"); shot("channel")
        val before = m.view.recorder.channels[1].fader!!
        node("Channel 2 Fader").performTouchInput { swipeLeft(centerX, left) }; run(500)
        assertTrue(m.view.recorder.channels[1].fader!! < before)
        tap("Close"); node("Channel 1").assertIsDisplayed()
    }

    @Test fun foldersAreUnderConstructionAndSendNothing() {
        start(); tap("SD card folders, under construction"); shot("folders")
        rule.onNodeWithText("Under construction").assertIsDisplayed()
        listOf("Browse folders", "Play takes", "Rename takes", "New folder", "Rename folders", "Delete folders", "Mark as to be deleted").forEach { rule.onNodeWithText(it).assertIsDisplayed().assertIsNotEnabled() }
        m.rec(); run(600); assertNull(m.panel); m.toggle(Panel.FOLDERS); assertNull(m.panel)
    }
    @Test fun settingsCloseWhenATakeBegins() { start(); tap("Settings"); m.rec(); run(600); assertTrue(m.view.recording); assertNull(m.panel) }

    @Test fun tapOutsideAPanelOnlyClosesIt() {
        start(); record(); m.toggle(Panel.SETTINGS); run(200) // the short panel
        node("Channel 4").performTouchInput { click(bottomCenter - Offset(0f, 20f)) }; run(200)
        assertNull(m.panel); assertNull(m.open)
    }

    @Test fun phoneThatDrainsWhileChargingStillWarns() {
        m.phone(20, true); assertFalse(m.drainingOnCharger)
        m.phone(19, true); assertTrue(m.drainingOnCharger)
        m.phone(21, true); assertFalse(m.drainingOnCharger)
    }
}

class OtherSizesTest : ScreenBase() {
    /** Pixel 8 Pro: the strips differ by a pixel, at the limit for buttons. */
    @Test @Config(qualifiers = "w800dp-h360dp-land-420dpi")
    fun oneRowSidewaysByDefault() { start(own = true); assertEquals(Layout.ROW, m.layout); shot("default-sideways") }

    @Test @Config(qualifiers = "w448dp-h997dp-port-360dpi") fun stripsInARowAreAlike() {
        start(); m.choose(Layout.GRID); run(200); shot("pixel-grid")
        val buttons = rule.onAllNodes(hasText("PFL") and hasClickAction())
        buttons.assertCountEquals(8)
        repeat(8) { buttons[it].assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp) }
        buttons[1].performClick(); run(500)
        assertEquals(true, m.view.recorder.channels[1].pfl); assertNull(m.open)
    }
    @Test @Config(qualifiers = "w780dp-h360dp-land-420dpi") fun landscape() { start(); node("Record").assertIsDisplayed(); node("Stop").assertIsDisplayed(); shot("landscape") }
    private fun gridSideways(name: String) {
        start(); m.choose(Layout.GRID); run(300); shot(name)
        rule.onNodeWithText("Lav Anna", useUnmergedTree = true).assertIsDisplayed()
        (1..8).forEach { node("Channel $it").assertIsDisplayed() }
        val before = m.view.recorder.channels[5].armed
        rule.onAllNodesWithText("REC")[5].performClick(); run(500); assertNotEquals(before, m.view.recorder.channels[5].armed)
        assertNull(m.open)
    }
    /** The recorder's own form, and nothing in the bar may be cut. */
    private fun barFits(name: String, take: String) {
        m.use(object : RecorderDriver by sim { override val state get() = sim.state.device { it.copy(rolling = Rolling.RECORDING, elapsedSeconds = 3723, take = 104) } }); start()
        for (t in listOf("001:02:03", take)) {
            val n = rule.onNodeWithText(t).assertIsDisplayed()
            val laid = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { it(laid) }
            val room = n.fetchSemanticsNode().size.width; val drawn = laid.single().getLineRight(0)
            assertTrue("$t is cut: $drawn in $room", !laid.single().isLineEllipsized(0) && drawn <= room + 1)
        }
        shot(name)
    }
    @Test @Config(qualifiers = "sv-w360dp-h800dp-port-420dpi") fun barUpright() = barFits("bar-upright", "12A Tagning 104")
    @Test @Config(qualifiers = "sv-w780dp-h360dp-land-420dpi") fun barSideways() = barFits("bar-sideways", "12A Tagning 104")
    @Test @Config(qualifiers = "w780dp-h360dp-land-420dpi") fun gridSidewaysSmall() = gridSideways("landscape-grid")
    @Test @Config(qualifiers = "w997dp-h448dp-land-360dpi") fun gridSidewaysPixel() = gridSideways("landscape-grid-pixel")
    @Test @Config(qualifiers = "w780dp-h360dp-land-420dpi") fun disturbancesSideways() {
        start(); record(); run(12_000, frames = false); m.toggle(Panel.DISTURBANCES); m.disturb(4.0, 9.0); run(200); node("Stop").assertIsDisplayed(); shot("disturbances-sideways")
        m.picking = m.unfolded; run(100); rule.onNodeWithText("OK").assertIsDisplayed(); shot("picker-sideways")
    }
    private fun slateFits(name: String) {
        start(); m.mixer = false; SlateField.entries.forEach { m.setSlateField(it, "Text") }; m.openSlate(); run(5000)
        listOf("BACK", "CLAP", "Slate text").forEach { node(it).assertIsDisplayed() }; shot(name)
    }
    @Test @Config(qualifiers = "w780dp-h360dp-land-420dpi") fun slateSideways() = slateFits("slate-sideways")
    @Test @Config(qualifiers = "sv-w997dp-h448dp-land-360dpi") fun slateSidewaysPixel() = slateFits2()
    private fun slateFits2() { start(); m.mixer = false; m.openSlate(); run(5000); shot("slate-sideways-pixel") }
    @Test @Config(qualifiers = "w780dp-h360dp-land-420dpi") fun phantomSideways() { start(); m.choose(Layout.GRID); run(100); shot("phantom-low") }
    @Test @Config(qualifiers = "w800dp-h1280dp-port-240dpi") fun tablet() { start(); shot("tablet") }
    @Test @Config(qualifiers = "sv-w360dp-h800dp-port-420dpi") fun swedish() { start(); shot("swedish") }
}
