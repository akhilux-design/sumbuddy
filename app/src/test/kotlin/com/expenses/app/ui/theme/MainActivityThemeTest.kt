package com.expenses.app.ui.theme

import android.app.Application
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import com.expenses.app.MainActivity
import com.expenses.app.data.settings.ThemeChoice
import com.expenses.app.data.settings.ThemeMirror
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v0.3.3 Theme switch, before the first frame: the activity sets the bar icons and the window colour from the kept
 * choice, not from the phone, so a person who chose against the phone's setting sees no flash of the other theme. The
 * activity is only created here, never shown (the settings and the screens are not involved).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MainActivityThemeTest {
    private val context: Application = RuntimeEnvironment.getApplication()

    private fun startedWith(choice: ThemeChoice): MainActivity {
        ThemeMirror(context).write(choice)
        return Robolectric.buildActivity(MainActivity::class.java).create().get()
    }

    private fun MainActivity.windowColor(): Int = (window.decorView.background as ColorDrawable).color

    private fun MainActivity.lightBarIcons(): Boolean =
        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars

    @Test fun darkChosenOnALightPhone() {
        val activity = startedWith(ThemeChoice.DARK)
        assertEquals(DarkColors.bgCanvas.toArgb(), activity.windowColor())
        // Light icons on the Dark theme: the bar does not ask for dark ("light status bar") icons.
        assertFalse(activity.lightBarIcons())
    }

    @Config(qualifiers = "night")
    @Test fun lightChosenOnADarkPhone() {
        val activity = startedWith(ThemeChoice.LIGHT)
        assertEquals(LightColors.bgCanvas.toArgb(), activity.windowColor())
        assertTrue(activity.lightBarIcons())
    }

    @Config(qualifiers = "night")
    @Test fun followingADarkPhone() {
        val activity = startedWith(ThemeChoice.SYSTEM)
        assertEquals(DarkColors.bgCanvas.toArgb(), activity.windowColor())
        assertFalse(activity.lightBarIcons())
    }
}
