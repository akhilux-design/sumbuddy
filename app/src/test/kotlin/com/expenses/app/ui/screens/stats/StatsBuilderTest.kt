package com.expenses.app.ui.screens.stats

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.AccountType
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.groups.data.ExpenseShareEntity
import com.expenses.app.groups.data.FamilyInfo
import com.expenses.app.groups.data.FamilyMember
import com.expenses.app.groups.data.FamilyRange
import com.expenses.app.groups.data.FamilyRangeRow
import com.expenses.app.groups.data.FamilyRow
import com.expenses.app.groups.data.GroupDetail
import com.expenses.app.groups.data.GroupEntity
import com.expenses.app.groups.data.GroupExpenseEntity
import com.expenses.app.groups.data.GroupExpenseWithShares
import com.expenses.app.groups.data.GroupKind
import com.expenses.app.groups.data.LoadState
import com.expenses.app.groups.data.MemberBalance
import com.expenses.app.groups.data.MemberEntity
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.groups.data.StatsGroup
import com.expenses.app.groups.data.SyncState
import com.expenses.app.ui.components.AvatarColor
import com.expenses.parser.Direction
import com.expenses.splits.SplitMethod
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Statistics counts in each scope (v0.3.3 item 9, the Reconciled rules). */
class StatsBuilderTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 11, 27)
    private val november = StatsRange.of(StatsPreset.THIS_MONTH, today)
    private val hdfc = Account(id = 1, bank = "HDFC Bank", type = AccountType.BANK_ACCOUNT, last4 = "4521", firstSeenAt = Instant.EPOCH)
    private val card = Account(id = 2, bank = "ICICI Amazon Pay", type = AccountType.CREDIT_CARD, last4 = "8890", firstSeenAt = Instant.EPOCH)
    private val pets = CustomCategory(id = 7, name = "Pets", icon = "heart")
    private var nextId = 1L

    private fun at(day: Int) = LocalDateTime.of(2026, 11, day, 12, 0).atZone(zone).toInstant()

    private fun row(
        amount: Long,
        day: Int,
        category: Category = Category.FOOD,
        share: Long = amount,
        account: Account? = null,
        status: ExpenseStatus = ExpenseStatus.ADDED,
        direction: Direction = Direction.DEBIT,
        currency: String = Expense.INR,
        scope: ExpenseScope = ExpenseScope.ME,
        groupExpenseId: String? = null,
        source: ExpenseSource = ExpenseSource.MANUAL,
        custom: CustomCategory? = null,
        payee: String = "Payee",
    ) = ExpenseWithAccount(
        expense = Expense(
            id = nextId++, amountMinor = amount, currency = currency, direction = direction, counterparty = payee,
            category = if (custom != null) Category.OTHER else category, occurredAt = at(day), source = source, status = status,
            accountId = account?.id, myShareMinor = share, scope = scope, groupExpenseId = groupExpenseId, customCategoryId = custom?.id,
        ),
        account = account,
        customCategory = custom,
    )

    private fun label(groupExpenseId: String, groupId: String, name: String, paidByMe: Boolean = true) = SplitLabel(
        groupExpenseId, groupId, GroupKind.GROUP, name, SplitMethod.EQUAL, totalMinor = 0, myShareMinor = 0, paidByMe = paidByMe,
        paidByName = if (paidByMe) "You" else "Arjun", notSent = false,
    )

    @Test fun meCountsTheMonthRuleTheShareOfAddedRupeeDebitsWithoutCardBillPayments() {
        val rows = listOf(
            row(100_000, 1, Category.RENT_AND_BILLS, account = hdfc),
            row(45_000, 2, share = 15_000, groupExpenseId = "g1", account = hdfc, payee = "Swiggy"),
            row(30_000, 3, Category.GROCERIES, scope = ExpenseScope.FAMILY, account = card),
            row(20_000, 4, Category.TRAVEL, groupExpenseId = "g2", source = ExpenseSource.GROUP, share = 5_000),
            row(12_000, 5, custom = pets),
            // Not counted: a card bill payment, a credit, a waiting payment, an ignored one, dollars.
            row(2_430_000, 6, Category.CARD_BILL, account = hdfc),
            row(9_000, 7, direction = Direction.CREDIT, account = hdfc),
            row(9_000, 8, status = ExpenseStatus.DETECTED),
            row(9_000, 9, status = ExpenseStatus.IGNORED),
            row(9_000, 10, currency = "USD"),
        )
        val content = StatsBuilder.personal(
            rows = rows,
            accounts = listOf(hdfc, card),
            labels = mapOf("g1" to label("g1", "flat", "Flat 302"), "g2" to label("g2", "goa", "Goa trip", paidByMe = false)),
            groups = listOf(StatsGroup("flat", "Flat 302", false, AvatarColor.Green), StatsGroup("goa", "Goa trip", false, AvatarColor.Yellow)),
            hasFamily = true,
            range = november,
            today = today,
            trackingStart = null,
            zone = zone,
        )
        assertEquals(162_000L, content.totalMinor)
        assertEquals(5, content.count)
        assertEquals(27L, content.countedDays)
        assertEquals(StatsMath.perDay(162_000, 27), content.perDayMinor)
        assertEquals(100, content.categories.sumOf { it.percent })
        // Rent, Groceries, Food (the share), Pets of its own, Travel (the share).
        assertEquals(
            listOf(Category.RENT_AND_BILLS, Category.GROCERIES, Category.FOOD, Category.OTHER, Category.TRAVEL),
            content.categories.map { it.category },
        )
        assertEquals(pets, content.categories[3].custom)
        assertEquals(15_000L, content.categories[2].totalMinor)

        val people = content.people as StatsPeople.Me
        assertFalse(people.nobodyToCompare)
        assertEquals(
            listOf(GroupShareKind.JustYou, GroupShareKind.Family, GroupShareKind.Group("flat", "Flat 302", AvatarColor.Green), GroupShareKind.Group("goa", "Goa trip", AvatarColor.Yellow)),
            people.groups.map { it.kind },
        )
        assertEquals(listOf(112_000L, 30_000L, 15_000L, 5_000L), people.groups.map { it.totalMinor })
        assertEquals(content.totalMinor, people.groups.sumOf { it.totalMinor })
        assertEquals(100, people.groups.sumOf { it.percent })
        // HDFC (rent, the Swiggy share), the card (Family groceries), then No account (the friend's mirror, Pets).
        assertEquals(listOf(1L, 2L, null), people.accounts.map { it.account?.id })
        assertEquals(listOf(115_000L, 30_000L, 17_000L), people.accounts.map { it.totalMinor })
        assertEquals(content.totalMinor, people.accounts.sumOf { it.totalMinor })
        assertTrue(people.friendsInNoAccount)

        val time = content.time
        assertEquals(BucketSize.DAY, time.size)
        assertEquals(30, time.buckets.size)
        assertEquals(content.totalMinor, time.buckets.sumOf { it.totalMinor })
        assertEquals(0, time.chosen)
        assertEquals(listOf(100_000L, 30_000L, 15_000L), time.biggest.map { it.amountMinor })
        assertEquals(listOf(BiggestMeta.JustYou, BiggestMeta.Family, BiggestMeta.Group("Flat 302")), time.biggest.map { it.meta })
        assertEquals(LocalDate.of(2026, 11, 1), time.biggest.first().date)
    }

    @Test fun withNoFamilyAndNoGroupThereIsNobodyToCompareAndTrackingStartShortensADay() {
        val content = StatsBuilder.personal(
            rows = listOf(row(54_000, 20)),
            accounts = emptyList(),
            labels = emptyMap(),
            groups = emptyList(),
            hasFamily = false,
            range = november,
            today = today,
            trackingStart = LocalDate.of(2026, 11, 19),
            zone = zone,
        )
        val people = content.people as StatsPeople.Me
        assertTrue(people.nobodyToCompare)
        assertFalse(people.friendsInNoAccount)
        assertEquals(listOf<Long?>(null), people.accounts.map { it.account?.id })
        // 19 to 27 November: 9 days, ₹60 a day.
        assertEquals(9L, content.countedDays)
        assertEquals(6_000L, content.perDayMinor)
    }

    @Test fun noAccountSaysFriendsPaidOnlyForAFriendsPayment() {
        fun noteFor(rows: List<ExpenseWithAccount>, labels: Map<String, SplitLabel>): Boolean {
            val content = StatsBuilder.personal(
                rows = rows,
                accounts = listOf(hdfc),
                labels = labels,
                groups = listOf(StatsGroup("goa", "Goa trip", false, AvatarColor.Yellow)),
                hasFamily = true,
                range = november,
                today = today,
                trackingStart = null,
                zone = zone,
            )
            return (content.people as StatsPeople.Me).friendsInNoAccount
        }
        val cash = row(30_000, 2)
        // A group expense the person paid, restored on a new phone with no SMS to link: a mirror with no account.
        val restoredOwn = row(60_000, 3, groupExpenseId = "g1", source = ExpenseSource.GROUP, share = 20_000)
        // The person's own family expense, restored the same way (scope Family, no label: family is not a split).
        val restoredFamily = row(40_000, 4, scope = ExpenseScope.FAMILY, groupExpenseId = "f1", source = ExpenseSource.GROUP)
        val paidByMe = mapOf("g1" to label("g1", "goa", "Goa trip"))

        assertFalse(noteFor(listOf(cash, restoredOwn, restoredFamily), paidByMe))
        // A friend paid: the note shows.
        val friendPaid = row(90_000, 5, groupExpenseId = "g2", source = ExpenseSource.GROUP, share = 30_000)
        assertTrue(noteFor(listOf(cash, restoredOwn, friendPaid), paidByMe + ("g2" to label("g2", "goa", "Goa trip", paidByMe = false))))
    }

    /** A Family payment that was then split counts under its group everywhere (docs/family.md rule 8). */
    @Test fun aFamilyPaymentThatWasSplitIsTheGroups() {
        val goa = StatsGroup("goa", "Goa trip", false, AvatarColor.Yellow)
        val content = StatsBuilder.personal(
            rows = listOf(
                row(90_000, 3, scope = ExpenseScope.FAMILY, groupExpenseId = "g1", share = 30_000, account = hdfc),
                row(20_000, 4, scope = ExpenseScope.FAMILY, account = hdfc),
                // A share of what a friend paid, whatever its scope says.
                row(10_000, 5, scope = ExpenseScope.FAMILY, groupExpenseId = "g2", share = 5_000, source = ExpenseSource.GROUP),
            ),
            accounts = listOf(hdfc),
            labels = mapOf("g1" to label("g1", "goa", "Goa trip"), "g2" to label("g2", "goa", "Goa trip", paidByMe = false)),
            groups = listOf(goa),
            hasFamily = true,
            range = november,
            today = today,
            trackingStart = null,
            zone = zone,
        )
        val people = content.people as StatsPeople.Me
        assertEquals(
            listOf(GroupShareKind.Group("goa", "Goa trip", AvatarColor.Yellow) to 35_000L, GroupShareKind.Family to 20_000L),
            people.groups.map { it.kind to it.totalMinor },
        )
        assertTrue(people.friendsInNoAccount)
        assertEquals(listOf(BiggestMeta.Group("Goa trip"), BiggestMeta.Family, BiggestMeta.Group("Goa trip")), content.time.biggest.map { it.meta })
        assertEquals(listOf(BiggestMeta.Group("Goa trip"), BiggestMeta.Family, BiggestMeta.Group("Goa trip")), content.rows.map { it.whose })
    }

    @Test fun nothingInTheRangeIsEmpty() {
        val content = StatsBuilder.personal(emptyList(), emptyList(), emptyMap(), emptyList(), false, november, today, null, zone)
        assertTrue(content.isEmpty)
        assertEquals(-1, content.time.chosen)
        assertEquals(0L, content.perDayMinor)
    }

    private fun member(id: String, name: String, removed: Boolean = false) =
        MemberEntity(id, "flat", null, name, null, null, onApp = false, removed = removed, version = 1)

    private fun expense(id: String, amount: Long, day: Int, paidBy: String, shares: Map<String, Long>, category: Category = Category.FOOD, deleted: Boolean = false) =
        GroupExpenseWithShares(
            GroupExpenseEntity(
                id, "flat", "Dinner $id", category, amount, LocalDate.of(2026, 11, day), paidBy, SplitMethod.AMOUNTS, auto = false,
                createdByMemberId = paidBy, updatedByMemberId = paidBy, updatedAt = Instant.EPOCH, deleted = deleted, version = 1,
                syncState = SyncState.SYNCED,
            ),
            shares.map { (member, share) -> ExpenseShareEntity(id, member, share, null) },
        )

    @Test fun aGroupShowsEachMembersShareWithWhatTheyPaidAndAFormerMemberStaysSoSharesAddUp() {
        val me = member("me", "Arjun Mehta")
        val rahul = member("rahul", "Rahul")
        val priya = member("priya", "Priya")
        val gone = member("kiran", "Kiran", removed = true)
        val left = member("old", "Old friend", removed = true)
        val group = GroupEntity("flat", GroupKind.GROUP, "Flat 302", null, "me", 1, 1, syncState = SyncState.SYNCED, createdAt = Instant.EPOCH)
        val detail = GroupDetail(
            group = group,
            name = "Flat 302",
            members = listOf(me, rahul, priya, gone, left).map { MemberBalance(it, it.id == "me", 0, 0, AvatarColor.Green) },
            expenses = listOf(
                expense("e1", 2_400_000, 1, "me", mapOf("me" to 600_000, "rahul" to 600_000, "priya" to 600_000, "kiran" to 600_000), Category.RENT_AND_BILLS),
                expense("e2", 45_000, 27, "rahul", mapOf("me" to 15_000, "rahul" to 15_000, "priya" to 15_000)),
                expense("e3", 10_001, 20, "priya", mapOf("me" to 3_334, "rahul" to 3_334, "priya" to 3_333)),
                // Not counted: deleted, another month, a card bill payment.
                expense("e4", 99_000, 5, "me", mapOf("me" to 99_000), deleted = true),
                expense("e5", 99_000, 1, "me", mapOf("me" to 99_000)).let { it.copy(expense = it.expense.copy(occurredOn = LocalDate.of(2026, 10, 31))) },
                expense("e6", 99_000, 6, "me", mapOf("me" to 99_000), Category.CARD_BILL),
            ),
            settlements = emptyList(),
            myNetMinor = 0,
            isOwner = true,
            load = LoadState.READY,
        )
        val content = StatsBuilder.group(detail, november, today)
        assertEquals(2_455_001L, content.totalMinor)
        assertEquals(3, content.count)
        val people = (content.people as StatsPeople.Group).people
        // Kiran left but has a share of the rent; the old friend has nothing in November and is not listed.
        assertEquals(listOf("me", "rahul", "priya", "kiran"), people.map { it.memberId })
        assertEquals(listOf("Arjun", "Rahul", "Priya", "Kiran"), people.map { it.name })
        assertTrue(people.first().isMe)
        assertEquals(content.totalMinor, people.sumOf { it.amountMinor })
        assertEquals(content.totalMinor, people.sumOf { it.paidMinor })
        assertEquals(listOf(2_400_000L, 45_000L, 10_001L, 0L), people.map { it.paidMinor })
        assertEquals(100, people.sumOf { it.percent })
        assertEquals(listOf(3, 3, 3, 1), people.map { it.count })
        // Biggest: the rent (the person paid, opens their row), then Swiggy (they have a share).
        assertEquals(listOf(BiggestMeta.YouPaid, BiggestMeta.Paid("Rahul"), BiggestMeta.Paid("Priya")), content.time.biggest.map { it.meta })
        assertEquals(StatsTarget.GroupExpense("e1"), content.time.biggest.first().target)
    }

    @Test fun familyCountsFullAmountsForWhoPaidAndThePeopleAddUpToTheTotal() {
        val me = FamilyMember("fme", "Arjun Mehta", "Arjun", AvatarColor.Purple)
        val meera = FamilyMember("meera", "Meera Iyer", "Meera", AvatarColor.Green)
        val former = FamilyMember("old", "Former member", "Former member", AvatarColor.Blue)
        val info = FamilyInfo("fam", "Home", "fme", true, me, meera, null, LoadState.READY)
        fun ranged(id: String, amount: Long, day: Int, paidBy: FamilyMember, category: Category = Category.GROCERIES) = FamilyRangeRow(
            FamilyRow(id, "Row $id", category, amount, paidBy == me, paidBy.shortName, LocalDate.of(2026, 11, day), if (paidBy == me) 42 else null),
            paidBy.memberId,
        )
        val data = FamilyRange(
            info = info,
            people = listOf(me, meera, former),
            expenses = listOf(
                ranged("a", 300_000, 1, me),
                ranged("b", 100_000, 20, me, Category.FOOD),
                ranged("c", 650_000, 2, meera, Category.RENT_AND_BILLS),
                ranged("d", 10_000, 3, former),
            ),
        )
        val content = StatsBuilder.family(data, november, today)
        assertEquals(1_060_000L, content.totalMinor)
        val people = (content.people as StatsPeople.Family).people
        assertEquals(listOf("fme", "meera", "old"), people.map { it.memberId })
        assertEquals(listOf(400_000L, 650_000L, 10_000L), people.map { it.amountMinor })
        assertEquals(listOf(2, 1, 1), people.map { it.count })
        assertEquals(content.totalMinor, people.sumOf { it.amountMinor })
        assertEquals(100, people.sumOf { it.percent })
        // The partner's rows open nothing; the person's open their own payment.
        assertNull(content.time.biggest.first().target)
        assertEquals(StatsTarget.Expense(42), content.time.biggest[1].target)
    }
}
