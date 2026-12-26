package com.expenses.app.ui.screens.paynotif

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.ReadOutcome
import com.expenses.app.data.repository.TestDatabase
import com.expenses.app.data.repository.nov
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.notify.PaymentApps
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.activity.paidWithLabel
import com.expenses.app.ui.screens.family.ClearedViewModels
import com.expenses.app.ui.screens.payment.AddToExpensesUiState
import com.expenses.app.ui.screens.payment.AddToExpensesViewModel
import com.expenses.app.ui.screens.payment.ExpenseDetailUiState
import com.expenses.app.ui.screens.payment.ExpenseDetailViewModel
import com.expenses.app.ui.screens.review.ReviewPaymentsUiState
import com.expenses.app.ui.screens.review.ReviewPaymentsViewModel
import com.expenses.app.ui.screens.you.WhatWeReadViewModel
import com.expenses.parser.Direction
import java.io.File
import java.nio.file.Files
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Where a payment read from a notification says so (1.0.0 part A, S8; design/spec/README.md A 12, A 14 to A 16, A 18,
 * H 231): each screen's state names the app, an SMS's names none, and What we've read keeps notifications out of its
 * messages and counts them on their own.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PayNotifSourceWordsTest {
    private val test = TestDatabase()
    private val folder: File = Files.createTempDirectory("paynotif-words").toFile()
    private val viewModels = ClearedViewModels()
    private val gmail = PaymentApps.of(PaymentApps.GMAIL)!!
    private val googlePay = PaymentApps.of("com.google.android.apps.nbu.paisa.user")!!

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        viewModels.clear()
        Dispatchers.resetMain()
        test.close()
        folder.deleteRecursively()
    }

    private fun payment(app: String?, status: ExpenseStatus = ExpenseStatus.DETECTED, payee: String = "Swiggy", day: Int = 16) = Expense(
        amountMinor = 18_000,
        direction = Direction.DEBIT,
        counterparty = payee,
        category = Category.FOOD,
        occurredAt = nov(day, 9, 12),
        source = ExpenseSource.SMS,
        status = status,
        paidWith = PaidWith.UPI,
        smsId = if (app == null) 900L + day else null,
        smsSender = app ?: "VM-HDFCBK",
        smsReceivedAt = nov(day, 9, 12),
        originalMessage = if (app == null) "Rs 180 debited" else null,
        notificationApp = app,
    )

    /** A 16 and Lent to a friend: the form names the app. */
    @Test fun addToExpensesNamesTheApp() = runTest {
        val fromGmail = test.expenses.insert(payment(PaymentApps.GMAIL))
        val fromSms = test.expenses.insert(payment(null, payee = "Uber", day = 15))

        suspend fun appOf(id: Long) = viewModels.keep { AddToExpensesViewModel(id, test.expenses, test.clock, SavedStateHandle()) }
            .let { vm ->
                backgroundScope.launch { vm.state.collect {} }
                (vm.state.first { it is AddToExpensesUiState.Form } as AddToExpensesUiState.Form).app
            }
        assertEquals(gmail, appOf(fromGmail))
        assertNull(appOf(fromSms))
    }

    /** A 12: the card names the app it was read from. */
    @Test fun reviewNamesTheApp() = runTest {
        val fromGooglePay = test.expenses.insert(payment("com.google.android.apps.nbu.paisa.user", day = 14))
        test.expenses.insert(payment(null, payee = "Uber", day = 15))
        val store = ReviewSessionStore(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "review.preferences_pb") })
        val vm = ReviewPaymentsViewModel(test.expenses, test.clock, store, backgroundScope)

        val first = vm.state.first { it is ReviewPaymentsUiState.Reviewing } as ReviewPaymentsUiState.Reviewing
        assertEquals(fromGooglePay, first.card.id)
        assertEquals(googlePay, first.card.app)
    }

    /** H 231: a LATEST row of a notification payment with no account reads "Food · Google Pay". */
    @Test fun aRowNamesTheAppWhenNoAccountIsNamed() {
        val row = ExpenseWithAccount(payment("com.google.android.apps.nbu.paisa.user", ExpenseStatus.ADDED), account = null)
        assertEquals(PaidWithLabel.App(googlePay.name), row.paidWithLabel())
        // An SMS's row names how it was paid, as before.
        assertEquals(PaidWithLabel.Method(PaidWith.UPI), ExpenseWithAccount(payment(null, ExpenseStatus.ADDED), account = null).paidWithLabel())
        // A card the notification names wins over the app.
        val card = Account(id = 1, bank = "ICICI Bank", type = AccountType.CREDIT_CARD, last4 = "8890", displayName = "ICICI Amazon Pay", firstSeenAt = nov(1))
        val onCard = ExpenseWithAccount(payment(PaymentApps.GMAIL, ExpenseStatus.ADDED).copy(paidWith = PaidWith.CARD, accountId = 1), card)
        assertEquals(PaidWithLabel.Account("ICICI Amazon Pay", "8890"), onCard.paidWithLabel())
    }

    /**
     * A 18: LATEST MESSAGES USED lists SMS only; PAYMENT NOTIFICATIONS counts the payments found, shown while the
     * feature is on or once a notification was read.
     */
    @Test fun whatWeReadCountsNotificationsApart() = runTest {
        test.expenses.insert(payment(PaymentApps.GMAIL, ExpenseStatus.ADDED, day = 16))
        val sms = test.expenses.insert(payment(null, ExpenseStatus.ADDED, payee = "Uber", day = 15))
        val counts = MutableStateFlow<Map<ReadOutcome, Int>>(emptyMap())
        val on = MutableStateFlow(false)
        val vm = viewModels.keep { WhatWeReadViewModel(test.expenses, test.readSms, test.clock, counts, on) }
        backgroundScope.launch { vm.state.collect {} }

        val off = vm.state.filterNotNull().first()
        assertEquals(listOf(sms), off.latestUsed.map { it.expenseId })
        assertNull(off.paymentNotificationsFound)

        on.value = true
        assertEquals(0, vm.state.filterNotNull().first { it.paymentNotificationsFound != null }.paymentNotificationsFound)

        counts.value = mapOf(ReadOutcome.PAYMENT to 5, ReadOutcome.DUPLICATE to 3)
        vm.state.filterNotNull().first { it.paymentNotificationsFound == 5 }

        // Turned off later: what was found still shows.
        on.value = false
        vm.state.filterNotNull().first { it.paymentNotificationsFound == 5 }
        counts.value = emptyMap()
        vm.state.filterNotNull().first { it.paymentNotificationsFound == null }
    }
}

/** A 14, A 15: Expense detail names the app and when the notification was read. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class PayNotifExpenseDetailTest {
    private val env = GroupsTestEnv()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun tearDown() {
        Dispatchers.resetMain()
        env.close()
    }

    @Test fun expenseDetailNamesTheAppAndTheReadTime() = runTest {
        val fromGmail = env.expenses.insert(
            Expense(
                amountMinor = 18_000, direction = Direction.DEBIT, counterparty = "Swiggy", category = Category.FOOD,
                occurredAt = nov(16, 9, 10), source = ExpenseSource.SMS, status = ExpenseStatus.ADDED, paidWith = PaidWith.UPI,
                smsSender = PaymentApps.GMAIL, smsReceivedAt = nov(16, 9, 12), notificationApp = PaymentApps.GMAIL,
            ),
        )
        val fromSms = env.smsPayment(45_000, "Uber", status = ExpenseStatus.ADDED)

        suspend fun detailsOf(id: Long) = ExpenseDetailViewModel(id, env.expenses, env.groups, env.clock, SavedStateHandle()).let { vm ->
            backgroundScope.launch { vm.state.collect {} }
            (vm.state.first { it is ExpenseDetailUiState.Shown } as ExpenseDetailUiState.Shown).details
        }
        val gmail = detailsOf(fromGmail)
        assertEquals(PaymentApps.of(PaymentApps.GMAIL), gmail.app)
        // The post time, in the phone's zone: "Read at 9:12".
        assertEquals(LocalDateTime.of(2026, 11, 16, 9, 12), gmail.readAt)

        val sms = detailsOf(fromSms)
        assertNull(sms.app)
        assertNull(sms.readAt)
    }
}
