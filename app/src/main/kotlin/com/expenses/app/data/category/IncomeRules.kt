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
 * Four more kinds of row are kept here about one payment the phone read, under keys with a second ":", which no payer rule has (W10
 * review; Room stays at 11). All hold [Category.OTHER], which means nothing:
 * - [takenOutKey]: the person (or a settle-up) took it out of income, so no later report of the same money, the bank's SMS or an
 *   app's alert, counts it again and Home never asks about it (BW10-1).
 * - [readPayerKey]: the payer as it was read, once the person changed "From" on its page, so a payer rule made there
 *   still holds for the payer's later money (BW10-7).
 * - [notPaidBackKey]: the person said it is no friend paying back a group balance, so no later report of it settles the balance by
 *   itself (W14 review, BW14a-13).
 * - [editedKey]: the person chose its category or edited it, so no later report of it does anything by itself. What they saved with
 *   "Do this every time" looks just like the app's own guess afterwards.
 *
 * Only [incomeRuleFor] and `ExpenseRepository.incomeRuleOf` read the payer rules: the ingest after its guards, Home's
 * question, Add income's guess and the Count as income sheet. `ExpenseRepository.guessChoice` never does, so no other
 * caller can give an income category.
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

    /** True for the key of a payer rule, false for a mark about one money in (see the object). */
    fun isPayerRule(key: String): Boolean = key.startsWith(PREFIX) && ':' !in key.removePrefix(PREFIX)

    /** The key that says money in [expenseId] was taken out of income (see the object). */
    fun takenOutKey(expenseId: Long): String = "${PREFIX}row:$expenseId"

    /** The key that says money in [expenseId] is no friend paying back (see the object). */
    fun notPaidBackKey(expenseId: Long): String = "${PREFIX}back:$expenseId"

    /** The key that says the person edited payment [expenseId] (see the object). */
    fun editedKey(expenseId: Long): String = "${PREFIX}edited:$expenseId"

    /** What every [readPayerKey] of money in [expenseId] starts with; the rest is the payer's key. */
    fun readPayerPrefix(expenseId: Long): String = "${PREFIX}read:$expenseId:"

    /** The key that keeps [payer], as it was read, for money in [expenseId]; null when it names nobody. */
    fun readPayerKey(expenseId: Long, payer: String?): String? =
        payer?.let(CategoryGuesser::merchantKey)?.takeIf { it.isNotEmpty() }?.let { readPayerPrefix(expenseId) + it }

    /**
     * The payer rule for money in from [name] with the UPI ID [vpa], or null when the person made none: an income
     * category, or [Category.OTHER] for "never by itself". The name's rule is read first, then the UPI ID's.
     */
    suspend fun incomeRuleFor(rules: CategoryRuleDao, name: String?, vpa: String?): Category? =
        incomeKeys(name, vpa).firstNotNullOfOrNull { rules.get(it) }?.category
}
