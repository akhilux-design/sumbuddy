package com.expenses.app.data.category

/**
 * Guesses a category from what the person types in "What was it for?" on Add expense, whose own examples are "Dinner,
 * auto, chemist". The shared table goes first ([CategoryGuesser]); then these everyday words, whole words only, ignoring
 * case. They are for typed text alone: in a payee's name they mislead ("Bajaj Auto"), so no payment read from a message, a
 * notification or a photo is guessed with them.
 */
internal object TypedWords {
    private val WORDS: List<Pair<Category, Set<String>>> = listOf(
        Category.TRAVEL to setOf("auto", "rickshaw", "taxi", "cab", "bus", "train"),
        Category.FOOD to setOf("breakfast", "lunch", "dinner", "snack", "snacks", "coffee", "tea", "chai"),
    )

    /** The category [text] names, or [Category.OTHER]. */
    fun guess(text: String): Category {
        val known = CategoryGuesser.guess(text)
        if (known != Category.OTHER) return known
        val typed = CategoryGuesser.merchantKey(text).split(' ')
        return WORDS.firstOrNull { (_, words) -> typed.any { it in words } }?.first ?: Category.OTHER
    }
}
