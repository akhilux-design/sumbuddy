package com.expenses.app.data.repository

import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.category.CustomCategoryIcons
import com.expenses.app.data.category.CustomCategoryNames
import com.expenses.app.data.db.CategoryRuleDao
import com.expenses.app.data.db.CustomCategoryDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * The person's own categories (v0.3.3 group 05): add, rename, change the icon, delete. They stay on this phone: an
 * expense in one keeps the built-in fallback Other in `expenses.category`, which is all that groups, Family, the
 * friends' page and the server ever see, so nothing here tells the family linker or the sync about a change.
 *
 * Names are unique, compared without case or spaces ([CustomCategoryNames.key]) against the other own categories and
 * the built-in names ([builtInNames]), and never blank.
 *
 * @param categories the table of own categories, and the expenses in them.
 * @param rules the "Do this every time" rules, ended with a deleted category.
 * @param transactions runs a delete as one transaction.
 * @param builtInNames the built-in categories' names as the person reads them ("Food", ..., "Other"), in the app's
 * language.
 */
class CustomCategoryRepository(
    private val categories: CustomCategoryDao,
    private val rules: CategoryRuleDao,
    private val transactions: TransactionRunner,
    private val builtInNames: () -> List<String>,
) {
    /** Every category of the person's own, oldest first. */
    fun observeAll(): Flow<List<CustomCategory>> = categories.observeAll()

    /** The category [id], or null once it is deleted. */
    fun observe(id: Long): Flow<CustomCategory?> = categories.observe(id)

    /** How many expenses (added or waiting) each own category has, by id; categories with none are missing. */
    fun observeExpenseCounts(): Flow<Map<Long, Int>> =
        categories.observeExpenseCounts().map { rows -> rows.associate { it.id to it.count } }

    /** The category [id], or null. */
    suspend fun get(id: Long): CustomCategory? = categories.get(id)

    /** How many expenses (added or waiting) are in [id]: what "Delete Pets?" says moves to Other. */
    suspend fun expenseCount(id: Long): Int = categories.expenseCount(id)

    /**
     * Saves a new category ([id] null) or changes the category [id], after checking the name.
     *
     * @param typedName the name as typed; stored cleaned ([CustomCategoryNames.clean]) and cut to
     * [CustomCategoryNames.MAX_LENGTH] ([CustomCategoryNames.cut], never inside a character).
     * @param icon the icon's key in [CustomCategoryIcons]; an unknown key is stored as the first icon.
     */
    suspend fun save(id: Long?, typedName: String, icon: String): CustomCategorySave = transactions.run {
        val name = CustomCategoryNames.cut(CustomCategoryNames.clean(typedName)).trimEnd()
        val iconKey = icon.takeIf(CustomCategoryIcons::isKnown) ?: CustomCategoryIcons.defaultKey
        val existing = id?.let { categories.get(it) }
        when {
            id != null && existing == null -> CustomCategorySave.Gone
            name.isEmpty() -> CustomCategorySave.NameBlank
            else -> {
                val key = CustomCategoryNames.key(name)
                val clash = builtInNames().firstOrNull { CustomCategoryNames.key(it) == key }
                    ?: categories.all().firstOrNull { it.id != id && CustomCategoryNames.key(it.name) == key }?.name
                when {
                    clash != null -> CustomCategorySave.NameUsed(clash)
                    existing != null -> {
                        categories.update(existing.copy(name = name, icon = iconKey))
                        CustomCategorySave.Saved(existing.id)
                    }
                    else -> CustomCategorySave.Saved(categories.insert(CustomCategory(name = name, icon = iconKey)))
                }
            }
        }
    }

    /**
     * Deletes the category [id] in one transaction: its expenses go to Other (their fallback), the "Do this every time"
     * rules that gave it end, and the category goes.
     *
     * @return how many expenses (added or waiting) moved to Other.
     */
    suspend fun delete(id: Long): Int = transactions.run {
        val moved = categories.expenseCount(id)
        categories.clearFromExpenses(id)
        rules.deleteForCustom(id)
        categories.delete(id)
        moved
    }
}

/** What [CustomCategoryRepository.save] did. */
sealed interface CustomCategorySave {
    /**
     * The category is stored.
     *
     * @param id its id.
     */
    data class Saved(val id: Long) : CustomCategorySave

    /** Nothing was stored: the name is blank ("Give the category a name."). */
    data object NameBlank : CustomCategorySave

    /**
     * Nothing was stored: another category has this name.
     *
     * @param existing that category's name as it is shown ("There is already a category called Food.").
     */
    data class NameUsed(val existing: String) : CustomCategorySave

    /** Nothing was stored: the category being changed was deleted meanwhile. */
    data object Gone : CustomCategorySave
}
