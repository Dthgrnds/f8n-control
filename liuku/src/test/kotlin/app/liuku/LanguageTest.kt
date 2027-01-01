package app.liuku

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

/** The real activity, on a phone set to Swedish. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "sv-w360dp-h800dp-port-420dpi")
class LanguageTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private fun title() = Robolectric.buildActivity(MainActivity::class.java).create().get().getString(R.string.language)

    @Test fun englishUntilAnotherIsChosen() = assertEquals("Language", title())
    @Test fun swedishWhenChosen() { app.settings.edit().putString("language", "sv").commit(); assertEquals("Språk", title()) }
    @Test @Config(sdk = [26]) fun englishOnAndroid8() = assertEquals("Language", title())
    @Test fun theNotificationFollows() = assertEquals("Connection", Robolectric.setupService(LinkService::class.java).getString(R.string.connection))
    @Test fun nothingElseChanges() {
        val c = Robolectric.buildActivity(MainActivity::class.java).create().get().resources.configuration
        assertEquals(360, c.screenWidthDp); assertEquals(420, c.densityDpi); assertEquals(app.resources.configuration.fontScale, c.fontScale, 0f)
    }
}
