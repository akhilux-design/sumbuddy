package com.expenses.app.groups.sync

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * When a request for a group sync is answered (docs/server.md 5.1, step 3), with the real WorkManager and a worker in
 * [SyncWorker]'s place that this test ends: a change is in the outbox before its request, so it is sent for sure only by
 * a sync that starts after the request.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class WorkSyncSchedulerTest {
    private val context: Application = ApplicationProvider.getApplicationContext()

    /** Every sync that started, oldest first; completing one ends it. */
    private val syncs = mutableListOf<CompletableDeferred<ListenableWorker.Result>>()

    @Before fun setUp() {
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                object : CoroutineWorker(appContext, workerParameters) {
                    override suspend fun doWork(): Result = CompletableDeferred<Result>().also { syncs += it }.await()
                }
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).setTaskExecutor(SynchronousExecutor()).setWorkerFactory(factory).build(),
        )
    }

    /**
     * Every sync ends here, before the database does. One left open is thrown away by the garbage collector during some
     * later test, WorkManager then asks its closed database about it, and that error fails the next `runTest` in the
     * JVM, another class's.
     */
    @After fun tearDown() {
        while (syncs.any { it.isActive }) syncs.filter { it.isActive }.forEach { it.complete(ListenableWorker.Result.success()) }
    }

    /** What the app knows of the network; WorkManager's own view of it is [online]. */
    private val phoneOnline = MutableStateFlow(true)

    private val scheduler by lazy { WorkSyncScheduler(context, phoneOnline, checks = SynchronousExecutor()) }

    /** What someone who starts to watch now sees first. */
    private fun syncing(): Boolean = runBlocking { scheduler.observeSyncing().first() }

    private fun works(): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork("group_sync").get()

    /** The phone is online: what waits only for the network starts. */
    private fun online() {
        val driver = WorkManagerTestInitHelper.getTestDriver(context)!!
        works().filter { it.state == WorkInfo.State.ENQUEUED }.forEach { driver.setAllConstraintsMet(it.id) }
    }

    /**
     * The change made while a sync ends, after it last read the outbox. The request used to be dropped, as a sync was
     * still running, and the change stayed on the phone until something else asked for a sync (up to 12 hours).
     */
    @Test fun aChangeMadeAsASyncEndsIsSentByAnotherSync() {
        scheduler.requestSync()
        online()
        assertEquals(1, syncs.size)

        scheduler.requestSync()
        syncs[0].complete(ListenableWorker.Result.success())
        online()

        assertEquals(2, syncs.size)
    }

    @Test fun manyChangesMadeWhileASyncRunsAreSentByOneMore() {
        scheduler.requestSync()
        online()
        repeat(5) { scheduler.requestSync() }
        assertEquals(1, syncs.size)

        syncs[0].complete(ListenableWorker.Result.success())
        online()
        assertEquals(2, syncs.size)
        syncs[1].complete(ListenableWorker.Result.success())
        online()

        assertEquals(2, syncs.size)
        assertEquals(emptyList<WorkInfo>(), works().filterNot { it.state.isFinished })
    }

    @Test fun changesMadeOfflineAreSentByOneSyncOnceOnline() {
        repeat(3) { scheduler.requestSync() }
        assertEquals(1, works().size)
        online()
        assertEquals(1, syncs.size)
    }

    /** A failed sync waits longer each time (up to 5 hours), and the one after it with it: a new change does not. */
    @Test fun aNewChangeDoesNotWaitForAFailedSyncsBackOff() {
        scheduler.requestSync()
        online()
        scheduler.requestSync()
        syncs[0].complete(ListenableWorker.Result.retry())
        assertEquals(setOf(WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED), works().map { it.state }.toSet())

        scheduler.requestSync()
        online()

        assertEquals(2, syncs.size)
        syncs[1].complete(ListenableWorker.Result.success())
        assertEquals(emptyList<WorkInfo>(), works().filterNot { it.state.isFinished })
    }

    /**
     * The Group page of a group just joined takes the end of the syncing as "a sync looked, and the group is not here",
     * and leaves. The sync that ran as the person joined read the list before that; the one after it brings the group.
     */
    @Test fun aSyncAndTheOneAskedForMeanwhileAreOneToWhoWatches() {
        scheduler.requestSync()
        assertFalse("not started yet", syncing())
        online()
        assertTrue(syncing())

        scheduler.requestSync()
        syncs[0].complete(ListenableWorker.Result.success())
        assertEquals(1, syncs.size)
        assertTrue("between the two", syncing())

        // Without a network the second one waits, for as long as that takes: nothing syncs.
        phoneOnline.value = false
        assertFalse("between the two, offline", syncing())
        phoneOnline.value = true

        online()
        assertEquals(2, syncs.size)
        assertTrue(syncing())
        syncs[1].complete(ListenableWorker.Result.success())
        assertFalse("both ended", syncing())

        // The ended ones are not taken for one before the next.
        scheduler.requestSync()
        assertFalse("the next one, not started yet", syncing())
    }

    @Test fun aSyncThatWaitsToTryAgainIsNotSyncing() {
        scheduler.requestSync()
        online()
        scheduler.requestSync()
        syncs[0].complete(ListenableWorker.Result.retry())

        assertFalse(syncing())
    }

    /**
     * The Group page asks for a sync and then watches. The sync that ran may end before the request is in the queue: its
     * end is not the end of the one asked for.
     */
    @Test fun whatWasAskedForBeforeWatchingIsInTheQueueFirst() {
        val held = LinkedBlockingQueue<Runnable>()
        val scheduler = WorkSyncScheduler(context, phoneOnline, checks = { held += it })
        scheduler.requestSync()
        held.remove().run()
        online()
        assertEquals(1, syncs.size)

        scheduler.requestSync()
        val request = held.remove()
        runBlocking {
            val seenFirst = async(Dispatchers.Default) { scheduler.observeSyncing().first() }
            val watching = checkNotNull(held.poll(10, TimeUnit.SECONDS)) { "it watches before the request is in the queue" }
            syncs[0].complete(ListenableWorker.Result.success())
            request.run()
            watching.run()

            assertFalse(seenFirst.await())
        }
        online()
        assertEquals(2, syncs.size)
    }

    /** A sync that throws would take the one queued after it along, and the change that one was to send. */
    @Test fun anErrorNobodyForesawIsTriedAgain() = runBlocking {
        assertEquals(SyncOutcome.RETRY, outcomeOf { throw IllegalStateException("test") })
        assertEquals(SyncOutcome.DONE, outcomeOf { SyncOutcome.DONE })
        // Android stopping the sync is not an error: WorkManager runs it again by itself.
        assertThrows(CancellationException::class.java) { runBlocking { outcomeOf { throw CancellationException("test") } } }
        Unit
    }
}
