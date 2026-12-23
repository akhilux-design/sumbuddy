package com.expenses.app.ui.screens.stats

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Account
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseWithAccount
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.groups.data.FamilyInfo
import com.expenses.app.groups.data.FamilyRange
import com.expenses.app.groups.data.GroupDetail
import com.expenses.app.groups.data.SplitLabel
import com.expenses.app.groups.data.StatsGroup
import com.expenses.app.ui.screens.currency.keptInItsCurrency
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Where Statistics reads from: the repositories' flows, given one by one so tests can hand in their own.
 *
 * @param personal every ADDED expense from one day to another listed in a currency (`ExpenseRepository.observeAddedBetween`).
 * @param firstPersonalDay the day of the first ADDED expense listed in a currency (`ExpenseRepository.observeFirstAddedDay`).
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
 * @param openCurrency 1.0.0: the open currency (`SettingsRepository.openCurrency`; rupees until part G): Me counts
 * debits in it only, and reads [personal] and [firstPersonalDay] for it. They take the currency rather than follow it by
 * themselves, so the rows and the currency they are counted in are always the same one.
 */
class StatsSources(
    val personal: (LocalDate, LocalDate, OpenCurrency) -> Flow<List<ExpenseWithAccount>>,
    val firstPersonalDay: (OpenCurrency) -> Flow<LocalDate?>,
    val accounts: Flow<List<Account>>,
    val splitLabels: Flow<Map<String, SplitLabel>>,
    val groups: Flow<List<StatsGroup>>,
    val family: Flow<FamilyInfo?>,
    val familyRange: (LocalDate, LocalDate) -> Flow<FamilyRange?>,
    val firstFamilyDay: Flow<LocalDate?>,
    val group: (String) -> Flow<GroupDetail?>,
    val trackingStart: Flow<Instant?>,
    val findGroupExpenseRow: suspend (String) -> Long?,
    val openCurrency: Flow<OpenCurrency> = flowOf(OpenCurrency.Rupees),
)

/** What Statistics asks the screen around it to do. */
sealed interface StatsEffect {
    /**
     * Open Expense detail.
     *
     * @param expenseId the person's own payment.
     */
    data class OpenExpense(val expenseId: Long) : StatsEffect

    /**
     * Open Android's share sheet with the CSV file (Export as CSV, Share).
     *
     * @param uri the file, readable by the app the person picks.
     */
    data class Share(val uri: String) : StatsEffect

    /**
     * Open Android's "Save to" screen for a new CSV file (Save to Downloads on Android 8 and 9); the answer comes back as
     * [StatsEvent.PlacePicked].
     *
     * @param name the file's name, as offered there.
     */
    data class PickPlace(val name: String) : StatsEffect

    /**
     * Open the saved file in an app that shows CSV files ("Saved to Downloads", Open).
     *
     * @param uri the file.
     */
    data class Open(val uri: String) : StatsEffect
}

/**
 * Holds Statistics (v0.3.3 group 08): whose expenses, which days and which view, and the figures for them. Whose, the
 * days and the view live in saved state, so they survive the process being recreated; they are not remembered after
 * the screen is left (it always opens on the scope and month it came from). A scope that goes away (the family left,
 * the group deleted) falls back to Me.
 *
 * Export as CSV (suggestion 8) writes the expenses shown ([StatsContent.rows]) for the scope and days shown: Share hands
 * the file to Android's share sheet, Save to Downloads saves it and shows "Saved to Downloads" or "Could not save" above
 * the button until the person scrolls, changes what is shown or leaves. One file is written at a time.
 *
 * @param savedState keeps whose, the days and the view.
 * @param openedScope the scope the screen was opened on.
 * @param openedMonth the month it was opened from (Month view), or null for This month.
 * @param sources where the figures come from.
 * @param clock the time zone that decides days.
 * @param today the current day, emitted again when it changes.
 * @param files where Export as CSV writes, and the words of its file.
 * @param compute where the figures and the CSV text are worked out.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StatsViewModel(
    private val savedState: SavedStateHandle,
    openedScope: StatsScope,
    openedMonth: YearMonth?,
    private val sources: StatsSources,
    private val clock: Clock,
    today: Flow<LocalDate>,
    private val files: StatsExportFiles,
    private val compute: CoroutineDispatcher = Dispatchers.Default,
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
    private val exportMessage = MutableStateFlow<StatsExportMessage?>(null)
    private var exportJob: Job? = null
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

    /** Me, Family when there is one, then each group and friend, as rupees offer them; null until read. */
    private val choices: Flow<List<ScopeChoice>?> = combine(sources.family, sources.groups) { family, groups ->
        buildList {
            add(ScopeChoice(StatsScope.Me))
            if (family != null) add(ScopeChoice(StatsScope.Family))
            groups.forEach { add(ScopeChoice(StatsScope.Group(it.id), it.name, it.avatar, it.direct)) }
        }
    }.distinctUntilChanged().map<List<ScopeChoice>, List<ScopeChoice>?> { it }.onStart { emit(null) }

    /**
     * The scope shown: the saved one while it is still a choice (or the choices are not read yet), else Me. 1.0.0 part G5
     * (spec-G.md b7, G 211): Me alone while another currency than rupees is open (Family and groups are rupees).
     */
    private val scope: Flow<ScopeIn> = combine(savedScope, choices, sources.openCurrency) { saved, all, currency ->
        when {
            !currency.isRupees -> ScopeIn(currency, StatsScope.Me, listOf(ScopeChoice(StatsScope.Me)))
            all == null || all.any { it.scope == saved } -> ScopeIn(currency, saved, all)
            else -> ScopeIn(currency, StatsScope.Me, all)
        }
    }.distinctUntilChanged()

    // While the figures of new days or another scope are read, the last ones stay on screen (one database read).
    private val content: Flow<ContentIn> = combine(scope.map { it.currency to it.scope }.distinctUntilChanged(), range, days) { (currency, s), r, d ->
        Reading(currency, s, r, d)
    }.flatMapLatest { (currency, s, r, d) ->
        combine(contentOf(s, r, d, currency), earliestOf(s, currency).onStart { emit(null) }) { c, e -> ContentIn(currency.code, c, e) }
    }.flowOn(compute)

    /**
     * What the screen shows; null until the scope and the days are read. While the figures of a currency just opened are
     * read, the last state stays whole: never the figures of one currency under the Tag of another; it goes when the
     * screen is away meanwhile ([keptInItsCurrency]).
     */
    val state: StateFlow<StatsUiState?> = combine(
        scope,
        range,
        view,
        combine(sheet, exportMessage, ::Pair),
        content,
    ) { (opened, shown, all), r, v, (open, message), (readIn, c, earliest) ->
        val currency = opened.code
        if (readIn != currency) return@combine null
        val group = (shown as? StatsScope.Group)?.let { g -> all?.firstOrNull { it.scope == g } }
        StatsUiState(
            scope = shown,
            scopeName = group?.name,
            choices = all ?: listOf(ScopeChoice(StatsScope.Me)),
            range = r,
            today = days.value,
            // 1.0.0 part G5 (G 211): People is not offered in another currency; the saved view comes back in rupees.
            view = v.takeIf { it in StatsView.shownIn(currency) } ?: StatsView.CATEGORY,
            content = c,
            sheet = open,
            earliest = earliest,
            exportMessage = message,
            currency = currency,
        )
    }.filterNotNull().stateIn(viewModelScope, keptInItsCurrency(sources.openCurrency, STOP_TIMEOUT_MILLIS) { state.value?.currency }, null)

    /** Handles the toggle, the chips, the sheets, Export as CSV and the rows that open Expense detail through a lookup. */
    fun onEvent(event: StatsEvent) {
        when (event) {
            StatsEvent.OpenScopes -> sheet.value = StatsSheet.Scope
            is StatsEvent.ScopeChosen -> {
                savedState[KEY_SCOPE] = event.scope.key
                savedState[KEY_GROUP] = event.scope.groupId
                sheet.value = null
                exportMessage.value = null
            }
            StatsEvent.CloseSheet -> sheet.value = null
            is StatsEvent.PresetChosen -> if (event.preset == StatsPreset.CUSTOM) {
                val today = days.value
                val shown = rangeOf(savedState[KEY_PRESET], savedState[KEY_FROM], savedState[KEY_TO], today)
                sheet.value = StatsSheet.Dates(from = minOf(shown.from, today), to = minOf(shown.to, today))
            } else {
                savedState[KEY_PRESET] = event.preset.name
                exportMessage.value = null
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
                    exportMessage.value = null
                }
            }
            is StatsEvent.ViewChosen -> {
                savedState[KEY_VIEW] = event.view.name
                exportMessage.value = null
            }
            is StatsEvent.RowTapped -> {
                exportMessage.value = null
                when (val target = event.target) {
                    is StatsTarget.Expense -> effects.trySend(StatsEffect.OpenExpense(target.expenseId))
                    is StatsTarget.GroupExpense -> viewModelScope.launch {
                        sources.findGroupExpenseRow(target.groupExpenseId)?.let { effects.send(StatsEffect.OpenExpense(it)) }
                    }
                }
            }
            // The screen around it opens the category's list.
            is StatsEvent.CategoryTapped -> exportMessage.value = null
            StatsEvent.OpenExport -> if (state.value?.content?.isEmpty == false) sheet.value = StatsSheet.Export
            StatsEvent.ShareExport -> {
                sheet.value = null
                share()
            }
            StatsEvent.SaveExport -> {
                sheet.value = null
                save()
            }
            is StatsEvent.PlacePicked -> event.uri?.let(::saveToPlace)
            StatsEvent.RetryExport -> when ((exportMessage.value as? StatsExportMessage.Failed)?.action) {
                StatsExportAction.SHARE -> share()
                StatsExportAction.SAVE -> save()
                null -> Unit
            }
            StatsEvent.OpenSaved -> (exportMessage.value as? StatsExportMessage.Saved)?.let { effects.trySend(StatsEffect.Open(it.uri)) }
            StatsEvent.ExportMessageGone -> exportMessage.value = null
            StatsEvent.Back -> Unit
        }
    }

    /** Share: the file for Android's share sheet. */
    private fun share() = write(StatsExportAction.SHARE) { name, bytes -> files.forSharing(name, bytes) }

    /** Save to Downloads: straight there, or through Android's "Save to" screen on older phones. */
    private fun save() {
        if (files.savesStraightToDownloads) {
            write(StatsExportAction.SAVE) { name, bytes -> files.saveToDownloads(name, bytes) }
        } else {
            val shown = exportable() ?: return
            exportMessage.value = null
            effects.trySend(StatsEffect.PickPlace(exportName(shown)))
        }
    }

    /**
     * Writes into the document [uri] the person made in Android's "Save to" screen (Android 8 and 9). That screen makes
     * the document, empty, before it answers, so it is never just left there: when the app was closed meanwhile and
     * opened again, the answer comes before Statistics is read again (whose, the days and the view are in saved state,
     * so the same expenses come back), and the file is written once they are. A file being written already is waited
     * for. When the expenses read hold nothing, or none are read within [PLACE_WAIT_MILLIS], the document is removed
     * and the bar says "Could not save" with Try again; when the screen is left first, it is removed with no bar.
     */
    private fun saveToPlace(uri: String) {
        val earlier = exportJob
        exportMessage.value = null
        exportJob = viewModelScope.launch {
            val shown = try {
                earlier?.join()
                exportable() ?: withTimeoutOrNull(PLACE_WAIT_MILLIS) { state.first { it?.content != null } }?.takeIf { it.content?.isEmpty == false }
            } catch (e: CancellationException) {
                withContext(NonCancellable) { files.discard(uri) }
                throw e
            }
            if (shown == null) {
                files.discard(uri)
                exportMessage.value = StatsExportMessage.Failed(StatsExportAction.SAVE, storageFull = false)
            } else {
                writeFile(StatsExportAction.SAVE, shown) { _, bytes -> files.saveTo(uri, bytes) }
            }
        }
    }

    /** What is on screen, when it holds expenses to export. */
    private fun exportable(): StatsUiState? = state.value?.takeIf { it.content?.isEmpty == false }

    /**
     * Writes the CSV file of what is on screen with [to] (its name and bytes), unless a file is being written already,
     * then shows how it went: Share opens the share sheet, Save the bar "Saved to Downloads"; a failure "Could not save".
     */
    private fun write(action: StatsExportAction, to: suspend (String, ByteArray) -> StatsExportResult) {
        if (exportJob?.isActive == true) return
        val shown = exportable() ?: return
        exportMessage.value = null
        exportJob = viewModelScope.launch { writeFile(action, shown, to) }
    }

    /** The file's name: with the currency's code outside rupees, `sumbuddy-USD-2026-11.csv` (1.0.0 part G, b12). */
    private fun exportName(shown: StatsUiState): String =
        StatsCsv.fileName(files.filePrefix, shown.range, shown.today, shown.content?.currency ?: Expense.INR)

    /** Writes the CSV file of [shown]'s expenses with [to] (its name and bytes) and shows how it went, as [write] says. */
    private suspend fun writeFile(action: StatsExportAction, shown: StatsUiState, to: suspend (String, ByteArray) -> StatsExportResult) {
        val rows = shown.content?.rows.orEmpty()
        val name = exportName(shown)
        val bytes = withContext(compute) { StatsCsv.bytes(rows, files.words()) }
        exportMessage.value = when (val result = to(name, bytes)) {
            is StatsExportResult.Written -> if (action == StatsExportAction.SHARE) {
                effects.send(StatsEffect.Share(result.uri))
                null
            } else {
                StatsExportMessage.Saved(result.name, result.uri, inDownloads = files.savesStraightToDownloads, canOpen = result.canOpen)
            }
            is StatsExportResult.Failed -> StatsExportMessage.Failed(action, result.storageFull)
        }
    }

    /** The figures of [scope] over [range], Me's in [currency]; null while a family or group is not on this phone. */
    private fun contentOf(scope: StatsScope, range: StatsRange, today: LocalDate, currency: OpenCurrency): Flow<StatsContent?> = when (scope) {
        StatsScope.Me -> combine(
            sources.personal(range.from, range.to, currency),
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
                currency = currency.code,
            )
        }
        StatsScope.Family -> sources.familyRange(range.from, range.to).map { data -> data?.let { StatsBuilder.family(it, range, today) } }
        is StatsScope.Group -> sources.group(scope.groupId).map { detail -> detail?.let { StatsBuilder.group(it, range, today) } }
    }

    /** The first day Choose dates offers for [scope] (Me's in [currency]): its first expense, or the tracking start if earlier. */
    private fun earliestOf(scope: StatsScope, currency: OpenCurrency): Flow<LocalDate?> = when (scope) {
        StatsScope.Me -> combine(sources.firstPersonalDay(currency), sources.trackingStart) { first, start ->
            listOfNotNull(first, start?.atZone(clock.zone)?.toLocalDate()).minOrNull()
        }
        StatsScope.Family -> sources.firstFamilyDay
        is StatsScope.Group -> sources.group(scope.groupId).map { detail -> detail?.expenses?.minOfOrNull { it.expense.occurredOn } }
    }.distinctUntilChanged()

    /** The open currency, the scope shown in it, and what the scope sheet offers (null until read). */
    private data class ScopeIn(val currency: OpenCurrency, val scope: StatsScope, val choices: List<ScopeChoice>?)

    /** What [content] reads: whose expenses, in which currency, over which days, as of [today]. */
    private data class Reading(val currency: OpenCurrency, val scope: StatsScope, val range: StatsRange, val today: LocalDate)

    /** The figures read with [currency] open, and the first day Choose dates offers. */
    private data class ContentIn(val currency: String, val content: StatsContent?, val earliest: LocalDate?)

    private companion object {
        const val KEY_SCOPE = "stats_scope"
        const val KEY_GROUP = "stats_group"
        const val KEY_PRESET = "stats_preset"
        const val KEY_FROM = "stats_from"
        const val KEY_TO = "stats_to"
        const val KEY_VIEW = "stats_view"
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** How long a place picked in "Save to" waits for Statistics to be read again before its document is removed. */
        const val PLACE_WAIT_MILLIS = 10_000L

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
