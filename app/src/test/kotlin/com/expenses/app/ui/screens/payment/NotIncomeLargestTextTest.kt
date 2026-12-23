package com.expenses.app.ui.screens.payment

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Not income?" (I 292) at the largest text on a short and on a narrow phone (W10 review, BW10-3): both choices are whole
 * on the screen, 48 high to a finger, and the switch above them is reached by scrolling. The dialog's window takes its
 * text size from the phone, so the phone's own is set.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so what does not fit is known
class NotIncomeLargestTextTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = ArrayList<ExpenseDetailEvent>()

    @Before fun largestText() = RuntimeEnvironment.setFontScale(2f)

    @Test
    @Config(qualifiers = "w360dp-h592dp-xhdpi")
    fun bothChoicesAndTheSwitchAreReachableOnAShortPhone() = check()

    @Test
    @Config(qualifiers = "w320dp-h663dp-xhdpi")
    fun bothChoicesAndTheSwitchAreReachableOnANarrowPhone() = check()

    private fun check() {
        val income = IncomeInfo(IncomeReason.SALARY_WORDS, canStop = true)
        val state = ExpenseDetailUiState.Shown(
            details = IncomeSamples.bluepeak.details(), edit = null, confirmingDelete = false, income = income,
            notIncome = NotIncomeAsk(canStop = true),
        )
        compose.setContent { AppTheme(dark = false) { ExpenseDetailScreen(state = state, onEvent = { events += it }) } }

        val screen = compose.onNode(isDialog()).getBoundsInRoot()
        for (words in listOf("Not income", "Keep it")) {
            val choice = compose.onNode(hasText(words) and hasClickAction() and inTheDialog).assertIsDisplayed().getBoundsInRoot()
            assertTrue("$words is ${choice.height}", choice.height >= 48.dp)
            assertTrue("$words ends at ${choice.bottom} of ${screen.bottom}", choice.bottom <= screen.bottom)
        }
        val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        val row = compose.onNode(switch and hasText("Don't count money from Bluepeak Software Pvt Ltd by itself"))
        row.performScrollTo().assertIsDisplayed()
        row.performClick()
        compose.onNodeWithText("Keep it").performClick()
        assertEquals(listOf(ExpenseDetailEvent.NotIncomeStop(true), ExpenseDetailEvent.DismissNotIncome), events)
    }

    private val inTheDialog = androidx.compose.ui.test.hasAnyAncestor(isDialog())
}
