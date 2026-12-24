package com.expenses.app.data.repository

import android.app.Application
import androidx.room.withTransaction
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The tests' own database ([MemoryDatabase]) closed while a screen's coroutine, which nobody ended, still uses it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class MemoryDatabaseTest {
    private val memory = MemoryDatabase()
    private val errors = mutableListOf<Throwable>()

    /** As a ViewModel's scope: an error in it goes to whoever listens, not to the test. */
    private val screen = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error -> errors += error })

    private val account = Account(bank = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "1234", firstSeenAt = nov(1))

    /** Closing used to shut the database under the work, which then failed. */
    @Test fun workOnItsWayEndsBeforeTheDatabaseCloses() {
        val working = CountDownLatch(1)
        val closing = CountDownLatch(1)
        var stored = 0L
        val work = screen.launch {
            memory.db.withTransaction {
                working.countDown()
                closing.await()
                stored = memory.db.accountDao().insert(account)
            }
        }
        working.await()
        val closer = thread { memory.close() }
        // Closed, or waiting for the work: either way it has begun.
        while (closer.state != Thread.State.TIMED_WAITING && closer.state != Thread.State.TERMINATED) Thread.onSpinWait()
        closing.countDown()
        closer.join()
        runBlocking { work.join() }

        assertEquals(emptyList<Throwable>(), errors)
        assertFalse(work.isCancelled)
        assertTrue(stored > 0)
    }

    @Test fun whatAsksAfterItClosedStopsWithoutAnError() {
        memory.close()

        val late = screen.launch { memory.db.accountDao().insert(account) }
        runBlocking { late.join() }

        assertEquals(emptyList<Throwable>(), errors)
        assertTrue(late.isCancelled)
    }
}
