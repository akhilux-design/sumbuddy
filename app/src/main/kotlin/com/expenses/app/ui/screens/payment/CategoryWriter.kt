package com.expenses.app.ui.screens.payment

import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.data.GroupExpenseDraft
import com.expenses.app.groups.data.GroupExpenseWithShares
import com.expenses.app.groups.data.GroupsRepository
import kotlinx.coroutines.flow.first

/**
 * Stores the category the person chose for an expense at once (Choose category, Expense detail outside an edit, and
 * "Move all" on Expense detail with its Undo). A split's category is the group expense's, so for a row linked to one
 * that is on this phone the group expense is changed first; it holds a built-in category only, the fallback Other for
 * one of the person's own. The row then takes the choice, so a category of the person's own stays on their row while
 * the group says Other.
 *
 * @param expenses where the row is changed.
 * @param groups the group expense a split row is linked to.
 */
internal class CategoryWriter(private val expenses: ExpenseRepository, private val groups: GroupsRepository) {
    /** Puts the expense [expenseId] in [choice]. */
    suspend fun store(expenseId: Long, choice: CategoryChoice) {
        changeGroupExpense(expenseId, choice)
        expenses.setCategory(expenseId, choice.category, choice.customId)
    }

    /**
     * Puts each expense of [changes] in its category: the group expense of each split first, then every row in one
     * transaction ([ExpenseRepository.setCategories]).
     */
    suspend fun storeAll(changes: Map<Long, CategoryChoice>) {
        changes.forEach { (expenseId, choice) -> changeGroupExpense(expenseId, choice) }
        expenses.setCategories(changes)
    }

    /** Changes the group expense the row [expenseId] is split as, when there is one on this phone, to [choice]. */
    private suspend fun changeGroupExpense(expenseId: Long, choice: CategoryChoice) {
        val stored = expenses.get(expenseId)?.groupExpenseId?.let { groups.storedSplit(it) } ?: return
        if (stored.expense.category == choice.category) return
        try {
            groups.updateGroupExpense(stored.expense.id, draftOf(stored).copy(category = choice.category))
        } catch (_: IllegalArgumentException) {
            // Deleted meanwhile: only the person's own row changes.
        }
    }
}

/** The group expense [groupExpenseId] with its shares, or null when it is not on this phone. */
internal suspend fun GroupsRepository.storedSplit(groupExpenseId: String): GroupExpenseWithShares? {
    val label = observeSplitLabel(groupExpenseId).first() ?: return null
    return observeGroup(label.groupId).first()?.expenses?.firstOrNull { it.expense.id == groupExpenseId }
}

/** [stored] as it is, as the draft an edit of it starts from. */
internal fun draftOf(stored: GroupExpenseWithShares): GroupExpenseDraft = GroupExpenseDraft(
    description = stored.expense.description,
    category = stored.expense.category,
    amountMinor = stored.expense.amountMinor,
    occurredOn = stored.expense.occurredOn,
    paidByMemberId = stored.expense.paidByMemberId,
    method = stored.expense.splitMethod,
    inputs = stored.shares.associate { it.memberId to it.input },
    auto = stored.expense.auto,
)
