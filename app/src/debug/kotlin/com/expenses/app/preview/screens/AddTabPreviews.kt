package com.expenses.app.preview.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.expenses.app.data.category.Category
import com.expenses.app.preview.PreviewEntry
import com.expenses.app.ui.components.MainTab
import com.expenses.app.ui.screens.payment.AddExpenseScreen
import com.expenses.app.ui.screens.payment.AddExpenseUiState
import com.expenses.app.ui.shell.MainScaffold
import java.time.LocalDate

/**
 * 1.0.0 part J (S26; build/keep/v1.0.0/spec-J.md section 3; design/spec/v1.0.0 J 300 to J 304): the Add tab, one entry per
 * drawn state, named after the design's number. J 303 (Activity at 130% text, the bar with icons alone) is in
 * [incomeMonthActivityPreviews], with the content it draws, and J 304 in [photoScreenPreviews], with the other photo forms;
 * the other states of the form in the tab are the entries of parts B, F, G and I, drawn with [AddTabForm]. The keyboard of
 * the frames drawn with it up is the phone's own, so previews show them without it.
 */
val addTabPreviews: List<PreviewEntry> = listOf(
    PreviewEntry(name = "add-j300-add-on-expense", fullScreen = true) { AddTabForm(Fresh) },
    PreviewEntry(name = "add-j301-add-on-income", fullScreen = true) { AddTabForm(Fresh.copy(income = true)) },
    PreviewEntry(name = "add-j302-add-a-kept-draft", fullScreen = true) {
        AddTabForm(Fresh.copy(amountText = "450", whatFor = "Lunch", category = Category.FOOD))
    },
)

/** The form as the tab opens with it: Monday 16 Nov 2026, on a phone with a camera. */
private val Fresh: AddExpenseUiState = AddExpenseUiState.empty(LocalDate.of(2026, 11, 16)).copy(canTakePhoto = true)

/** Where a frame drawn scrolled to the form's end is scrolled to. */
internal val FormEnd: Dp = Dp.Infinity

/**
 * Add expense in [state] as the Add tab shows it: the title alone at the top, the bottom navigation under the button.
 *
 * @param thumbnail the photo's thumbnail, or null.
 * @param scrolled how far the frame's form is scrolled ([FormEnd]: to its end).
 */
@Composable
internal fun AddTabForm(state: AddExpenseUiState, thumbnail: ImageBitmap? = null, scrolled: Dp = 0.dp) {
    val density = LocalDensity.current
    val scroll = remember { ScrollState(if (scrolled == FormEnd) Int.MAX_VALUE else with(density) { scrolled.roundToPx() }) }
    MainScaffold(active = MainTab.Add, onSelect = {}) { padding ->
        AddExpenseScreen(
            state = state,
            onEvent = {},
            focusAmount = false,
            thumbnail = thumbnail,
            tab = padding,
            scrollState = scroll,
        )
    }
}
