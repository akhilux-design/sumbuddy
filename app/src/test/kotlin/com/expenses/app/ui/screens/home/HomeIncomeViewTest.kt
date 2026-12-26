package com.expenses.app.ui.screens.home

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.LocalOpenCurrency
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.ActivitySamples
import com.expenses.app.ui.screens.income.IncomeSamples
import com.expenses.app.ui.theme.AppTheme
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * How Home draws income (1.0.0 part I; design/spec/README.md I 250 to I 265): the spent card's Income line and its words,
 * the question "Is this income?" with where the money came from, its two answers and what waits after it, and the bars.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h2000dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text sizes, so heights and what wraps are known
class HomeIncomeViewTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<HomeEvent>()
    private var state by mutableStateOf(HomeSamples.default)

    private fun show(shown: HomeUiState, fontScale: Float = 1f) {
        state = shown
        compose.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalOpenCurrency provides state.currency,
            ) {
                AppTheme(dark = false, reducedMotion = true) { HomeScreen(state = state, onEvent = { events += it }) }
            }
        }
    }

    private fun swap(shown: HomeUiState) {
        state = shown
        compose.waitForIdle()
    }

    private fun count(text: String): Int = compose.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().size

    /** The spent card: the button that says what was spent. */
    private fun spentCard(): SemanticsNodeInteraction = compose.onNode(hasText("spent in november", substring = true, ignoreCase = true) and hasClickAction())

    /** What screen readers say for the spent card, thing by thing. */
    private fun spokenCard(): List<String> {
        val said = mutableListOf<String>()
        fun walk(node: SemanticsNode) {
            val words = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                ?: node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            if (words != null) said += words else node.children.forEach(::walk)
        }
        val id = spentCard().fetchSemanticsNode().id
        walk(compose.onNode(SemanticsMatcher("the card") { it.id == id }, useUnmergedTree = true).fetchSemanticsNode())
        return said
    }

    // ---- the spent card ----

    /** I 250, I 252, I 255, I 256: 195 high with the line, 145 without it: a face of 190 or 140 on its edge of 5. */
    @Test fun theCardIs195HighWithIncomeAnd145OnTheFamilySide() {
        show(HomeSamples.default)
        assertEquals(190f, spentCard().getUnclippedBoundsInRoot().height.value, 1f)
        swap(HomeSamples.default.copy(incomeMinor = 0))
        assertEquals(190f, spentCard().getUnclippedBoundsInRoot().height.value, 1f)
        for (family in listOf(HomeSamples.familyNoFamily, HomeSamples.familyMonth)) {
            swap(family)
            assertEquals(140f, spentCard().getUnclippedBoundsInRoot().height.value, 1f)
            assertEquals(0, count("Income"))
        }
    }

    @Test fun theWholeCardIsOneButtonAndSaysWhereItLeads() {
        show(HomeSamples.default)
        assertEquals(
            listOf("SPENT IN NOVEMBER", "₹18,240", "your spending + your share of splits", "Income, ₹85,000. Opens your month"),
            spokenCard().map { if (it.equals("Spent in November", ignoreCase = true)) "SPENT IN NOVEMBER" else it },
        )
        swap(HomeSamples.startFresh)
        assertEquals("Income, ₹0. Opens your month", spokenCard().last())
        swap(HomeSamples.familyNoFamily)
        assertEquals("your Family expenses on this phone. Opens your month", spokenCard().last())
        swap(HomeSamples.familyMonth)
        assertEquals("Arjun and Meera · 64 expenses. Opens the family month", spokenCard().last())

        spentCard().performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.SpentClicked), events)
    }

    /** I 257: by the currency's name. */
    @Test fun anotherCurrencyIsSaidByName() {
        show(HomeSamples.default.copy(currency = "USD", spentMinor = 41_250, incomeMinor = 120_000, content = HomeContent.StartFresh))
        assertEquals("Income, 1,200 US dollars. Opens your month", spokenCard().last())
    }

    // ---- LATEST ----

    /** I 251: Mom's income is drawn and said as on Activity, "Income" where plain money in says "Not spending", and opens its page. */
    @Test fun anIncomeInLatestSaysIncomeAndOpensItsPage() {
        val home = HomeSamples.default
        val content = home.content as HomeContent.Tracking
        show(home.copy(content = content.copy(latest = listOf(ActivitySamples.incomeRow(IncomeSamples.momToday)) + content.latest)))
        for (words in listOf("Mom", "Pocket money · UPI", "+₹2,000")) assertEquals(words, 1, count(words))
        assertEquals("Not spending", 0, count("Not spending"))

        compose.onNodeWithContentDescription("Mom, pocket money, UPI, plus ₹2,000, income").assertHasClickAction().performClick()
        assertEquals(listOf<HomeEvent>(HomeEvent.ExpenseTapped(ActivityItemId.Expense(IncomeSamples.momToday.id))), events)
    }

    // ---- the question ----

    @Test fun theQuestionAsksAndItsAnswersAreSent() {
        show(HomeIncomeSamples.asks)
        val card = compose.onNodeWithContentDescription(
            "Money in, plus ₹12,000 from Lumen Design Studio LLP. Is this income? It came by bank transfer from a company.",
        ).assertHasClickAction()
        assertEquals("See this money in", card.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick)?.label)

        card.performClick()
        answer("Income").performClick()
        answer("Not income").performClick()

        val id = HomeIncomeSamples.lumen.id
        assertEquals(listOf(HomeEvent.ExpenseTapped(ActivityItemId.Expense(id)), HomeEvent.CountIncome(id), HomeEvent.NotIncome(id)), events)
    }

    private fun answer(label: String) = compose.onNode(hasText(label) and hasClickAction() and !hasText("spent in", substring = true, ignoreCase = true))

    /** How high the target of the answer [label] is, in dp. */
    private fun touchHeight(label: String): Float = answer(label).fetchSemanticsNode().let { it.touchBoundsInRoot.height / it.layoutInfo.density.density }

    @Test fun bothAnswersAreEquallyWideAndBigEnoughToTap() {
        show(HomeIncomeSamples.asks)
        assertEquals(answer("Income").getUnclippedBoundsInRoot().width.value, answer("Not income").getUnclippedBoundsInRoot().width.value, 0.5f)
        for (label in listOf("Income", "Not income")) assertTrue(label, touchHeight(label) >= 48f)
    }

    /** Where and when it was read: the account, the app, the time alone; an earlier day's date. */
    @Test fun theCardSaysWhereAndWhenItCame() {
        val lumen = HomeIncomeSamples.lumen
        var question by mutableStateOf(lumen)
        var said = ""
        compose.setContent { said = incomeSourceText(question, today = LocalDate.of(2026, 11, 16)) }
        fun source(of: IncomeQuestion): String {
            question = of
            compose.waitForIdle()
            return said
        }
        assertTrue(source(lumen), source(lumen).startsWith("••4521 · 9:05"))
        assertTrue(source(lumen.copy(accountLast4 = null)).startsWith("9:05"))
        assertTrue(source(HomeIncomeSamples.manualAsks.question!!).startsWith("HDFC Bank · 9:05"))
        assertEquals("••4521 · 15 Nov", source(HomeIncomeSamples.orbit))
    }

    @Test fun moreWaitingIsTextUnderTheAnswers() {
        show(HomeIncomeSamples.asks)
        assertEquals(0, count("more after this"))
        swap(HomeIncomeSamples.asksTwo)
        val more = compose.onNodeWithText("1 more after this")
        assertEquals(null, more.fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick))
        assertTrue(more.getUnclippedBoundsInRoot().top > answer("Income").getUnclippedBoundsInRoot().bottom)
        swap(HomeIncomeSamples.asksAboutYesterday)
        assertEquals(1, count("2 more after this"))
    }

    /** At Android's largest font size nothing is cut: the answers are still there, each at least 48 high. */
    @Test fun theQuestionHoldsAtTheLargestText() {
        show(HomeIncomeSamples.asksTwo, fontScale = 2f)
        val yes = answer("Income").getUnclippedBoundsInRoot()
        val no = answer("Not income").getUnclippedBoundsInRoot()
        for (label in listOf("Income", "Not income")) assertTrue(label, touchHeight(label) >= 48f)
        assertTrue("inside the screen", yes.left.value >= 0f && no.right.value <= 360f)
        assertEquals(1, count("1 more after this"))
    }

    /** At a larger text size the letters reach past their line; the card's tap area does not cut them ("company."). */
    @Test fun theQuestionsLastLineIsNotCutAtALargerText() {
        show(HomeIncomeSamples.asksTwo, fontScale = 1.6f)
        val ask = compose.onNodeWithText("Is this income?", substring = true, useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("the part on the screen is the whole text", ask.size.height.toFloat(), ask.boundsInRoot.height, 0.5f)
    }

    // ---- the bars ----

    @Test fun eachBarSaysWhatWasAnsweredOnceWithUndo() {
        show(HomeIncomeSamples.counted)
        val id = HomeIncomeSamples.lumen.id
        val counted = compose.onNodeWithContentDescription("Counted as income, plus ₹12,000 from Lumen Design Studio LLP")
        assertEquals(LiveRegionMode.Polite, counted.fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion))
        compose.onNode(hasText("Undo") and hasClickAction()).performClick()

        swap(HomeIncomeSamples.kept)
        compose.onNodeWithContentDescription("Kept as money in. You won't be asked about Lumen Design Studio LLP again.")
            .fetchSemanticsNode()
        compose.onNode(hasText("Undo") and hasClickAction()).performClick()

        assertEquals(listOf<HomeEvent>(HomeEvent.UndoIncome(id), HomeEvent.UndoIncome(id)), events)
    }

    /** A payer nothing names (read again after Android stopped the app, spec-I.md b3). */
    @Test fun theCountedBarWithoutAPayerSaysTheAmount() {
        show(HomeIncomeSamples.counted.copy(incomeBar = HomeIncomeBar.Counted(1, null, 1_200_000, Expense.INR)))
        compose.onNodeWithContentDescription("Counted as income, plus ₹12,000").fetchSemanticsNode()
    }
}
