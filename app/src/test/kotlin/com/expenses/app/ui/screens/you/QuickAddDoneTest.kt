package com.expenses.app.ui.screens.you

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.shell.MainScaffold
import com.expenses.app.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Done stands out (design/spec/README.md B 36 and B 37, 22 Dec): the Quick add sheet's one closing action is Primary, as
 * the note's Got it (D 78), so its face is the brand green and never the sheet's own grey, which read as disabled.
 * Sampled left of the label, inside the face. At mdpi one px is one dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp-mdpi")
class QuickAddDoneTest {
    @get:Rule
    val compose = createComposeRule()

    private var brand = Color.Unspecified
    private var sheet = Color.Unspecified

    private fun show(state: YouUiState, dark: Boolean) {
        compose.setContent {
            AppTheme(dark = dark, reducedMotion = true) {
                brand = AppTheme.colors.brandPrimary
                sheet = AppTheme.colors.bgSurfaceRaised
                MainScaffold(active = MainTab.You, onSelect = {}) { padding ->
                    YouScreen(state = state, contentPadding = padding, onEvent = {})
                }
            }
        }
        compose.waitForIdle()
    }

    private fun doneFace(): Color =
        compose.onNode(hasText("Done") and hasClickAction()).captureToImage().toPixelMap()[FACE_X, FACE_Y]

    private fun close(a: Color, b: Color): Boolean =
        abs(a.red - b.red) < TOLERANCE && abs(a.green - b.green) < TOLERANCE && abs(a.blue - b.blue) < TOLERANCE

    private fun assertDoneIsGreen(state: YouUiState, dark: Boolean) {
        show(state, dark)
        val face = doneFace()
        assertTrue("Done's face should be brand/primary $brand, was $face", close(face, brand))
        assertFalse("Done's face must not be the sheet's colour $sheet", close(face, sheet))
    }

    @Test fun tileAddedDoneIsPrimaryInDark() = assertDoneIsGreen(YouSamples.quickAddTileAdded, dark = true)

    @Test fun tileAddedDoneIsPrimaryInLight() = assertDoneIsGreen(YouSamples.quickAddTileAdded, dark = false)

    @Test fun stepsDoneIsPrimaryInDark() = assertDoneIsGreen(YouSamples.quickAddSteps, dark = true)

    @Test fun stepsDoneIsPrimaryInLight() = assertDoneIsGreen(YouSamples.quickAddSteps, dark = false)

    private companion object {
        /** 24dp in from the face's left edge (clear of the 16dp corner and of the centred label), 20dp down. */
        const val FACE_X = 24
        const val FACE_Y = 20
        const val TOLERANCE = 0.03f
    }
}
