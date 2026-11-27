package com.expenses.app.ui.screens.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.groups.data.FamilyInfo
import com.expenses.app.groups.data.FamilyRange
import com.expenses.app.groups.data.GroupDetail
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.groups.data.StatsGroup
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Where Statistics reads from: the repositories' flows, given one by one so tests can hand in their own.
 *
 * @param personal every ADDED expense from one day to another (`ExpenseRepository.observeAddedBetween`).
 * @param firstPersonalDay the day of the first ADDED expense (`ExpenseRepository.observeFirstAddedDay`).
 * @param accounts every account.
 * @param splitLabels what each split payment is part of (`GroupsRepository.observeSplitLabels`).
 * @param groups every group and friend (`GroupsRepository.observeStatsGroups`).
 * @param family the family, or null (`FamilyRepository.observeFamily`).
 * @param familyRange the family's expenses from one day to another (`FamilyRepository.observeRange`).
 * @param firstFamilyDay the day of the family's first expense (`FamilyRepository.observeFirstDay`).
 * @param group one group's page data, or null once it is gone (`GroupsRepository.observeGroup`).
 * @param trackingStart when the app started reading bank SMS, or null.
 * @param findGroupExpenseRow the person's own row of a group expense, for a Biggest row of a group
 * (`ExpenseRepository.findByGroupExpense`).
 */
class StatsSources(
    val personal: (LocalDate, LocalDate) -> Flow<List<ExpenseWithAccount>>,
    val firstPersonalDay: Flow<LocalDate?>,
    val accounts: Flow<List<Account>>,
    val splitLabels: Flow<Map<String, SplitLabel>>,
    val groups: Flow<List<StatsGroup>>,
    val family: Flow<FamilyInfo?>,
    val familyRange: (LocalDate, LocalDate) -> Flow<FamilyRange?>,
    val firstFamilyDay: Flow<LocalDate?>,
    val group: (String) -> Flow<GroupDetail?>,
    val trackingStart: Flow<Instant?>,
    val findGroupExpenseRow: suspend (String) -> Long?,
)

/** What Statistics asks the screen around it to do. */
sealed interface StatsEffect {
    /**
     * Open Expense detail.
     *
     * @param expenseId the person's own payment.
     */
    data class OpenExpense(val expenseId: Long) : StatsEffect
}

/**
 * Holds Statistics (v0.3.3 group 08): whose expenses, which days and which view, and the figures for them. Whose, the
 * days and the view live in saved state, so they survive the process being recreated; they are not remembered after
 * the screen is left (it always opens on the scope and month it came from). A scope that goes away (the family left,
 * the group deleted) falls back to Me.
 *
 * @param savedState keeps whose, the days and the view.
 * @param openedScope the scope the screen was opened on.
 * @param openedMonth the month it was opened from (Month view), or null for This month.
 * @param sources where the figures come from.
 * @param clock the time zone that decides days.
 * @param today the current day, emitted again when it changes.
 * @param compute where the figures are worked out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val savedState: SavedStateHandle,
    openedScope: StatsScope,
    openedMonth: YearMonth?,
    private val sources: StatsSources,
    private val clock: Clock,
    today: Flow<LocalDate>,
    compute: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    init {
        if (!savedState.contains(KEY_SCOPE)) {
            val range = StatsRange.forMonth(openedMonth, LocalDate.now(clock))
            savedState[KEY_SCOPE] = openedScope.key
            savedState[KEY_GROUP] = openedScope.groupId
            savedState[KEY_PRESET] = range.preset.name
            savedState[KEY_FROM] = range.from.toString()
            savedState[KEY_TO] = range.to.toString()
            savedState[KEY_VIEW] = StatsView.CATEGORY.name
        }
    }

    private val sheet = MutableStateFlow<StatsSheet?>(null)
    private val effects = Channel<StatsEffect>(Channel.BUFFERED)

    /** One-off requests for the screen around it. */
    val effect: Flow<StatsEffect> = effects.receiveAsFlow()

    private val days: StateFlow<LocalDate> = today.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LocalDate.now(clock))

    private val savedScope: Flow<StatsScope> = combine(
        savedState.getStateFlow<String?>(KEY_SCOPE, null),
        savedState.getStateFlow<String?>(KEY_GROUP, null),
    ) { key, group -> StatsScope.of(key, group) }

    private val range: Flow<StatsRange> = combine(
        savedState.getStateFlow<String?>(KEY_PRESET, null),
        savedState.getStateFlow<String?>(KEY_FROM, null),
        savedState.getStateFlow<String?>(KEY_TO, null),
        days,
    ) { preset, from, to, today -> rangeOf(preset, from, to, today) }.distinctUntilChanged()

    private val view: Flow<StatsView> = savedState.getStateFlow(KEY_VIEW, StatsView.CATEGORY.name)
        .map { name -> StatsView.entries.firstOrNull { it.name == name } ?: StatsView.CATEGORY }

    /** Me, Family when there is one, then each group and friend; null until read. */
    private val choices: Flow<List<ScopeChoice>?> = combine(sources.family, sources.groups) { family, groups ->
        buildList {
            add(ScopeChoice(StatsScope.Me))
            if (family != null) add(ScopeChoice(StatsScope.Family))
            groups.forEach { add(ScopeChoice(StatsScope.Group(it.id), it.name, it.avatar, it.direct)) }
        }
    }.distinctUntilChanged().map<List<ScopeChoice>, List<ScopeChoice>?> { it }.onStart { emit(null) }

    /** The scope shown: the saved one while it is still a choice (or the choices are not read yet), else Me. */
    private val scope: Flow<Pair<StatsScope, List<ScopeChoice>?>> = combine(savedScope, choices) { saved, all ->
        val shown = if (all == null || all.any { it.scope == saved }) saved else StatsScope.Me
        shown to all
    }.distinctUntilChanged()

    // While the figures of new days or another scope are read, the last ones stay on screen (one database read).
    private val content: Flow<Pair<StatsContent?, LocalDate?>> = combine(scope.map { it.first }.distinctUntilChanged(), range, days) { s, r, d ->
        Triple(s, r, d)
    }.flatMapLatest { (s, r, d) ->
        combine(contentOf(s, r, d), earliestOf(s).onStart { emit(null) }) { c, e -> c to e }
    }.flowOn(compute)

    /** What the screen shows; null until the scope and the days are read. */
    val state: StateFlow<StatsUiState?> = combine(scope, range, view, sheet, content) { (shown, all), r, v, open, (c, earliest) ->
        val group = (shown as? StatsScope.Group)?.let { g -> all?.firstOrNull { it.scope == g } }
        StatsUiState(
            scope = shown,
            scopeName = group?.name,
            choices = all ?: listOf(ScopeChoice(StatsScope.Me)),
            range = r,
            today = days.value,
            view = v,
            content = c,
            sheet = open,
            earliest = earliest,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    /** Handles the toggle, the chips, the sheets and the rows that open Expense detail through a lookup. */
    fun onEvent(event: StatsEvent) {
        when (event) {
            StatsEvent.OpenScopes -> sheet.value = StatsSheet.Scope
            is StatsEvent.ScopeChosen -> {
                savedState[KEY_SCOPE] = event.scope.key
                savedState[KEY_GROUP] = event.scope.groupId
                sheet.value = null
            }
            StatsEvent.CloseSheet -> sheet.value = null
            is StatsEvent.PresetChosen -> if (event.preset == StatsPreset.CUSTOM) {
                val today = days.value
                val shown = rangeOf(savedState[KEY_PRESET], savedState[KEY_FROM], savedState[KEY_TO], today)
                sheet.value = StatsSheet.Dates(from = minOf(shown.from, today), to = minOf(shown.to, today))
            } else {
                savedState[KEY_PRESET] = event.preset.name
            }
            is StatsEvent.FromPicked -> (sheet.value as? StatsSheet.Dates)?.let { sheet.value = it.copy(from = event.date, wrongOrder = false) }
            is StatsEvent.ToPicked -> (sheet.value as? StatsSheet.Dates)?.let { sheet.value = it.copy(to = event.date, wrongOrder = false) }
            StatsEvent.ShowDates -> (sheet.value as? StatsSheet.Dates)?.let { dates ->
                if (dates.to < dates.from) {
                    sheet.value = dates.copy(wrongOrder = true)
                } else {
                    savedState[KEY_PRESET] = StatsPreset.CUSTOM.name
                    savedState[KEY_FROM] = dates.from.toString()
                    savedState[KEY_TO] = dates.to.toString()
                    sheet.value = null
                }
            }
            is StatsEvent.ViewChosen -> savedState[KEY_VIEW] = event.view.name
            is StatsEvent.RowTapped -> when (val target = event.target) {
                is StatsTarget.Expense -> effects.trySend(StatsEffect.OpenExpense(target.expenseId))
                is StatsTarget.GroupExpense -> viewModelScope.launch {
                    sources.findGroupExpenseRow(target.groupExpenseId)?.let { effects.send(StatsEffect.OpenExpense(it)) }
                }
            }
            StatsEvent.Back, is StatsEvent.CategoryTapped -> Unit
        }
    }

    /** The figures of [scope] over [range]; null while a family or group is not on this phone. */
    private fun contentOf(scope: StatsScope, range: StatsRange, today: LocalDate): Flow<StatsContent?> = when (scope) {
        StatsScope.Me -> combine(
            sources.personal(range.from, range.to),
            sources.accounts,
            sources.splitLabels,
            sources.groups,
            combine(sources.family, sources.trackingStart) { family, start -> (family != null) to start },
        ) { rows, accounts, labels, groups, (hasFamily, start) ->
            StatsBuilder.personal(
                rows = rows,
                accounts = accounts,
                labels = labels,
                groups = groups,
                hasFamily = hasFamily,
                range = range,
                today = today,
                trackingStart = start?.atZone(clock.zone)?.toLocalDate(),
                zone = clock.zone,
            )
        }
        StatsScope.Family -> sources.familyRange(range.from, range.to).map { data -> data?.let { StatsBuilder.family(it, range, today) } }
        is StatsScope.Group -> sources.group(scope.groupId).map { detail -> detail?.let { StatsBuilder.group(it, range, today) } }
    }

    /** The first day Choose dates offers for [scope]: its first expense, or the tracking start if earlier. */
    private fun earliestOf(scope: StatsScope): Flow<LocalDate?> = when (scope) {
        StatsScope.Me -> combine(sources.firstPersonalDay, sources.trackingStart) { first, start ->
            listOfNotNull(first, start?.atZone(clock.zone)?.toLocalDate()).minOrNull()
        }
        StatsScope.Family -> sources.firstFamilyDay
        is StatsScope.Group -> sources.group(scope.groupId).map { detail -> detail?.expenses?.minOfOrNull { it.expense.occurredOn } }
    }.distinctUntilChanged()

    private companion object {
        const val KEY_SCOPE = "stats_scope"
        const val KEY_GROUP = "stats_group"
        const val KEY_PRESET = "stats_preset"
        const val KEY_FROM = "stats_from"
        const val KEY_TO = "stats_to"
        const val KEY_VIEW = "stats_view"
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** The range kept in saved state: a preset follows [today]; Custom keeps its own days. */
        fun rangeOf(preset: String?, from: String?, to: String?, today: LocalDate): StatsRange {
            val chosen = StatsPreset.entries.firstOrNull { it.name == preset } ?: StatsPreset.THIS_MONTH
            if (chosen != StatsPreset.CUSTOM) return StatsRange.of(chosen, today)
            val first = from?.let(LocalDate::parse)
            val last = to?.let(LocalDate::parse)
            return if (first != null && last != null && first <= last) {
                StatsRange(StatsPreset.CUSTOM, first, last)
            } else {
                StatsRange.of(StatsPreset.THIS_MONTH, today)
            }
        }
    }
}
