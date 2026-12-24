package com.expenses.app.ui.screens.grouppage

import android.app.Application
import android.content.Context
import androidx.lifecycle.SavedStateHandle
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
import com.expenses.app.groups.G1
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.M_ME
import com.expenses.app.groups.M_RAHUL
import com.expenses.app.groups.RAHUL_USER
import com.expenses.app.groups.api.ChangesPage
import com.expenses.app.groups.api.MeGroupsResponse
import com.expenses.app.groups.json
import com.expenses.app.groups.meGroups
import com.expenses.app.groups.memberDto
import com.expenses.app.groups.page
import com.expenses.app.groups.sync.SyncOutcome
import com.expenses.app.groups.sync.SyncScheduler
import com.expenses.app.groups.sync.WorkSyncScheduler
import com.expenses.app.ui.screens.you.MainThreadViewModels
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The Group page of a group joined through its link while a sync runs, with the app's own scheduler, WorkManager and sync
 * engine: only the worker is this test's, so that it says when a sync ends.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class GroupPageJoinTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val env = GroupsTestEnv()
    private val main = MainThreadViewModels()
    private val watching = CoroutineScope(Dispatchers.Default + Job())

    /** Every sync that has read the server, oldest first; completing one ends it. */
    private val syncs = CopyOnWriteArrayList<CompletableDeferred<Unit>>()

    @Before fun setUp() {
        main.start()
        val factory = object : WorkerFactory() {
            override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters): ListenableWorker =
                object : CoroutineWorker(appContext, workerParameters) {
                    override suspend fun doWork(): Result {
                        check(env.engine.sync() == SyncOutcome.DONE)
                        CompletableDeferred<Unit>().also { syncs += it }.await()
                        return Result.success()
                    }
                }
        }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).setTaskExecutor(SynchronousExecutor()).setWorkerFactory(factory).build(),
        )
    }

    /** Every sync ends before the databases close (see `WorkSyncSchedulerTest`). */
    @After fun tearDown() {
        watching.coroutineContext[Job]!!.cancel()
        syncs.forEach { it.complete(Unit) }
        main.finish(close = env::close, idle = { true })
    }

    private fun works(): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork("group_sync").get()

    /** The phone is online: what waits only for the network starts. */
    private fun online() {
        val driver = WorkManagerTestInitHelper.getTestDriver(context)!!
        works().filter { it.state == WorkInfo.State.ENQUEUED }.forEach { driver.setAllConstraintsMet(it.id) }
    }

    private suspend fun waitFor(condition: () -> Boolean) {
        while (!condition()) delay(5)
    }

    /**
     * A new phone: the first sync brings the person's other groups while they open an invite link and tap Join. That sync
     * read the list before they joined. The page used to take its end for "the group is gone" and left for the Groups tab,
     * in the moment before the sync asked for by the join started.
     */
    @Test fun aGroupJoinedWhileASyncRunsIsWaitedFor() = runBlocking {
        withTimeout(TIMEOUT_MS) {
            val real = WorkSyncScheduler(context, MutableStateFlow(true))
            env.fake.on("GET", "/v1/me/groups", json(200, MeGroupsResponse.serializer(), meGroups()))
            real.requestSync()
            waitFor { works().isNotEmpty() }
            online()
            waitFor { syncs.size == 1 }

            // "Join": the server lists the group from now on, and the join asks for a sync.
            env.fake.on("GET", "/v1/me/groups", json(200, MeGroupsResponse.serializer(), meGroups(G1 to 6L)))
            val people = listOf(memberDto(M_ME, userId = ME_USER, name = "Arjun"), memberDto(M_RAHUL, userId = RAHUL_USER, name = "Rahul"))
            env.fake.on("GET", "/v1/groups/$G1/changes", json(200, ChangesPage.serializer(), page(from = 0, to = 6, members = people)))
            real.requestSync()
            val told = CopyOnWriteArrayList<Boolean>()
            val sync = object : SyncScheduler by real {
                override fun observeSyncing(): Flow<Boolean> = real.observeSyncing().onEach { told += it }
            }
            val vm = main.kept {
                GroupPageViewModel(
                    G1, env.groups, env.rejectedChanges, env.expenses, MutableStateFlow(true), sync, env.clock, SavedStateHandle(),
                    ticks = flowOf(env.clock.instant()),
                )
            }
            val seen = CopyOnWriteArrayList<GroupPageUiState>()
            watching.launch { vm.state.collect { seen += it } }
            waitFor { told.toList() == listOf(true) }

            syncs[0].complete(Unit)
            assertEquals(listOf(WorkInfo.State.ENQUEUED, WorkInfo.State.SUCCEEDED), works().map { it.state }.sorted())
            // A phone starts the next one within a few ms; long enough here for the page to have left.
            delay(GAP_MS)
            online()
            waitFor { syncs.size == 2 }

            vm.state.first { it is GroupPageUiState.Shown }
            assertEquals("one sync to the page", listOf(true), told.toList())
            assertFalse("the page left: $seen", GroupPageUiState.Gone in seen)
        }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
        const val GAP_MS = 300L
    }
}
