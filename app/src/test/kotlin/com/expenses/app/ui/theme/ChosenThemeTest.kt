package com.expenses.app.ui.theme

import android.app.Application
import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.expenses.app.data.settings.ThemeChoice
import com.expenses.app.ui.components.core.AppText
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v0.3.3 Theme switch: the app shows the stored choice, switches in place when it changes (nothing is rebuilt, so what
 * the person was doing stays), and tells the activity when Dark turns on or off for the system bars.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ChosenThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private val kept = mutableListOf<ThemeChoice>()
    private val looks = mutableListOf<Boolean>()

    /** Shows "dark" or "light" from [AppTheme], and a tap counter whose count lives in the composition. */
    private fun show(stored: Flow<ThemeChoice>, keptAtStart: ThemeChoice) {
        compose.setContent {
            ChosenTheme(stored = stored, kept = keptAtStart, onStored = { kept += it }, onLook = { looks += it }) {
                var taps by remember { mutableIntStateOf(0) }
                AppText(text = if (AppTheme.colors.isDark) "dark" else "light", style = AppTheme.type.bodyM)
                AppText(
                    text = "taps $taps",
                    style = AppTheme.type.bodyM,
                    modifier = Modifier.testTag("taps").clickable { taps++ },
                )
            }
        }
    }

    @Test fun theKeptChoiceShowsUntilTheSettingsLoad() {
        show(stored = MutableSharedFlow(), keptAtStart = ThemeChoice.DARK)
        compose.onNodeWithText("dark").assertExists()
        assertEquals(listOf(true), looks)
        // Nothing was read from the settings yet, so nothing is written back.
        assertEquals(emptyList<ThemeChoice>(), kept)
    }

    @Test fun aNewChoiceAppliesAtOnceAndKeepsWhatIsOnScreen() {
        val stored = MutableStateFlow(ThemeChoice.DARK)
        show(stored = stored, keptAtStart = ThemeChoice.DARK)
        compose.onNodeWithTag("taps").performClick().performClick()
        compose.onNodeWithText("taps 2").assertExists()

        stored.value = ThemeChoice.LIGHT
        compose.waitForIdle()

        compose.onNodeWithText("light").assertExists()
        // The content was recomposed in place, not rebuilt: its state is still there.
        compose.onNodeWithText("taps 2").assertExists()
        assertEquals(listOf(true, false), looks)
        assertEquals(listOf(ThemeChoice.DARK, ThemeChoice.LIGHT), kept)
    }

    @Test fun aStaleCopyIsCorrectedByTheSettings() {
        show(stored = MutableStateFlow(ThemeChoice.LIGHT), keptAtStart = ThemeChoice.DARK)
        compose.waitForIdle()
        compose.onNodeWithText("light").assertExists()
        assertEquals(listOf(ThemeChoice.LIGHT), kept)
        assertEquals(false, looks.last())
    }

    @Test fun followingThePhoneShowsLightOnALightPhone() {
        show(stored = MutableStateFlow(ThemeChoice.SYSTEM), keptAtStart = ThemeChoice.SYSTEM)
        compose.onNodeWithText("light").assertExists()
    }

    @Config(qualifiers = "night")
    @Test fun followingThePhoneShowsDarkOnADarkPhone() {
        show(stored = MutableStateFlow(ThemeChoice.SYSTEM), keptAtStart = ThemeChoice.SYSTEM)
        compose.onNodeWithText("dark").assertExists()
    }

    /**
     * androidx's edge to edge setup puts the bars back to the look the activity started with on every configuration
     * change (on Android 12 and later a switch itself changes the app's night mode), so the look is set again after it.
     */
    @Test fun theLookIsSetAgainAfterAConfigurationChange() {
        val base = Configuration(RuntimeEnvironment.getApplication().resources.configuration)
        var configuration by mutableStateOf(base)
        compose.setContent {
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                ChosenTheme(MutableStateFlow(ThemeChoice.DARK), ThemeChoice.DARK, onStored = {}, onLook = { looks += it }) {}
            }
        }
        compose.waitForIdle()
        configuration = Configuration(base).apply { fontScale = base.fontScale + 0.3f }
        compose.waitForIdle()
        assertEquals(listOf(true, true), looks)
    }

    @Config(qualifiers = "night")
    @Test fun aChoiceWinsOverThePhone() {
        show(stored = MutableStateFlow(ThemeChoice.LIGHT), keptAtStart = ThemeChoice.LIGHT)
        compose.onNodeWithText("light").assertExists()
        assertEquals(listOf(false), looks)
    }

    /** v0.3.3 84 (suggestion 7): Match the phone turned on again shows the phone's theme at once, in place. */
    @Config(qualifiers = "night")
    @Test fun matchingThePhoneAgainShowsThePhonesThemeAtOnce() {
        val stored = MutableStateFlow(ThemeChoice.LIGHT)
        show(stored = stored, keptAtStart = ThemeChoice.LIGHT)
        compose.onNodeWithTag("taps").performClick()
        compose.onNodeWithText("light").assertExists()

        stored.value = ThemeChoice.SYSTEM
        compose.waitForIdle()

        compose.onNodeWithText("dark").assertExists()
        compose.onNodeWithText("taps 1").assertExists()
        assertEquals(listOf(false, true), looks)
        assertEquals(listOf(ThemeChoice.LIGHT, ThemeChoice.SYSTEM), kept)
    }
}
