package com.expenses.app.data.category

import com.expenses.app.data.income.IncomeBefore
import com.expenses.app.data.income.IncomeFixtures.income
import com.expenses.app.data.income.IncomeFixtures.moneyIn
import com.expenses.app.data.income.IncomeFixtures.november
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.CategoryRule
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.ReviewItem
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.lend.PersonChoice
import com.expenses.parser.Direction
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The payer rules of income ("Every time from …", "Don't count … by itself"; 1.0.0 part I, build/keep/v1.0.0/spec-I.md
 * b3, b4, c1): kept apart from the payments' category rules, written and undone together with the money in, and read
 * nowhere else. Every name is made up.
 */
@RunWith(RobolectricTestRunner::class)
class IncomeRulesTest {
    private val test = TestDatabase()
    private val expenses get() = test.expenses
    private val rules get() = test.db.categoryRuleDao()

    @After fun close() = test.close()

    // ---- the keys ----

    @Test fun noMerchantKeyHoldsTheSignOfAPayerRule() {
        for (name in listOf("income:Mom", "Income: Bluepeak", "a:b@upi", ":", "mom:", "INCOME:SALARY")) {
            assertFalse(name, ':' in CategoryGuesser.merchantKey(name))
        }
        assertEquals(listOf("income:mom", "income:${CategoryGuesser.merchantKey("mom@okaxis")}"), IncomeRules.incomeKeys("Mom", "mom@okaxis"))
        assertEquals(listOf("income:mom"), IncomeRules.incomeKeys("Mom", "MOM"))
        assertTrue(IncomeRules.incomeKeys(null, null).isEmpty())
        assertTrue(IncomeRules.incomeKeys("  ", "").isEmpty())
    }

    @Test fun theNamesRuleIsReadBeforeTheUpiIds() = runTest {
        rules.upsert(CategoryRule(IncomeRules.incomeKeys("Mom", null).single(), Category.GIFT))
        rules.upsert(CategoryRule(IncomeRules.incomeKeys("mom@okaxis", null).single(), Category.POCKET_MONEY))

        assertEquals(Category.GIFT, expenses.incomeRuleFor("Mom", "mom@okaxis"))
        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor(null, "mom@okaxis"))
        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor("Someone else", "mom@okaxis"))
        assertNull(expenses.incomeRuleFor("Someone else", null))
        assertNull(expenses.incomeRuleFor(null, null))
    }

    @Test fun aRuleMadeFromANameAndAUpiIdMatchesALaterRowWithOnlyOneOfThem() = runTest {
        val id = expenses.moneyIn(200_000, payer = "Sunita Sharma", vpa = "sunita@okaxis", paidWith = PaidWith.UPI)
        assertNotNull(expenses.countAsIncome(id, Category.POCKET_MONEY, everyTime = true))

        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor(null, "sunita@okaxis"))
        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor("Sunita Sharma", null))
    }

    // ---- a payment never meets one ----

    @Test fun aPaymentToAPayerWithARuleKeepsItsSpendingGuess() = runTest {
        val id = expenses.moneyIn(200_000, payer = "Swiggy", vpa = "swiggy@icici")
        assertNotNull(expenses.countAsIncome(id, Category.OTHER_INCOME, everyTime = true))

        // Neither for a payment nor for money in: only the reader, after its guards, follows a payer rule.
        assertEquals(CategoryChoice(Category.FOOD), expenses.guessChoice("Swiggy", "swiggy@icici"))
        assertEquals(Category.FOOD, expenses.guessCategory("Swiggy"))
    }

    @Test fun guessChoiceNeverGivesAnIncomeCategoryEvenFromAPlainRule() = runTest {
        // A row no write of the app makes.
        rules.upsert(CategoryRule(CategoryGuesser.merchantKey("Bluepeak"), Category.SALARY))

        assertFalse(expenses.guessChoice("Bluepeak", null).category.isIncome)
        assertFalse(expenses.guessChoice(null, "Bluepeak").category.isIncome)
    }

    @Test fun rememberCategoryRefusesAnIncomeCategory() = runTest {
        expenses.rememberCategory("Mom", Category.POCKET_MONEY)
        assertNull(rules.get(CategoryGuesser.merchantKey("Mom")))
        assertNull(expenses.incomeRuleFor("Mom"))
        // The person's own rule for paying Mom stays what it was.
        expenses.rememberCategory("Mom", Category.GROCERIES)
        expenses.rememberCategory("Mom", Category.SALARY)
        assertEquals(Category.GROCERIES, expenses.guessCategory("Mom"))
    }

    @Test fun moneyInAddedFromNeedsReviewStaysPlainWhateverItsPayersRuleIs() = runTest {
        val ruled = expenses.moneyIn(200_000, payer = "Sunita Sharma")
        assertNotNull(expenses.countAsIncome(ruled, Category.POCKET_MONEY, everyTime = true))
        val item = test.reviews.add(ReviewItem(smsId = 4, sender = "VM-HDFCBK", body = "Rs 500 credited", receivedAt = nov(9), hint = "amount"))
        val stored = test.reviews.get(item)!!

        // What Needs review stores for "Money in" (ReviewDetailViewModel): the payee's guess, never the payer rule.
        val guess = expenses.guessChoice("Sunita Sharma", null)
        expenses.insert(
            Expense(
                amountMinor = 50_000, direction = Direction.CREDIT, counterparty = "Sunita Sharma", category = guess.category,
                occurredAt = stored.receivedAt, source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, smsId = stored.smsId,
                smsReceivedAt = stored.receivedAt, smsSender = stored.sender,
            ),
        )

        assertEquals(200_000L, expenses.income())
    }

    // ---- Count as income, Not income and Undo ----

    @Test fun undoPutsTheMoneyInAndTheRulesBackExactly() = runTest {
        // Money in the person had put in Shopping for Family, from a payer they had said never to count.
        val id = expenses.moneyIn(200_000, payer = "Sunita Sharma", vpa = "sunita@okaxis", category = Category.SHOPPING, scope = ExpenseScope.FAMILY)
        rules.upsert(CategoryRule(IncomeRules.incomeKeys("Sunita Sharma", null).single(), Category.OTHER))
        val was = expenses.get(id)!!

        val before = expenses.countAsIncome(id, Category.POCKET_MONEY, everyTime = true)!!
        assertEquals(was.copy(category = Category.POCKET_MONEY, scope = ExpenseScope.ME), expenses.get(id))
        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor("Sunita Sharma"))
        assertTrue(before.wroteRule)

        // Through the text the sheet hands to the screen under it.
        expenses.undoIncome(IncomeBefore.decode(before.encode())!!)
        assertEquals(was, expenses.get(id))
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Sunita Sharma"))
        assertNull(rules.get(IncomeRules.incomeKeys("sunita@okaxis", null).single()))
    }

    // ---- W10 review, BW10-1 and BW10-7: marks about one money in, beside the payer rules ----

    @Test fun theMarksAreNeverPayerRules() = runTest {
        val rule = IncomeRules.incomeKeys("Row 12: read", null).single()
        assertTrue(IncomeRules.isPayerRule(rule))
        assertFalse(IncomeRules.isPayerRule(IncomeRules.takenOutKey(12)))
        assertFalse(IncomeRules.isPayerRule(IncomeRules.readPayerKey(12, "Sunita Sharma")!!))
        assertNull(IncomeRules.readPayerKey(12, " - "))
        // The marks of 1 and of 12 are apart.
        assertFalse(IncomeRules.readPayerKey(12, "Sunita")!!.startsWith(IncomeRules.readPayerPrefix(1)))
    }

    @Test fun everyRuleFollowsThePayerAsReadAfterFromWasChangedTwice() = runTest {
        val id = expenses.moneyIn(200_000, payer = "Sunita Sharma", vpa = "sunita@okaxis", app = "com.phonepe.app")
        expenses.updateEdited(expenses.get(id)!!.copy(counterparty = "Mum", note = "rent"))
        expenses.updateEdited(expenses.get(id)!!.copy(counterparty = "Mother"))
        assertEquals("Mother", expenses.get(id)!!.counterparty)

        val before = expenses.countAsIncome(id, Category.POCKET_MONEY, everyTime = true)!!
        for (name in listOf("SUNITA SHARMA", "Mother", "sunita@okaxis")) assertEquals(name, Category.POCKET_MONEY, expenses.incomeRuleFor(name))
        // Only the name it was read with and the one it shows, not the one in between.
        assertNull(expenses.incomeRuleFor("Mum"))
        expenses.undoIncome(IncomeBefore.decode(before.encode())!!)
        for (name in listOf("SUNITA SHARMA", "Mother", "sunita@okaxis")) assertNull(name, expenses.incomeRuleFor(name))
    }

    @Test fun aQuestionDoesNotStandForAPayerAnsweredUnderTheNameTheBankSends() = runTest {
        val first = expenses.moneyIn(1_200_000, payer = "Orbit Logistics")
        val second = expenses.moneyIn(1_300_000, nov(12), payer = "Orbit Logistics")
        assertTrue(expenses.incomeAskStands(second))
        expenses.updateEdited(expenses.get(second)!!.copy(counterparty = "Freelance"))
        assertTrue(expenses.incomeAskStands(second))
        assertNotNull(expenses.answerNotIncome(first))
        assertFalse(expenses.incomeAskStands(second))
    }

    @Test fun undoNeverTouchesARuleTheTapDidNotWrite() = runTest {
        val first = expenses.moneyIn(200_000, payer = "Sunita Sharma")
        assertNotNull(expenses.countAsIncome(first, Category.POCKET_MONEY, everyTime = true))
        val second = expenses.moneyIn(300_000, nov(9), payer = "Sunita Sharma")

        val before = expenses.countAsIncome(second, Category.GIFT, everyTime = false)!!
        assertFalse(before.wroteRule)
        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor("Sunita Sharma"))
        expenses.undoIncome(before)

        assertEquals(Category.POCKET_MONEY, expenses.incomeRuleFor("Sunita Sharma"))
        assertEquals(Category.OTHER, expenses.get(second)!!.category)
        assertEquals(200_000L, expenses.income())
    }

    @Test fun notIncomeGoesBackToThePlainGuessAndWritesARuleOnlyWhenAsked() = runTest {
        val id = expenses.moneyIn(200_000, payer = "Zomato Ltd", category = Category.OTHER_INCOME)

        val once = expenses.notIncome(id, dontCountByItself = false)!!
        assertEquals(Category.FOOD, expenses.get(id)!!.category)
        assertNull(expenses.incomeRuleFor("Zomato Ltd"))
        expenses.undoIncome(once)
        assertEquals(Category.OTHER_INCOME, expenses.get(id)!!.category)

        val always = expenses.notIncome(id, dontCountByItself = true)!!
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Zomato Ltd"))
        expenses.undoIncome(always)
        assertNull(expenses.incomeRuleFor("Zomato Ltd"))
        assertEquals(200_000L, expenses.income())
        // Twice does nothing: it is not income any more.
        assertNotNull(expenses.notIncome(id, dontCountByItself = false))
        assertNull(expenses.notIncome(id, dontCountByItself = true))
        assertNull(expenses.incomeRuleFor("Zomato Ltd"))
    }

    @Test fun homesNotIncomeOnlyWritesTheRule() = runTest {
        val id = expenses.moneyIn(1_200_000, payer = "Orbit Logistics")
        val row = expenses.get(id)!!

        val before = expenses.answerNotIncome(id)!!
        assertEquals(row, expenses.get(id))
        assertEquals(Category.OTHER, expenses.incomeRuleFor("Orbit Logistics"))
        assertNull(before.category)

        expenses.undoIncome(IncomeBefore.decode(before.encode())!!)
        assertEquals(row, expenses.get(id))
        assertNull(expenses.incomeRuleFor("Orbit Logistics"))
        assertNull(expenses.answerNotIncome(expenses.moneyIn(100_000, payer = null)))
    }

    @Test fun theUndoTextReadsBackAndRefusesOtherText() {
        val full = IncomeBefore(
            expenseId = 42, category = Category.OTHER, customCategoryId = 7, scope = ExpenseScope.FAMILY,
            rules = mapOf("income:sunita sharma" to null, "income:sunita okaxis" to Category.OTHER), askedAt = Instant.ofEpochMilli(1_794_000_000_000),
        )
        assertEquals(full, IncomeBefore.decode(full.encode()))
        val bare = IncomeBefore(expenseId = 42, category = null, customCategoryId = null, scope = null)
        assertEquals(bare, IncomeBefore.decode(bare.encode()))

        for (text in listOf(null, "", "42", "x|OTHER||ME|", "42|NOPE||ME|", "42|OTHER|x|ME|", "42|OTHER||NOBODY|", "42|OTHER||ME|x", "42|OTHER||ME||swiggy=OTHER")) {
            assertNull("$text", IncomeBefore.decode(text))
        }
    }

    // ---- Home's question, asked again before it shows ----

    @Test fun aQuestionStandsOnlyWhileTheMoneyInCanStillBeCounted() = runTest {
        suspend fun company(amount: Long, at: Instant = nov(12)) = expenses.moneyIn(amount, at, payer = "Orbit Logistics")
        val open = company(1_200_000)
        assertTrue(expenses.incomeAskStands(open))

        val counted = company(1_300_000).also { expenses.countAsIncome(it, Category.OTHER_INCOME, everyTime = false) }
        val linked = company(1_400_000).also { assertNotNull(test.loans.borrowPayment(it, PersonChoice.Typed("Sneha"), null)) }
        val deleted = company(1_500_000).also { expenses.ignore(it) }
        val typedMeanwhile = company(1_600_000).also {
            expenses.addManual(1_600_000, "Client", Category.OTHER_INCOME, nov(14), direction = Direction.CREDIT)
        }
        for (id in listOf(counted, linked, deleted, typedMeanwhile, 99_999L)) assertFalse("$id", expenses.incomeAskStands(id))
        assertTrue(expenses.incomeAskStands(open))

        // A rule for the payer, either way, answers every question about them.
        assertNotNull(expenses.answerNotIncome(open))
        assertFalse(expenses.incomeAskStands(open))
    }

    @Test fun aQuestionAboutASwitchedOffAccountsMoneyInDoesNotStand() = runTest {
        val account = test.accounts.findOrCreate("ICICI Bank", AccountType.BANK_ACCOUNT, "0521").account
        val id = expenses.moneyIn(1_200_000, payer = "Orbit Logistics", accountId = account.id)
        assertTrue(expenses.incomeAskStands(id))
        test.accounts.setTracked(account.id, false)
        assertFalse(expenses.incomeAskStands(id))
    }

    // ---- an income's own Edit, Choose category and Delete ----

    @Test fun anIncomeKeepsToTheIncomeCategoriesAndPlainMoneyInTakesNone() = runTest {
        val income = expenses.moneyIn(200_000, payer = "Mom", category = Category.POCKET_MONEY)
        val plain = expenses.moneyIn(300_000, payer = "Meera Iyer")

        expenses.setCategory(income, Category.GIFT)
        assertEquals(Category.GIFT, expenses.get(income)!!.category)
        expenses.setCategory(income, Category.FOOD)
        assertEquals(Category.GIFT, expenses.get(income)!!.category)
        expenses.setCategory(plain, Category.GIFT)
        assertEquals(Category.OTHER, expenses.get(plain)!!.category)
        assertEquals(200_000L, expenses.income())
    }

    @Test fun aDeletedIncomeIsCountedAgainInItsCategoryJustMe() = runTest {
        val id = expenses.moneyIn(200_000, payer = "Mom", category = Category.POCKET_MONEY)
        expenses.ignore(id)
        assertEquals(0L, expenses.income())
        assertEquals(Category.POCKET_MONEY, expenses.get(id)!!.category)

        expenses.add(id, Category.POCKET_MONEY, scope = ExpenseScope.FAMILY)

        assertEquals(200_000L, expenses.income())
        assertEquals(ExpenseScope.ME, expenses.get(id)!!.scope)
        assertEquals(0L, expenses.observeMonthTotal(november).first())
    }

    @Test fun anIncomeTypedByHandIsMoneyInJustMeWithNoPhoto() = runTest {
        val id = expenses.addManual(
            200_000, "Mom", Category.POCKET_MONEY, nov(16, 9, 30), scope = ExpenseScope.FAMILY, customCategoryId = 3, photoFile = "a.jpg",
            direction = Direction.CREDIT,
        )
        val row = expenses.get(id)!!
        assertEquals(Direction.CREDIT, row.direction)
        assertEquals(ExpenseStatus.ADDED, row.status)
        assertEquals(ExpenseSource.MANUAL, row.source)
        assertEquals(ExpenseScope.ME, row.scope)
        assertNull(row.customCategoryId)
        assertNull(row.photoFile)
        assertEquals(200_000L, expenses.income())

        assertTrue(runCatching { expenses.addManual(100, "x", Category.SALARY) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { expenses.addManual(100, "x", Category.FOOD, direction = Direction.CREDIT) }.exceptionOrNull() is IllegalArgumentException)
    }
}
