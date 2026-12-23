package com.expenses.app.ui.screens.lend

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.lend.LendRepository
import com.expenses.app.lend.LentPersonRow
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.screens.currency.keptInItsCurrency
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * The Lent screen (design/spec/screens/03-getting-paid-back 33, 35 to 37, 39, 40): what is still to come back, what was
 * lent in all and what came back, and everyone lent to under the chips Open, Repaid and All (spec b2, D10's order:
 * people who still owe first, most first; then those who paid everything back, latest repaid first). Nobody lent to at
 * all is [LentUiState.Empty] (C 58): a person stays only while they have a loan. The chosen chip is kept in
 * [savedState], so it survives a rotation and the app being stopped.
 *
 * @param loans everything lent.
 * @param clock for today, so the rows' days carry a year only when it is not this one.
 * @param groupColors the avatar colours of the person's groups: a friend from groups has their colour from there.
 * 1.0.0 part E3 (S13a; build/keep/v1.0.0/spec-E.md E 128 to E 132, b11): the section "Lent and borrowed" shows one side
 * at a time, Lent or Borrowed, each with its own totals and people (never netted). The toggle switches the side in
 * place; the side shown is kept in [savedState] too, so Back from a person's page returns to it. One chip choice serves
 * both sides.
 *
 * @param openCurrency 1.0.0: the open currency (`SettingsRepository.openCurrency`; rupees until part G): the loans and
 * totals are in it.
 * @param initialCurrency 1.0.0: the open currency's code as already known when the screen opens
 * ([com.expenses.app.ui.format.LocalOpenCurrency]), so the loading frame has its Tag from the first frame ([currency]).
 * @param initialSide 1.0.0 part E3: the side the section opens on ([com.expenses.app.ui.nav.Lent.side]).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LentViewModel(
    loans: LendRepository,
    private val clock: Clock,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    groupColors: Flow<AvatarColors> = flowOf(AvatarColors.None),
    openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
    initialCurrency: String = Expense.INR,
    initialSide: LoanDirection = LoanDirection.LENT,
) : ViewModel() {
    private val filter = savedState.getStateFlow(FILTER_KEY, LentFilter.Open.name)

    private val sideName = savedState.getStateFlow(SIDE_KEY, initialSide.name)

    /** 1.0.0 part E3: the side shown, for the toggle; it moves at once, before the side's people are read. */
    val side: StateFlow<LoanDirection> = sideName.map(::sideOf)
        .stateIn(viewModelScope, SharingStarted.Eagerly, sideOf(sideName.value))

    private val colors = combine(loans.observePeopleByFirstLent(), groupColors) { people, groups -> lendAvatarColors(people, groups) }

    /**
     * The screen's state; [LentUiState.Loading] until the first read. The totals are summed from the same list of people
     * the rows show (spec b2), so the card, the tiles and the rows never disagree for a moment.
     */
    val state: StateFlow<LentUiState> = combine(
        combine(openCurrency.distinctUntilChanged(), sideName, ::Pair).flatMapLatest { (open, name) ->
            val direction = sideOf(name)
            loans.observePeople(direction, open.code).map { Triple(open.code, direction, it) }
        },
        colors,
        filter,
    ) { (currency, direction, people), avatars, chosen ->
        if (people.isEmpty()) {
            LentUiState.Empty(direction, currency)
        } else {
            val shownFilter = LentFilter.entries.firstOrNull { it.name == chosen } ?: LentFilter.Open
            val rows = people.map { it.toRow(avatars[it.person.id] ?: AvatarColor.Green) }
            val owing = people.filter { it.open }
            LentUiState.Shown(
                stillOutMinor = people.sumOf { it.outMinor },
                openPeople = owing.size,
                onlyOpenName = owing.singleOrNull()?.shortName,
                lentInAllMinor = people.sumOf { it.lentMinor },
                gotBackMinor = people.sumOf { it.backMinor },
                filter = shownFilter,
                open = if (shownFilter == LentFilter.Repaid) emptyList() else rows.filter { it.outMinor > 0 },
                repaid = if (shownFilter == LentFilter.Open) emptyList() else rows.filter { it.outMinor == 0L },
                today = LocalDate.now(clock),
                currency = currency,
                side = direction,
            )
        }
    }.stateIn(viewModelScope, keptInItsCurrency(openCurrency, STOP_TIMEOUT_MILLIS) { state.value.readIn }, LentUiState.Loading)

    /**
     * The open currency (an ISO 4217 code), for the Tag under the title while the loans are read; what was read has its own
     * (build/keep/v1.0.0/plan-1.0.md 2.7); [initialCurrency] until the settings say, so the bar never grows once they do. It
     * is read for as long as this ViewModel lives, so it is the one open now when the screen comes back.
     */
    val currency: StateFlow<String> = openCurrency.map { it.code }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, initialCurrency)

    /** Handles the chips and the toggle; Back, the rows and Add are handled by the caller. */
    fun onEvent(event: LentEvent) {
        when (event) {
            is LentEvent.Filter -> savedState[FILTER_KEY] = event.filter.name
            is LentEvent.Side -> savedState[SIDE_KEY] = event.side.name
            LentEvent.Back, LentEvent.AddLoan, is LentEvent.OpenPerson -> Unit
        }
    }

    private fun sideOf(name: String): LoanDirection = LoanDirection.entries.firstOrNull { it.name == name } ?: LoanDirection.LENT

    private fun LentPersonRow.toRow(color: AvatarColor) = LentRow(
        personId = person.id,
        name = shortName,
        initial = initialOf(person.name),
        avatarColor = color,
        loanCount = loanCount,
        backMinor = backMinor,
        outMinor = outMinor,
        repaidOn = repaidOn,
    )

    private companion object {
        const val FILTER_KEY = "lentFilter"
        const val SIDE_KEY = "lentSide"
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
