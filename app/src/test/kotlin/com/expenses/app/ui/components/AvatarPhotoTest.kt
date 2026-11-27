package com.expenses.app.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.screens.you.YouAccountScreen
import com.expenses.app.ui.screens.you.YouSamples
import com.expenses.app.ui.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * v0.3.3, 07 Profile picture: the Avatar draws the person's own picture in place of the initial, with a
 * `color/border/subtle` ring (Avatar Photo), and Account says where the picture comes from only while there is one.
 * At mdpi one px is one dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h640dp-mdpi")
class AvatarPhotoTest {
    @get:Rule
    val compose = createComposeRule()

    private val photo: ImageBitmap = ImageBitmap(PHOTO_PX, PHOTO_PX).also { bitmap ->
        Canvas(bitmap).drawRect(0f, 0f, PHOTO_PX.toFloat(), PHOTO_PX.toFloat(), Paint().apply { color = PHOTO })
    }

    private fun pixel(x: Int, y: Int): Color = compose.onNodeWithTag(TAG).captureToImage().toPixelMap()[x, y]

    private fun close(a: Color, b: Color): Boolean =
        abs(a.red - b.red) < 0.03f && abs(a.green - b.green) < 0.03f && abs(a.blue - b.blue) < 0.03f

    @Test fun thePictureFillsTheCircleInsideARing() {
        var fill = Color.Unspecified
        var ring = Color.Unspecified
        compose.setContent {
            AppTheme(dark = true) {
                fill = AppTheme.colors.accentPurple
                ring = AppTheme.colors.borderSubtle
                Avatar(initial = "A", modifier = Modifier.testTag(TAG), color = SelfAvatarColor, size = 56.dp, photo = photo)
            }
        }
        compose.waitForIdle()

        // The middle is the picture; just inside the edge (in the 2.1dp ring), top and left, is the ring's colour.
        assertTrue(close(pixel(28, 28), PHOTO))
        assertTrue(close(pixel(28, 1), ring))
        assertTrue(close(pixel(1, 28), ring))
        assertTrue(close(pixel(28, 4), PHOTO))
        assertTrue(!close(pixel(28, 28), fill))
    }

    @Test fun theRingGrowsWithTheCircle() {
        // 1.5 at 40 (Home, Account, Family month, Split), 2.1 at 56 (You, 35-you-picture); never thinner than 1.5.
        assertEquals(1.5f, photoRingWidth(40.dp).value, 0.001f)
        assertEquals(2.1f, photoRingWidth(56.dp).value, 0.001f)
        assertEquals(1.5f, photoRingWidth(32.dp).value, 0.001f)
    }

    @Test fun theRingIsThickerOnTheBiggerAvatar() {
        var ring = Color.Unspecified
        var size by mutableStateOf(56.dp)
        compose.setContent {
            AppTheme(dark = true) {
                ring = AppTheme.colors.borderSubtle
                Avatar(initial = "A", modifier = Modifier.testTag(TAG), color = SelfAvatarColor, size = size, photo = photo)
            }
        }
        compose.waitForIdle()
        // A border is drawn whole pixels wide (rounded up): at mdpi 2.1dp is 3 px and 1.5dp is 2 px. The third row from
        // the top is the ring at 56dp; at 40dp it is the picture's edge, past the ring.
        assertTrue(close(pixel(28, 1), ring))
        assertTrue(close(pixel(28, 2), ring))

        size = 40.dp
        compose.waitForIdle()
        assertTrue(close(pixel(20, 1), ring))
        assertTrue(!close(pixel(20, 2), ring))
        assertTrue(close(pixel(20, 3), PHOTO))
    }

    @Test fun withoutAPictureTheInitialIsOnTheColouredCircle() {
        var fill = Color.Unspecified
        compose.setContent {
            AppTheme(dark = true) {
                fill = AppTheme.colors.accentPurple
                Avatar(initial = "A", modifier = Modifier.testTag(TAG), color = SelfAvatarColor, size = 56.dp, contentDescription = "Arjun")
            }
        }
        compose.waitForIdle()

        assertTrue(close(pixel(28, 6), fill))
        compose.onNodeWithContentDescription("Arjun").assertExists()
    }

    @Test fun aPictureThatComesLaterReplacesTheInitialAndGoesAgain() {
        var shown: ImageBitmap? by mutableStateOf(null)
        var fill = Color.Unspecified
        compose.setContent {
            AppTheme(dark = true) {
                fill = AppTheme.colors.accentPurple
                Avatar(initial = "A", modifier = Modifier.testTag(TAG), color = SelfAvatarColor, size = 56.dp, photo = shown)
            }
        }
        compose.waitForIdle()
        assertTrue(close(pixel(28, 6), fill))

        // It fades in over 150 ms: well after that only the picture shows.
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { shown = photo }
        compose.mainClock.advanceTimeBy(50)
        assertTrue(!close(pixel(28, 28), PHOTO))
        compose.mainClock.advanceTimeBy(550)
        assertTrue(close(pixel(28, 28), PHOTO))
        assertTrue(close(pixel(28, 6), PHOTO))

        // Signed out: the initial on its circle again, at once.
        compose.mainClock.autoAdvance = true
        shown = null
        compose.waitForIdle()
        assertTrue(close(pixel(28, 6), fill))
    }

    @Test fun accountSaysWhereThePictureComesFromOnlyWhileThereIsOne() {
        var current: ImageBitmap? by mutableStateOf(photo)
        compose.setContent {
            AppTheme(dark = false) {
                CompositionLocalProvider(LocalSelfPhoto provides current) {
                    YouAccountScreen(state = YouSamples.account, onEvent = {})
                }
            }
        }
        compose.onNodeWithText("Profile picture", useUnmergedTree = true).assertExists()
        compose.onNodeWithText("From Google · only on this phone", useUnmergedTree = true).assertExists()

        current = null
        compose.onNodeWithText("Profile picture", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithText("Name").assertExists()
    }

    private companion object {
        const val TAG = "avatar"
        const val PHOTO_PX = 64
        val PHOTO = Color(0xFFFF00FF)
    }
}
