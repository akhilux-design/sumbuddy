package com.expenses.app.data.repository

import androidx.room.Room
import com.expenses.app.data.db.AppDatabase
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.groups.data.Person
import com.expenses.app.lend.LendRepository
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import org.robolectric.RuntimeEnvironment

/** The time zone the repository tests use: India, where the app is used. */
val TestZone: ZoneId = ZoneId.of("Asia/Kolkata")

/** A clock fixed at 16 Nov 2026, 12:00 in India. */
val TestClock: Clock = Clock.fixed(Instant.parse("2026-11-16T06:30:00Z"), TestZone)

/**
 * An in-memory database with every repository on top of it, for one test.
 *
 * @param deleteKeptPhoto what deletes a kept photo's file once its expense no longer names it (1.0.0 part F4).
 */
class TestDatabase(val clock: Clock = TestClock, deleteKeptPhoto: suspend (String) -> Unit = {}) {
    /** The database; close it after the test. */
    val db: AppDatabase = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .build()

    private val transactions = RoomTransactionRunner(db)

    /** Expenses; deletes clear the ids loans keep, as the app's do. */
    val expenses = ExpenseRepository(
        db.expenseDao(), db.categoryRuleDao(), transactions, clock, afterDeleting = { db.lendDao().clearMissingPayments() },
        deleteKeptPhoto = deleteKeptPhoto,
    )

    /** Friends from the person's groups, as the lending picker reads them; set it in a test. */
    val knownPeople = MutableStateFlow<List<Person>>(emptyList())

    /** The open currency and the added ones (1.0.0), as lending reads them; rupees only unless a test sets it. */
    val openCurrency = MutableStateFlow(OpenCurrency.Rupees)

    /** Money lent to friends. */
    val loans = LendRepository(
        db.lendDao(), expenses, transactions, clock, knownPeople = { knownPeople }, openCurrency = { openCurrency },
    )

    /** The person's own categories; the built-in names are the English ones. */
    val customCategories = CustomCategoryRepository(db.customCategoryDao(), db.categoryRuleDao(), transactions) {
        BuiltInNames
    }

    /** Accounts. */
    val accounts = AccountRepository(db.accountDao(), transactions, clock)

    /** Card bills. */
    val cardBills = CardBillRepository(db.cardBillDao(), transactions)

    /** Review items. */
    val reviews = ReviewRepository(db.reviewDao())

    /** Read SMS ids. */
    val readSms = ReadSmsRepository(db.readSmsDao())

    /** Read payment notifications (1.0.0). */
    val readNotifications = ReadNotificationRepository(db.readNotificationDao())

    /** Closes the database. */
    fun close() = db.close()
}

/** The built-in categories' names in English, as `strings_category.xml` has them. */
val BuiltInNames: List<String> =
    listOf("Food", "Groceries", "Travel", "Rent and bills", "Shopping", "Fun", "Medical", "Card bill", "Other")

/** The instant of [day] of November 2026 at [hour]:[minute] in India. */
fun nov(day: Int, hour: Int = 12, minute: Int = 0): Instant =
    LocalDateTime.of(2026, 11, day, hour, minute).atZone(TestZone).toInstant()
