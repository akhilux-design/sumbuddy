package com.expenses.app.ui.screens.you

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.cardbill.CardBillReminders
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.ReadSmsRepository
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.data.settings.TrackingMode
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.groups.data.FamilyInfo
import com.expenses.app.groups.data.FamilyState
import com.expenses.app.lend.LendSummary
import com.expenses.app.quickadd.QuickAdd
import com.expenses.app.quickadd.TileAnswer
import com.expenses.app.ui.components.SelfAvatarColor
import com.expenses.app.ui.screens.currency.keptInItsCurrency
import com.expenses.app.ui.screens.paynotif.PayNotifStatus
import com.expenses.app.update.UpdateOverview
import java.time.Clock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Holds the You tab: the person's name and whether they are signed in, whether SMS tracking and reminders are on, how
 * many accounts are tracked, the tracking start date and how many bank messages were used. Nothing is ever sent off
 * the phone, so that count is always 0.
 *
 * @param settings the person's settings.
 * @param accounts the accounts and cards found in SMS.
 * @param readSms the counts of messages read.
 * @param clock gives the time zone that turns the tracking start into a day.
 * @param auth who is signed in (`AuthRepository.state`).
 * @param family the family on this phone (`FamilyRepository.observeFamily()`), for the FAMILY row.
 * @param customCategories the person's own categories (`CustomCategoryRepository.observeAll`), counted on the
 * Categories row.
 * @param update the app's update (`AppUpdates.overview`), for the banner and the App version row; null leaves both out.
 * @param lendSummary both sides of lending in a currency (`LendRepository.observeLendSummary`; before 1.0.0 the lent
 * side alone), for "Lent and borrowed" under MORE (design/spec/screens/04-you 24; 1.0.0 part E3, spec-E.md b12, E 148).
 * It is read in the open currency, and again when that changes (1.0.0 part G, S16): the line's amounts and their mark
 * come from the same read, so a switch never shows one currency's amounts with another's mark.
 * @param canRequestTile whether Android can show its add-tile dialog ([QuickAdd.canRequestTile]; Android 13 and later):
 * false makes the Quick add sheet show the steps to add the tile by hand (design/spec/README.md B 37).
 * @param paymentNotifications 1.0.0 part A: payment notifications' state for TRACKING's row, read again at each of its
 * checks (You shown again, [onResumed]: Android's access or the apps on this phone may have changed meanwhile;
 * `observePayNotifStatus`).
 * @param savedState where whether the Currency sheet is open is kept while Android stops the app (W8 review, BW8-6), so
 * Back from Add a currency shows the sheet again after the app was ended in the background.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class YouViewModel(
    private val settings: SettingsRepository,
    accounts: AccountRepository,
    readSms: ReadSmsRepository,
    private val clock: Clock,
    auth: Flow<AuthState>,
    family: Flow<FamilyInfo?> = flowOf(null),
    customCategories: Flow<List<CustomCategory>> = flowOf(emptyList()),
    update: Flow<UpdateOverview?> = flowOf(null),
    lendSummary: (currency: String) -> Flow<LendSummary> = { flowOf(LendSummary.Empty) },
    private val canRequestTile: Boolean = QuickAdd.canRequestTile(),
    paymentNotifications: (checks: Flow<Unit>) -> Flow<PayNotifStatus> = { flowOf(PayNotifStatus.Off) },
    private val savedState: SavedStateHandle = SavedStateHandle(),
) : ViewModel() {
    /** Counts the times You was shown again ([onResumed]), when payment notifications' state is read again. */
    private val shownAgain = MutableStateFlow(0)

    /** Whether the Theme sheet is open (v0.3.3 85). It lives as long as this ViewModel, so a rotation keeps it open. */
    private val themeSheetOpen = MutableStateFlow(false)

    /** The Quick add sheet while it is open (B 35 to B 38), or null. Lives as long as this ViewModel, as the Theme sheet. */
    private val quickAddSheet = MutableStateFlow<QuickAddSheet?>(null)

    /**
     * Whether the Currency sheet is open (1.0.0 part G, G 182 to G 187). It is kept in [savedState], so it is still open
     * when the person comes back from Add a currency, also after Android ended the app meanwhile (spec-G.md G1: "back
     * from the screen shows the sheet again"; W8 review, BW8-6). Add a currency is the only screen opened over a sheet
     * of You, so the Theme and Quick add sheets live as long as this ViewModel only.
     */
    private val currencySheetOpen = savedState.getStateFlow(CURRENCY_SHEET_KEY, false)

    /** What the tab shows; null until the first read of the settings, the session and the database. */
    val state: StateFlow<YouUiState?> = combine(
        settings.settings,
        accounts.observeAll(),
        readSms.observeCounts(),
        auth.filter { it != AuthState.Loading },
        combine(
            family,
            customCategories,
            update,
            combine(themeSheetOpen, quickAddSheet, currencySheetOpen, paymentNotifications(shownAgain.map {}), ::Sheets),
            settings.openCurrency.flatMapLatest { open -> lendSummary(open.code).map { open.code to YouLent.of(it, open.code) } },
        ) { familyInfo, own, updates, sheets, (currency, lent) ->
            YouExtras(familyInfo, own.size, updates, sheets, lent, currency)
        },
    ) { appSettings, allAccounts, counts, session, extras ->
        val (familyInfo, ownCategories, updates, sheets, lent, currency) = extras
        val (sheetOpen, quickAdd, currencyOpen, notifications) = sheets
        val signedIn = session as? AuthState.SignedIn
        YouUiState(
            // The name used on Home; saving the profile sets it too. Signed in without one, the account's name.
            profile = YouProfile(
                name = appSettings.userName ?: signedIn?.name?.takeIf { it.isNotBlank() },
                avatarColor = SelfAvatarColor,
            ),
            signedIn = signedIn != null,
            smsTrackingOn = appSettings.trackingMode == TrackingMode.SMS,
            trackedAccountCount = allAccounts.count { it.tracked },
            remindersOn = appSettings.remindersOn,
            reminderDaysBefore = REMINDER_DAYS_BEFORE,
            trackingStartDate = appSettings.trackingStartAt?.atZone(clock.zone)?.toLocalDate(),
            messagesRead = counts.used,
            messagesSent = 0,
            family = familyInfo.toYouFamily(),
            customCategoryCount = ownCategories,
            update = updates?.takeIf { it.enabled }?.let {
                YouUpdate(
                    installedName = it.installedName,
                    newVersion = it.release?.versionName,
                    checksOn = it.checksOn,
                    checked = it.lastCheckAt != null,
                )
            },
            theme = appSettings.theme,
            themeSheetOpen = sheetOpen,
            // The loans are read in the open currency; their amount is written with its mark (1.0.0).
            lent = lent,
            quickTileAdded = appSettings.quickTileAdded,
            quickAdd = quickAdd?.let { sheet ->
                quickAddPage(
                    // Android's "added" shows at once, before the settings have it.
                    tileAdded = appSettings.quickTileAdded || sheet.answer == TileAnswer.Added,
                    canRequestTile = canRequestTile,
                    refused = sheet.answer == TileAnswer.NotAdded,
                )
            },
            paymentNotifications = notifications,
            // The one the loans were read in, not the settings' own: the two rows change together.
            currency = currency,
            openCurrency = appSettings.openCurrency.code,
            currencySheetOpen = currencyOpen,
        )
    }.stateIn(viewModelScope, keptInItsCurrency(settings.openCurrency, STOP_TIMEOUT_MILLIS) { state.value?.currency }, null)

    /**
     * Handles the switches and the Theme sheet (the choice is kept in the settings; `MainActivity` applies it).
     * Turning SMS tracking on is done with [onSmsAccessGranted] when SMS access is already allowed, otherwise through
     * the Privacy promise; the rows that open other screens are handled by the caller.
     */
    fun onEvent(event: YouEvent) {
        when (event) {
            is YouEvent.SetSmsTracking -> if (!event.on) viewModelScope.launch { settings.turnSmsTrackingOff() }
            is YouEvent.SetReminders -> viewModelScope.launch { settings.setRemindersOn(event.on) }
            YouEvent.OpenTheme -> themeSheetOpen.value = true
            YouEvent.CloseTheme -> themeSheetOpen.value = false
            // The sheet closes at once; the choice follows as soon as the settings have it (the tick moves with it).
            is YouEvent.ChooseTheme -> {
                themeSheetOpen.value = false
                viewModelScope.launch { settings.setTheme(event.choice) }
            }
            // A new sheet starts at the offer (or the steps, or "Tile added"); Android's last answer is forgotten.
            YouEvent.OpenQuickAdd -> quickAddSheet.value = QuickAddSheet()
            YouEvent.CloseQuickAdd -> quickAddSheet.value = null
            // 1.0.0 part G: the sheet's own ViewModel switches, removes and deletes (CurrencyViewModel).
            YouEvent.OpenCurrency -> savedState[CURRENCY_SHEET_KEY] = true
            YouEvent.CloseCurrency -> savedState[CURRENCY_SHEET_KEY] = false
            YouEvent.OpenAccountsAndCards, YouEvent.OpenTrackingStartDate, YouEvent.OpenWhatWeRead,
            YouEvent.OpenAccount, YouEvent.SignIn, YouEvent.OpenImport, YouEvent.OpenFamily, YouEvent.OpenSourceCode,
            YouEvent.OpenCategories, YouEvent.OpenAppUpdate, is YouEvent.OpenLent, YouEvent.AddQuickTile,
            YouEvent.OpenPaymentNotifications,
            -> Unit
        }
    }

    /**
     * "Add tile to Quick Settings" or "Try again" on the Quick add sheet: returns true when the caller should ask Android
     * now ([QuickAdd.requestTile]) and give its answer to [onTileAnswer]. False while an ask is already out (a second
     * tap, which Android would refuse as "in progress"), while the sheet is closed, or on a phone without the dialog.
     */
    fun startTileRequest(): Boolean {
        var start = false
        quickAddSheet.update { sheet ->
            start = sheet != null && !sheet.asking && canRequestTile
            if (start) sheet?.copy(asking = true) else sheet
        }
        return start
    }

    /**
     * Android's answer to the add-tile dialog (spec b7): added or already added keeps the tile as added and the sheet
     * says "Tile added" (B 36); anything else shows the steps with "Try again" (B 38) and changes nothing else.
     */
    fun onTileAnswer(answer: TileAnswer) {
        quickAddSheet.update { sheet -> sheet?.copy(asking = false, answer = answer) }
        if (answer == TileAnswer.Added) viewModelScope.launch { settings.setQuickTileAdded(true) }
    }

    /**
     * You is in front again (1.0.0 part A): payment notifications' row is read again, as Android's access or the apps on
     * this phone may have changed while the person was away.
     */
    fun onResumed() {
        shownAgain.update { it + 1 }
    }

    /** Turns SMS tracking on when SMS access is already allowed. */
    fun onSmsAccessGranted() {
        viewModelScope.launch { settings.turnSmsTrackingOn(clock) }
    }

    /**
     * The parts of [state] read from the family, the own categories, the update, the sheets and the loans, with the open
     * currency the loans were read in.
     */
    private data class YouExtras(
        val family: FamilyInfo?,
        val ownCategories: Int,
        val update: UpdateOverview?,
        val sheets: Sheets,
        val lent: YouLent,
        val currency: String,
    )

    /** The sheets over You (the Theme sheet, the Quick add sheet, the Currency sheet) and payment notifications' state. */
    private data class Sheets(
        val themeSheetOpen: Boolean,
        val quickAdd: QuickAddSheet?,
        val currencySheetOpen: Boolean,
        val paymentNotifications: PayNotifStatus,
    )

    /**
     * The open Quick add sheet: Android's last [answer] to the add-tile dialog (null before one), and whether an ask is
     * out now ([asking]).
     */
    private data class QuickAddSheet(val answer: TileAnswer? = null, val asking: Boolean = false)

    /** What the FAMILY row says about [this] family. */
    private fun FamilyInfo?.toYouFamily(): YouFamily {
        val info = this ?: return YouFamily.None
        val partner = info.partner
        return when (info.state) {
            FamilyState.TOGETHER -> YouFamily.Together(info.name, info.me.shortName, partner?.shortName.orEmpty())
            FamilyState.WAITING -> YouFamily.Waiting(info.name)
            FamilyState.ALONE -> YouFamily.Alone(info.name)
        }
    }

    private companion object {
        /** How many days before a card bill is due the reminder goes out. */
        const val REMINDER_DAYS_BEFORE = 3

        /** How long the reads stay active after the screen stops watching, so a rotation does not restart them. */
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** Where [currencySheetOpen] is kept. */
        const val CURRENCY_SHEET_KEY = "you_currency_sheet_open"
    }
}
