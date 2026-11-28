package com.expenses.app.preview.screens

import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.screens.category.CategoriesScreen
import com.expenses.app.ui.screens.category.CategoryFormScreen
import com.expenses.app.ui.screens.category.CategorySamples

/**
 * The category screens of v0.3.3 group 05: "category-new" (22), "category-new-chosen" (23), "category-new-blank"
 * (24), "category-new-used" (25), "categories" (27), "categories-none" (28), "category-edit" (29),
 * "category-edit-delete" (30), and suggestion 10's "category-new-more-icons" (94) and "categories-new-icons" (95).
 * Choose category (20, 21, 101) is with the payment previews, You (More) (26) is "screen-you" scrolled to its end, and
 * Month view with Pets (31) is "screen-month-card-bill".
 */
val categoryScreenPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "category-new", fullScreen = true) {
        CategoryFormScreen(state = CategorySamples.newCategory, onEvent = {})
    },
    PreviewEntry(name = "category-new-chosen", fullScreen = true) {
        CategoryFormScreen(state = CategorySamples.newCategoryChosen, onEvent = {})
    },
    PreviewEntry(name = "category-new-blank", fullScreen = true) {
        CategoryFormScreen(state = CategorySamples.newCategoryBlank, onEvent = {})
    },
    PreviewEntry(name = "category-new-used", fullScreen = true) {
        CategoryFormScreen(state = CategorySamples.newCategoryUsed, onEvent = {})
    },
    PreviewEntry(name = "category-edit", fullScreen = true) {
        CategoryFormScreen(state = CategorySamples.editCategory, onEvent = {})
    },
    PreviewEntry(name = "category-edit-delete", fullScreen = true) {
        CategoryFormScreen(state = CategorySamples.editCategoryDelete, onEvent = {})
    },
    PreviewEntry(name = "categories", fullScreen = true) {
        CategoriesScreen(state = CategorySamples.categories, onEvent = {})
    },
    PreviewEntry(name = "categories-none", fullScreen = true) {
        CategoriesScreen(state = CategorySamples.categoriesNone, onEvent = {})
    },
    PreviewEntry(name = "category-new-more-icons", fullScreen = true) {
        CategoryFormScreen(state = CategorySamples.newCategoryMoreIcons, onEvent = {})
    },
    PreviewEntry(name = "categories-new-icons", fullScreen = true) {
        CategoriesScreen(state = CategorySamples.categoriesNewIcons, onEvent = {})
    },
)
