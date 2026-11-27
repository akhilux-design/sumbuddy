package com.expenses.app.ui.screens.category

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.category.CustomCategoryIcons
import com.expenses.app.data.category.CustomCategoryNames
import com.expenses.app.data.repository.CustomCategoryRepository
import com.expenses.app.data.repository.CustomCategorySave
import com.expenses.app.ui.state.keepForm
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What New category and Edit category show (v0.3.3 22 to 25, 29, 30).
 *
 * @param editing true on Edit category (title "Edit category", a "Delete category" button); false on New category.
 * @param name the Name field as typed.
 * @param icon the chosen icon's key in [CustomCategoryIcons]; New category starts with the first one.
 * @param error what is wrong with the name after Save, or null; cleared when the name is typed again.
 * @param refusedSaves how many times Save was refused in this form; each one shakes the Name field.
 * @param deleting the "Delete Pets?" dialog while it is open, or null.
 * @param result what ended the form, or null while it is open; the caller then leaves.
 */
@Immutable
data class CategoryFormUiState(
    val editing: Boolean,
    val name: String,
    val icon: String,
    val error: CategoryNameError? = null,
    val refusedSaves: Int = 0,
    val deleting: CategoryDeleteQuestion? = null,
    val result: CategoryFormResult? = null,
)

/** What is wrong with a category's name (v0.3.3 24 and 25). */
@Immutable
sealed interface CategoryNameError {
    /** Nothing was typed: "Give the category a name." */
    data object Blank : CategoryNameError

    /**
     * Another category has the name: "There is already a category called Food."
     *
     * @param existing that category's name as it is shown.
     */
    data class Used(val existing: String) : CategoryNameError
}

/**
 * The question before a category of your own is deleted (v0.3.3 30): "Delete Pets?" / "12 expenses move to Other.".
 *
 * @param name the category's name as stored.
 * @param expenseCount how many expenses (added or waiting) move to Other.
 */
@Immutable
data class CategoryDeleteQuestion(val name: String, val expenseCount: Int)

/** How New category or Edit category ended. */
@Immutable
sealed interface CategoryFormResult {
    /**
     * The category was saved.
     *
     * @param id its id: New category opened from Choose category picks it for the payment.
     */
    data class Saved(val id: Long) : CategoryFormResult

    /** The category was deleted; its expenses are in Other now. */
    data object Deleted : CategoryFormResult

    /** The category being edited no longer exists (deleted elsewhere). */
    data object Gone : CategoryFormResult
}

/** Everything the person can do on New category and Edit category. */
sealed interface CategoryFormEvent {
    /** The Name field changed to [text]. */
    data class NameChanged(val text: String) : CategoryFormEvent

    /** The icon [key] was tapped in the grid. */
    data class IconChosen(val key: String) : CategoryFormEvent

    /** "Save category". */
    data object Save : CategoryFormEvent

    /** "Delete category" (Edit only): asks first. */
    data object Delete : CategoryFormEvent

    /** "Delete category" in the dialog. */
    data object ConfirmDelete : CategoryFormEvent

    /** "Keep it", Back or a tap outside the dialog. */
    data object DismissDelete : CategoryFormEvent

    /** The back button. Handled by the caller. */
    data object Back : CategoryFormEvent
}

/**
 * New category ([categoryId] null) or Edit category for the person's own category [categoryId]. The name and icon
 * are kept in [savedState] while Android stops the app in the background. Save checks the name in the repository
 * (blank, or used by a built-in or another own category) and stays enabled, as on Account. Delete asks first, with
 * the number of expenses that move to Other.
 *
 * @param categoryId the category edited, or null for a new one.
 * @param categories where categories are read and written.
 * @param savedState keeps the typed name and the chosen icon.
 */
class CategoryFormViewModel(
    private val categoryId: Long?,
    private val categories: CustomCategoryRepository,
    savedState: SavedStateHandle,
) : ViewModel() {
    /** The form as the person changed it; [loaded] is false until an edited category was read. */
    private data class Form(
        val name: String = "",
        val icon: String = CustomCategoryIcons.defaultKey,
        val loaded: Boolean = false,
        val error: CategoryNameError? = null,
        val refusedSaves: Int = 0,
        val deleting: CategoryDeleteQuestion? = null,
        val result: CategoryFormResult? = null,
        val busy: Boolean = false,
    )

    private val form = MutableStateFlow(
        Form(
            name = savedState[NAME_KEY] ?: "",
            icon = savedState[ICON_KEY] ?: CustomCategoryIcons.defaultKey,
            loaded = categoryId == null || savedState.get<Boolean>(LOADED_KEY) == true,
        ),
    )

    init {
        savedState.keepForm(viewModelScope, form) {
            set(NAME_KEY, it.name)
            set(ICON_KEY, it.icon)
            set(LOADED_KEY, it.loaded)
        }
        if (categoryId != null && !form.value.loaded) {
            viewModelScope.launch {
                val stored = categories.get(categoryId)
                form.update { current ->
                    when {
                        current.loaded -> current
                        stored == null -> current.copy(result = CategoryFormResult.Gone)
                        else -> current.copy(name = stored.name, icon = stored.icon, loaded = true)
                    }
                }
            }
        }
    }

    /** The edited category as stored now; null for New category, and once it is deleted elsewhere. */
    private val stored: Flow<CustomCategory?> = categoryId?.let(categories::observe) ?: flowOf(null)

    /** The screen's state. */
    val state: StateFlow<CategoryFormUiState> = combine(form, stored) { form, stored ->
        CategoryFormUiState(
            editing = categoryId != null,
            name = form.name,
            icon = form.icon,
            error = form.error,
            refusedSaves = form.refusedSaves,
            deleting = form.deleting,
            // An edited category deleted elsewhere closes the form (not this form's own delete, which says Deleted).
            result = form.result
                ?: if (categoryId != null && form.loaded && stored == null && !form.busy) CategoryFormResult.Gone else null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), initialState())

    private fun initialState() = form.value.let {
        CategoryFormUiState(editing = categoryId != null, name = it.name, icon = it.icon)
    }

    /** Handles what the person did. Back is handled by the caller and ignored here. */
    fun onEvent(event: CategoryFormEvent) {
        when (event) {
            is CategoryFormEvent.NameChanged ->
                form.update { it.copy(name = event.text.take(CustomCategoryNames.MAX_LENGTH), error = null) }
            is CategoryFormEvent.IconChosen -> if (CustomCategoryIcons.isKnown(event.key)) form.update { it.copy(icon = event.key) }
            CategoryFormEvent.Save -> save()
            CategoryFormEvent.Delete -> askDelete()
            CategoryFormEvent.ConfirmDelete -> delete()
            CategoryFormEvent.DismissDelete -> form.update { it.copy(deleting = null) }
            CategoryFormEvent.Back -> Unit
        }
    }

    private fun save() {
        val current = form.value
        if (current.busy || current.result != null || !current.loaded) return
        form.update { it.copy(busy = true) }
        viewModelScope.launch {
            val outcome = categories.save(categoryId, current.name, current.icon)
            form.update {
                val refused = it.copy(busy = false, refusedSaves = it.refusedSaves + 1)
                when (outcome) {
                    is CustomCategorySave.Saved -> it.copy(busy = false, result = CategoryFormResult.Saved(outcome.id))
                    CustomCategorySave.NameBlank -> refused.copy(error = CategoryNameError.Blank)
                    is CustomCategorySave.NameUsed -> refused.copy(error = CategoryNameError.Used(outcome.existing))
                    CustomCategorySave.Gone -> it.copy(busy = false, result = CategoryFormResult.Gone)
                }
            }
        }
    }

    private fun askDelete() {
        val id = categoryId ?: return
        if (form.value.busy || form.value.result != null) return
        viewModelScope.launch {
            val stored = categories.get(id)
            if (stored == null) {
                form.update { it.copy(result = CategoryFormResult.Gone) }
                return@launch
            }
            val count = categories.expenseCount(id)
            form.update { it.copy(deleting = CategoryDeleteQuestion(stored.name, count)) }
        }
    }

    private fun delete() {
        val id = categoryId ?: return
        if (form.value.busy || form.value.deleting == null) return
        form.update { it.copy(busy = true, deleting = null) }
        viewModelScope.launch {
            categories.delete(id)
            form.update { it.copy(busy = false, result = CategoryFormResult.Deleted) }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
        const val NAME_KEY = "category_name"
        const val ICON_KEY = "category_icon"
        const val LOADED_KEY = "category_loaded"
    }
}
