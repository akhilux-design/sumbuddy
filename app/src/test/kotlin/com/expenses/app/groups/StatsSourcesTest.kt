package com.expenses.app.groups

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.repository.TestClock
import com.expenses.app.data.repository.TestZone
import com.expenses.app.groups.data.GroupEntity
import com.expenses.app.groups.data.GroupExpenseEntity
import com.expenses.app.groups.data.GroupKind
import com.expenses.app.groups.data.MemberEntity
import com.expenses.app.groups.data.SyncState
import com.expenses.app.groups.match.MovingClock
import com.expenses.splits.SplitMethod
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What Statistics reads (v0.3.3 item 9): a range of the person's own expenses cut at India midnight, a range of the
 * family's, and the groups and friends "Show statistics for" offers.
 */
@RunWith(RobolectricTestRunner::class)
class StatsSourcesTest {
    private val env = GroupsTestEnv(MovingClock(TestClock.instant(), TestZone))
    private val dao = env.db.groupDao()

    @After fun close() = env.close()

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int) =
        LocalDateTime.of(year, month, day, hour, minute).atZone(TestZone).toInstant()

    @Test fun aRangeOfTheirOwnIsCutAtIndiaMidnightAndBothDaysAreIn() = runTest {
        val before = env.expenses.addManual(10_000, "Before", Category.FOOD, occurredAt = at(2026, 11, 9, 23, 59))
        val first = env.expenses.addManual(20_000, "First", Category.FOOD, occurredAt = at(2026, 11, 10, 0, 0))
        val last = env.expenses.addManual(30_000, "Last", Category.FOOD, occurredAt = at(2026, 11, 12, 23, 59))
        val after = env.expenses.addManual(40_000, "After", Category.FOOD, occurredAt = at(2026, 11, 13, 0, 0))
        val rows = env.expenses.observeAddedBetween(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 12)).first()
        assertEquals(setOf(first, last), rows.map { it.expense.id }.toSet())
        assertTrue(before !in rows.map { it.expense.id } && after !in rows.map { it.expense.id })
        // A month read as a range gives Month view's rows.
        assertEquals(
            env.expenses.observeMonth(java.time.YearMonth.of(2026, 11)).first().map { it.expense.id },
            env.expenses.observeAddedBetween(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)).first().map { it.expense.id },
        )
        assertEquals(LocalDate.of(2026, 11, 9), env.expenses.observeFirstAddedDay().first())
    }

    private suspend fun store(id: String, paidBy: String, amount: Long, on: LocalDate, deleted: Boolean = false) = env.transactions.run {
        dao.upsertExpense(
            GroupExpenseEntity(
                id, FAMILY, "Expense", Category.GROCERIES, amount, on, paidBy, SplitMethod.EQUAL, auto = false, createdByMemberId = paidBy,
                updatedByMemberId = paidBy, updatedAt = Instant.EPOCH, deleted = deleted, version = 3, syncState = SyncState.SYNCED,
            ),
        )
        env.mirrors.sync(id)
    }

    @Test fun aFamilyRangeHoldsBothDaysAtFullAmountsWaitingChangesIncludedAndDeletedOnesNot() = runTest {
        assertNull(env.family.observeRange(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)).first())
        env.seedFamily()
        store("f0000000-0000-4000-8000-000000000701", M_FME, 300_000, LocalDate.of(2026, 11, 10))
        store("f0000000-0000-4000-8000-000000000702", M_MEERA, 650_000, LocalDate.of(2026, 11, 12))
        store("f0000000-0000-4000-8000-000000000703", M_MEERA, 70_000, LocalDate.of(2026, 11, 9))
        store("f0000000-0000-4000-8000-000000000704", M_MEERA, 80_000, LocalDate.of(2026, 11, 13))
        store("f0000000-0000-4000-8000-000000000705", M_FME, 90_000, LocalDate.of(2026, 11, 11), deleted = true)
        val pending = env.expenses.addManual(
            150_000, "Dinner", Category.FOOD, occurredAt = at(2026, 11, 11, 21, 0), scope = ExpenseScope.FAMILY,
        )
        val range = env.family.observeRange(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 12)).first()!!
        assertEquals(listOf(M_FME, M_MEERA), range.people.map { it.memberId })
        assertEquals(listOf("Arjun", "Meera"), range.people.map { it.shortName })
        assertEquals(1_100_000L, range.expenses.sumOf { it.row.amountMinor })
        assertEquals(3, range.expenses.size)
        val mine = range.expenses.first { it.row.personalExpenseId == pending }
        assertEquals(M_FME, mine.paidByMemberId)
        // Choose dates offers Family's days from its first expense that is not deleted.
        assertEquals(LocalDate.of(2026, 11, 9), env.family.observeFirstDay().first())
    }

    @Test fun showStatisticsForListsNamedGroupsThenFriendsWithTheNamesTheGroupPageShows() = runTest {
        env.seedGroup(G1)
        dao.upsertGroup(GroupEntity(G2, GroupKind.DIRECT, null, ME_USER, M_ME2, 1, 1, syncState = SyncState.SYNCED, createdAt = Instant.EPOCH))
        dao.upsertMembers(
            listOf(
                MemberEntity(M_ME2, G2, ME_USER, "Arjun", null, null, onApp = true, removed = false, version = 1),
                MemberEntity(M_RAHUL2, G2, RAHUL_USER, "Rahul", null, null, onApp = true, removed = false, version = 1),
            ),
        )
        env.seedFamily()
        val choices = env.groups.observeStatsGroups().first()
        assertEquals(listOf(G1, G2), choices.map { it.id })
        assertEquals(listOf("Flat 302", "Rahul"), choices.map { it.name })
        assertEquals(listOf(false, true), choices.map { it.direct })
        // A friend has the colour they have on Groups.
        val colours = env.groups.observeAvatarColors().first()
        assertEquals(colours.ofGroup(G1), choices[0].avatar)
        assertEquals(colours.ofPerson(RAHUL_USER), choices[1].avatar)
    }
}
