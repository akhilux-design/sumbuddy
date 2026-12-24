package com.expenses.app.data.repository

import androidx.room.Room
import com.expenses.app.data.db.AppDatabase
import java.io.Closeable
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import org.robolectric.RuntimeEnvironment

/**
 * An in-memory database for one test, which lets its work end before it closes.
 *
 * A ViewModel nobody cleared goes on reading after its test: closed under it, the query failed with "connection is
 * closed", and coroutines gave that error to the next test of the run, whichever it was (UncaughtExceptionsBeforeTest).
 * Close it before `Dispatchers.resetMain`: work that ends goes on into Main, which must not be taken back meanwhile.
 */
class MemoryDatabase : Closeable {
    private val work = CountedWork()

    /** The database; every query and transaction of its coroutines runs as [work]. */
    val db: AppDatabase = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
        .allowMainThreadQueries()
        .setQueryExecutor(work)
        .build()

    /** Waits until no query runs or waits to run, refuses the ones asked for from then on, and closes the database. */
    override fun close() {
        work.end()
        db.close()
    }
}

/**
 * Runs work on four threads all tests share, as Room's own are, and knows when none is left. Work asked for by other
 * work counts from before that one ends, so a chain of queries is never taken for ended half way.
 */
private class CountedWork : Executor {
    private val lock = Object()
    private var open = 0
    private var ended = false

    override fun execute(command: Runnable) {
        synchronized(lock) {
            // Coroutines take this as a cancellation: what asks for a query after the test stops, without an error.
            if (ended) throw RejectedExecutionException("The test's database is closed")
            open++
        }
        threads.execute {
            try {
                command.run()
            } finally {
                synchronized(lock) {
                    open--
                    lock.notifyAll()
                }
            }
        }
    }

    /** Waits until no work is left, then refuses more. Work that never ends is a fault of the test, so it fails here. */
    fun end() = synchronized(lock) {
        val limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(LIMIT_SECONDS)
        while (open > 0) {
            val leftMs = TimeUnit.NANOSECONDS.toMillis(limit - System.nanoTime())
            check(leftMs > 0) { "$open pieces of database work still ran $LIMIT_SECONDS s after the test" }
            lock.wait(leftMs)
        }
        ended = true
    }

    private companion object {
        const val LIMIT_SECONDS = 30L
        val threads: Executor = Executors.newFixedThreadPool(4) { Thread(it, "test-database").apply { isDaemon = true } }
    }
}
