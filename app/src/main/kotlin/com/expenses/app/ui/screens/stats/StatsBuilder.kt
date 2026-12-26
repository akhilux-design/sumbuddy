package com.expenses.app.ui.screens.stats

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.ExpenseSource
import com.expenses.app.data.model.ExpenseStatus
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.payee
import com.expenses.app.groups.data.ExpenseShareEntity
import com.expenses.app.groups.data.FamilyRange
import com.expenses.app.groups.data.FamilyRangeRow
import com.expenses.app.groups.data.GroupDetail
import com.expenses.app.groups.data.GroupExpenseWithShares
import com.expenses.app.groups.data.MemberBalance
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.groups.data.StatsGroup
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.shortName
import com.expenses.app.ui.screens.month.MonthCategory
import com.expenses.app.ui.screens.onboarding.AccountItem
import com.expenses.parser.Direction
import java.time.LocalDate
import java.time.ZoneId

/**
 * Turns what is stored into what Statistics shows (v0.3.3 item 9), one scope at a time. Plain functions over the rows
 * a repository read, so JVM tests cover them; the arithmetic is [StatsMath]'s.
 *
 * Counting rules (`docs/product.md` "Statistics"):
 * - Me: the month rule. The person's share ([Expense.myShareMinor]) of every ADDED rupee debit, card bill payments left
 *   out, Family expenses in full and group shares included, so This month here is what Home and Month view say.
 * - Family: every family expense that is not deleted, at its full amount, counted for whoever paid it.
 * - A group: every expense that is not deleted, at its full amount; a member's share is their stored share. Settlements
 *   are repayments, never spending, and are never read.
 * Card bill payments are not spending in any scope.
 */
internal object StatsBuilder {
    /** How many rows "Biggest expenses" lists. */
    const val BIGGEST: Int = 3

    /**
     * True for an expense the month rule counts: ADDED, a debit, in the open [currency] (rupees until part G), and
     * spending (not a card bill payment).
     */
    fun counts(expense: Expense, currency: String = Expense.INR): Boolean =
        expense.status == ExpenseStatus.ADDED && expense.direction == Direction.DEBIT && expense.currency == currency &&
            expense.category.countsAsSpending

    /**
     * Me's figures from [rows] (every ADDED expense of the range, `ExpenseRepository.observeAddedBetween`).
     *
     * @param accounts every account, for By account.
     * @param labels what each split payment is part of (`GroupsRepository.observeSplitLabels`).
     * @param groups every group and friend (`GroupsRepository.observeStatsGroups`), for By group's names and colours.
     * @param hasFamily true when there is a family on this phone.
     * @param trackingStart the day the app started reading bank SMS, or null: "A day" counts from it.
     * @param zone the time zone that decides days.
     * @param currency 1.0.0: the open currency (rupees until part G): only debits in it count.
     */
    fun personal(
        rows: List<ExpenseWithAccount>,
        accounts: List<Account>,
        labels: Map<String, SplitLabel>,
        groups: List<StatsGroup>,
        hasFamily: Boolean,
        range: StatsRange,
        today: LocalDate,
        trackingStart: LocalDate?,
        zone: ZoneId,
        currency: String = Expense.INR,
    ): StatsContent {
        val counted = rows.filter { counts(it.expense, currency) }
        // Averages in whole units of the open currency (1.0.0, spec-G.md b2): whole rupees, whole dollars, whole yen.
        val unit = CurrencyInfo.of(currency).minorPerMajor
        val total = counted.sumOf { it.expense.myShareMinor }
        val days = StatsMath.countedDays(range.from, range.to, trackingStart, today)
        val dayOf = { row: ExpenseWithAccount -> row.expense.occurredAt.atZone(zone).toLocalDate() }

        val categories = categoriesOf(counted.map { Triple(it.expense.category, it.customCategory, it.expense.myShareMinor) })

        val groupsById = groups.associateBy { it.id }
        val byGroup = counted.groupBy { row ->
            val expense = row.expense
            val label = expense.groupExpenseId?.let(labels::get)
            when {
                expense.scope == ExpenseScope.FAMILY -> GroupShareKind.Family
                label != null -> groupsById[label.groupId]
                    ?.let { GroupShareKind.Group(it.id, it.name, it.avatar) }
                    ?: GroupShareKind.Group(label.groupId, label.groupName, AvatarColor.Green)
                else -> GroupShareKind.JustYou
            }
        }.map { (kind, list) -> kind to list }
            .sortedWith(compareByDescending<Pair<GroupShareKind, List<ExpenseWithAccount>>> { (_, list) -> list.sumOf { it.expense.myShareMinor } })
        val groupPercents = StatsMath.percentages(byGroup.map { (_, list) -> list.sumOf { it.expense.myShareMinor } })

        val accountsById = accounts.associateBy { it.id }
        val byAccount = counted.groupBy { row -> row.expense.accountId?.let(accountsById::get) }
            .toList()
            .sortedWith(
                compareByDescending<Pair<Account?, List<ExpenseWithAccount>>> { (_, list) -> list.sumOf { it.expense.myShareMinor } }
                    .thenBy { (account, _) -> account == null }
                    .thenBy { (account, _) -> account?.id ?: 0 },
            )
        val accountPercents = StatsMath.percentages(byAccount.map { (_, list) -> list.sumOf { it.expense.myShareMinor } })

        val biggest = counted
            .sortedWith(
                compareByDescending<ExpenseWithAccount> { it.expense.myShareMinor }
                    .thenByDescending { it.expense.occurredAt }
                    .thenByDescending { it.expense.id },
            )
            .take(BIGGEST)
            .map { row ->
                val expense = row.expense
                val label = expense.groupExpenseId?.let(labels::get)
                BiggestRow(
                    key = "expense-${expense.id}",
                    title = expense.payee,
                    date = dayOf(row),
                    category = expense.category,
                    custom = row.customCategory,
                    amountMinor = expense.myShareMinor,
                    meta = when {
                        expense.scope == ExpenseScope.FAMILY -> BiggestMeta.Family
                        label != null -> BiggestMeta.Group(label.groupName)
                        else -> BiggestMeta.JustYou
                    },
                    target = StatsTarget.Expense(expense.id),
                )
            }

        return StatsContent(
            totalMinor = total,
            count = counted.size,
            perDayMinor = StatsMath.perDay(total, days, unit),
            countedDays = days,
            categories = categories,
            people = StatsPeople.Me(
                groups = byGroup.mapIndexed { i, (kind, list) ->
                    GroupShare(kind, list.size, list.sumOf { it.expense.myShareMinor }, groupPercents[i])
                },
                accounts = byAccount.mapIndexed { i, (account, list) ->
                    AccountShare(account?.let(AccountItem::from), list.size, list.sumOf { it.expense.myShareMinor }, accountPercents[i])
                },
                friendsInNoAccount = byAccount.any { (account, list) ->
                    account == null && list.any { isFriendsPayment(it.expense, labels) }
                },
                nobodyToCompare = !hasFamily && groups.isEmpty(),
            ),
            time = timeOf(range, total, days, counted.map { dayOf(it) to it.expense.myShareMinor }, biggest, unit),
            rows = counted
                .sortedWith(compareBy<ExpenseWithAccount> { it.expense.occurredAt }.thenBy { it.expense.id })
                .map { row ->
                    val expense = row.expense
                    StatsExportRow(
                        date = dayOf(row),
                        payee = expense.payee,
                        category = expense.category,
                        custom = row.customCategory,
                        amountMinor = expense.amountMinor,
                        shareMinor = expense.myShareMinor,
                        account = (expense.accountId?.let(accountsById::get) ?: row.account)?.let(AccountItem::from),
                        whose = whoseOf(expense, labels, groupsById),
                        note = expense.note?.takeIf { it.isNotBlank() },
                        // 1.0.0 part G (S18, b12).
                        currency = expense.currency,
                    )
                },
            currency = currency,
        )
    }

    /** Where one of Me's expenses counts, as By group says it: Family, the group's or friend's name, or Just you. */
    private fun whoseOf(expense: Expense, labels: Map<String, SplitLabel>, groupsById: Map<String, StatsGroup>): BiggestMeta {
        val label = expense.groupExpenseId?.let(labels::get)
        return when {
            expense.scope == ExpenseScope.FAMILY -> BiggestMeta.Family
            label != null -> BiggestMeta.Group(groupsById[label.groupId]?.name ?: label.groupName)
            else -> BiggestMeta.JustYou
        }
    }

    /**
     * True for the mirror of the person's share of a group expense a friend paid: what "No account also holds what
     * friends paid for you." is about. A mirror the app made of the person's own payment (a group or family expense
     * they paid, restored from the server with no SMS or typed debit to link) is not one.
     */
    private fun isFriendsPayment(expense: Expense, labels: Map<String, SplitLabel>): Boolean =
        expense.source == ExpenseSource.GROUP && expense.scope != ExpenseScope.FAMILY &&
            expense.groupExpenseId?.let(labels::get)?.paidByMe == false

    /**
     * Family's figures from [data] (`FamilyRepository.observeRange`): full amounts, each for whoever paid it. Family data
     * is the family's whole history, so "A day" counts from the range's first day, not the tracking start.
     */
    fun family(data: FamilyRange, range: StatsRange, today: LocalDate): StatsContent {
        val rows = data.expenses.filter { it.row.category.countsAsSpending && it.row.occurredOn in range.from..range.to }
        val total = rows.sumOf { it.row.amountMinor }
        val days = StatsMath.countedDays(range.from, range.to, null, today)
        val paid = data.people.map { member -> member to rows.filter { it.paidByMemberId == member.memberId } }
        val percents = StatsMath.percentages(paid.map { (_, list) -> list.sumOf { it.row.amountMinor } })
        val biggest = rows
            .sortedWith(compareByDescending<FamilyRangeRow> { it.row.amountMinor }.thenByDescending { it.row.occurredOn })
            .take(BIGGEST)
            .map { ranged ->
                val row = ranged.row
                BiggestRow(
                    key = "family-${row.groupExpenseId}",
                    title = row.title,
                    date = row.occurredOn,
                    category = row.category,
                    custom = null,
                    amountMinor = row.amountMinor,
                    meta = if (row.paidByMe) BiggestMeta.YouPaid else BiggestMeta.Paid(row.paidByName),
                    target = row.personalExpenseId?.takeIf { row.paidByMe }?.let(StatsTarget::Expense),
                )
            }
        return StatsContent(
            totalMinor = total,
            count = rows.size,
            perDayMinor = StatsMath.perDay(total, days),
            countedDays = days,
            categories = categoriesOf(rows.map { Triple(it.row.category, null, it.row.amountMinor) }),
            people = StatsPeople.Family(
                paid.mapIndexed { i, (member, list) ->
                    val sum = list.sumOf { it.row.amountMinor }
                    PersonShare(
                        memberId = member.memberId,
                        name = member.shortName,
                        isMe = member.memberId == data.info.myMemberId,
                        avatar = member.avatar,
                        count = list.size,
                        amountMinor = sum,
                        paidMinor = sum,
                        percent = percents[i],
                    )
                }.filter { it.isMe || it.memberId == data.info.partner?.memberId || it.amountMinor > 0 },
            ),
            time = timeOf(range, total, days, rows.map { it.row.occurredOn to it.row.amountMinor }, biggest),
            rows = rows
                .sortedWith(compareBy<FamilyRangeRow> { it.row.occurredOn }.thenBy { it.row.groupExpenseId })
                .map { ranged ->
                    val row = ranged.row
                    StatsExportRow(
                        date = row.occurredOn,
                        payee = row.title.takeIf { it.isNotBlank() },
                        category = row.category,
                        custom = null,
                        amountMinor = row.amountMinor,
                        // A family has no shares: an expense counts for the person who paid it.
                        shareMinor = null,
                        account = null,
                        whose = if (row.paidByMe) BiggestMeta.YouPaid else BiggestMeta.Paid(row.paidByName),
                        note = null,
                    )
                },
        )
    }

    /**
     * A group's or friend's figures from [detail] (`GroupsRepository.observeGroup`): its expenses of the range at full
     * amounts, each member's stored share and what they paid. Members who left stay listed while they have a share or a
     * payment in the range, so the shares add up to the total. Group data is the group's whole history, so "A day"
     * counts from the range's first day.
     */
    fun group(detail: GroupDetail, range: StatsRange, today: LocalDate): StatsContent {
        val rows = detail.expenses.filter {
            !it.expense.deleted && it.expense.category.countsAsSpending && it.expense.occurredOn in range.from..range.to
        }
        val total = rows.sumOf { it.expense.amountMinor }
        val days = StatsMath.countedDays(range.from, range.to, null, today)
        val me = detail.group.myMemberId
        val names = detail.members.map { it.member.name }
        val people = detail.members.map { balance ->
            val id = balance.member.id
            val shares = rows.mapNotNull { row -> row.shares.firstOrNull { it.memberId == id }?.takeIf { it.shareMinor > 0 } }
            Triple(balance, shares, rows.filter { it.expense.paidByMemberId == id }.sumOf { it.expense.amountMinor })
        }.filter { (balance, shares, paid) -> !balance.member.removed || shares.isNotEmpty() || paid > 0 }
            .sortedWith(
                compareByDescending<Triple<MemberBalance, List<ExpenseShareEntity>, Long>> { (_, shares, _) ->
                    shares.sumOf { it.shareMinor }
                }.thenBy { (balance, _, _) -> balance.member.id != me }.thenBy { (balance, _, _) -> balance.member.name.lowercase() },
            )
        val percents = StatsMath.percentages(people.map { (_, shares, _) -> shares.sumOf { it.shareMinor } })
        val namesById = detail.members.associate { it.member.id to shortName(it.member.name, names) }
        val biggest = rows
            .sortedWith(compareByDescending<GroupExpenseWithShares> { it.expense.amountMinor }.thenByDescending { it.expense.occurredOn })
            .take(BIGGEST)
            .map { row ->
                val expense = row.expense
                val paidByMe = expense.paidByMemberId == me
                val myShare = row.shares.firstOrNull { it.memberId == me }?.shareMinor ?: 0L
                BiggestRow(
                    key = "group-${expense.id}",
                    title = expense.description,
                    date = expense.occurredOn,
                    category = expense.category,
                    custom = null,
                    amountMinor = expense.amountMinor,
                    meta = if (paidByMe) BiggestMeta.YouPaid else BiggestMeta.Paid(namesById[expense.paidByMemberId].orEmpty()),
                    // The person's own row exists when they paid (their payment) or have a share (a mirror).
                    target = if (paidByMe || myShare > 0) StatsTarget.GroupExpense(expense.id) else null,
                )
            }
        return StatsContent(
            totalMinor = total,
            count = rows.size,
            perDayMinor = StatsMath.perDay(total, days),
            countedDays = days,
            categories = categoriesOf(rows.map { Triple(it.expense.category, null, it.expense.amountMinor) }),
            people = StatsPeople.Group(
                people.mapIndexed { i, (balance, shares, paid) ->
                    PersonShare(
                        memberId = balance.member.id,
                        name = namesById.getValue(balance.member.id),
                        isMe = balance.isMe,
                        avatar = balance.avatar,
                        count = shares.size,
                        amountMinor = shares.sumOf { it.shareMinor },
                        paidMinor = paid,
                        percent = percents[i],
                    )
                },
            ),
            time = timeOf(range, total, days, rows.map { it.expense.occurredOn to it.expense.amountMinor }, biggest),
            rows = rows
                .sortedWith(compareBy<GroupExpenseWithShares> { it.expense.occurredOn }.thenBy { it.expense.id })
                .map { row ->
                    val expense = row.expense
                    StatsExportRow(
                        date = expense.occurredOn,
                        payee = expense.description.takeIf { it.isNotBlank() },
                        category = expense.category,
                        custom = null,
                        amountMinor = expense.amountMinor,
                        shareMinor = row.shares.firstOrNull { it.memberId == me }?.shareMinor ?: 0L,
                        account = null,
                        whose = if (expense.paidByMemberId == me) {
                            BiggestMeta.YouPaid
                        } else {
                            BiggestMeta.Paid(namesById[expense.paidByMemberId].orEmpty())
                        },
                        note = null,
                    )
                },
        )
    }

    /**
     * The category rows of [amounts] (category, the person's own category or null, amount): one per category and own
     * category, largest first (ties by category name, then own category, as Your month's rows are
     * read), with percentages that add up to 100.
     */
    fun categoriesOf(amounts: List<Triple<Category, CustomCategory?, Long>>): List<MonthCategory> {
        val grouped = amounts.groupBy { (category, custom, _) -> category to custom }
            .map { (key, list) -> Triple(key.first, key.second, list) }
            .sortedWith(
                compareByDescending<Triple<Category, CustomCategory?, List<Triple<Category, CustomCategory?, Long>>>> { (_, _, list) ->
                    list.sumOf { it.third }
                }.thenBy { it.first.name }.thenBy { it.second?.id ?: 0 },
            )
        val percents = StatsMath.percentages(grouped.map { (_, _, list) -> list.sumOf { it.third } })
        return grouped.mapIndexed { i, (category, custom, list) ->
            MonthCategory(category = category, count = list.size, totalMinor = list.sumOf { it.third }, percent = percents[i], custom = custom)
        }
    }

    /** The Time view of a range: its bars, the tallest chosen, the average a bar and the biggest expenses. */
    private fun timeOf(
        range: StatsRange,
        total: Long,
        days: Long,
        amounts: List<Pair<LocalDate, Long>>,
        biggest: List<BiggestRow>,
        minorPerMajor: Long = CurrencyInfo.Rupees.minorPerMajor,
    ): StatsTime {
        val size = StatsMath.bucketSizeOf(range.from, range.to)
        val buckets = StatsMath.buckets(range.from, range.to, size, amounts)
        return StatsTime(
            size = size,
            buckets = buckets,
            chosen = StatsMath.tallest(buckets),
            averageMinor = StatsMath.perBucket(total, days, size, minorPerMajor),
            biggest = biggest,
        )
    }
}
