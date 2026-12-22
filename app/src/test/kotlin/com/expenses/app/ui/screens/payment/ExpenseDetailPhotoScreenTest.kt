package com.expenses.app.ui.screens.payment

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.lend.LoanStatus
import com.expenses.app.ui.theme.AppTheme
import com.expenses.parser.Direction
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Expense detail's Photo section and Delete question with a kept photo (1.0.0 part F4, build/keep/v1.0.0/spec-F.md b10,
 * F 176; S15): the label, the card read as "Photo of this expense" that opens the photo, the privacy line, no "No note"
 * row above it, the same section on a lent row, and "Its photo is deleted from this phone." in the Delete question.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h800dp")
class ExpenseDetailPhotoScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<ExpenseDetailEvent>()

    private val apollo = ExpenseDetailUiState.Shown(
        details = ExpenseDetails(
            source = ExpenseSource.MANUAL,
            status = ExpenseStatus.ADDED,
            direction = Direction.DEBIT,
            merchant = "Apollo Pharmacy",
            amountMinor = 61_240,
            currency = Expense.INR,
            category = Category.MEDICAL,
            scope = ExpenseScope.ME,
            note = null,
            time = PaymentTime(at = LocalDateTime.of(2026, 11, 15, 18, 40), today = LocalDate.of(2026, 11, 16)),
            account = null,
            paidWith = PaidWith.CASH,
            originalMessage = null,
            month = YearMonth.of(2026, 11),
        ),
        edit = null,
        confirmingDelete = false,
        lendable = true,
        photo = File("0b6f9d3e-1a2b-4c5d-8e9f-0123456789ab.jpg"),
    )

    private fun show(state: ExpenseDetailUiState.Shown, photo: ImageBitmap? = ImageBitmap(3, 4)) {
        compose.setContent {
            AppTheme(dark = false, reducedMotion = true) {
                ExpenseDetailScreen(state = state, onEvent = { events += it }, photo = photo)
            }
        }
    }

    @Test fun thePhotoSectionShowsAndOpensThePhoto() {
        show(apollo)
        compose.onNodeWithText("PHOTO").performScrollTo().assertExists()
        compose.onNodeWithText("Kept on this phone only. Never sent to groups or Family.").assertExists()
        // F 176: no "No note" row above the photo.
        compose.onNodeWithText("No note").assertDoesNotExist()
        val card = compose.onNodeWithContentDescription("Photo of this expense").performScrollTo()
        // TalkBack: "Photo of this expense, button. Double-tap to open."
        val node = card.fetchSemanticsNode()
        assertEquals("open", node.config.getOrNull(SemanticsActions.OnClick)?.label)
        assertEquals(androidx.compose.ui.semantics.Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        card.performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.OpenPhoto), events)
    }

    @Test fun aNoteStillShowsAboveThePhoto() {
        show(apollo.copy(details = apollo.details.copy(note = "for Amma")))
        compose.onNodeWithText("for Amma").assertExists()
    }

    @Test fun withoutAPhotoThereIsNoSection() {
        show(apollo.copy(photo = null), photo = null)
        compose.onNodeWithText("Kept on this phone only. Never sent to groups or Family.").assertDoesNotExist()
        compose.onNodeWithContentDescription("Photo of this expense").assertDoesNotExist()
        compose.onNodeWithText("No note").assertExists()
    }

    @Test fun aPhotoStillBeingReadKeepsItsPlaceAndOpens() {
        // The card is there before the photo is decoded, so the page does not jump.
        show(apollo, photo = null)
        compose.onNodeWithContentDescription("Photo of this expense").performScrollTo().performClick()
        assertEquals(listOf<ExpenseDetailEvent>(ExpenseDetailEvent.OpenPhoto), events)
    }

    @Test fun aLentRowShowsItsPhotoToo() {
        show(
            apollo.copy(
                details = apollo.details.copy(status = ExpenseStatus.LENT),
                lendable = false,
                lent = LentInfo(
                    loanId = 1, friend = "Priya", status = LoanStatus.NOT_REPAID, amountMinor = 61_240, outMinor = 61_240,
                    before = ExpenseStatus.ADDED, repayments = 0,
                ),
            ),
        )
        compose.onNodeWithContentDescription("Photo of this expense").performScrollTo().assertExists()
        compose.onNodeWithText("No note").assertDoesNotExist()
    }

    @Test fun deleteSaysThePhotoGoesToo() {
        show(apollo.copy(confirmingDelete = true))
        compose.onNodeWithText("It will not count in November any more. Its photo is deleted from this phone.").assertExists()
    }

    @Test fun deleteWithoutAPhotoSaysNothingOfOne() {
        show(apollo.copy(photo = null, confirmingDelete = true), photo = null)
        compose.onNodeWithText("It will not count in November any more.").assertExists()
    }

    @Test fun aTypedFamilyRowHasNoBankMessageToKeep() {
        show(apollo.copy(details = apollo.details.copy(inFamilyMonth = true), confirmingDelete = true))
        compose.onNodeWithText(
            "It will not count in November or in the family month any more. Its photo is deleted from this phone.",
        ).assertExists()
    }
}
