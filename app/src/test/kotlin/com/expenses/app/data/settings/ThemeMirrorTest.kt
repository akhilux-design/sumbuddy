package com.expenses.app.data.settings

import android.app.Application
import android.app.UiModeManager
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** v0.3.3 Theme switch: the copy of the choice that the first frame and Android's launch screen read. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ThemeMirrorTest {
    private val context: Application = RuntimeEnvironment.getApplication()
    private val uiModes = shadowOf(context.getSystemService(UiModeManager::class.java))

    @Test fun followsThePhoneUntilAChoiceIsKept() {
        assertEquals(ThemeChoice.SYSTEM, ThemeMirror(context).read())
    }

    @Test fun aChoiceIsReadBackAfterARestart() {
        ThemeMirror(context).write(ThemeChoice.DARK)
        assertEquals(ThemeChoice.DARK, ThemeMirror(context).read())

        ThemeMirror(context).write(ThemeChoice.LIGHT)
        assertEquals(ThemeChoice.LIGHT, ThemeMirror(context).read())
    }

    /** Android 12 and later draw the launch screen in the app's own night mode, so it is set with the choice. */
    @Test fun theAppNightModeFollowsTheChoice() {
        val mirror = ThemeMirror(context)
        mirror.write(ThemeChoice.DARK)
        assertEquals(UiModeManager.MODE_NIGHT_YES, uiModes.applicationNightMode)
        mirror.write(ThemeChoice.LIGHT)
        assertEquals(UiModeManager.MODE_NIGHT_NO, uiModes.applicationNightMode)
        mirror.write(ThemeChoice.SYSTEM)
        assertEquals(UiModeManager.MODE_NIGHT_AUTO, uiModes.applicationNightMode)
        assertEquals(ThemeChoice.SYSTEM, ThemeMirror(context).read())
    }
}
