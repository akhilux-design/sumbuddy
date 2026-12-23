package com.expenses.app.ui.screens.payment

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.expenses.app.R
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The photo sheets over Add expense (1.0.0 part F, build/keep/v1.0.0/spec-F.md b4, (d); F 160, F 161, F 169): which
 * choices each shows, with and without a camera, their words, each card one button read whole, and Cancel.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class PhotoSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private val choices = mutableListOf<PhotoSheetChoice>()
    private var dismisses = 0

    private fun show(kind: PhotoSheetKind, canTakePhoto: Boolean = true) {
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) {
                PhotoSheet(
                    kind = kind,
                    canTakePhoto = canTakePhoto,
                    onChoice = { choices += it },
                    onDismiss = { dismisses++ },
                    overlay = null,
                )
            }
        }
    }

    private fun button(label: String) = compose.onNode(hasText(label, substring = true) and hasClickAction())

    private fun shows(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertExists() }

    private fun hides(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist() }

    @Test fun theChoicesFollowTheSheetAndTheCamera() {
        assertEquals(
            listOf(PhotoSheetChoice.TakePhoto, PhotoSheetChoice.ChoosePhoto),
            photoSheetChoices(PhotoSheetKind.Choose, canTakePhoto = true),
        )
        assertEquals(listOf(PhotoSheetChoice.ChoosePhoto), photoSheetChoices(PhotoSheetKind.Choose, canTakePhoto = false))
        assertEquals(
            listOf(PhotoSheetChoice.TakePhoto, PhotoSheetChoice.ChoosePhoto, PhotoSheetChoice.ClearPhoto),
            photoSheetChoices(PhotoSheetKind.AfterPhoto, canTakePhoto = true),
        )
        assertEquals(
            listOf(PhotoSheetChoice.ChoosePhoto, PhotoSheetChoice.ClearPhoto),
            photoSheetChoices(PhotoSheetKind.AfterPhoto, canTakePhoto = false),
        )
    }

    /** F 160. */
    @Test fun fillInFromAPhotoOffersTheCameraAndThePicker() {
        show(PhotoSheetKind.Choose)
        shows(
            "Fill in from a photo",
            "Take a photo",
            "Opens your camera app",
            "Choose from your photos",
            "SumBuddy sees only the one you pick",
            "Read on this phone and never uploaded. Kept with this expense unless you turn off Keep this photo.",
            "Google’s ML Kit does the reading. It sends Google usage details, like your phone model, never the photo.",
            "Cancel",
        )
        hides("Change the photo", "Clear what the photo filled", "Take another photo")

        button("Take a photo").performClick()
        button("Choose from your photos").performClick()
        assertEquals(listOf(PhotoSheetChoice.TakePhoto, PhotoSheetChoice.ChoosePhoto), choices)
        assertEquals(0, dismisses)
    }

    /**
     * OW-6 (owner, 23 Dec): Keep this photo is on by default, so the sheet no longer says a photo is kept only when
     * asked. Word for word, as F 160, F 161 and F 169 draw it.
     */
    @Test fun thePrivacyLineSaysThePhotoIsKeptUnlessKeepIsTurnedOff() {
        val words = ApplicationProvider.getApplicationContext<Context>().getString(R.string.photo_sheet_privacy)
        assertEquals("Read on this phone and never uploaded. Kept with this expense unless you turn off Keep this photo.", words)
        show(PhotoSheetKind.Choose)
        shows(words)
        hides("Read on this phone and never uploaded. Not kept unless you turn on Keep this photo.")
    }

    /** F 161. */
    @Test fun withoutACameraOnlyThePickerShows() {
        show(PhotoSheetKind.Choose, canTakePhoto = false)
        shows("Fill in from a photo", "Choose from your photos")
        hides("Take a photo", "Opens your camera app")
    }

    /** F 169. */
    @Test fun changeThePhotoOffersAnotherAndClearing() {
        show(PhotoSheetKind.AfterPhoto)
        shows(
            "Change the photo",
            "Take another photo",
            "Opens your camera app",
            "Choose another photo",
            "SumBuddy sees only the one you pick",
            "Clear what the photo filled",
            "What you typed stays",
            "Read on this phone and never uploaded. Kept with this expense unless you turn off Keep this photo.",
        )
        hides("Fill in from a photo", "Take a photo", "Choose from your photos")

        button("Clear what the photo filled").performClick()
        assertEquals(listOf(PhotoSheetChoice.ClearPhoto), choices)
    }

    /** Not drawn: after a photo on a phone without a camera. */
    @Test fun changeThePhotoWithoutACamera() {
        show(PhotoSheetKind.AfterPhoto, canTakePhoto = false)
        shows("Choose another photo", "Clear what the photo filled")
        hides("Take another photo")
    }

    @Test fun eachChoiceIsOneButtonReadWithItsLine() {
        show(PhotoSheetKind.AfterPhoto)
        listOf(
            "Take another photo" to "Opens your camera app",
            "Choose another photo" to "SumBuddy sees only the one you pick",
            "Clear what the photo filled" to "What you typed stays",
        ).forEach { (title, line) ->
            val read = button(title).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
            assertEquals(listOf(title, line), read)
        }
    }

    @Test fun cancelClosesAndChoosesNothing() {
        show(PhotoSheetKind.Choose)
        compose.onNode(hasText("Cancel") and hasClickAction()).performClick()
        assertEquals(1, dismisses)
        assertEquals(emptyList<PhotoSheetChoice>(), choices)
    }
}
