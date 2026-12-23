package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import com.expenses.app.data.category.Category
import com.expenses.app.ui.theme.AppTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Add expense's photo parts as the person sees and hears them (1.0.0 part F, build/keep/v1.0.0/spec-F.md (d), b7, b9;
 * F 158 to F 175): the row's words in each state and whether it is a button, the Keep row, the words on the fields a
 * photo filled (never colour alone), the bill's other currency and month, and the sheet the row opens.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
class AddExpensePhotoScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<AddExpenseEvent>()
    private val today = LocalDate.of(2026, 11, 16)
    private val empty = AddExpenseUiState.empty(today).copy(canTakePhoto = true)
    private val withPhoto = empty.copy(photo = PhotoUi.Reading, photoName = "a.jpg")
    private val filled = withPhoto.copy(
        photo = PhotoUi.Filled(FilledNote.ALL),
        amountText = "612.40",
        whatFor = "Apollo Pharmacy",
        category = Category.MEDICAL,
        date = today.minusDays(1),
        photoFilled = PhotoField.entries.toSet(),
    )

    private fun show(state: AddExpenseUiState) {
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) {
                AddExpenseScreen(state = state, onEvent = { events += it }, focusAmount = false)
            }
        }
    }

    private fun row(title: String) = compose.onNode(hasText(title, substring = true) and hasClickAction())

    private fun shows(vararg texts: String) = texts.forEach {
        compose.onNodeWithText(it, useUnmergedTree = true).performScrollTo().assertExists()
    }

    private fun hides(vararg texts: String) = texts.forEach { compose.onNodeWithText(it, useUnmergedTree = true).assertDoesNotExist() }

    /** F 158: the row is first, a button, and opens the sheet. */
    @Test fun theIdleRowOpensThePhotoSheet() {
        show(empty)
        shows("Fill in from a photo", "Best with a bill or price tag")
        hides("Keep this photo", "FROM PHOTO", "From your photo")
        row("Fill in from a photo").assertHasClickAction().performClick()
        assertEquals(listOf<AddExpenseEvent>(AddExpenseEvent.PhotoRowTapped), events)
    }

    /** F 163, F 164: busy rows are not buttons and say what they do. */
    @Test fun theBusyRowsSayWhatTheyDo() {
        show(withPhoto.copy(photo = PhotoUi.GettingReady(42)))
        compose.onNode(hasContentDescription("Getting the photo reader ready, 42 percent")).assertHasNoClickAction()
        shows("Keep this photo", "Saved on this phone only, with this expense")
    }

    @Test fun readingSaysSo() {
        show(withPhoto)
        compose.onNode(hasContentDescription("Reading your photo")).assertHasNoClickAction()
    }

    /** F 165, F 166: every field the photo filled says so in words. */
    @Test fun theFilledFieldsSaySoInWords() {
        show(filled)
        shows("Filled in from your photo", "Check the details below", "From your photo", "From your photo · tap to change")
        // The Tags under the amount and on the CATEGORY line (screen readers hear the fields instead).
        assertEquals(2, compose.onAllNodes(hasText("FROM PHOTO"), useUnmergedTree = true).fetchSemanticsNodes().size)
        compose.onNode(
            hasContentDescription("Amount") and
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "from your photo"),
        ).assertExists()
        compose.onNode(
            hasText("Medical") and SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected, from your photo"),
        ).assertExists()
        row("Filled in from your photo").performScrollTo().performClick()
        assertEquals(listOf<AddExpenseEvent>(AddExpenseEvent.PhotoRowTapped), events)
    }

    /** A field the person changed loses its words; the others keep theirs. */
    @Test fun onlyTheFieldsStillFromThePhotoSaySo() {
        show(filled.copy(photoFilled = setOf(PhotoField.WHAT_FOR)))
        shows("From your photo")
        hides("FROM PHOTO", "From your photo · tap to change")
        shows("Tap to change the date")
    }

    /** F 168. */
    @Test fun aPrintedPriceSaysSo() {
        show(filled.copy(amountText = "1299", printedPrice = true))
        shows("Printed price (MRP). Change it if you paid less.")
        // F 168 draws the photo's amount grouped; the field holds plain digits (BW11-10).
        shows("₹1,299")
    }

    /** F 173. */
    @Test fun aBillInAnotherCurrencyNamesIt() {
        show(filled.copy(amountText = "", billCurrency = "USD", photoFilled = setOf(PhotoField.WHAT_FOR, PhotoField.CATEGORY)))
        // 1.0.0 part G (S18, G 219): US dollars not added.
        shows("This bill looks like US dollars. Add US dollars in You to keep it apart.")
    }

    @Test fun aBillInACurrencyTheAppCannotNameSaysItIsNotRupees() {
        show(filled.copy(amountText = "", billCurrency = "XXX", photoFilled = emptySet()))
        shows("This bill is not in rupees. Type the amount in rupees.")
    }

    /** F 174. */
    @Test fun aBillFromAnotherMonthCountsThere() {
        show(filled.copy(date = LocalDate.of(2026, 10, 30)))
        shows("30 Oct", "From your photo · counts in October")
        compose.onNodeWithText("Add to October").assertExists() // the footer, which does not scroll
    }

    /** F 175: with Split this on, the Keep row has no switch and says why. */
    @Test fun aSplitSaysThePhotoIsNotKept() {
        show(filled.copy(splitThis = true))
        shows("Not kept for a split. Turn off Split this to keep it.")
        compose.onNode(hasText("Keep this photo", substring = true) and hasClickAction()).assertDoesNotExist()
    }

    /** F 165, OW-6: with a photo in, the Keep row is a switch that is on; a tap turns it off. */
    @Test fun theKeepRowIsASwitchThatIsOn() {
        show(filled)
        keepSwitch().performScrollTo().assertIsOn().performClick()
        assertEquals(listOf<AddExpenseEvent>(AddExpenseEvent.KeepPhotoChanged(false)), events)
    }

    /** OW-6: on in every state of the photo row, from the moment a photo is in (F 163, F 164, F 170, F 171). */
    @Test fun theKeepRowIsOnWhileThePhotoIsReadAndWhenItCouldNotBe() {
        var state by mutableStateOf(withPhoto.copy(photo = PhotoUi.GettingReady(42)))
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) { AddExpenseScreen(state = state, onEvent = {}, focusAmount = false) }
        }
        listOf(withPhoto, withPhoto.copy(photo = PhotoUi.CouldNotRead), withPhoto.copy(photo = PhotoUi.SetupFailed)).forEach {
            keepSwitch().assertIsOn()
            state = it
            compose.waitForIdle()
        }
        keepSwitch().assertIsOn()
    }

    /** Not drawn since OW-6: the person turned it off; the row says the same words and its switch is off. */
    @Test fun theKeepRowTurnedOffIsASwitchThatIsOff() {
        show(filled.copy(keepPhotoChoice = false))
        shows("Keep this photo", "Saved on this phone only, with this expense")
        keepSwitch().performScrollTo().assertIsOff().performClick()
        assertEquals(listOf<AddExpenseEvent>(AddExpenseEvent.KeepPhotoChanged(true)), events)
    }

    private fun keepSwitch() = compose.onNode(hasText("Keep this photo", substring = true) and hasClickAction())

    /** F 170, F 171, F 172. */
    @Test fun theOtherRowsSayWhatHappened() {
        show(withPhoto.copy(photo = PhotoUi.CouldNotRead))
        row("Could not read this photo").assertExists()
    }

    @Test fun setUpFailedCanBeTriedAgain() {
        show(withPhoto.copy(photo = PhotoUi.SetupFailed))
        row("Could not set up photo reading").assertExists()
    }

    @Test fun offlineCanBeTriedAgain() {
        show(withPhoto.copy(photo = PhotoUi.Offline))
        row("Photo reading needs internet once").assertExists()
    }

    @Test fun withoutPlayServicesTheRowIsNotAButton() {
        show(empty.copy(photo = PhotoUi.NeedsPlayServices))
        shows("Photo reading needs Google Play services", "Type the details in.")
        row("Photo reading needs Google Play services").assertDoesNotExist()
        hides("Keep this photo")
    }

    /** F 160, F 169: the sheet over the form, its choices sent as the form's events. */
    @Test fun theSheetsChoicesAreTheFormsEvents() {
        show(filled.copy(sheet = PhotoSheetKind.AfterPhoto))
        compose.onNode(hasText("Clear what the photo filled", substring = true) and hasClickAction()).performClick()
        compose.onNode(hasText("Choose another photo", substring = true) and hasClickAction()).performClick()
        compose.onNode(hasText("Take another photo", substring = true) and hasClickAction()).performClick()
        compose.onNode(hasText("Cancel") and hasClickAction()).performClick()
        assertEquals(
            listOf(AddExpenseEvent.ClearPhoto, AddExpenseEvent.ChoosePhoto, AddExpenseEvent.TakePhoto, AddExpenseEvent.SheetClosed),
            events,
        )
    }

    /** A photo's amount in a focused, empty amount leaves the cursor after it, so the next digit goes at its end. */
    @Test fun aPhotosAmountPutsTheCursorAtItsEnd() {
        var state by mutableStateOf(empty)
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) {
                AddExpenseScreen(state = state, onEvent = { events += it }, focusAmount = true)
            }
        }
        compose.waitForIdle()
        state = filled
        compose.waitForIdle()
        compose.onNode(hasSetTextAction() and hasContentDescription("Amount")).assert(
            SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(6)),
        )
    }

    /** What the person types keeps their cursor: a digit typed at the start stays at the start. */
    @Test fun typingKeepsTheCursorWhereItIs() {
        var state by mutableStateOf(empty.copy(amountText = "50"))
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) {
                AddExpenseScreen(
                    state = state,
                    onEvent = { event ->
                        events += event
                        if (event is AddExpenseEvent.AmountChanged) state = state.copy(amountText = event.text)
                    },
                    focusAmount = false,
                )
            }
        }
        val amount = compose.onNode(hasSetTextAction() and hasContentDescription("Amount"))
        amount.performClick()
        amount.performTextInputSelection(TextRange(0))
        amount.performTextInput("1")
        compose.waitForIdle()
        assertEquals("150", state.amountText)
        amount.assert(SemanticsMatcher.expectValue(SemanticsProperties.TextSelectionRange, TextRange(1)))
    }

    @Test fun theOutcomeIsToldInWords() {
        var told = ""
        compose.setContent {
            AppTheme(dark = true, reducedMotion = true) {
                told = photoNewsText(PhotoNews(PhotoField.entries.toSet(), 1))
            }
        }
        compose.waitForIdle()
        assertEquals("Filled in from your photo: amount, what it was for, category and date. Check them.", told)
    }
}
