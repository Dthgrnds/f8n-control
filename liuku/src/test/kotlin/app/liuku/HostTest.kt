package app.liuku

import android.os.Looper
import androidx.lifecycle.ViewModelProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The real activity, as Android drives it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-port-480dpi")
class HostTest {
    private fun after(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    /** Android may make the activity anew behind Våg. It then passes onResume without being in front. */
    @Test fun madeAnewBehindVagItDoesNotEndTheBreak() {
        val c = Robolectric.buildActivity(MainActivity::class.java).setup()
        val ui = ViewModelProvider(c.get())[LiukuViewModel::class.java].ui
        ui.links!!.simulate(); after(1000); assertTrue(ui.mayRest)
        ui.rest(); assertTrue(ui.resting); assertEquals("se.atelje.vag.MainActivity", shadowOf(c.get()).nextStartedActivity.component!!.className)
        c.windowFocusChanged(false); c.pause(); after(300); assertTrue(ui.resting)
        c.resume(); c.pause(); after(2000)
        assertTrue("the break goes on", ui.resting)
        c.resume(); c.windowFocusChanged(true); after(2000)
        assertFalse("in front again, the break is over", ui.resting)
    }
}
