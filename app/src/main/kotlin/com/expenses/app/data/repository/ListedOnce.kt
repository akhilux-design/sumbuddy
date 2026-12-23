package com.expenses.app.data.repository

import com.expenses.app.data.model.ExpenseWithAccount
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/**
 * Two lists of payments a screen joins, with every payment in one of them only (1.0.0, questions.md CL-9).
 *
 * @param first what the first read lists, without the payments [second] holds more newly.
 * @param second what the second read lists, without the payments [first] holds more newly.
 */
data class ListedOnce(val first: List<ExpenseWithAccount>, val second: List<ExpenseWithAccount>) {
    /** Both lists as one, each payment once. */
    val all: List<ExpenseWithAccount> get() = first + second
}

/**
 * Joins two reads of `expenses` that a screen lists together, so that no payment is ever in both.
 *
 * Home's LATEST, Activity and Month view list the ADDED payments and the payments set aside (lent, paying back, moved
 * to another currency) from two queries, and What we've read the ADDED and the waiting ones. When a payment moves from
 * one to the other (lent, paid back, moved, added, or any of these undone) each query answers on its own, so for a
 * moment one list is new and the other old: the payment is in both, once as it was and once as it is. Listed twice it
 * has the same key twice, and a lazy list with a repeated key throws; a line counted from the lists ("Lent" under "Not
 * counted in spending") counts it while its row still reads as before.
 *
 * Here a payment in both lists stays in the one that was read last, which is how it is now, and leaves the other: a
 * payment just lent is the lent one as soon as the set-aside list has it, and one just put back ("Not lent") is the
 * added one as soon as the added list has it. When the list it left answers first, the payment is in neither until the
 * other answers. The first value comes once both lists were read, then one with each new list, as `combine` gives them.
 *
 * @param first one list of payments, each payment once.
 * @param second the other list, each payment once.
 */
fun listedOnce(first: Flow<List<ExpenseWithAccount>>, second: Flow<List<ExpenseWithAccount>>): Flow<ListedOnce> = flow {
    var one: List<ExpenseWithAccount>? = null
    var two: List<ExpenseWithAccount>? = null
    merge(first.map { Read(it, isFirst = true) }, second.map { Read(it, isFirst = false) }).collect { read ->
        if (read.isFirst) one = read.rows else two = read.rows
        val a = one ?: return@collect
        val b = two ?: return@collect
        emit(if (read.isFirst) ListedOnce(a, b.without(a)) else ListedOnce(a.without(b), b))
    }
}

/** One answer of one of the two reads. */
private class Read(val rows: List<ExpenseWithAccount>, val isFirst: Boolean)

/** This list without the payments [newer] lists; the same list when it has none of them. */
private fun List<ExpenseWithAccount>.without(newer: List<ExpenseWithAccount>): List<ExpenseWithAccount> {
    if (isEmpty() || newer.isEmpty()) return this
    val ids = newer.mapTo(HashSet(newer.size)) { it.expense.id }
    return if (none { it.expense.id in ids }) this else filterNot { it.expense.id in ids }
}
