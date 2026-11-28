package com.expenses.app.ui.screens.category

import com.expenses.app.data.category.CustomCategory

/** Pets, a category of the person's own with the heart (v0.3.3 21, 27, 29, 31). */
val SamplePets: CustomCategory = CustomCategory(id = 1, name = "Pets", icon = "heart")

/** Gym, a category of the person's own with the target (v0.3.3 21, 27). */
val SampleGym: CustomCategory = CustomCategory(id = 2, name = "Gym", icon = "target")

/** The person's own categories the designs draw. */
val SampleOwnCategories: List<CustomCategory> = listOf(SamplePets, SampleGym)

/** Pets with the paw, one of the four icons of suggestion 10 (v0.3.3 94, 95). */
val SamplePetsWithPaw: CustomCategory = SamplePets.copy(icon = "pet")

/** School fees, a category of the person's own with the graduation cap (v0.3.3 95). */
val SampleSchoolFees: CustomCategory = CustomCategory(id = 3, name = "School fees", icon = "school")

/** Sample states of the category screens (v0.3.3 group 05), for previews and screen tests. */
object CategorySamples {
    /** 22 "New category": nothing typed, the first icon (sparkle) chosen. */
    val newCategory: CategoryFormUiState = CategoryFormUiState(editing = false, name = "", icon = "sparkle")

    /** 23 "New category (name and icon chosen)": Pets with the heart. */
    val newCategoryChosen: CategoryFormUiState = CategoryFormUiState(editing = false, name = "Pets", icon = "heart")

    /** 24 "New category (name blank)": Save with no name. */
    val newCategoryBlank: CategoryFormUiState =
        CategoryFormUiState(editing = false, name = "", icon = "heart", error = CategoryNameError.Blank)

    /** 25 "New category (name already used)": Food, a built-in name. */
    val newCategoryUsed: CategoryFormUiState =
        CategoryFormUiState(editing = false, name = "Food", icon = "food", error = CategoryNameError.Used("Food"))

    /** 29 "Edit category": Pets. */
    val editCategory: CategoryFormUiState = CategoryFormUiState(editing = true, name = "Pets", icon = "heart")

    /** 30 "Edit category (delete?)": "Delete Pets?", 12 expenses move to Other. */
    val editCategoryDelete: CategoryFormUiState =
        editCategory.copy(deleting = CategoryDeleteQuestion(name = "Pets", expenseCount = 12))

    /** 27 "Categories": Pets (12 expenses) and Gym (4), then the built-in ones. */
    val categories: CategoriesUiState =
        CategoriesUiState(own = listOf(OwnCategoryRow(SamplePets, 12), OwnCategoryRow(SampleGym, 4)))

    /** 28 "Categories (none of your own)". */
    val categoriesNone: CategoriesUiState = CategoriesUiState(own = emptyList())

    /** 94 "New category (more icons)": Pets with the paw, the first of the four icons that end the grid. */
    val newCategoryMoreIcons: CategoryFormUiState = CategoryFormUiState(editing = false, name = "Pets", icon = "pet")

    /** 95 "Categories (your own, new icons)": Pets with the paw (12 expenses) and School fees with the cap (3). */
    val categoriesNewIcons: CategoriesUiState = CategoriesUiState(
        own = listOf(OwnCategoryRow(SamplePetsWithPaw, 12), OwnCategoryRow(SampleSchoolFees, 3)),
    )
}
