package io.github.f8ncontrol

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.f8ncontrol.core.Param
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w780dp-h360dp-land-420dpi")
abstract class ScreenBase {
    @get:Rule val rule = createComposeRule()
    protected val c by lazy { Controller(ApplicationProvider.getApplicationContext<Application>()) }

    protected fun show(name: String) {
        rule.mainClock.autoAdvance = false
        rule.setContent { App(c, {}, {}) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) // lets the demo run
        rule.mainClock.advanceTimeBy(500)
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    protected fun tap(button: String, name: String) {
        rule.onNodeWithContentDescription(button).performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }
}

class PhoneTest : ScreenBase() {
    @Test fun connect() = show("connect")

    @Test fun phone() {
        c.startDemo()
        show("phone")
        assertTrue(c.state.tracks[0].meter > 0)
        rule.onNodeWithContentDescription("Arm track 8").performClick()
        rule.onNodeWithContentDescription("Solo track 2").performClick()
        assertEquals(true, c.state.tracks[7].armed)
        assertEquals(true, c.state.tracks[1].solo)
        rule.onNodeWithContentDescription("Track 1 fader").performTouchInput { swipeUp() }
        assertTrue(c.state.tracks[0].fader!! > 80)
        rule.mainClock.advanceTimeBy(500)
        rule.onRoot().captureRoboImage("build/screens/phone-after.png")
    }

    @Test fun settingsMenu() {
        c.startDemo()
        show("menu-closed")
        rule.onNodeWithContentDescription("Settings").assertWidthIsAtLeast(72.dp).assertHeightIsAtLeast(64.dp)
        tap("Settings", "menu")
        listOf("USB MIXER", "FADERS", "KNOBS", "BUTTON TEST", "BLUETOOTH LOG", "RECORDER").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        rule.onNodeWithContentDescription("Track 1 fader").assertDoesNotExist()
        tap("Night mode", "menu-night")
        tap("Close settings", "phone-night")
        rule.onNodeWithContentDescription("Track 1 fader").assertIsDisplayed()
        rule.onNodeWithContentDescription("Settings").performClick()
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText("Disconnect").performClick()
        rule.mainClock.advanceTimeBy(500)
        assertEquals(Controller.Link.IDLE, c.link)
        rule.onNodeWithText("Find recorder").assertIsDisplayed()
        rule.onRoot().captureRoboImage("build/screens/connect-night.png")
    }

    @Test fun nightModeIsRemembered() {
        assertFalse(c.night)
        c.switchNight()
        assertTrue(Controller(ApplicationProvider.getApplicationContext<Application>()).night)
    }

    @Test fun nothingIsSetBeforeConnecting() {
        c.set(Param.FADER, 0, 100)
        assertNull(c.state.tracks[0].fader)
    }
}

class OtherSizesTest : ScreenBase() {
    @Test @Config(qualifiers = "w360dp-h780dp-port-420dpi") fun portrait() { c.startDemo(); show("portrait"); tap("Settings", "portrait-menu") }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-240dpi") fun tablet() { c.startDemo(); show("tablet") }
}
