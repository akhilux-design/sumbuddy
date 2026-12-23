package com.expenses.app.data.income

import com.expenses.app.data.category.Category
import com.expenses.app.data.category.IncomeRules
import com.expenses.app.data.model.ExpenseScope
import java.time.Instant

/**
 * What an income action changed, as it was before, so Undo can put it back (1.0.0 part I, build/keep/v1.0.0/spec-I.md
 * b3, b4): the money in's category and scope, and each payer rule the action wrote.
 * `ExpenseRepository.countAsIncome`, `notIncome` and `answerNotIncome` give one; `ExpenseRepository.undoIncome` takes
 * it.
 *
 * It travels from the Count as income sheet to the screen under it as text ([encode], [decode]): a navigation result
 * holds only simple values. The text names the expense's id, category names, a time and the payer rules' keys (the
 * payer's name or UPI ID in the lower-case form the rules keep), nothing else, and never leaves the phone.
 *
 * @param expenseId the money in.
 * @param category the category it had; null when the action did not touch the money in (Home's "Not income").
 * @param customCategoryId the person's own category it had, or null.
 * @param scope who it counted for; null with a null [category].
 * @param rules the payer rules the action wrote, by key: the category each held before, or null for none. The mark
 * that the money in was taken out of income ([IncomeRules.takenOutKey]) is among them when the action wrote or removed
 * it, so Undo puts that back too.
 * @param askedAt when the money in arrived, if Home was asking about it when it was counted (it then left the question
 * list): Undo puts it back on the list with this time (spec-I.md b3). Null when it was not on the list. The
 * repository never reads it; the screen that undoes does.
 */
data class IncomeBefore(
    val expenseId: Long,
    val category: Category?,
    val customCategoryId: Long?,
    val scope: ExpenseScope?,
    val rules: Map<String, Category?> = emptyMap(),
    val askedAt: Instant? = null,
) {
    /** True when the action wrote at least one payer rule ("Every time from …", "Don't count … by itself"). */
    val wroteRule: Boolean get() = rules.keys.any(IncomeRules::isPayerRule)

    /** This as one line of text; [decode] reads it back. */
    fun encode(): String {
        val head = listOf(
            expenseId.toString(),
            category?.name.orEmpty(),
            customCategoryId?.toString().orEmpty(),
            scope?.name.orEmpty(),
            askedAt?.toEpochMilli()?.toString().orEmpty(),
        )
        val keys = rules.map { (key, was) -> key + KEY_VALUE + was?.name.orEmpty() }
        return (head + keys).joinToString(FIELD.toString())
    }

    companion object {
        /** Between fields. A key of [IncomeRules] holds only letters, digits, spaces and ":", so never this. */
        private const val FIELD = '|'

        /** Between a rule's key and the category it held. */
        private const val KEY_VALUE = '='

        /** How many fields come before the rules. */
        private const val HEAD = 5

        /** [text] as [encode] wrote it, or null for null, other text, or a key that is not one of [IncomeRules]. */
        fun decode(text: String?): IncomeBefore? {
            val fields = text?.split(FIELD) ?: return null
            if (fields.size < HEAD) return null
            val id = fields[0].toLongOrNull() ?: return null
            val category = fields[1].takeIf { it.isNotEmpty() }?.let { name -> categoryOf(name) ?: return null }
            val custom = fields[2].takeIf { it.isNotEmpty() }?.let { it.toLongOrNull() ?: return null }
            val scope = fields[3].takeIf { it.isNotEmpty() }?.let { name ->
                ExpenseScope.entries.firstOrNull { it.name == name } ?: return null
            }
            val askedAt = fields[4].takeIf { it.isNotEmpty() }?.let { Instant.ofEpochMilli(it.toLongOrNull() ?: return null) }
            val rules = fields.drop(HEAD).associate { field ->
                val at = field.lastIndexOf(KEY_VALUE)
                if (at <= 0) return null
                val key = field.substring(0, at)
                if (!key.startsWith(IncomeRules.PREFIX)) return null
                val was = field.substring(at + 1).takeIf { it.isNotEmpty() }?.let { name -> categoryOf(name) ?: return null }
                key to was
            }
            return IncomeBefore(id, category, custom, scope, rules, askedAt)
        }

        private fun categoryOf(name: String): Category? = runCatching { Category.valueOf(name) }.getOrNull()
    }
}
