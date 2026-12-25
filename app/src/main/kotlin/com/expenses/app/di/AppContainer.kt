package com.expenses.app.di

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.expenses.app.BuildConfig
import com.expenses.app.cardbill.CardBillReader
import com.expenses.app.cardbill.CardBillReminders
import com.expenses.app.data.category.Category
import com.expenses.app.data.db.AppDatabase
import com.expenses.app.data.income.OwnAccount
import com.expenses.app.data.repository.AccountRepository
import com.expenses.app.data.repository.CardBillRepository
import com.expenses.app.data.repository.CurrencyRepository
import com.expenses.app.data.repository.CustomCategoryRepository
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.ReadNotificationRepository
import com.expenses.app.data.repository.ReadSmsRepository
import com.expenses.app.data.repository.ReviewRepository
import com.expenses.app.data.repository.RoomTransactionRunner
import com.expenses.app.data.repository.TransactionRunner
import com.expenses.app.data.settings.ReviewSessionStore
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.api.GroupsApi
import com.expenses.app.groups.api.serverHttpClient
import com.expenses.app.groups.auth.AndroidCredentials
import com.expenses.app.groups.auth.AuthHooks
import com.expenses.app.groups.auth.AuthRepository
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.groups.auth.GoogleSignIn
import com.expenses.app.groups.auth.KeystoreCipher
import com.expenses.app.groups.auth.TokenStore
import com.expenses.app.groups.auth.ProfilePhotoStore
import com.expenses.app.groups.auth.devSignIn
import com.expenses.app.groups.auth.profilePhotoSource
import com.expenses.app.groups.data.FamilyLinker
import com.expenses.app.groups.data.FamilyRepository
import com.expenses.app.groups.data.GroupsRepository
import com.expenses.app.groups.data.MirrorWriter
import com.expenses.app.groups.data.RejectedChanges
import com.expenses.app.groups.match.SettlementMatcher
import com.expenses.app.groups.push.PushSetup
import com.expenses.app.groups.split.AutoSplitter
import com.expenses.app.groups.sync.AndroidNetworkStatus
import com.expenses.app.groups.sync.GroupNotifications
import com.expenses.app.groups.sync.GroupNotifier
import com.expenses.app.groups.sync.LiveRoom
import com.expenses.app.groups.sync.LocalGroupData
import com.expenses.app.groups.sync.NetworkStatus
import com.expenses.app.groups.sync.Outbox
import com.expenses.app.groups.sync.SyncEngine
import com.expenses.app.groups.sync.SyncScheduler
import com.expenses.app.groups.sync.WorkSyncScheduler
import com.expenses.app.ingest.IngestPipeline
import com.expenses.app.ingest.NewPaymentsFollowUp
import com.expenses.app.ingest.NewPaymentsHook
import com.expenses.app.ingest.NotificationIngest
import com.expenses.app.lend.LendMatcher
import com.expenses.app.lend.LendRepository
import com.expenses.app.notify.PaymentApps
import com.expenses.app.notify.PaymentNotificationReader
import com.expenses.app.photo.DevicePhotoFiles
import com.expenses.app.photo.KeptPhotoSweep
import com.expenses.app.photo.MlKitPhotoReader
import com.expenses.app.photo.PhotoFileProvider
import com.expenses.app.photo.PhotoFiles
import com.expenses.app.photo.PhotoForms
import com.expenses.app.photo.PhotoReader
import com.expenses.app.photo.debugPhotoReader
import com.expenses.app.sms.AndroidSmsInbox
import com.expenses.app.sms.PagedSmsInbox
import com.expenses.app.sms.ParserRulesCleanup
import com.expenses.app.sms.PaymentNotifications
import com.expenses.app.sms.SmsIngestPipeline
import com.expenses.app.ui.nav.LinkCurrency
import com.expenses.app.ui.nav.switchedBy
import com.expenses.app.ui.screens.currency.SwitchedByLink
import com.expenses.app.ui.screens.home.HomeView
import com.expenses.app.update.AppUpdates
import com.expenses.app.update.HttpUpdateSource
import com.expenses.app.update.UpdateConfig
import com.expenses.app.update.UpdateStore
import com.expenses.parser.SmsParser
import java.io.File
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * The coroutine dispatchers the app uses, passed in so tests can replace them.
 *
 * @param io for blocking I/O such as reading the SMS content provider.
 * @param default for CPU work such as parsing many messages.
 * @param main for the user interface.
 */
data class AppDispatchers(
    val io: CoroutineDispatcher = Dispatchers.IO,
    val default: CoroutineDispatcher = Dispatchers.Default,
    val main: CoroutineDispatcher = Dispatchers.Main,
)

/**
 * The app's dependencies, made once per process by [com.expenses.app.ExpensesApplication] and handed to
 * ViewModels through [appViewModelFactory]. Everything is created on first use.
 *
 * @param context any context; only its application context is kept.
 */
class AppContainer(context: Context) {
    private val appContext: Context = context.applicationContext

    /**
     * The clock for "now" and for the time zone that months and days use: always India time ([ZONE]), the same zone
     * the parser reads printed SMS dates in, so a payment falls on the same day and month everywhere in the app
     * whatever zone the phone is set to.
     */
    val clock: Clock = Clock.system(ZONE)

    /** Dispatchers for work off the main thread. */
    val dispatchers: AppDispatchers = AppDispatchers()

    /** A scope that lives as long as the process, for work that must finish even when a screen closes. */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatchers.default)

    /** The SMS parser. Stateless, so one is shared. */
    val parser: SmsParser = SmsParser(ZONE)

    /** The app's database. */
    val database: AppDatabase by lazy { AppDatabase.open(appContext) }

    /** Runs several repository writes as one transaction. */
    val transactions: TransactionRunner by lazy { RoomTransactionRunner(database) }

    /** Expenses and payments. Writes tell [familyLinker], so the family month follows them (docs/family.md 7.4). */
    val expenses: ExpenseRepository by lazy {
        ExpenseRepository(
            database.expenseDao(), database.categoryRuleDao(), transactions, clock, personalChanges = { familyLinker },
            afterDeleting = { database.lendDao().clearMissingPayments() },
            // 1.0.0 part F4 (S15): a kept photo goes with its expense, after the row (spec-F.md b10).
            deleteKeptPhoto = { photoFiles.deleteKept(it) },
        )
    }

    /**
     * Money lent to friends (0.4.0): loans, repayments and the people lent to. On this phone only, signed in or not;
     * the picker also offers friends from the person's groups.
     */
    val loans: LendRepository by lazy {
        LendRepository(
            database.lendDao(), expenses, transactions, clock, knownPeople = { groups.observeKnownPeople() },
            // 1.0.0 part E and G data (S1): which currencies money in and payments can be lent or borrowed in.
            openCurrency = { settings.openCurrency },
        )
    }

    /** The person's own categories (v0.3.3 group 05); they never leave this phone. */
    val customCategories: CustomCategoryRepository by lazy {
        CustomCategoryRepository(database.customCategoryDao(), database.categoryRuleDao(), transactions) {
            // 1.0.0 part I: the spending names only, so an own "Gift" or "Interest" stays possible.
            Category.spending.map { appContext.getString(it.label) }
        }
    }

    /** Accounts and cards. */
    val accounts: AccountRepository by lazy { AccountRepository(database.accountDao(), transactions, clock) }

    /** Credit card bills. */
    val cardBills: CardBillRepository by lazy { CardBillRepository(database.cardBillDao(), transactions) }

    /** Needs review items. */
    val reviews: ReviewRepository by lazy { ReviewRepository(database.reviewDao()) }

    /** Which SMS were already read. */
    val readSms: ReadSmsRepository by lazy { ReadSmsRepository(database.readSmsDao()) }

    /** The person's settings. */
    val settings: SettingsRepository by lazy {
        SettingsRepository(PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile(SETTINGS_FILE) })
    }

    /** The phone's SMS inbox, read page by page. */
    val smsInbox: PagedSmsInbox by lazy { AndroidSmsInbox(appContext, dispatchers.io) }

    /**
     * Stores what SMS and payment notifications give, one instance for both ([ingestPipeline], [notificationIngest]): a
     * bank's SMS that rewrites a notification's payment must know what the notification said, so a payee the person changed
     * since stays (W14 review, BW14a-1).
     */
    private val paymentIngest: SmsIngestPipeline by lazy {
        SmsIngestPipeline(
            parser = parser,
            transactions = transactions,
            expenses = expenses,
            accounts = accounts,
            cardBills = cardBills,
            reviews = reviews,
            readSms = readSms,
            clock = clock,
            parsing = dispatchers.default,
            parserZone = ZONE,
            readNotifications = readNotifications,
            // 1.0.0 part I (spec-I.md b3 point 3): money in counts by itself only in rupees or an added currency.
            added = { settings.openCurrency.first().added },
            // W10 review (BW10-9): money from the person's own account is no salary.
            firstName = { OwnAccount.firstNameOf(settings.settings.first().userName) },
        )
    }

    /** Turns SMS into stored payments, card bills and review items. */
    val ingestPipeline: IngestPipeline get() = paymentIngest

    /** Removes, once per parser rules version, stored SMS rows the current parser no longer reads as payments. */
    val parserRulesCleanup: ParserRulesCleanup by lazy {
        ParserRulesCleanup(
            parser = parser,
            transactions = transactions,
            expenseDao = database.expenseDao(),
            expenses = expenses,
            accountDao = database.accountDao(),
            readSmsDao = database.readSmsDao(),
            settings = settings,
            parsing = dispatchers.default,
        )
    }

    // ---- Splitting (docs/server.md 9). Only group data reaches the server; SMS and personal expenses never do. ----

    /** The HTTP client of the splitting server: nothing is logged, and a whole call is cut off after 20 seconds. */
    val httpClient: OkHttpClient by lazy { serverHttpClient() }

    /** The splitting server's API (`BuildConfig.API_BASE_URL`). */
    val api: GroupsApi by lazy { GroupsApi(BuildConfig.API_BASE_URL, httpClient, session = { auth }) }

    /** The stored session, encrypted with a key in the Android Keystore. */
    private val tokenStore: TokenStore by lazy {
        TokenStore(PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile(AUTH_FILE) }, KeystoreCipher())
    }

    /** Sign-in, session and profile. */
    val auth: AuthRepository by lazy {
        AuthRepository(
            api = api,
            store = tokenStore,
            google = GoogleSignIn(BuildConfig.GOOGLE_WEB_CLIENT_ID, AndroidCredentials(appContext)),
            dev = devSignIn(api),
            settings = settings,
            hooks = authHooks,
            clock = clock,
            scope = appScope,
        )
    }

    /**
     * The signed-in person's Google profile picture, kept in the app's private files and shown only on this phone
     * (v0.3.3, 07). Downloaded with the plain [httpClient], never with the signed-in one.
     */
    val profilePhoto: ProfilePhotoStore by lazy {
        ProfilePhotoStore(
            urls = auth.pictureUrl,
            dir = File(appContext.filesDir, PROFILE_PHOTO_DIR),
            source = profilePhotoSource(appContext, httpClient),
            io = dispatchers.io,
            scope = appScope,
        )
    }

    /** Asks for group syncs through WorkManager. */
    val sync: SyncScheduler by lazy { WorkSyncScheduler(appContext, network.online) }

    /** Group changes waiting to be sent. */
    val outbox: Outbox by lazy { Outbox(database.outboxDao(), clock) }

    /** Shares the person's Family payments in the family month (docs/family.md 7). */
    val familyLinker: FamilyLinker by lazy {
        FamilyLinker(
            expenses = database.expenseDao(),
            groups = database.groupDao(),
            outbox = outbox,
            scheduler = sync,
            clock = clock,
            zone = ZONE,
            categoryName = { appContext.getString(it.label) },
        )
    }

    /** Keeps personal rows in step with group expenses, and family expenses through [familyLinker]. */
    private val mirrors: MirrorWriter by lazy { MirrorWriter(database.expenseDao(), database.groupDao(), ZONE, familyLinker) }

    /** Removes group data from this phone, and the "Groups" notifications with every group (sign out, account deletion). */
    private val localGroups: LocalGroupData by lazy {
        LocalGroupData(
            transactions, database.groupDao(), database.outboxDao(), outbox, database.groupExtrasDao(), mirrors, groupNotifier,
            family = familyLinker,
        )
    }

    /** The "Groups" notifications. */
    val groupNotifier: GroupNotifier by lazy { GroupNotifications(appContext) }

    /** Sends the outbox and pulls group changes. */
    val syncEngine: SyncEngine by lazy {
        SyncEngine(
            api = api,
            transactions = transactions,
            groups = database.groupDao(),
            outbox = outbox,
            local = localGroups,
            mirrors = mirrors,
            notifier = groupNotifier,
            clock = clock,
            visibleGroup = { liveRoom.visibleGroupId.value },
            family = familyLinker,
        )
    }

    /** The live connection of the group whose screen is open. */
    val liveRoom: LiveRoom by lazy {
        LiveRoom(
            api, database.groupDao(),
            pullGroup = { syncEngine.pullGroup(it) },
            pullChanged = { groupId, version -> syncEngine.pullChanged(groupId, version) },
            scheduler = sync, scope = appScope,
        )
    }

    /** Push through Firebase, when this build has a Firebase project. */
    val push: PushSetup by lazy { PushSetup(api = { api }, store = tokenStore, clock = clock) }

    /** Groups, group expenses, settlements, links and invites. */
    val groups: GroupsRepository by lazy {
        GroupsRepository(
            api = api,
            transactions = transactions,
            groups = database.groupDao(),
            extras = database.groupExtrasDao(),
            expenses = database.expenseDao(),
            outbox = outbox,
            mirrors = mirrors,
            local = localGroups,
            scheduler = sync,
            currentUser = { auth.profile() },
            clock = clock,
            linkHost = BuildConfig.LINK_HOST,
            categoryName = { appContext.getString(it.label) },
            family = familyLinker,
        )
    }

    /** The family on this phone: its month, set up, invite, rename, remove, leave (docs/family.md 8.1). */
    val family: FamilyRepository by lazy {
        FamilyRepository(
            api = api,
            transactions = transactions,
            groups = database.groupDao(),
            expenses = database.expenseDao(),
            linker = familyLinker,
            groupsRepository = groups,
            local = localGroups,
            scheduler = sync,
            currentUser = { auth.profile() },
            clock = clock,
            zone = ZONE,
        )
    }

    /**
     * The side of Home's Me / Family toggle, app-scoped so Join Family, Set up Family and "Meera joined Home" can open
     * Home on the Family side (docs/family.md 1.5). Back to [HomeView.Me] in a new process.
     */
    val homeView: MutableStateFlow<HomeView> = MutableStateFlow(HomeView.Me)

    /** Changes the server refused, for the Group page's "Not saved" row (Try again, Dismiss). */
    val rejectedChanges: RejectedChanges by lazy {
        RejectedChanges(transactions, database.groupDao(), outbox, mirrors, database.expenseDao(), sync, clock, groups)
    }

    /** Whether the phone is online now (Home's offline banner, online-only actions). */
    val network: NetworkStatus by lazy { AndroidNetworkStatus(appContext) }

    /** Splits a new payment by itself when its merchant has an automatic split rule (docs/server.md 9.4). */
    val autoSplitter: AutoSplitter by lazy {
        AutoSplitter(appContext, groups, expenses, signedIn = { auth.isSignedIn() }, clock = clock)
    }

    /**
     * Card bills with their card, payments and what friends owe (docs/card-bills.md 2.10). It waits until the session
     * is read, so a signed-in person never sees the signed-out view for a moment.
     */
    val cardBillReader: CardBillReader by lazy {
        CardBillReader(
            bills = cardBills,
            accounts = accounts,
            expenses = expenses,
            owedOn = { ids -> groups.observeOwedOn(ids) },
            signedIn = auth.state.filter { it != AuthState.Loading }.map { it is AuthState.SignedIn },
            settings = settings.settings,
            zone = ZONE,
        )
    }

    /** The automatic card bill reminder: a notification to the person only (docs/card-bills.md 2.7). */
    val cardBillReminders: CardBillReminders by lazy {
        CardBillReminders(appContext, cardBills, cardBillReader, settings.settings, clock)
    }

    /** Settles balances from payment and money-received SMS, and Pay by UPI (docs/server.md 9.5). */
    val settlementMatcher: SettlementMatcher by lazy {
        SettlementMatcher(
            appContext, groups, expenses, database.groupExtrasDao(), signedIn = { auth.isSignedIn() }, clock = clock,
            loanMayMatch = loans::mayMatch,
            // 1.0.0 part E data (S1, spec-E.md R11): a friend with a loan either way is asked, never cleared.
            hasLoansWith = loans::hasLoansWith,
            // 1.0.0 part I (spec-I.md b10): money in that settles a balance leaves Home's question list.
            forgetIncomeAsk = settings::removeIncomeAsk,
        )
    }

    /** Asks whether money in is a friend paying back a loan (0.4.0, spec b7); never marks it by itself. */
    val lendMatcher: LendMatcher by lazy { LendMatcher(appContext, expenses, loans, clock) }

    /**
     * What runs after new SMS were read, before "Payment detected" notifications (`IncomingSmsWorker`), in this order:
     * a payment the matcher took as a repayment never reaches the auto splitter or the lending question
     * ([com.expenses.app.ingest.runNewPaymentsHooks]); the lending question comes last and claims nothing.
     */
    val newPaymentsHooks: List<NewPaymentsHook> by lazy { listOf(settlementMatcher, autoSplitter, lendMatcher) }

    /**
     * The in-app update (v0.3.3, App update): a daily check of the newest GitHub release while "Check for updates" is on,
     * and the download, check and install the person asks for. Read with the plain [httpClient]: no sign-in, nothing
     * about the person. Debug builds read a local folder instead (docs/releasing.md), never the release app.
     */
    val appUpdates: AppUpdates by lazy {
        val config = UpdateConfig(BuildConfig.UPDATE_RELEASES_URL, BuildConfig.UPDATE_CERT_SHA256)
        AppUpdates(
            context = appContext,
            config = config,
            store = UpdateStore(PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile(UPDATE_FILE) }),
            source = HttpUpdateSource(httpClient, config, dispatchers.io),
            clock = clock,
            scope = appScope,
            io = dispatchers.io,
            online = network.online,
        )
    }

    /** The current run of Review payments, kept until All sorted's Done (Undo after a restart, All sorted counts). */
    val reviewSession: ReviewSessionStore by lazy {
        ReviewSessionStore(PreferenceDataStoreFactory.create { appContext.preferencesDataStoreFile(REVIEW_SESSION_FILE) })
    }

    private val authHooks: AuthHooks = object : AuthHooks {
        override suspend fun flushOutbox(): Boolean = syncEngine.flush()

        override suspend fun clearGroupData() = localGroups.clearAll()

        override suspend fun switchAccount() {
            localGroups.switchAccount()
            push.forgetSentToken()
        }

        override suspend fun onSignedIn() {
            sync.requestSync()
            sync.schedulePeriodic()
            push.register()
        }

        override suspend fun onSignedOut() {
            sync.cancelAll()
            push.unregister()
        }

        override fun clearAppData() {
            appContext.getSystemService(ActivityManager::class.java).clearApplicationUserData()
        }
    }

    @Volatile private var lastForegroundSync = 0L

    private val _foregrounds = MutableStateFlow(0)

    /**
     * How many times the app came to the front in this process, one more on every start and return, but not when the phone
     * is turned (1.0.0 part J, S26; build/keep/v1.0.0/spec-J.md R31): Add expense looks at the day then, so a draft of
     * yesterday and its photo never stay.
     */
    val foregrounds: StateFlow<Int> = _foregrounds.asStateFlow()

    /** True from a start or return until the app leaves the front ([onBackground]). */
    private var inFront = false

    /** The app left the front: another app, the Home screen or the lock screen shows. Not called when the phone is turned. */
    fun onBackground() {
        inFront = false
    }

    /**
     * The app came to the foreground (or started), or its activity started again because the phone was turned:
     * [foregrounds] counts the first two, and on a new day old photo files go then. Then sync when signed in, at most once
     * every 30 seconds (docs/server.md 5.2). The push token is checked too, so a PUT that failed is sent again without a
     * new process; while the server accepted this token recently, that is a local read and nothing is sent. The profile is
     * read again from the server, so a change made on another phone shows, but at most once in 10 minutes (also across
     * processes).
     */
    fun onForeground() {
        if (!inFront) {
            inFront = true
            _foregrounds.update { it + 1 }
            sweepPhotosOnANewDay()
        }
        val now = clock.millis()
        if (now - lastForegroundSync < FOREGROUND_SYNC_GAP_MS) return
        lastForegroundSync = now
        appScope.launch {
            if (auth.isSignedIn()) {
                sync.requestSync()
                launch { auth.refreshProfile(onlyIfDue = true) }
                push.register()
            }
        }
    }

    // ---- 1.0.0 part A data (S1) ----

    /** Which payment notifications were already read (hashes and outcomes, never text). */
    val readNotifications: ReadNotificationRepository by lazy { ReadNotificationRepository(database.readNotificationDao()) }

    // ---- 1.0.0 part F photo core (S3, spec-F.md F2) ----

    /**
     * Reads a photo of a bill, price tag or item on this phone for Add expense (spec-F.md b5, b6): Google's ML Kit
     * through Google Play services. Making it starts nothing: ML Kit starts on the photo row's first tap
     * ([PhotoReader.prepare]). The photo and what is read from it never leave the phone.
     */
    val photoReader: PhotoReader by lazy { MlKitPhotoReader(appContext, appScope, dispatchers.default) }

    /**
     * The form's photo in the cache and the photos kept with expenses (spec-F.md b4, b9, b10), in the app's private
     * folders, never backed up or uploaded. Only the camera's one empty file is ever handed out ([PhotoFileProvider]).
     */
    val photoFiles: PhotoFiles by lazy {
        DevicePhotoFiles(
            cacheRoot = appContext.cacheDir,
            filesRoot = appContext.filesDir,
            io = dispatchers.io,
            clock = clock,
            open = { uri -> appContext.contentResolver.openInputStream(Uri.parse(uri)) },
            uriOf = { file -> PhotoFileProvider.uriOf(appContext, file) },
        )
    }

    // ---- 1.0.0 part F, the form (S14, spec-F.md F3) ----

    /**
     * The reader Add expense uses: [photoReader]. Debug builds can put a made-up reading in its place for checks on an
     * emulator, where ML Kit's models cannot be downloaded (`src/debug` `debugPhotoReader`); release builds always use
     * [photoReader].
     */
    val formPhotoReader: PhotoReader by lazy { debugPhotoReader(appContext, photoReader) }

    // ---- 1.0.0 part A ingest (S6, build/keep/v1.0.0/spec.md b2, b5) ----

    /**
     * Stores payments read from payment notifications: the SMS reader itself, with the notification parser and the
     * read-once keys. Nothing of a notification's text is kept.
     */
    val notificationIngest: NotificationIngest get() = paymentIngest

    /** What runs after a notification payment was stored: the hooks, the card bill reminders, "Payment detected". */
    val newPaymentsFollowUp: NewPaymentsFollowUp by lazy {
        NewPaymentsFollowUp(
            hooks = newPaymentsHooks,
            planCardBillReminders = { cardBillReminders.syncQuietly() },
            account = { accounts.get(it) },
            notify = { expense, account -> PaymentNotifications.show(appContext, expense, account) },
            // 1.0.0 part I (spec-I.md b3): Home's question; a notification is always read live.
            askAboutIncome = { id, arrivedAt -> settings.addIncomeAsk(id, arrivedAt) },
        )
    }

    /** The payment notification listener's work, off the main thread in [appScope]. */
    val paymentNotificationReader: PaymentNotificationReader by lazy {
        PaymentNotificationReader(
            settings.settings, notificationIngest, newPaymentsFollowUp, clock, appScope,
            isFound = { PaymentApps.isFound(appContext.packageManager, it) },
        )
    }

    // ---- 1.0.0 part G1 (W4 lane 2, the currency screens, build/keep/v1.0.0/spec-G.md b3 to b6) ----

    /**
     * The currencies the person added and the open one, for the Currency sheet and Add a currency: add, open, remove
     * with Undo, and delete what a currency holds (loans as Delete loan does, typed payments with their kept photos).
     */
    val currencies: CurrencyRepository by lazy {
        CurrencyRepository(
            settings, database.currencyDao(), expenses, loans, transactions,
            deleteKeptPhoto = { photoFiles.deleteKept(it) },
        )
    }

    // ---- 1.0.0 part F4, kept photos (S15, build/keep/v1.0.0/spec-F.md b9, b10) ----

    /**
     * The sweep at app start and on a new day: old photo cache files every time, at the start also those of splits that were
     * added, and once a day the kept photos no expense names, and the names of kept photos whose files are gone.
     */
    val keptPhotoSweep: KeptPhotoSweep by lazy {
        KeptPhotoSweep(
            files = photoFiles,
            namedPhotos = { expenses.keptPhotoNames() },
            forgetPhotos = { expenses.forgetPhotos(it) },
            lastDay = { settings.settings.first().photoSweepDay },
            rememberDay = { settings.setPhotoSweepDay(it) },
            clock = clock,
            photoForUndo = { photoForms.photoForUndo(foregrounds) },
        )
    }

    /** The open forms of Add expense that may still need a photo file, and the one Undo may bring back. */
    val photoForms: PhotoForms = PhotoForms()

    /**
     * The same sweep as the app comes to the front on another day than the last one (W12 review, questions.md BW12-11).
     * Not on the return from a form's own camera or photo picker, whose photo comes in now: asked here at once, before the
     * activity hands the form their answer. The next time the app comes to the front sweeps then.
     */
    private fun sweepPhotosOnANewDay() {
        if (photoForms.anyNeedsItsPhoto) return
        appScope.launch {
            try {
                keptPhotoSweep.runOnANewDay()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Nothing is logged: photos and their names stay on the phone and out of logs. The next time tries again.
            }
        }
    }

    // ---- 1.0.0 part G5 (S17, W9 lane 1, Home and tabs per currency, build/keep/v1.0.0/spec-G.md b5) ----

    /**
     * The switched bar Home shows after a link opened another currency (G 199), in memory only. The links set it when they
     * change the open currency (`SwitchedByLink.switched`); the switch on any other currency and Home end it.
     */
    val switchedByLink: SwitchedByLink = SwitchedByLink()

    // ---- 1.0.0 part G, links (S18, build/keep/v1.0.0/spec-G.md b5 "From outside", R15) ----

    /**
     * Sets the open currency a notification's or a link's screen needs before it opens, and tells Home's switched bar
     * (G 199, [switchedByLink]) when that changed it (questions.md BS18-6, BS17-6).
     */
    val linkCurrency: LinkCurrency by lazy {
        LinkCurrency(
            open = currencies.open,
            openCurrency = { currencies.open(it) },
            rowCurrency = { expenses.get(it)?.currency },
            onSwitched = { previous, shown, link -> link.switchedBy()?.let { switchedByLink.switched(previous, shown, it) } },
        )
    }

    /** Constants of the container. */
    companion object {
        /** The one time zone of the app: India time, where bank SMS print their dates. */
        val ZONE: ZoneId = ZoneId.of("Asia/Kolkata")

        private const val SETTINGS_FILE = "settings"
        private const val AUTH_FILE = "auth"
        private const val PROFILE_PHOTO_DIR = "profile"
        private const val REVIEW_SESSION_FILE = "review_session"
        private const val UPDATE_FILE = "app_update"
        private const val FOREGROUND_SYNC_GAP_MS = 30_000L
    }
}
