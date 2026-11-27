package com.expenses.app.data.category

/**
 * The category an expense is in, as it is stored: a built-in [category], or one of the person's own ([customId], a
 * [CustomCategory] id) with the built-in fallback [Category.OTHER] in [category]. The fallback is what groups, Family,
 * the friends' page and the server see; it also decides whether the expense counts ([Category.countsAsSpending]).
 *
 * @param category the built-in category; [Category.OTHER] for one of the person's own.
 * @param customId the person's own category, or null for a built-in one.
 */
data class CategoryChoice(val category: Category, val customId: Long? = null) {
    init {
        require(customId == null || category == Category.OTHER) { "a category of your own falls back to Other" }
    }

    /** True for one of the person's own categories. */
    val isCustom: Boolean get() = customId != null

    /** The form kept in routes and saved state: the built-in's name ("FOOD") or "custom:12". */
    fun encode(): String = customId?.let { "$CUSTOM_PREFIX$it" } ?: category.name

    /** Building and reading choices. */
    companion object {
        private const val CUSTOM_PREFIX = "custom:"

        /** The person's own category [id]. */
        fun custom(id: Long): CategoryChoice = CategoryChoice(Category.OTHER, id)

        /**
         * The choice [encode] wrote, or null for text it never writes. A built-in name that no longer exists is null,
         * so a stale saved state is dropped, never a crash.
         */
        fun decode(text: String?): CategoryChoice? {
            text ?: return null
            if (text.startsWith(CUSTOM_PREFIX)) return text.removePrefix(CUSTOM_PREFIX).toLongOrNull()?.let(::custom)
            return Category.entries.firstOrNull { it.name == text }?.let { CategoryChoice(it) }
        }
    }
}
