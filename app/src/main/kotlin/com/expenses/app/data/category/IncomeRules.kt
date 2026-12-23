package com.expenses.app.data.category

import com.expenses.app.data.db.CategoryRuleDao

/**
 * The payer rules of income (1.0.0 part I, build/keep/v1.0.0/spec-I.md c1): what the person chose for money in from
 * one payer, kept as rows of `category_rules` under the key `"income:" + merchantKey`.
 *
 * - A rule with one of the five income categories ("Every time from <payer>" on the Count as income sheet) counts
 *   later money in from that payer by itself, in that category.
 * - A rule with [Category.OTHER] ("Don't count money from <payer> by itself", Home's "Not income") means: never count
 *   or ask about that payer's money by itself.
 *
 * A rule is written under the payer name's key and the UPI ID's key when the money in has both, and read name first,
 * then UPI ID, as the category rules of a payment are. A merchant key holds only letters, digits and spaces
 * ([CategoryGuesser.merchantKey]), so a key with ":" is never a payee's and a payment's category rule can never be
 * read as a payer rule or the other way round. No screen lists the rules; nothing but the payer's name or UPI ID in
 * that lower-case form is kept.
 *
 * Only [incomeRuleFor] reads them: the ingest after its guards, Home's question, Add income's guess and the Count as
 * income sheet. `ExpenseRepository.guessChoice` never does, so no other caller can give an income category.
 */
object IncomeRules {
    /** What every payer rule's key starts with. */
    const val PREFIX = "income:"

    /**
     * The keys of the payer rules for money in from [name] with the UPI ID [vpa]: the name's first, then the UPI ID's;
     * none for a payer with neither. Equal keys are given once.
     */
    fun incomeKeys(name: String?, vpa: String?): List<String> =
        listOfNotNull(name, vpa)
            .map(CategoryGuesser::merchantKey)
            .filter { it.isNotEmpty() }
            .distinct()
            .map { PREFIX + it }

    /**
     * The payer rule for money in from [name] with the UPI ID [vpa], or null when the person made none: an income
     * category, or [Category.OTHER] for "never by itself". The name's rule is read first, then the UPI ID's.
     */
    suspend fun incomeRuleFor(rules: CategoryRuleDao, name: String?, vpa: String?): Category? =
        incomeKeys(name, vpa).firstNotNullOfOrNull { rules.get(it) }?.category
}
