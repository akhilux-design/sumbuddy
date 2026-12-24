package com.expenses.app.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.expenses.app.data.income.IncomeAsk
import com.expenses.app.data.income.IncomeAskEntry
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.OpenCurrency
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** How the person tracks expenses. */
enum class TrackingMode {
    /** Payments are read from bank SMS. */
    SMS,

    /** SMS access was not given; expenses are typed in by hand. */
    MANUAL,
}

/**
 * Which theme the app shows (v0.3.3, Theme switch). Stored as its name under the key "theme".
 */
enum class ThemeChoice {
    /**
     * Light or dark as the phone is set: "Match the phone" in the Theme sheet (v0.3.3 85). The default, so after the
     * update from 0.3.2 and on a new install nobody's look changes.
     */
    SYSTEM,

    /** Always the Light theme, whatever the phone says. */
    LIGHT,

    /** Always the Dark theme, whatever the phone says. */
    DARK,
    ;

    /** True when this choice shows the Dark theme on a phone whose own dark theme is [phoneDark]. */
    fun isDark(phoneDark: Boolean): Boolean = when (this) {
        SYSTEM -> phoneDark
        LIGHT -> false
        DARK -> true
    }
}

/**
 * The person's settings, all kept on this phone.
 *
 * @param userName the name they gave on Your name, or null before that step.
 * @param onboardingDone true once onboarding finished; the app then opens on Home.
 * @param trackingMode how they track expenses, or null before onboarding decided it.
 * @param trackingStartAt SMS received before this moment are never read, or null before it was chosen.
 * "Start fresh" stores the moment it was chosen; "This month" the start of the month's first day.
 * @param lastScanAt when the inbox was last read up to, or null before the first scan.
 * @param theme the theme the person chose in the Theme sheet on You; [ThemeChoice.SYSTEM] (Match the phone) until they
 * choose Light or Dark.
 * @param remindersOn true while the person wants the card bill reminder, a notification 3 days before a bill is due
 * (docs/card-bills.md 2.7).
 * @param smsAskedBefore true once the person said no to Android's SMS dialog at least once, so the app can tell
 * when Android will no longer show it.
 * @param quickTileAdded true while the Quick add tile "Add expense" is in the person's Quick Settings, as far as the app
 * knows (spec b7): set when Android adds it (the tile's `onTileAdded`, or "added" or "already added" from the
 * add-tile dialog) and whenever Quick Settings shows it, cleared when the person removes it. You > More and its sheet
 * read it (B 34 to B 39).
 * @param smsCutNoteDismissed true once the person tapped "Got it" on the note about the banks' SMS for small payments
 * (build/keep/v1.0.0/spec.md b9; design/spec/v1.0.0 D 70 to D 80): Home shows it after onboarding until then, and never
 * again on this install.
 * @param paymentNotificationsOn 1.0.0 part A (spec.md b6): true while the person wants payments read from payment
 * notifications. Off until they turn it on.
 * @param paymentNotificationsSince 1.0.0 part A: the moment the feature was last turned on; notifications posted before
 * it are never read. Null until it is first turned on.
 * @param paymentNotificationsAppsOff 1.0.0 part A: the packages of the listed apps the person switched off on the
 * feature's settings screen; empty, so every app found is read.
 * @param paymentNotificationsAppsOnSince 1.0.0 part A (spec.md edge case 11; W3 deep review): for each listed app the
 * person switched back on after switching it off, the moment they did; its notifications posted before are never read,
 * as [paymentNotificationsSince] does for the whole feature. Emptied when the feature is turned on.
 * @param photoSweepDay 1.0.0 part F (spec-F.md): the day the app last swept kept photos whose rows are gone, or null
 * before the first sweep. Once a day at app start.
 * @param currentCurrency 1.0.0 part G (spec-G.md b1): the open currency's code; rupees when the stored one is not in
 * [currencies] or nothing is stored.
 * @param currencies 1.0.0 part G: the currencies the person added; always holds rupees.
 */
data class AppSettings(
    val userName: String? = null,
    val onboardingDone: Boolean = false,
    val trackingMode: TrackingMode? = null,
    val trackingStartAt: Instant? = null,
    val lastScanAt: Instant? = null,
    val theme: ThemeChoice = ThemeChoice.SYSTEM,
    val remindersOn: Boolean = true,
    val smsAskedBefore: Boolean = false,
    val quickTileAdded: Boolean = false,
    val smsCutNoteDismissed: Boolean = false,
    val paymentNotificationsOn: Boolean = false,
    val paymentNotificationsSince: Instant? = null,
    val paymentNotificationsAppsOff: Set<String> = emptySet(),
    val paymentNotificationsAppsOnSince: Map<String, Instant> = emptyMap(),
    val photoSweepDay: LocalDate? = null,
    val currentCurrency: String = Expense.INR,
    val currencies: Set<String> = setOf(Expense.INR),
) {
    /** The open currency and the added ones, as every per-currency list and total takes them. */
    val openCurrency: OpenCurrency get() = OpenCurrency.of(currentCurrency, currencies)
}

/** Reads and writes [AppSettings] in a Preferences DataStore. Writes are main-safe. */
class SettingsRepository(private val store: DataStore<Preferences>) {
    /** The current settings; emits again on every change. */
    val settings: Flow<AppSettings> = store.data.map { prefs ->
        val open = OpenCurrency.of(prefs[CURRENT_CURRENCY], prefs[CURRENCIES])
        AppSettings(
            userName = prefs[USER_NAME],
            onboardingDone = prefs[ONBOARDING_DONE] ?: false,
            trackingMode = prefs[TRACKING_MODE]?.let { name -> TrackingMode.entries.firstOrNull { it.name == name } },
            trackingStartAt = prefs[TRACKING_START_AT]?.let(Instant::ofEpochMilli),
            lastScanAt = prefs[LAST_SCAN_AT]?.let(Instant::ofEpochMilli),
            theme = prefs[THEME]?.let { name -> ThemeChoice.entries.firstOrNull { it.name == name } }
                ?: ThemeChoice.SYSTEM,
            remindersOn = prefs[REMINDERS_ON] ?: true,
            smsAskedBefore = prefs[SMS_ASKED_BEFORE] ?: false,
            quickTileAdded = prefs[QUICK_TILE_ADDED] ?: false,
            smsCutNoteDismissed = prefs[SMS_CUT_NOTE_DISMISSED] ?: false,
            paymentNotificationsOn = prefs[PAYMENT_NOTIFICATIONS_ON] ?: false,
            paymentNotificationsSince = prefs[PAYMENT_NOTIFICATIONS_SINCE]?.let(Instant::ofEpochMilli),
            paymentNotificationsAppsOff = prefs[PAYMENT_NOTIFICATIONS_APPS_OFF] ?: emptySet(),
            paymentNotificationsAppsOnSince = onSinceOf(prefs[PAYMENT_NOTIFICATIONS_APPS_ON_SINCE]),
            photoSweepDay = prefs[PHOTO_SWEEP_DAY]?.let(LocalDate::ofEpochDay),
            currentCurrency = open.code,
            currencies = open.added,
        )
    }.distinctUntilChanged()

    /**
     * The open currency and the added ones (1.0.0, plan-1.0.md 1.3); emits again when either changes. Every ViewModel
     * that reads a per-currency list or total passes it; rupees until part G lets it change.
     */
    val openCurrency: Flow<OpenCurrency> = settings.map { it.openCurrency }.distinctUntilChanged()

    /** Stores the person's name, trimmed; blank removes it. */
    suspend fun setUserName(name: String) {
        val trimmed = name.trim()
        store.edit { if (trimmed.isEmpty()) it.remove(USER_NAME) else it[USER_NAME] = trimmed }
    }

    /** Stores how the person tracks expenses. */
    suspend fun setTrackingMode(mode: TrackingMode) {
        store.edit { it[TRACKING_MODE] = mode.name }
    }

    /** Stores the moment from which SMS are read. */
    suspend fun setTrackingStart(at: Instant) {
        store.edit { it[TRACKING_START_AT] = at.toEpochMilli() }
    }

    /** Stores when the inbox was last read up to. */
    suspend fun setLastScan(at: Instant) {
        store.edit { it[LAST_SCAN_AT] = at.toEpochMilli() }
    }

    /** Stores the theme the person chose; [ThemeChoice.SYSTEM] follows the phone again. */
    suspend fun setTheme(choice: ThemeChoice) {
        store.edit { it[THEME] = choice.name }
    }

    /** Stores whether the person wants card bill reminders. */
    suspend fun setRemindersOn(on: Boolean) {
        store.edit { it[REMINDERS_ON] = on }
    }

    /** Remembers that the person said no to Android's SMS dialog. */
    suspend fun markSmsAsked() {
        store.edit { it[SMS_ASKED_BEFORE] = true }
    }

    /** Stores whether the Quick add tile is in Quick Settings ([AppSettings.quickTileAdded]). */
    suspend fun setQuickTileAdded(added: Boolean) {
        store.edit { it[QUICK_TILE_ADDED] = added }
    }

    /**
     * "Got it" on Home's note about the banks' SMS for small payments: it is not shown again
     * ([AppSettings.smsCutNoteDismissed]).
     */
    suspend fun dismissSmsCutNote() {
        store.edit { it[SMS_CUT_NOTE_DISMISSED] = true }
    }

    // ---- 1.0.0 (plan-1.0.md 1.3): every key of the release, added by the Data step, each used by its own part. ----

    /**
     * Turns reading payment notifications on or off (part A, spec.md b6). Turning it on sets
     * [AppSettings.paymentNotificationsSince] to [now], so nothing posted before is read, and forgets each app's own
     * moment ([AppSettings.paymentNotificationsAppsOnSince]), which is earlier; turning it off keeps both.
     */
    suspend fun setPaymentNotificationsOn(on: Boolean, now: Instant) {
        store.edit { prefs ->
            prefs[PAYMENT_NOTIFICATIONS_ON] = on
            if (on) {
                prefs[PAYMENT_NOTIFICATIONS_SINCE] = now.toEpochMilli()
                prefs.remove(PAYMENT_NOTIFICATIONS_APPS_ON_SINCE)
            }
        }
    }

    /**
     * Switches one listed app ([packageName]) off or back on for payment notifications (part A). Switching an app that
     * was off back on remembers [now] for it ([AppSettings.paymentNotificationsAppsOnSince]), so what it posted while
     * it was off is never read, even when still in the shade at the listener's next connect (spec.md edge case 11).
     */
    suspend fun setPaymentNotificationAppOff(packageName: String, off: Boolean, now: Instant) {
        store.edit { prefs ->
            val wasOff = prefs[PAYMENT_NOTIFICATIONS_APPS_OFF] ?: emptySet()
            prefs[PAYMENT_NOTIFICATIONS_APPS_OFF] = if (off) wasOff + packageName else wasOff - packageName
            if (!off && packageName in wasOff) {
                val others = (prefs[PAYMENT_NOTIFICATIONS_APPS_ON_SINCE] ?: emptySet())
                    .filterNot { it.substringBefore(ON_SINCE_SEPARATOR) == packageName }
                prefs[PAYMENT_NOTIFICATIONS_APPS_ON_SINCE] = others.toSet() + "$packageName$ON_SINCE_SEPARATOR${now.toEpochMilli()}"
            }
        }
    }

    /** Remembers the day kept photos were last swept (part F). */
    suspend fun setPhotoSweepDay(day: LocalDate) {
        store.edit { it[PHOTO_SWEEP_DAY] = day.toEpochDay() }
    }

    /**
     * Opens currency [code] (part G, spec-G.md b5). A code that is not added is stored as asked and read as rupees
     * ([AppSettings.currentCurrency]).
     */
    suspend fun setCurrentCurrency(code: String) {
        store.edit { it[CURRENT_CURRENCY] = code }
    }

    /** Stores the currencies the person added (part G); rupees are always kept. */
    suspend fun setCurrencies(codes: Set<String>) {
        store.edit { it[CURRENCIES] = codes + Expense.INR }
    }

    /** Marks onboarding finished, so the app opens on Home from now on. */
    suspend fun completeOnboarding() {
        store.edit { it[ONBOARDING_DONE] = true }
    }

    /**
     * The parser rules version whose clean-up of stored SMS rows has run ([com.expenses.app.sms.ParserRulesCleanup]),
     * or 0 before the first one.
     */
    suspend fun cleanedParserRules(): Int = store.data.first()[PARSER_RULES_CLEANED] ?: 0

    /** Remembers that the clean-up for parser rules [version] has run. */
    suspend fun setCleanedParserRules(version: Int) {
        store.edit { it[PARSER_RULES_CLEANED] = version }
    }

    /**
     * Remembers that the form of Add expense typed at [typedAt] (epoch milliseconds) was added as the row [expenseId]
     * (1.0.0 part J, spec-J.md R34a; W12 review, build/keep/v1.0.0/questions.md BW12-7). A form left before its save ended
     * is kept by Android as it was then, and may come back after a stop; by this it knows it was added, whatever became of
     * the row since. Only the moment and the row's id are kept, on this phone, for the last few forms.
     */
    suspend fun rememberAddedForm(typedAt: Long, expenseId: Long) {
        store.edit { prefs ->
            val others = prefs[ADDED_FORMS].orEmpty().split(',').filter { it.isNotEmpty() && it.substringBefore(':') != "$typedAt" }
            prefs[ADDED_FORMS] = (others + "$typedAt:$expenseId").takeLast(ADDED_FORMS_KEPT).joinToString(",")
        }
    }

    /** The row the form typed at [typedAt] was added as ([rememberAddedForm]), or null when nothing says it was. */
    suspend fun rowOfAddedForm(typedAt: Long): Long? = store.data.first()[ADDED_FORMS].orEmpty().split(',')
        .firstOrNull { it.substringBefore(':') == "$typedAt" }?.substringAfter(':')?.toLongOrNull()

    /**
     * Home's question list (1.0.0 part I, build/keep/v1.0.0/spec-I.md b3, c1): the money in the app may ask "Is this
     * income?" about, newest arrival first. Only expense ids and arrival times are kept, on this phone. An entry leaves
     * when its question is answered, when its money in is counted, linked, ignored or deleted ([removeIncomeAsk]), and
     * 30 days after it arrived ([pruneIncomeAsks]). Entries that do not read are left out.
     */
    val incomeAsks: Flow<List<IncomeAskEntry>> = store.data
        .map { prefs -> asksOf(prefs[INCOME_ASKS]) }
        .distinctUntilChanged()

    /**
     * Puts money in [expenseId], which arrived at [arrivedAt], on Home's question list ([incomeAsks]). One already on
     * the list keeps its place with the new time (Undo puts a question back with the time it arrived).
     */
    suspend fun addIncomeAsk(expenseId: Long, arrivedAt: Instant) {
        store.edit { prefs ->
            val others = asksOf(prefs[INCOME_ASKS]).filterNot { it.expenseId == expenseId }
            prefs[INCOME_ASKS] = (others + IncomeAskEntry(expenseId, arrivedAt)).mapTo(mutableSetOf()) { it.encode() }
        }
    }

    /** Takes money in [expenseId] off Home's question list; nothing happens when it is not on it. */
    suspend fun removeIncomeAsk(expenseId: Long) {
        store.edit { prefs ->
            val stored = prefs[INCOME_ASKS] ?: return@edit
            val kept = stored.filterTo(mutableSetOf()) { IncomeAskEntry.decode(it)?.expenseId != expenseId }
            if (kept.size != stored.size) prefs[INCOME_ASKS] = kept
        }
    }

    /**
     * Drops the questions whose money in arrived more than 30 days before [now] ([IncomeAsk.KEEP]), and entries that do
     * not read. Runs at app start; the money in stays plain money in, and its page still offers "Count as income".
     */
    suspend fun pruneIncomeAsks(now: Instant) {
        val oldest = now.minus(IncomeAsk.KEEP)
        store.edit { prefs ->
            val stored = prefs[INCOME_ASKS] ?: return@edit
            val kept = stored.filterTo(mutableSetOf()) { entry -> IncomeAskEntry.decode(entry)?.arrivedAt?.isBefore(oldest) == false }
            if (kept.size != stored.size) prefs[INCOME_ASKS] = kept
        }
    }

    /**
     * Notes What's new of [versionCode] as announced (v0.3.3 81, suggestion 5), in one edit, and says whether this call
     * did it: true the first time for a version newer than the last one announced, false after that. Home announces a
     * version only when this is true, so the bar shows at most once per version.
     */
    suspend fun claimWhatsNew(versionCode: Int): Boolean {
        var claimed = false
        store.edit { prefs ->
            claimed = (prefs[WHATS_NEW_SHOWN] ?: 0) < versionCode
            if (claimed) prefs[WHATS_NEW_SHOWN] = versionCode
        }
        return claimed
    }

    private companion object {
        /** Each app's moment of [PAYMENT_NOTIFICATIONS_APPS_ON_SINCE]; an entry that does not read is left out. */
        fun onSinceOf(entries: Set<String>?): Map<String, Instant> = entries.orEmpty().mapNotNull { entry ->
            val millis = entry.substringAfter(ON_SINCE_SEPARATOR, "").toLongOrNull() ?: return@mapNotNull null
            entry.substringBefore(ON_SINCE_SEPARATOR) to Instant.ofEpochMilli(millis)
        }.toMap()

        val USER_NAME = stringPreferencesKey("user_name")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val TRACKING_MODE = stringPreferencesKey("tracking_mode")
        val TRACKING_START_AT = longPreferencesKey("tracking_start_at")
        val LAST_SCAN_AT = longPreferencesKey("last_scan_at")
        val THEME = stringPreferencesKey("theme")
        val REMINDERS_ON = booleanPreferencesKey("reminders_on")
        val SMS_ASKED_BEFORE = booleanPreferencesKey("sms_asked_before")
        val PARSER_RULES_CLEANED = intPreferencesKey("parser_rules_cleaned")
        val WHATS_NEW_SHOWN = intPreferencesKey("whats_new_shown")
        val QUICK_TILE_ADDED = booleanPreferencesKey("quick_tile_added")
        val SMS_CUT_NOTE_DISMISSED = booleanPreferencesKey("sms_cut_note_dismissed")

        // 1.0.0 (plan-1.0.md 1.3).
        val PAYMENT_NOTIFICATIONS_ON = booleanPreferencesKey("payment_notifications_on")
        val PAYMENT_NOTIFICATIONS_SINCE = longPreferencesKey("payment_notifications_since")
        val PAYMENT_NOTIFICATIONS_APPS_OFF = stringSetPreferencesKey("payment_notifications_apps_off")

        /** W3 deep review: "package=epochMillis" for each app switched back on ([AppSettings.paymentNotificationsAppsOnSince]). */
        val PAYMENT_NOTIFICATIONS_APPS_ON_SINCE = stringSetPreferencesKey("payment_notifications_apps_on_since")
        const val ON_SINCE_SEPARATOR = '='
        val PHOTO_SWEEP_DAY = longPreferencesKey("photo_sweep_day")
        val CURRENT_CURRENCY = stringPreferencesKey("current_currency")
        val CURRENCIES = stringSetPreferencesKey("currencies")

        /** W12 review (BW12-7): the last forms of Add expense that were added, `"<typedAtEpochMs>:<expenseId>"` each, by commas. */
        val ADDED_FORMS = stringPreferencesKey("added_forms")

        /** More than one: a page of its own may be adding while the Add tab's form is kept. */
        const val ADDED_FORMS_KEPT = 8

        /** 1.0.0 part I (spec-I.md c1): Home's question list, `"<expenseId>:<arrivedAtEpochMs>"` each. */
        val INCOME_ASKS = stringSetPreferencesKey("income_asks")

        /** The entries of [INCOME_ASKS] that read, newest arrival first (then the larger id). */
        fun asksOf(entries: Set<String>?): List<IncomeAskEntry> = entries.orEmpty().mapNotNull(IncomeAskEntry::decode)
            .sortedWith(compareByDescending<IncomeAskEntry> { it.arrivedAt }.thenByDescending { it.expenseId })
    }
}
