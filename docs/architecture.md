# Architecture

The contract the feature code is written against. Names and signatures here match the code; when one changes,
change this file in the same commit.

## Modules and packages

| Module / package | What lives there |
|---|---|
| `:parser` (`com.expenses.parser`) | Pure Kotlin parser. `SmsParser().parse(SmsMessage): ParseResult` for SMS and, since 1.0.0, `NotificationParser().parse(AppNotification): ParseResult` for a payment notification; `Duplicates.compare` (two reports of one payment: which to `Keep`, by their `Reporter`) and `Duplicates.keepBankCopies(List<ReadPayment>)`; `MoneySigns.currencyOf(token)`, the one table of money signs and codes, which the photo reader uses too; `ParsedPayment.moneyIn: MoneyInKind?`, what the message says money in is (salary, refund, …). See `parser/README.md`. |
| `:splits` (`com.expenses.splits`) | Pure Kotlin split maths shared with the server (docs/server.md 6): `SplitMethod`, `SplitMath.shares(method, amountMinor, inputs)`, `SplitMath.check`, `SplitMath.leftToAssign`, `Balances.nets`, `Balances.simplify`, `DirectIds.groupId` / `memberId` (UUID v5). Tests run the shared vectors (`shared/vectors`, or `server/test/vectors` while the server keeps them there). |
| `:splitwise` (`com.expenses.splitwise`) | Pure Kotlin reader of a Splitwise export for Import from Splitwise (docs/splitwise-import.md 4). No Android dependencies; it depends on `:splits` only, and the file never leaves the phone. `SplitwiseCsv.parse(bytes, truncated): SplitwiseResult` (`Ok(SplitwiseFile)` or `Refused(Refusal)`; limits `MAX_BYTES` 5 MB, `MAX_PEOPLE` 50, `MAX_ROWS` 5,000) and `SplitwiseCsv.fileHash(bytes)` (SHA-256, lowercase hex); `SplitwiseFile` (`people`, `expenses: List<SwExpense>` with `SwPart`s, `payments: List<SwPayment>`, `balancesPaise`, rows left out by currency); `ImportParts` (`items`, `clampDate`, `chunk`: at most 50 items and 30,000 bytes a part); `SplitwiseCategories.map`; `SplitwiseText.clean` (the server's text rules), `GroupNameFromFile.of`, `SplitwisePeople.preselect`. |
| `com.expenses.app.groups.*` | Splitting: API client, sign-in and session, group tables, sync, push. See docs/server.md 9.1 for the package list; only group data reaches the server. `groups.match.SettlementMatcher` and `groups.split.AutoSplitter` are two of the three `NewPaymentsHook`s (9.5 matching, 9.4 recurring rule; the third is `lend.LendMatcher`); `groups.data.RejectedChanges` keeps refused changes for "Not saved"; `groups.sync.NetworkStatus` says whether the phone is online. The hooks take `signedIn: suspend () -> Boolean`, not the `AuthRepository`, so tests pass a plain function. `groups.splitwise` turns a `SplitwiseFile` into what one import writes (`ImportPlanner`: the group, its members, expenses, settlements and the request parts; `ImportBodies`; `ImportCategories`); `GroupsRepository.importSplitwise`, `importedFile`, `observeImport` and `observeImported` are its data API (docs/splitwise-import.md 5.3). |
| `com.expenses.app.lend` | Lent and borrowed (0.4.0, borrowed since 1.0.0; docs/product.md): the tables (`LendEntities`, `LendDao`), `LendRepository` (every write of a loan or repayment, with the mark on its payment, in one transaction), `LendMath` (the pure rules: what can be lent, borrowed or pay back, placing a repayment, matching), `LendMatcher` (asks when money in looks like a friend paying back), `LendNotifications`, `LendRemind`. Nothing of it reaches the server. |
| `com.expenses.app.notify` | Payment notifications (1.0.0): `PaymentApps` (the fixed list of apps), `PaymentNotificationListener` and `PaymentNotificationReader` (what the listener does with one notification), `PostKeys` (the hashes kept instead of text), `NotificationAccess` (Android's setting). See "Reading payment notifications". |
| `com.expenses.app.photo` | Fill in from a photo (1.0.0): `PhotoReader` and `MlKitPhotoReader`, `ReceiptRules` (what a photo may fill, pure Kotlin), `PhotoFiles`, `KeptPhotoSweep`, `PhotoFileProvider`. See "Reading a photo". |
| `com.expenses.app.quickadd` | Quick add (1.0.0): `QuickAdd` (the launcher shortcut, and asking Android to add the tile) and `QuickAddTileService` (the Quick Settings tile). Both start `MainActivity` with `QuickAdd.ACTION_ADD_EXPENSE`, which carries no data. |
| `com.expenses.app.ui.screens.grouppage`, `.split`, `.settle`, `.join` | Group page and settings, the split flow, settling up, Join group. Each registers its routes from its own `*Nav.kt` (docs/groups-build-plan.md lists who owns which file). |
| `com.expenses.app.ui.screens.splitwise` | Import from Splitwise and Group imported (design 02-everyday/28 to 31 and 133 to 141; docs/splitwise-import.md 5.6, 5.7): `ImportSplitwiseScreen` / `ImportSplitwiseViewModel` / `ImportUiState`, `GroupImportedScreen` / `GroupImportedViewModel`, `PickedFile` and `readPicked` (the picked document, read once into memory), and `SplitwiseNav.kt`. |
| `com.expenses.app.ui.screens.signin` | Sign in, Sign in (could not sign in), Your name (after sign-in), the Google button, and `SignInNav.kt`. The debug-only `DevSignInEntry` lives in `src/debug` (an empty one in `src/release`). |
| `com.expenses.app` | `ExpensesApplication` (makes the `AppContainer`), `MainActivity` (single activity, notification deep link). |
| `com.expenses.app.di` | `AppContainer`, `AppDispatchers`, `appViewModelFactory`, `appViewModel`, `CreationExtras.appContainer()`. |
| `com.expenses.app.data.model` | Room entities and read models: `Account`, `Expense`, `CardBill`, `ReviewItem`, `ReadSms`, `ReadNotification`, `CategoryRule`, enums, `ExpenseWithAccount`, `DayExpenses`, `CategoryTotal`, `ReadCounts`, `FoundAccount`; `OpenCurrency` (the currency shown and the ones added). |
| `com.expenses.app.data.category` | `Category` enum, `CategoryGuesser`, `TypedWords` (more words, for text typed in Add expense only), `CustomCategory` and `CategoryChoice`, `IncomeRules` (the person's rules for a payer of money in). |
| `com.expenses.app.data.income` | Income (1.0.0), pure Kotlin where it can be: `IncomeAsk` (what counts by itself, and what Home asks about), `MoneyInRead` and `MoneyInSource` (what is known of money in when it is stored), `IncomeBefore` (what Undo puts back), `MoneyInHints` (reads a kept SMS again for the sheet), `OwnAccount` (a payer that looks like the person). |
| `com.expenses.app.data.db` | `AppDatabase`, `TimeConverters`, DAOs (`Daos.kt`). Only repositories use DAOs. |
| `com.expenses.app.data.repository` | `ExpenseRepository`, `CustomCategoryRepository` (the person's own categories, 0.3.3), `CurrencyRepository` (add, open, remove and delete a currency, 1.0.0), `AccountRepository`, `CardBillRepository`, `ReviewRepository`, `ReadSmsRepository`, `ReadNotificationRepository`, `TransactionRunner`. |
| `com.expenses.app.data.settings` | `SettingsRepository`, `AppSettings`, `TrackingMode` (DataStore Preferences); `ReviewSessionStore` (the current run of Review payments, ids only: see "Review payments and bulk Add"). |
| `com.expenses.app.ingest` | What both readers share: the interfaces `SmsInbox`, `InboxSms`, `IngestPipeline`, `IngestResult`, `NotificationPost` and `NotificationIngest`; `NewPaymentsHook` (what runs after new payments were read, before "Payment detected" notifications) and `runNewPaymentsHooks` (in order; each hook sees only what earlier hooks did not handle, so a repayment the matcher took is never also split); `NewPaymentsFollowUp` (the steps after a read, one list for SMS and notifications). |
| `com.expenses.app.sms` | The Android side of ingestion; SMS text passes through here and is never logged or sent. `AndroidSmsInbox` (the phone's inbox, read page by page), `SmsIngestPipeline` (the `IngestPipeline` and the `NotificationIngest`: parse, de-duplicate, store), `SmsScanner` and `ScanWorker` (the onboarding scan and "add older payments"), `SmsReceivedReceiver` and `IncomingSmsWorker` (a new SMS, and catching up from the last scan), `SmsWork` (the quiet notification the two workers show while reading, where expedited work runs as a foreground service), `PaymentNotifications` and `PaymentActionReceiver` ("Payment detected" with Add, Split and Ignore), `ParserRulesCleanup` (once per version of the parser's rules, removes untouched rows read from SMS that the current rules no longer count, and counts salaries read before 1.0.0 as income; see its KDoc). |
| `com.expenses.app.ui.theme`, `ui.components`, `ui.icons`, `ui.format` | Design tokens, shared components, icons, `formatMoney(minor, currency)` with `CurrencyInfo` (sign, decimals, grouping, names) and `spokenMoney` for screen readers, `formatRupees` only where money is in rupees by rule (`BuildRulesTest` keeps the list), `PayeeWording` ("₹450 at Swiggy", "₹350 to Ramesh", "₹350 for Auto to station"), `PayeeKinds` (a person, a shop or a company). Reuse; never re-implement a component inline. `PageFrame` is the frame of a full screen (top bar, scrolling body, footer); `ChoiceDialog` the design's confirm dialog (icon, title, body, two choice pills); `BottomSheet` the design's sheet; `Banner` the banner at the top of a body (02-everyday/03 offline, 40 someone joined with Undo, 41 join undone); `PlaceholderCard` and `PlaceholderRow` the grey loading shapes of 22 (Groups tab and Group page). |
| `com.expenses.app.ui.nav` | Routes (`Routes.kt`), `AppNavHost`, `openTab`, `openAdd` and `returnToTab` (into the Add tab and back), `finishOnboarding`, `mainTab`, `isCurrent`, `leave`, `rememberNavigateOnce`; `AppLink` and `openLink` (screens opened from notifications and pay links), `LinkCurrency` (the currency a link opens in), `PayLinks`; `SignInGate` (Sign in first, then the screen). |
| `com.expenses.app.ui.time` | `minuteTicks(clock)` and `Flow<Instant>.months(clock)`: "now" every minute, so screens that show the month or "5 min ago" stay right while open. |
| `com.expenses.app.ui.state` | `SavedStateHandle.keepForm(scope, form) { }`: keeps typed form fields across process death. |
| `com.expenses.app.ui.shell` | `AppRoot`, `AppRootViewModel`, `MainScaffold`. |
| `com.expenses.app.ui.screens.<feature>` | One package per feature: screen composables, `UiState`, `Event`, `ViewModel`, samples, and the feature's `*Nav.kt`. |

Gradle: Room 2.8.5 with KSP (schema exported to `app/schemas`; database version 11, see `AppDatabase`), DataStore
Preferences, WorkManager, OkHttp, Credential Manager with Google ID, Firebase Messaging (no google-services plugin),
ML Kit's text recognition and image labelling through Google Play services (the models are downloaded by Google Play
services and are not in the APK), Navigation Compose with kotlinx.serialization routes. The task
`check<Variant>NoCameraPermission` fails a build whose merged manifest asks for `CAMERA`. Unit tests use JUnit 4,
kotlinx-coroutines-test and Robolectric (for Room in memory). Versions only in `gradle/libs.versions.toml`.

## Data model

All amounts are `Long` minor units of the row's own currency (paise for INR; yen has none). Times are
`java.time.Instant` (stored as epoch millis), dates `LocalDate` (stored as epoch days). Enums are stored by name:
never rename an enum constant. `Direction`, `InstrumentType` and `Channel` are the parser's enums.

### `Account` (table `accounts`)

| Field | Type | Notes |
|---|---|---|
| `id` | `Long` | auto |
| `bank` | `String?` | parser's bank display name ("HDFC Bank") |
| `type` | `AccountType` | `BANK_ACCOUNT, CREDIT_CARD, DEBIT_CARD, WALLET, UPI_ID, OTHER`; `AccountType.from(InstrumentType)` |
| `last4` | `String?` | as printed |
| `upiId` | `String?` | the person's own UPI ID for `UPI_ID` accounts |
| `displayName` | `String?` | person's rename; null shows `bank` |
| `tracked` | `Boolean` | default true; switched off hides its DETECTED payments |
| `firstSeenAt` | `Instant` | |

Index `(bank, type, last4)`. Matching treats null = null.

### `Expense` (table `expenses`)

| Field | Type | Notes |
|---|---|---|
| `id` | `Long` | auto |
| `amountMinor` | `Long` | whole payment, positive |
| `currency` | `String` | ISO 4217 code, default `"INR"` (`Expense.INR`); never converted |
| `direction` | `Direction` | `DEBIT` money out, `CREDIT` money in |
| `counterparty` | `String?` | "Swiggy" |
| `counterpartyVpa` | `String?` | other side's UPI address |
| `category` | `Category` | |
| `occurredAt` | `Instant` | printed date, else SMS time, else entry time |
| `source` | `ExpenseSource` | `SMS`, `MANUAL`, `GROUP` (a mirror of a group expense someone else paid; docs/server.md 9.4) |
| `status` | `ExpenseStatus` | `DETECTED`, `ADDED`, `IGNORED`, and three set aside, listed but counted nowhere: `LENT` (0.4.0: lent to a friend; its loan in `lend_loans` remembers the status before), `GAVE_BACK` (1.0.0: gives back money borrowed; its parts in `lend_repayments` remember it) and `MOVED` (1.0.0: moved to another currency) |
| `paidWith` | `PaidWith` | `CASH, UPI, CARD, BANK_TRANSFER, WALLET, ATM, OTHER`; `PaidWith.from(Channel)` |
| `accountId` | `Long?` | FK `accounts.id`, `SET NULL` on delete |
| `referenceId` | `String?` | UPI ref / RRN |
| `smsId` | `Long?` | SMS provider `_id`; unique together with `smsReceivedAt` (the provider reuses the id of a deleted newest message) |
| `smsSender` | `String?` | |
| `smsReceivedAt` | `Instant?` | for the 15 minute duplicate window |
| `originalMessage` | `String?` | SMS text for Expense detail's "original message" (on phone only); null once IGNORED and for payments of an untracked account |
| `note` | `String?` | |
| `myShareMinor` | `Long` | defaults to `amountMinor`; the person's share for later splitting |
| `scope` | `ExpenseScope` | `ME` (default), `FAMILY` |
| `lowConfidence` | `Boolean` | parser confidence was LOW: ask the person to check |
| `groupExpenseId` | `String?` | the group expense this row is linked to (version 2); unique. The month rule is unchanged: a split payment counts `myShareMinor` = the person's share |
| `familyExpenseId` | `String?` | the family expense this payment is shared as (version 6; docs/family.md 7); only the payer's own row; unique. Set exactly while the row is shared: `FAMILY`, `ADDED`, a rupee debit, not split, and a family is on the phone. The month rule is unchanged: it counts in full (`myShareMinor = amountMinor`) |
| `paysCardLast4` | `String?` | the last digits of the credit card whose bill this bank debit pays, as the SMS prints them (version 8; docs/card-bills.md D27); set at ingest from the parser's `paysCardLast4`, with the category Card bill. Kept when the row is ignored |
| `billMatchUndone` | `Boolean` | default `false` (version 8): the person tapped Undo on Home's "Bill marked as paid", so this payment pays no bill (D29) |
| `customCategoryId` | `Long?` | the person's own category (version 9; below), with `category` its fallback `OTHER` |
| `notificationApp` | `String?` | the package of the app whose notification reported this payment (version 11); null for an SMS, a typed or a group row, and cleared when the bank's SMS takes the row over |
| `photoFile` | `String?` | the file name of the photo kept with it, in `filesDir/expense-photos/` (version 11) |
| `movedTo` | `String?` | the currency a rupee payment was moved to (version 11; status `MOVED`) |
| `statusBeforeMove` | `ExpenseStatus?` | the status "Not moved" puts back (version 11) |

Indices: `(status, occurredAt)`, `(occurredAt)`, `(accountId)`, `(direction, amountMinor, smsReceivedAt)`,
`(referenceId)`, unique `(smsId, smsReceivedAt)`, `(smsReceivedAt)`, unique `(groupExpenseId)`, unique
`(familyExpenseId)`, `(customCategoryId)`.

A payment read from a notification is an `SMS` row too (`source` says "read by the phone"): `smsReceivedAt` is when it
was posted, `smsSender` the app's package, and it has no `smsId` and no text. Ask `notificationApp`, not `smsSender`,
where it came from.

The group tables (`grp_*`, version 2) are listed in docs/server.md 9.3. Version 1 to 2 is Room's automatic migration
(new tables and one nullable column); version 2 to 3 adds `grp_groups.ownerMemberId`, `grp_members.joinedAt`,
`undoUntil` and `placeName`, and the table `grp_rejected` (automatic too); version 3 to 4 adds the table
`grp_link_priors` (how a payment was before a split linked it, docs/server.md 9.4); version 4 to 5 adds the table
`grp_imports` (the Splitwise imports made on this phone, docs/splitwise-import.md 5.1) and the outbox kind `IMPORT`,
which is stored by name and so changes no column; version 5 to 6 (Family, docs/family.md 6.1) adds
`expenses.familyExpenseId` with its unique index, `category_rules.scope`, and the group kind `FAMILY` (stored by
name); version 6 to 7 (card bill reminders, docs/card-bills.md D8) adds `card_bills.remindedAt`; version 7 to 8 (card
bills marked as paid, docs/card-bills.md D27 to D29) adds `card_bills.markedPaidOn`, `expenses.paysCardLast4` and
`expenses.billMatchUndone` (default 0); version 8 to 9 (categories of the person's own, 0.3.3) adds the table
`custom_categories`, `expenses.customCategoryId` with an index and `category_rules.customCategoryId`; version 9 to 10
(money lent to friends, 0.4.0, docs/product.md "Lent to friends") adds the tables `lend_people`, `lend_loans` and
`lend_repayments` (`lend/LendEntities.kt`) and the status `LENT` (stored by name); version 10 to 11 (1.0.0) adds the
table `read_notifications`, `expenses.notificationApp`, `photoFile`, `movedTo` and `statusBeforeMove`,
`lend_loans.direction` (default `LENT`), `currency` (default `INR`) and `fromDebitId`, `lend_repayments.priorStatus`,
and the statuses `GAVE_BACK` and `MOVED` (stored by name). The income categories are names in `expenses.category` and
`category_rules.category`, so they change no column. All ten are `AutoMigration`s (`AutoMigration(from = 10, to = 11)`
is the newest), tested by `DatabaseMigrationTest` from the exported schemas (`app/schemas/.../1.json` to `11.json`).
The database is at version 11.

Read models: `ExpenseWithAccount(expense: Expense, account: Account?, customCategory: CustomCategory? = null)`,
`DayExpenses(date: LocalDate, expenses: List<ExpenseWithAccount>, spentMinor: Long)`,
`CategoryTotal(category: Category, count: Int, totalMinor: Long, custom: CustomCategory? = null)`,
`FamilyLink(id: Long, familyExpenseId: String)`.

Categories of the person's own (0.3.3): `data.category.CustomCategory(id, name, icon)` (table `custom_categories`;
`icon` is a key of `CustomCategoryIcons`), and `CategoryChoice(category: Category, customId: Long? = null)`, one value
for "a built-in category, or one of the person's own with the fallback Other" (`encode()` "FOOD" or "custom:12" for
routes and saved state, `decode`). An expense or rule in one of the person's own stores `category = OTHER` and its
`customCategoryId`; only `category` ever leaves the phone. `Expense.withCategory(category)` is how group and family
data put a built-in category on a row: the same category keeps the own one, another takes it off.

### Loans (tables `lend_people`, `lend_loans`, `lend_repayments`)

`LendPerson(name, personKey unique, createdAt)`: one friend, whichever way the money went. `Loan(personId,
amountMinor, lentOn, note?, expenseId? unique, priorStatus?, createdAt, direction, currency, fromDebitId?)`:
`direction` is `LoanDirection.LENT` or `BORROWED`; `expenseId` is the payment lent, or the money in borrowed (which
stays `ADDED`), and null for a loan typed by hand; `fromDebitId` marks a lent loan made from what a paying-back
payment paid over. `LoanRepayment(loanId, amountMinor, paidOn, creditExpenseId?, createdAt, priorStatus?)`: money that
came back or was given back. `creditExpenseId` is the payment it came from: money in for a lent loan, and in spite of
its name a payment out (`GAVE_BACK`) for a borrowed one, whose status before is `priorStatus`. No foreign key points
at `expenses`, so that table is never rebuilt. Lists and totals of loans take a direction and a currency, so the two
sides and two currencies are never added together.

### `CardBill` (table `card_bills`)

`id`, `accountId: Long?` (FK, cascade), `bank: String?`, `cardLast4: String?`, `totalDueMinor: Long`,
`minimumDueMinor: Long?`, `dueDate: LocalDate?`, `receivedAt: Instant`, `smsId: Long?`, `remindedAt: Instant?`
(version 7: when the automatic reminder was posted; a bill is reminded at most once), `markedPaidOn: LocalDate?`
(version 8: the day the person tapped "Mark as paid"; "Not paid yet" clears it; docs/card-bills.md D28); unique
`(smsId, receivedAt)`. Never spending.

### `ReviewItem` (table `review_items`)

`id`, `smsId: Long`, `sender: String`, `body: String`, `receivedAt: Instant`, `hint: String?`,
`resolved: Boolean`; unique `(smsId, receivedAt)`. `body` is cleared to `""` when resolved.

### `ReadSms` (table `read_sms`)

`smsId: Long`, `receivedAt: Instant`, `sender: String` (primary key: all three), `readAt: Instant`,
`outcome: ReadOutcome` (`PAYMENT, CARD_BILL, REVIEW, DUPLICATE, SKIPPED`, and `PAYMENT_UNSURE` and `UNREADABLE`, which
only a notification gets). No text. A message is named by `SmsKey(smsId, receivedAt, sender)`: the SMS provider gives the id of a deleted
newest message to the next one, and new ids after an SMS restore, so the id alone is not enough.
`ReadCounts(byOutcome)` gives `total`, `used` (PAYMENT + CARD_BILL + REVIEW) and `notStored`.

### `ReadNotification` (table `read_notifications`, version 11)

`packageName: String`, `postKey: String` (primary key: both), `slotKey: String`, `factsKey: String?`,
`postedAt: Instant`, `readAt: Instant`, `outcome: ReadOutcome`; index `(packageName, slotKey, postedAt)`. One row for
every notification of a listed app that was read, so none is read twice. No text and no Android key: `PostKeys` makes
the three keys as SHA-256 hashes (the first 32 characters), because a notification's key can hold an account name.
`postKey` names this one post, `slotKey` the place in the shade it updates, `factsKey` what was read from it (null
when nothing was). `PAYMENT_UNSURE` is a payment stored from an email or an alert that is not plain: the row that names
its app and post time (`notificationApp`, `smsReceivedAt`) could only ask so far, so a sure report of it may still act.

### `CategoryRule` (table `category_rules`)

`merchantKey: String` (primary key, `CategoryGuesser.merchantKey(name)`), `category: Category`, `scope: ExpenseScope?`
(version 6; null: the rule says nothing about Just me or Family). Made by "Do this every time" on Add to expenses,
which remembers the scope chosen there ("Swiggy is always Food · Family"); a new payment to that merchant waits with
the scope pre-selected (`SmsIngestPipeline` sets it from `guessScope`), and is never added without a tap
(docs/family.md 8.5). The key is the payee as the app shows it: the name, else the UPI ID of a payee the SMS named
only by it (0.3.3). `guessCategory` and `guessScope` look up the name's rule first, then the UPI ID's.

The rules for a payer of money in (1.0.0) live in the same table under their own keys (`IncomeRules`):
`income:<merchantKey>` with an income category for "Every time from …", or with `OTHER` for "never by itself"; and
marks for one row, `income:row:<id>` (the person took it out, so no later report counts it again), `income:back:<id>` (they said it is no
friend paying back), `income:edited:<id>` (they edited it or chose its category, so no later report acts by itself) and
`income:read:<id>:<payer>` (the payer as it was read, once the person changed "From"). A category rule for a payment
and a rule for a payer never meet.

### `Category`

`enum class Category(val icon: AppIcon, @StringRes val label: Int, @StringRes val examples: Int)`, in Choose category
order: `FOOD` (Food), `GROCERIES` (Cart), `TRAVEL` (Car), `RENT_AND_BILLS` (Home), `SHOPPING` (Bag), `FUN` (Film),
`MEDICAL` (Medical), `CARD_BILL` (Card), `OTHER` (Plus), and since 1.0.0 the five of income: `SALARY` (Bank),
`POCKET_MONEY` (Heart), `GIFT` (Gift), `INTEREST` (Sprout), `OTHER_INCOME` (Sparkle). `Category.spending` and
`Category.income` are the two lists screens offer; `isIncome`, `countsAsSpending` (false for a card bill payment and
for income) and `forGroups` (an income category is `OTHER` for a group) say what one may do. Strings in
`strings_category.xml`, the income ones in `strings_income.xml`.

`CategoryGuesser.guess(counterparty: String?, vpa: String? = null): Category` matches whole-word keywords in the
order Card bill, Groceries, Fun, Food, Travel, Rent and bills, Medical, Shopping (so "Swiggy Instamart" is Groceries,
"Amazon Prime Video" is Fun and "Amazon Pharmacy" is Medical), then tries the VPA, else `OTHER`. Text typed in Add
expense that matches none is read by `TypedWords` too ("Dinner" is Food, "auto" is Travel); a payee's name never is.

## Month rule

A month's spending (Home "Spent in November", Expense added "November so far", Month view) is the sum of
`myShareMinor` over expenses with `status == ADDED`, `direction == DEBIT`, a category that counts as spending (not a
card bill payment), `currency` exactly the open one (rupees until another is opened) and `occurredAt` in the month in
India time (`AppContainer.ZONE`, the zone of `AppContainer.clock` and of the parser, so a date-only SMS falls in the
same month whatever zone the phone is set to). DETECTED, IGNORED and the set-aside statuses never count. Credits
(refunds, cashback, money received) are listed (latest, by day) but never count and never reduce the total. FAMILY
expenses still count in the person's own month.

**Currencies** (1.0.0, `OpenCurrency`). A row's home currency is its own when the person added that currency, else
rupees. A row is listed under its home currency and counted only in its own, so a card payment in dollars is listed
under rupees, not counted, until US dollars are added; then it is listed and counted there. Nothing about the row
changes. ViewModels pass the open currency to every list and total. Background readers (the notifications, the hooks,
What we've read, the onboarding scan) pass none and see every currency, so opening another one never posts or cancels
a notification. A screen is whole in one currency: its ViewModel reads what must agree together, or keeps the last
whole state until every part is of the same currency (`WholeInOneCurrencyTest`).

**Income** (1.0.0, one rule in `Daos.kt`, `COUNTED_INCOME_E`). A month's income is the sum of `amountMinor` over money
in that is ADDED, in one of the five income categories, in exactly the open currency, into no account or a tracked
one, and neither a borrowed loan's money in nor a repayment's. The same rule decides whether a row looks like income.
It is never part of spending, Family, Statistics or the CSV.

The family month (Home's Family side with a family, Month view (Family); docs/family.md rule 5) is a different sum:
every family expense of the month that is not deleted, at its full amount, by its India date (`grp_expenses`
of the `FAMILY` group, `FamilyRepository.observeMonth`). The person's own family expenses also count in their own
month as above; a partner's never become a personal row.

## Repository APIs

Reads return `Flow` (re-emits on change); writes are main-safe `suspend` functions. Never call DAOs from features.

### `ExpenseRepository`

```kotlin
// Totals: one currency, rupees by default (OpenCurrency.Rupees).
fun observeMonthTotal(month: YearMonth, currency: OpenCurrency = Rupees): Flow<Long>
fun observeCategoryTotals(month: YearMonth, currency: OpenCurrency = Rupees): Flow<List<CategoryTotal>>    // counted spending, largest first
fun observeNotCountedTotals(month: YearMonth, currency: OpenCurrency = Rupees): Flow<List<CategoryTotal>>  // card bill payments
fun observeMonthIncome(month: YearMonth, currency: OpenCurrency = Rupees): Flow<Long>
fun observeIncomeTotals(month: YearMonth, currency: OpenCurrency = Rupees): Flow<List<CategoryTotal>>
fun observeIsIncome(id: Long, currency: String): Flow<Boolean>
// Lists: what the open currency lists, or every currency with none given.
fun observeMonth(month: YearMonth, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>>          // ADDED, debits and credits (not credits of untracked accounts), newest first
fun observeByDay(month: YearMonth, currency: OpenCurrency? = null): Flow<List<DayExpenses>>                 // newest day first
fun observeAddedBetween(from: LocalDate, to: LocalDate, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>>  // Statistics
fun observeLatest(limit: Int, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>>               // ADDED, newest first, not credits of untracked accounts
fun observeIgnored(limit: Int, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>>              // IGNORED, newest first
fun observeSetAsideMonth(month: YearMonth, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>>  // LENT, GAVE_BACK, MOVED
fun observeLatestSetAside(limit: Int, currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>>
fun observeDetected(currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>>                         // DETECTED of tracked/unknown accounts, newest first
fun observeWaiting(currency: OpenCurrency? = null): Flow<List<ExpenseWithAccount>>                          // DETECTED debits of tracked/unknown accounts, oldest first (Home card, Review payments)
fun observe(id: Long): Flow<ExpenseWithAccount?>
suspend fun get(id: Long): Expense?
suspend fun insert(expense: Expense): Long                                  // throws SQLiteConstraintException on a repeated smsId
suspend fun add(id: Long, category: Category, scope: ExpenseScope = ME, note: String? = null, alwaysThisCategory: Boolean = false,
                customCategoryId: Long? = null)
suspend fun ignore(id: Long)                                                // IGNORED, and originalMessage cleared
suspend fun undoAdd(id: Long)                                               // back to DETECTED
suspend fun addWaiting(ids: Collection<Long>): List<Long>                   // one transaction; each keeps its category; only rows still DETECTED debits; returns ids added
suspend fun ignoreWaiting(ids: Collection<Long>): List<Long>                // one transaction; IGNORED and originalMessage cleared; returns ids ignored
suspend fun backToWaiting(ids: Collection<Long>): List<Long>                // Undo on Review payments: decided SMS payments back to DETECTED; returns ids restored
suspend fun editWaiting(id: Long, payee: String?, category: Category, scope: ExpenseScope, note: String?,
                        alwaysThisCategory: Boolean, customCategoryId: Long? = null): Boolean   // Edit details on Review payments; stays DETECTED
suspend fun setCategory(id: Long, category: Category, customCategoryId: Long? = null)   // a built-in one clears the own one
suspend fun setCategories(changes: Map<Long, CategoryChoice>)               // "Move all" and its Undo, one transaction
suspend fun olderToSamePayee(expense: Expense): List<OwnPayment>
suspend fun update(expense: Expense)
suspend fun delete(id: Long)                                                // with its kept photo
suspend fun removePhoto(id: Long): Boolean
suspend fun addManual(amountMinor: Long, counterparty: String?, category: Category, occurredAt: Instant = now,
                      paidWith: PaidWith = CASH, note: String? = null, scope: ExpenseScope = ME,
                      customCategoryId: Long? = null, currency: String = INR, photoFile: String? = null,
                      direction: Direction = DEBIT): Long                   // CREDIT for income typed by hand
suspend fun markLent(id: Long, added: Set<String>): ExpenseStatus?          // the status before, or null when it cannot be lent; undone by unmarkLent(id, prior)
suspend fun markGaveBack(id: Long, added: Set<String>): ExpenseStatus?      // the same for a payment that gives back; unmarkGaveBack(id, prior)
suspend fun markMoved(id: Long, to: String): ExpenseStatus?                 // "Moved to US dollars"; undone by unmarkMoved(id)
suspend fun incomeRefusal(id: Long, added: Set<String>): IncomeRefusal?     // why it cannot be counted as income, or null
suspend fun countAsIncome(id: Long, category: Category, everyTime: Boolean, added: Set<String>, readPayer: String? = null): IncomeBefore?
suspend fun notIncome(id: Long, dontCountByItself: Boolean, readPayer: String? = null): IncomeBefore?
suspend fun answerNotIncome(id: Long): IncomeBefore?                        // "Not income" on Home's question
suspend fun undoIncome(before: IncomeBefore)                                // the category, the scope and the payer rules as they were
suspend fun clearIncome(id: Long): Boolean                                  // a settle-up claimed this money in
suspend fun incomeAskStands(id: Long, added: Set<String>): Boolean          // whether Home may still ask about it
suspend fun incomeRuleFor(name: String?, vpa: String? = null): Category?    // the payer's rule; OTHER for "never by itself"
suspend fun findPossibleCopies(direction: Direction, amountMinor: Long, currency: String, receivedAt: Instant,
                               referenceId: String?, window: Duration = 15 min): List<Expense>
suspend fun guessCategory(counterparty: String?, vpa: String? = null): Category   // rules first, then CategoryGuesser; Other for an own one
suspend fun guessChoice(counterparty: String?, vpa: String? = null): CategoryChoice   // the same, with the rule's own category
suspend fun guessTyped(text: String): CategoryChoice   // text typed in Add expense: rules first, then TypedWords
suspend fun rememberCategory(counterparty: String, category: Category, scope: ExpenseScope? = null)  // null keeps the rule's scope
suspend fun rememberCategory(counterparty: String, choice: CategoryChoice, scope: ExpenseScope? = null)
suspend fun guessScope(counterparty: String?, vpa: String? = null): ExpenseScope   // the rule's scope, else ME (pre-selected only)
suspend fun deleteSmsBefore(before: Instant)                                // onboarding scan restarted from a later day; every currency, notifications too
```

`add(..., alwaysThisCategory = true)` remembers the category and the chosen scope. `added` is the currencies the
person added (`OpenCurrency.added`). Every write that can change whether a payment is shared in the family month
(`add`, `addWaiting`, `ignoreWaiting`, `backToWaiting`, `ignore`, `undoAdd`, `setCategory`, `update`, `addManual`, the
marks for lent, giving back and moved, the income ones, `editWaiting` and `setCategories`) tells
`PersonalChangeListener.onChanged(ids)` inside its own transaction, and `delete` and `deleteSmsBefore` tell
`onDeleting(rows)` before rows go. The app's listener is `FamilyLinker` (constructor parameter
`personalChanges: () -> PersonalChangeListener`, default no-op). Loans are written through `LendRepository` only,
which calls the marks above inside its own transaction.

### `CurrencyRepository`

```kotlin
val open: Flow<OpenCurrency>                                  // the open currency and the added ones
fun observeUse(): Flow<Map<String, CurrencyUse>>              // what each currency holds, for the Currency sheet
suspend fun open(code: String): Boolean
suspend fun add(code: String): Boolean                        // adds it and opens it
suspend fun remove(code: String): RemoveOutcome               // only from the list, when nothing in it would be lost
suspend fun putBack(code: String)                             // Undo of remove
suspend fun delete(code: String, told: CurrencyUse? = null): DeleteOutcome  // with what was typed in it and its loans
```

The codes live in `SettingsRepository`; the rows stay in `expenses`. A row the phone read (SMS or notification) is
never deleted with a currency: it is listed under rupees again. `told` is what the dialog said would go: when that
changed meanwhile nothing is deleted (`DeleteOutcome.Changed`) and the person is asked again. Rupees are always there.

### Family (`groups/data`, docs/family.md 6 to 8)

A family is a group of kind `GroupKind.FAMILY` in the `grp_*` tables. `FamilyLinker` keeps the family month in step
with the person's own payments (eligibility, the fields sent, entry points, refusals; run inside the caller's
transaction); `MirrorWriter.sync` hands family expenses to `FamilyLinker.applyStored`; `SyncEngine` reconciles before
each push and after each pull; `LocalGroupData.removeGroup` unlinks a family's rows (they keep the Family tag) and
`switchAccount` unlinks every row; sign-out keeps the links. `GroupsRepository` never shows a family (Groups, Friends,
totals, split labels, known people, stored groups, balances), and `avatarColorsOf` puts a family after every group so
it changes no other colour (its placeholder takes none).

```kotlin
// FamilyRepository (AppContainer.family)
fun observeFamily(): Flow<FamilyInfo?>                    // null: no family; FamilyInfo.state WAITING / ALONE / TOGETHER, load
fun observeMonth(month: YearMonth): Flow<FamilyMonth?>    // null: no family; totals, people (me first, ₹0 rows), top 2 categories, latest 5, all rows
fun observeShareableEarlier(): Flow<Int>                  // "Your 12 Family expenses on this phone are shared too."
suspend fun create(name: String): FamilyResult<String>    // online; Ok(groupId), Offline, SignedOut, AlreadyInFamily, Failed(code)
suspend fun inviteLink(): FamilyResult<String>            // online; re-adds the placeholder if none; 7-day link renewed after 3 days
suspend fun join(token: String, familyName: String): FamilyResult<String>  // online; the family shows LOADING at once
suspend fun rename(name: String)                          // queued
suspend fun removePartner(memberId: String): ActionResult // online; owner only
suspend fun cancelInvite(memberId: String): ActionResult  // online
suspend fun leave(): ActionResult                         // online; rows unlinked, keep the Family tag
```

`AppContainer.homeView: MutableStateFlow<HomeView>` is the side of Home's Me / Family toggle, app-scoped so other
screens can open Home on the Family side.

### `AccountRepository`

```kotlin
fun observeAll(): Flow<List<Account>>                                       // oldest first
fun observe(id: Long): Flow<Account?>
suspend fun get(id: Long): Account?
suspend fun findOrCreate(bank: String?, type: AccountType, last4: String?, upiId: String? = null): FoundAccount
    // CREDIT_CARD with a known bank and last4 upgrades a stored OTHER account of that bank and last4 in place
    // (same id, so payments, bills and labels follow); a known type is never changed back
    // not when that bank also has a BANK_ACCOUNT or DEBIT_CARD with the same last4: then a new CREDIT_CARD is made
suspend fun setTracked(id: Long, tracked: Boolean)
suspend fun rename(id: Long, name: String?)                                 // blank or null goes back to the bank name
suspend fun deleteUnused()                                                  // accounts no payment or bill refers to
```

### `CardBillRepository`

```kotlin
suspend fun upsert(bill: CardBill): Long        // replaces the bill of the same bank + cardLast4 + dueDate; a bill with
                                                // no due date, or with neither bank nor card, is always a new row. A
                                                // replaced bill keeps the earlier SMS's receivedAt and smsId, and
                                                // remindedAt; amounts and account come from the later SMS, in
                                                // whichever order they are stored (D7)
suspend fun get(id: Long): CardBill?
fun observe(id: Long): Flow<CardBill?>
suspend fun all(): List<CardBill>
suspend fun setRemindedAt(id: Long, at: Instant)
suspend fun deleteBefore(before: Instant)
fun observeAll(): Flow<List<CardBill>>
fun observeDueFrom(from: LocalDate): Flow<List<CardBill>>
fun observeForAccount(accountId: Long): Flow<List<CardBill>>
```

### `ReviewRepository`

```kotlin
fun observeOpen(): Flow<List<ReviewItem>>
fun observeOpenCount(): Flow<Int>
suspend fun get(id: Long): ReviewItem?
suspend fun add(item: ReviewItem): Long
suspend fun resolve(id: Long)                   // resolved = true, body cleared
suspend fun deleteBefore(before: Instant)
```

### `ReadSmsRepository`

```kotlin
suspend fun alreadyRead(messages: Collection<SmsKey>): Set<SmsKey>   // id, arrival time and sender must all match
suspend fun markRead(entries: List<ReadSms>)    // first outcome wins
suspend fun forgetBefore(before: Instant)
fun observeCounts(): Flow<ReadCounts>
```

### `ReadNotificationRepository`

```kotlin
suspend fun wasRead(packageName: String, postKey: String): Boolean
suspend fun wasReadAt(packageName: String, slotKey: String, postedAt: Instant): Boolean   // the same post, read by an older parser
suspend fun repostOf(packageName: String, slotKey: String, factsKey: String?, after: Instant): ReadNotification?
suspend fun isUnsureAt(packageName: String, postedAt: Instant): Boolean   // the payment stored from that post may only ask
suspend fun record(row: ReadNotification)
fun observeCounts(): Flow<Map<ReadOutcome, Int>>              // what the Payment notifications page says it found
```

### `TransactionRunner`

`suspend fun <T> run(block: suspend () -> T): T` runs repository writes as one Room transaction (nestable).

### `SettingsRepository`

```kotlin
val settings: Flow<AppSettings>
suspend fun setUserName(name: String)           // trimmed; blank removes it
suspend fun setTrackingMode(mode: TrackingMode) // SMS or MANUAL
suspend fun setTrackingStart(at: Instant)
suspend fun setLastScan(at: Instant)
suspend fun setTheme(choice: ThemeChoice)       // SYSTEM (follow the phone), LIGHT or DARK
suspend fun setRemindersOn(on: Boolean)
suspend fun markSmsAsked()                      // the person said no to Android's SMS dialog
suspend fun completeOnboarding()
// Since 1.0.0:
suspend fun setQuickTileAdded(added: Boolean)
suspend fun dismissSmsCutNote()                 // "Got it" on Home's note about small payments
suspend fun setPaymentNotificationsOn(on: Boolean, now: Instant)
suspend fun setPaymentNotificationAppOff(packageName: String, off: Boolean, now: Instant)
suspend fun setPhotoSweepDay(day: LocalDate)
suspend fun setCurrentCurrency(code: String)    // both through CurrencyRepository only
suspend fun setCurrencies(codes: Set<String>)
val incomeAsks: Flow<List<IncomeAskEntry>>      // Home's question list: ids of money in and when it arrived, newest first
suspend fun addIncomeAsk(expenseId: Long, arrivedAt: Instant)
suspend fun removeIncomeAsk(expenseId: Long)
suspend fun pruneIncomeAsks(now: Instant)       // at each start: questions older than 30 days
suspend fun rememberAddedForm(typedAt: Long, expenseId: Long)   // Add expense: the last forms added, moment and row id only
suspend fun rowOfAddedForm(typedAt: Long): Long?
```

`AppSettings(userName: String?, onboardingDone: Boolean, trackingMode: TrackingMode?, trackingStartAt: Instant?,
lastScanAt: Instant?, theme: ThemeChoice, remindersOn: Boolean, smsAskedBefore: Boolean, quickTileAdded: Boolean,
smsCutNoteDismissed: Boolean, paymentNotificationsOn: Boolean, paymentNotificationsSince: Instant?,
paymentNotificationsAppsOff: Set<String>, paymentNotificationsAppsOnSince: Map<String, Instant>, photoSweepDay:
LocalDate?, currentCurrency: String, currencies: Set<String>)`, with `openCurrency: OpenCurrency` made of the last
two. The two "since" values are the moments the feature, and an app switched off and on again, were turned on: nothing
posted before them is read. `theme` (default `SYSTEM`, set in the Theme sheet the round button on You opens) is
applied by `MainActivity` through `ChosenTheme`; `ThemeMirror` keeps a copy that the first frame reads, and on Android
12 and later sets the app's own night mode for the launch screen. `remindersOn` (default true, set with
`setRemindersOn(on)`) turns the card bill reminder on and off (`CardBillReminders`, below). Tracking start: "Start
fresh" = the moment chosen; "This month" = first day of the month 00:00 local; "Last 3 months" = first day of the
month two months back; "From a date" = that date 00:00 local.

## Dependencies: `AppContainer`

Made once in `ExpensesApplication.onCreate()`. Properties: `clock: Clock` (`Clock.system(AppContainer.ZONE)`, India
time), `dispatchers: AppDispatchers(io, default, main)`, `appScope: CoroutineScope` (process lifetime, SupervisorJob +
default), `parser: SmsParser`, `database`, `transactions`, `expenses`, `accounts`, `cardBills`, `reviews`, `readSms`,
`settings`, `smsInbox: PagedSmsInbox` (the phone's inbox, read page by page) and `ingestPipeline: IngestPipeline`.
Splitting adds `httpClient`, `api: GroupsApi`, `auth: AuthRepository`, `sync: SyncScheduler`, `outbox`, `syncEngine`,
`liveRoom`, `groupNotifier`, `push: PushSetup`, `groups: GroupsRepository`, `rejectedChanges: RejectedChanges`,
`network: NetworkStatus`, `autoSplitter`, `settlementMatcher`, `newPaymentsHooks` (these two and `lendMatcher`; run by
`NewPaymentsFollowUp`), `reviewSession: ReviewSessionStore`, Family's `familyLinker: FamilyLinker`,
`family: FamilyRepository` and `homeView: MutableStateFlow<HomeView>`, and `onForeground()` (called by
`MainActivity.onStart`: syncs when signed in, at most every 30 s). Lending has `loans: LendRepository`; 1.0.0 adds
`readNotifications`, `notificationIngest`, `newPaymentsFollowUp`, `paymentNotificationReader`, `photoReader`,
`photoFiles`, `formPhotoReader` (the reader Add expense uses; debug builds can put a sample one in its place),
`keptPhotoSweep`, `currencies: CurrencyRepository`, `linkCurrency: LinkCurrency`, `switchedByLink: SwitchedByLink`,
and `foregrounds: StateFlow<Int>` with `onBackground()` (how often the app came to the front, not when the phone is
turned: Add expense looks at the day then). `ExpensesApplication` starts push (only with a Firebase project) and the
12-hour sync when signed in; its KDoc lists the rest of what a start does.

ViewModels get dependencies through the factory, never from a global:

```kotlin
@Composable
fun AddToExpensesRoute(...) {
    val viewModel = appViewModel { app ->
        AddToExpensesViewModel(createSavedStateHandle().toRoute<AddToExpenses>().expenseId, app.expenses, app.clock)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    AddToExpensesScreen(state = state, onEvent = viewModel::onEvent)
}
```

Each screen: a stateless `XScreen(state: XUiState, onEvent: (XEvent) -> Unit, ...)` and an `XViewModel` exposing
`val state: StateFlow<XUiState>`. Take `Clock` from the container for "now" and the time zone; never call
`Instant.now()` or `ZoneId.systemDefault()` directly, so tests can fix time.

## Ingestion interfaces (`com.expenses.app.ingest`)

```kotlin
data class InboxSms(val providerId: Long, val message: SmsMessage, val sentAt: Instant? = null)  // sentAt: date_sent
data class SmsTimes(val receivedAt: Instant, val sentAt: Instant?)   // the two times of one message, nothing else

interface SmsInbox {
    suspend fun read(since: Instant): List<InboxSms>     // inbox messages received at or after since, oldest first
}

interface IngestPipeline {
    suspend fun ingest(messages: List<InboxSms>): IngestResult
}

data class IngestResult(
    val detected: List<Expense>, val credits: List<Expense>, val newAccounts: List<Account>,
    val cardBills: List<CardBill>, val reviewItems: List<ReviewItem>,
    val duplicates: Int, val skipped: Int, val alreadyRead: Int,
    val firstRead: List<SmsTimes>,   // times of the messages this call marked read itself, oldest first
    val incomeAsks: List<Expense>,   // the credits Home may ask "Is this income?" about
    val takenOver: List<Expense>,    // stored rows a sure report stands for now ("What acts by itself", below)
    val plain: Set<Long>,            // which of the rows a plain alert gave
    val again: Map<Long, List<Long>>, // rows that may be payments stored before, with the ids of those
)

class NotificationPost(val packageName: String, val notificationKey: String, val whenMillis: Long, val notification: AppNotification)

fun interface NotificationIngest {
    suspend fun ingestNotification(post: NotificationPost): IngestResult    // "Reading payment notifications", below
}
```

`SmsInbox`: returns an empty list without READ_SMS; does its own I/O off the main thread; never logs or stores text.

`IngestPipeline.ingest` contract (also in KDoc):

1. Drop messages whose `SmsKey(providerId, receivedAt, sender)` is in `ReadSmsRepository.alreadyRead` (counted in
   `alreadyRead`).
2. Parse each with `SmsParser`. `Skipped` is never stored: `ReadSms(outcome = SKIPPED)` only.
3. Payments: `Duplicates.keepBankCopies` over the whole call, then against stored payments with
   `ExpenseRepository.findPossibleCopies` and the same rules (bank SMS wins; two bank SMS are one payment only with
   the same reference). A stored row with the same sender and the same arrival time is the same message read again
   under a new provider id, and is a copy too. A dropped copy is `ReadSms(DUPLICATE)`. If the stored copy came from a
   non-bank sender and a new bank SMS reports the same payment, update the stored row in place with the bank SMS's
   fields, keeping its id, status, category, note, scope and a payee the person changed (`SmsIngestPipeline.namedBy`: told by
   reading a kept text again, or by the hash of what a notification said). The stored row may have come from a notification (1.0.0): the
   bank's SMS takes it over the same way and clears `notificationApp`; so does any other SMS when that row could only
   ask, for the app does not know every bank's header. Of several rows it takes the one with its reference, else its
   payee, else the nearest in time; never one with another UPI reference (`Duplicates.areTwoUpiPayments`: 12 digits that
   begin with the year and day; an id of the app's or the shop's own says nothing). A row the person ignored, whose alert
   could only ask, is not taken over: that alert may have been of a payment that did not go through, so the SMS gives a new
   row, in `again`.
4. DEBIT → `Expense(status = DETECTED, source = SMS)`, never ADDED. CREDIT → `status = ADDED` (listed, never part of
   spending); it gets an income category when `IncomeAsk.countsAs` says so (the payer's rule, or the message's salary
   words from a bank), and is given back in `incomeAsks` when `IncomeAsk.asks` does. Category otherwise from
   `ExpenseRepository.guessCategory`. Fill `smsId`, `smsSender`, `smsReceivedAt`, `originalMessage`, `referenceId`,
   `counterpartyVpa`, `paidWith = PaidWith.from(channel)`, `lowConfidence = confidence == LOW`,
   `occurredAt = occurredAtMillis ?: receivedAtMillis`.
5. Account from `AccountRepository.findOrCreate(bank, AccountType.from(instrumentType), instrumentLast4)`. Payments
   of untracked accounts are still stored, without `originalMessage`; `observeDetected` hides them, and
   `observeLatest` / `observeMonth` hide their credits.
6. `CardBill` → `CardBillRepository.upsert` (account found or created as `CREDIT_CARD`), `ReadSms(CARD_BILL)`.
   A card first stored as `OTHER` (an HDFC spend that only said "Card 4521") becomes `CREDIT_CARD` when a bill, a
   payment towards the card or a typed spend later names the same bank and last digits as a credit card, unless the
   bank also has a bank account or debit card with those digits (the `OTHER` account may hold its payments): then a
   new credit card is made and the `OTHER` account stays as it is.
7. `Unreadable` → `ReviewRepository.add(ReviewItem(...body = text))`, `ReadSms(REVIEW)`.
8. Each message's writes and its `ReadSms` row go in one `TransactionRunner.run { }`.
9. `firstRead` holds the times (`receivedAt`, and `sentAt` from the inbox's `date_sent` when the SMS app recorded it)
   of the messages this call wrote `ReadSms` rows for, whatever their outcome (an OTP counts). A message read before,
   or by another reader between the first check and the transaction, is not in it. `IncomingSmsWorker` uses it to
   tell that its SMS has reached the inbox. `SmsScanner` keeps, across pages, only the ones its caller asks for (none
   by default), so a long scan does not hold the times of every message.

Payments found by the onboarding scan of past months start as DETECTED like any other; when more than one waits,
Home's payment card offers "Review all N", which opens Review payments (swipe review and Add all, below).

**After a read**, `NewPaymentsFollowUp.run(result, now, liveFrom)` does the same for SMS and notifications, in this
order: money in Home may ask about goes on the question list, only when it was read live and arrived in the last 30
days; the hooks run (settle up, automatic split, lend), and a payment one of them handled gets no "Payment detected";
the card bill reminders are planned again when a bill or money in is new, or an SMS stands for money in now; then "Payment detected" is posted for each
new waiting payment at most a day old.

**What acts by itself.** `IngestResult.actsAlone(expense)` is the one place that says it, and settle up and the automatic
split ask it: true for an SMS, and for a notification only when its alert is plain (`ParsedPayment.plain`, a form known word
for word; parser/README.md "Payment notifications"), and for neither when it may be a payment stored before (`again`): an
alert and another report of the same amount up to 12 hours apart whose payees do not tell them apart, or a plain alert
minutes after one of the same app that could only ask (`SmsIngestPipeline.seenBefore`). Money in of `again` that matches a friend's
debt is asked about, also after "No, something else" about the other row: it may be new money. A clear match read from an alert settles
only by the friend's whole name or UPI ID (`CreditMatching.match`, `wholeName`). A Pay by UPI the person started is settled by such an SMS all the same, once, when the
payment names the friend. `IncomeAsk.countsAs` asks the same of the reading. Every other
notification payment waits or is asked about. When the bank's SMS (`IngestPipeline` step 3) or a plain alert ("Reading
payment notifications") later stands for such a row, the row is in `IngestResult.takenOver`, as that report says it: an SMS that names nobody hands on no
name, though the row goes on showing the one an email gave it. One payment may be two rows by then (an email, and an alert more than 15 minutes after it):
the SMS rewrites one of them, and the row is in `takenOver`, or counts as income, only when neither was dealt with. Settle up and the automatic
split look at it then; the lending question and "Payment detected" do not come a second time, and "Was this ... paying you
back?" only when the report names somebody else (`renamed`). Left out is a payment that
was split before and undone (`grp_link_priors`) or that the person edited (another payee or category, or a note; a mark remembers it,
for "Do this every time" makes what they saved what the app guesses), and money
in that a loan uses, that a settle-up with the same friend or of its amount may be already, or that the person answered
"No, something else" about (a mark in `category_rules`, `IncomeRules`).

### Review payments and bulk Add

- The stack is `observeWaiting()`: DETECTED debits of tracked or unknown accounts, oldest first. Money in is never
  in it; payments of an account switched off are left out, as on Home.
- A swipe or button calls `addWaiting(listOf(id))` or `ignoreWaiting(listOf(id))`; Add all calls `addWaiting` with
  every id on the stack, in one transaction. Each payment keeps the category it shows (the suggested one, or the one
  chosen on the card: Choose category without a draft stores it while the payment stays DETECTED). Rows that stopped
  waiting meanwhile (handled from a notification, for example) are left alone and dropped from the decision.
- Undo (on the stack and on All sorted) takes back the last decision with `backToWaiting(ids)`: after Add all, every
  payment it added.
- The run (its payments, decisions and splits, ids only, never SMS text) is kept in `ReviewSessionStore`, so Undo
  still works after Android stopped the app and All sorted counts every payment of the run, not only this visit.
  Payments decided elsewhere meanwhile drop out of the run. "Split it instead" on a card opens Split it; Done on
  Split. Sorted. comes back here, and the split counts in All sorted as added with the person's share (Review's Undo
  never undoes a split: Undo on Split. Sorted. does). The run records whether All sorted was reached; it ends on Done,
  on Back from All sorted, or on the next visit that finds a waiting payment that is not part of it (a run left on All
  sorted another way, by a link or notification, still offers Undo while nothing new waits). Only the person's own
  action (a decision, Undo, "Split it instead") reopens a sorted run, not a payment that arrives while All sorted
  shows.
- Privacy choice for Undo of Ignore (here, and on Home's "Payment ignored" since 0.3.3): the SMS text is dropped the
  moment a payment is ignored, as everywhere else, and Undo brings the payment back to waiting without it (Expense
  detail then shows no original message). The text is
  not kept, on disk or in memory, in case of an Undo: the ViewModel's undo snapshots are copies with
  `originalMessage = null`. A payment Undo brings back is also missing its notification: it is not posted again.
- Notifications: nothing extra. `ExpensesApplication` already cancels the notification of every payment that leaves
  `observeDetected()` through `PaymentNotifications.cancelHandled`, so payments added or ignored here lose theirs.
- Duplicates: decided rows stay in the table with their `smsReceivedAt` and `referenceId`, so the 15 minute
  duplicate rules see them as before.

## Navigation

Type-safe routes in `ui/nav/Routes.kt` (`@Serializable`). `AppNavHost` puts the graphs together; each feature
registers its destinations from one file via an extension on `NavGraphBuilder` taking the `NavController`:

| Feature file | Function | Routes |
|---|---|---|
| `ui/screens/onboarding/OnboardingNav.kt` | `onboardingGraph(navController)` | graph `OnboardingGraph` (start `Welcome`): `Welcome`, `YourName`, `PrivacyPromise`, `SmsPermission`, `SmsRestricted` (1.0.0: "One more step", when Android locks SMS access for an app installed from a file), `NotificationPermission`, `HowFarBack`, `Scanning`, `NothingFound`, `ConfirmAccounts` |
| `ui/screens/home/HomeNav.kt` | `homeDestinations(navController)` | `Home` (tab) |
| `ui/screens/groups/GroupsNav.kt` | `groupsDestinations(navController)` | `Groups` (tab), `NewGroup(people, friends)`, `AddFriend(groupId?)` |
| `ui/screens/grouppage/GroupPageNav.kt` | `groupPageDestinations(navController)` | `GroupPage(groupId)`, `GroupSettings(groupId)` |
| `ui/screens/split/SplitNav.kt` | `splitDestinations(navController)` | `SplitPayment(expenseId)`, `SplitTyped(draft)`, `ChoosePeople(selectedGroupId?)`, `SplitAdded(groupExpenseId, priorStatus?)`, `RecurringSplitOffer(expenseId)` |
| `ui/screens/settle/SettleNav.kt` | `settleDestinations(navController)` | `SettleUp(groupId, memberId)`, `MarkAsPaid(groupId, memberId)`, `PaymentMatch(creditExpenseId)`, `BalanceCleared(groupId, memberId, amountMinor, app?)`, `RemindOnWhatsApp(groupId, memberId)` |
| `ui/screens/join/JoinNav.kt` | `joinDestinations(navController)` | `JoinGroup(token)` |
| `ui/screens/splitwise/SplitwiseNav.kt` | `splitwiseDestinations(navController)` | `ImportSplitwise` (signed in only, through `SignInGate`; from New group on the Groups tab and from You > More), `GroupImported(groupId)` (opens in place of Import from Splitwise once every part is sent) |
| `ui/screens/activity/ActivityNav.kt` | `activityDestinations(navController)` | `Activity` (tab), `MonthView(yearMonth: String)`, `NeedsReview` |
| `ui/screens/you/YouNav.kt` | `youDestinations(navController)` | `You` (tab), `AccountsAndCards`, `WhatWeHaveRead`, `TrackingStartDate`, `TurnOnSmsTracking`, `TurnOnSmsRestricted` (1.0.0: `SmsRestricted` from You), `YouAccount` |
| `ui/screens/payment/PaymentNav.kt` | `addTabDestinations(navController)` | `AddTab` (tab, 1.0.0): the form that adds an expense or income by hand, above the bar |
| `ui/screens/payment/PaymentNav.kt` | `paymentDestinations(navController)` | `AddToExpenses(expenseId: Long)`, `ChooseCategory(expenseId: Long, draft: String? = null)`, `ExpenseAdded(expenseId: Long, photoNotKept: Boolean = false, phoneFull: Boolean = false, returnTo: String = "")`, `ExpenseDetail(expenseId: Long)`, `AddExpense(groupId: String? = null, income: Boolean = false, day: Long? = null)` (the same form as a page of its own: a group's Add, and "+ Add income" on Your month) |
| `ui/screens/payment/ExpensePhotoNav.kt` | `expensePhotoDestinations(navController)` | `ExpensePhoto(expenseId)` (1.0.0: the photo kept with an expense, from Expense detail) |
| `ui/screens/income/IncomeNav.kt` | `incomeDestinations(navController)` | `CountAsIncome(expenseId)` (1.0.0: a sheet as a dialog destination, over money in's page or over Home; what it counted goes back under `INCOME_COUNTED_KEY` for Undo) |
| `ui/screens/lend/LendNav.kt` | `lendDestinations(navController)` | `LendPayment(expenseId, personId?)`, `LoanAdded(loanId)`, `RepaidMatch(creditExpenseId)`, `LoanRepaid(creditExpenseId)`, `Lent(sideName)`, `LentPerson(personId, sideName)`, `LoanPage(loanId)`, `AddLoan(personId?, sideName)`, `EditLoan(loanId)` (0.4.0; `sideName`, lent or borrowed, since 1.0.0), `BorrowPayment(creditExpenseId, personId?)` (1.0.0) |
| `ui/screens/lend/PayBackNav.kt` | `payBackDestinations(navController)` | `PayBack(debitExpenseId)`, `PaidBack(debitExpenseId)` (1.0.0: a payment that gives back money borrowed) |
| `ui/screens/currency/CurrencyNav.kt` | `currencyDestinations(navController)` | `AddCurrency` (1.0.0: from the Currency sheet on You) |
| `ui/screens/paynotif/PayNotifNav.kt` | `payNotifDestinations(navController)` | `PayNotifIntro`, `PayNotif` (1.0.0: from You > Tracking and from Home's note about small payments) |
| `ui/screens/review/ReviewPaymentsNav.kt` | `reviewDestinations(navController)` | `ReviewPayments` (from "Review all N" on Home) |
| `ui/screens/signin/SignInNav.kt` | `signInDestinations(navController)` | `SignIn(fromWelcome: Boolean = false, forJoin: Boolean = false, forFamily: Boolean = false)`, `SignInName(fromWelcome: Boolean = false)` |
| `ui/screens/family/FamilyNav.kt` | `familyDestinations(navController)` | `SetUpFamily` and `FamilySettings(sendLink: Boolean = false)` (signed in only, through `SignInGate` with `SignIn(forFamily = true)`), `FamilyMonthView(yearMonth: String)` (docs/family.md 8.3) |
| `ui/screens/cardbill/CardBillNav.kt` | `cardBillDestinations(navController)` | `CardBillView(billId: Long, remind: Boolean = false)` (docs/card-bills.md 2.5; from Home's CARD BILLS rows and the card bill reminder) |
| `ui/screens/category/CategoryNav.kt` | `categoryDestinations(navController)` | `Categories` (from You > More), `NewCategory(pick: Boolean = false)` (from Categories, and from Choose category with `pick`: the new id goes back under `NEW_CATEGORY_KEY` and is picked), `EditCategory(categoryId: Long)` |
| `ui/screens/stats/StatsNav.kt` | `statsDestinations(navController)` | `Statistics(scope: String = "me", groupId: String? = null, yearMonth: String? = null)` (v0.3.3 group 08; `Statistics.me(month)` from Month view's "Statistics", `Statistics.family(month)` from Month view (Family)'s, `Statistics.group(groupId)` from a Group page's Statistics row), `StatisticsCategory(scope, groupId, from, to, category, customId)` (one category's expenses, 41) |
| `ui/screens/update/UpdateNav.kt` | `updateDestinations(navController)` | `AppUpdate(install: Boolean = false)` (v0.3.3 group 09; from the You banner and App version row, and the update notifications; `install` from "ready to install") |

A route never takes an enum: it goes as text (`sideName`, `scope`), checked by `RouteArgumentsTest`.

The five tabs sit in graph `MainGraph` (start `Home`): Home, Groups, Add, Activity and You. Register a tab with
`mainTab<Route>(MainTab.X, navController) { padding -> XRoute(contentPadding = padding) }`: it draws `MainScaffold`
with the bottom navigation. Tab to tab has no screen transition: each tab draws its own dock, and `MainScaffold`
slides the pill from the tab shown before (`LocalTabMemory`, provided by `AppRoot`) and fades the content in from 96%.
A tab's bottom sheet or dialog goes in `TabOverlay(modal) { AnimatedOverlay(...) { ... } }`, called once from the
tab's screen: `MainScaffold` draws it over the page, the status bar strip and the dock, and while `modal` hides those
from screen readers (Home's What's new, v0.3.3 82). Helpers: `NavController.openTab(tab)`,
`NavController.openAdd(from, family, income)` and `returnToTab(tab)` (below), `NavController.finishOnboarding()`
(navigates to `MainGraph` and removes onboarding from the back stack), `MainTab.route`, `MonthView.of(YearMonth)` and
`MonthView.month`, `FamilyMonthView.of(YearMonth)`, and `NavController.openFamilyMonth()` (sets
`AppContainer.homeView` to Family, closes the screens above Home and shows it: after Join Family, Set up Family and
Leave Family, and for `AppLink.Family`). A finished family screen is closed without saving it, so the next tap on its
tab does not bring it back; only `AppLink.Family` (`openFamilyMonth(keepScreens = true)`) saves the closed screens, as
every other link does.

Screens move by their kind (`ui/nav/ScreenTransitions.kt`; values in `design/spec/motion.md`): a **Push** slides on
the X axis, a **Modal** (Sign in, Add expense, Choose category, New group, Add friend, Import from Splitwise, Lent to
a friend, Add a loan, Edit loan, Borrowed from a friend, Lent or paid back) rises from below over a still screen, a
**Result** (Expense added, Split added, Balance cleared, Group imported, Loan added, Loan repaid, Paid back) fades in
and grows from 96%, and a **Tab** reached from outside the tabs arrives the same way. A screen drawn inside
`SignInGate` only fades in while signed out. The NavHost's six transition lambdas come from `rememberNavTransitions`
in one place; no destination sets its own. **Adding a route:** add it to `ScreenKind` (the sets in
`ScreenTransitions.kt`) when it is not a plain push, and to the gate set when it is drawn inside `SignInGate`;
`ScreenTransitionsTest` fails until every route in `Routes.kt` has a kind.

**The Add tab** (1.0.0). `AddTab` carries no values: an entry that comes back keeps the values it was made with, and
what a way in asks for is new each time. `openAdd` puts an `AddRequest` (a number of its own, the tab it was opened
from, whether a fresh form counts in Family, whether it opens on Income) under `ADD_REQUEST_KEY` on Home's entry and
opens the tab; `AddExpenseViewModel.shown(request)` answers it. A form with an amount, a word or a photo in it is a
draft and stays as it was left, also after Android stopped the app; an empty one starts fresh, in the open currency.
"Add income" moves a draft to Income only when it holds no photo and nothing a photo filled. No draft stays past the day
it was made, past its currency, or past Add. The day is looked at on each opening and when the app comes back to the
front (`AppContainer.foregrounds`), but not on the return from the form's own camera or photo picker. Everything stays
in the tab's saved state and in the photo cache; nothing of it is in the database until Add, which stores it once even
when the app was stopped in between: `SettingsRepository.rememberAddedForm` notes the moment and the row, as Android's
copy of a tab left during the save never hears of it. A form that is added, made fresh or gone deletes its photo from the cache. The form
of a stopped app is there again only when Add opens; its photo does not wait for that: `KeptPhotoSweep` takes it as the
app next comes to the front on a later day.

That tab is the one on top of the back stack as the plus is tapped, never the one whose bar took the tap: just after a
tab change the bar of the tab that was left still lies over the new one's. A tab that was left takes no touches and its
form no events, though it is drawn for a moment more (`MainScaffold`, `LocalMayNavigate`); else a tap on Home could add
the kept draft with nobody seeing it.

Back from the tab goes to the tab it was opened from (`backFromAdd`), and the draft stays. Home is uncovered by a pop
that saves the Add tab, never opened as a tab: `openTab(Home)` would bring back a page that a link closed over it.
Expense added opens above the tabs, in place of the Add tab; `returnTo` says where it leads:

- **The name of a tab**, the one the Add tab was opened from: Done, Back and Undo all go there (`returnToTab`), and the
  expense's page opens over it.
- **`RETURN_UNDER`** (Your month's "+ Add income"): all three go to the page under it.
- **Empty** (Add to expenses, and a group's own form): Done goes to Home, Back to the page under it; Undo reopens Add to
  expenses for a payment read on the phone, and else goes to the page under it.

Undo there does nothing in the page's first 0.8 seconds (`UNDO_AFTER_MILLIS`): it lies where the bar was, and a tap
meant for a tab took the new row back. Done and Undo on Split. Sorted. and on the result of Lent to a friend or Borrowed
from a friend wait half a second (`buttonsWork`, `ui/motion`, as in Review payments): Undo lies where "Split ₹450" or
"Mark as lent" was, and the second tap of a double tap took the split or the loan back. The pages whose main button
records something and is ready when they open wait in the same way (Settle up, Mark as paid, Split it, Mark as lent and
the rest; `DoubleTapOpensOnlyTest`), as that button lies where the one that opened them was. `ChoiceDialog` waits so for
every question, and a sheet's button that asks nothing more waits by itself (Turn off link, Add repayment;
`DoubleTapAsksFirstTest`). After a split typed in the tab,
Done on Split. Sorted. and leaving Same split? go to that same tab (`leaveSplit`); Undo shows the form again with what
was typed. `AppLink.AddExpense`, the launcher shortcut and the Quick Settings tile, opens the tab over Home, and does
nothing while the form already shows.

A page that says something is done (Expense added, Split. Sorted., Loan added, Loan repaid, Paid back, Balance cleared)
is never saved with a tab: `openTab` and `openLink` drop it first (`dropFinished`), Split. Sorted. together with the form
it was typed in, whose expense is that split now. Saved, the plus and quick add showed it again in place of the form. A
split of a draft left half done is no such page: it comes back with the Add tab, over its form, until the draft's day ends
(`SPLIT_DAY_KEY`), as people and parts were chosen on it.

Every navigate-on-click goes through `rememberNavigateOnce()` (it runs only while the screen is resumed) and
destinations that a double tap could stack use `launchSingleTop`; Back from a screen uses `navController.leave(entry)`.
`TurnOnSmsTracking` is the Privacy promise shown again before Android's SMS dialog when SMS tracking is turned on
from the Home tip or the You switch (Play's prominent disclosure). `ChooseCategory` with a `draft` stores nothing:
it hands the choice back under `CHOSEN_CATEGORY_KEY` in the previous entry's saved state, for Expense detail's
unsaved edit. The draft and the choice are `CategoryChoice.encode()` texts ("FOOD", "custom:12"). Without a draft it
stores the choice and, when that changed the category and Expense detail is below, hands back the category it replaced
under `CATEGORY_CHANGED_KEY`; Expense detail then asks "Change the others too?" (0.3.3 76 to 78), reading the older
payments with `ExpenseRepository.olderToSamePayee` and moving them, and back on Undo, with `CategoryWriter.storeAll`.

Read route arguments in the ViewModel with `createSavedStateHandle().toRoute<Route>()` (inside `appViewModel { }`)
or in the destination with `entry.toRoute<Route>()`.

Every route has its real screen (the stage 2 `PlaceholderScreen` is gone). Only edit your own `*Nav.kt`, your feature
package and your `strings_<feature>.xml`; `AppNavHost`, `Routes.kt`, `AppLinks.kt`, `SignInGate.kt` and
`Navigation.kt` are shared (add a route only if your feature needs a new one, and say so in your notes).

Start: `AppRoot` reads `AppSettings.onboardingDone` once through `AppRootViewModel` and starts at `OnboardingGraph`
or `MainGraph`. The onboarding feature must call `SettingsRepository.completeOnboarding()` (and set tracking mode,
start and name) before `finishOnboarding()`.

Screens opened from outside are `AppLink`s (`ui/nav/AppLinks.kt`): `Payment(expenseId, split)`, `Group(groupId)`,
`MoneyReceived(creditExpenseId)`, `Repaid(creditExpenseId)` (money in that looks like a loan coming back),
`AllSquare(groupId, memberId, amountMinor, app?)`, `Join(token)`, `Family` (Home with the Family side chosen;
`openLink` sets `AppContainer.homeView` first), `CardBill(billId, remind)` (the card bill reminder's tap and its
"Remind friends"; `MainActivity` cancels that bill's notification when it reads the link), `Update(install)` and
`AddExpense` (Quick add). Before a link opens, `LinkCurrency.switchFor(link)` opens the currency it needs (1.0.0): a
payment's own, or rupees for groups, card bills and Family; `Update` and `AddExpense` change nothing. When that
changed the open currency, Home shows a bar that says so (`AppContainer.switchedByLink`,
`ui/screens/currency/SwitchedByLink.kt`) until it is left. The family screens that end on Home's Family side do the
same (`openFamilyMonthInRupees`). A `Group` link (or any route to `GroupPage` or `GroupSettings`) whose id is the
family on this phone opens Home on the Family side instead: a family is never shown as a group. A notification builds
its tap intent with `MainActivity.openLinkIntent(context, link)` (or `openExpenseIntent(context, expenseId, split)`),
extra `MainActivity.EXTRA_LINK` (the link as JSON). Each different link also gets different intent data (a digest of
the link, never the token or ids), so two notifications' PendingIntents never overwrite each other whatever request
codes their areas pick; the same link gives the same intent, so its notification updates in place. It targets the not
exported activity alias `.NotificationTarget`; `MainActivity` (exported as the launcher) reads extras only from
intents sent to that alias, so no other app can open a payment's screen. Quick add's `QuickAdd.ACTION_ADD_EXPENSE` may
come from anywhere: it has no extras and only opens the form. A friend's pay link `https://<LINK_HOST>/pay/<token>`
reaches `MainActivity` through the App Link intent filter (hosts from `app.linkHost` and
`app.oldLinkHost.<link host>`, the host links had before); only `/pay/` and a 24 character token are accepted
(`PayLinks.tokenOf`), and the token is never logged. A start from Recents (`FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY`)
follows no link: its screen was shown when the task began. `MainActivity` is `singleTop`; `AppRoot` follows the link
with `NavController.openLink` once onboarding is done and Home is on the back stack. Before that a pay link
(`AppLink.Join`) waits, also across recreation (the activity's saved state), so a friend who installed the app from
the link lands on Join group after onboarding; other links are dropped. The screen opens on a fresh stack above Home,
so Back from it goes to Home whatever was open before (the screens above Home are saved as a tab switch saves them, but
for a finished page, which is dropped).
`ExpensesApplication` removes a payment's notification as soon as it stops being DETECTED, wherever it was added or
ignored. On the notification, Add opens Add to expenses and Split opens Split it (`SplitPayment`); only Ignore is
handled in the background, by `PaymentActionReceiver`.

Split: Split on Home's card, the notification, Review payments, Add to expenses ("Split it instead") and Expense detail
("Split this expense") all open `SplitPayment(expenseId)`. It is wrapped in `SignInGate`: signed out, Sign in opens
first; Not now leaves the payment waiting. Plus is not built.

Sign in: onboarding has no sign-in. Welcome's "I already have an account" opens `SignIn(fromWelcome = true)`; after
signing in, a new account sees `SignInName` (name from the account, optional phone and UPI ID) and onboarding goes on
at `PrivacyPromise` (Your name is not asked again). Anywhere else (Groups, Split, You, Join group) a screen
navigates to `SignIn()`; after signing in it is shown again with `SIGNED_IN_KEY` set to true in its own saved state
("Back where they were"). A screen that needs sign-in before it can show anything wraps itself in `SignInGate`
(`SplitPayment`, `SplitTyped`, and `JoinGroup` with `SignIn(forJoin = true)`, which reads "Join a group"; `SetUpFamily`
and `FamilySettings` with `SignIn(forFamily = true)`, which reads "Share a family month"). A family invite link opened
signed out keeps `forJoin`: its kind is known only after sign-in. On Sign in, Not now and Back return with nothing changed; on `SignInName` the person is
signed in already, so Back (the top bar's and the system's alike) goes on as Continue does; while Continue saves, Back
waits, and a save that started finishes even if the screen goes. Google's sheet is offered once by itself when
Sign in opens; debug builds also show "Dev sign-in" (local server). A screen of one group keeps its live connection
with `LiveGroup(app.liveRoom, groupId)`.

## Groups and splitting screens

Built in stage 2 (docs/groups-build-plan.md section 4 has the full task list; docs/server.md 6.4 and 9 the rules).
Each screen is a stateless `XScreen` with an `XViewModel`, registered from its area's `*Nav.kt`.

- **Groups tab** (`GroupsViewModel`, 02-everyday/20, 21, 22, 39, 44): signed out shows 39 with `signin.GoogleButton`;
  the placeholders of 22 show only while a sync runs and nothing is stored yet, or a group the tab has not shown
  complete in this sign-in is still `LOADING`; outside a sync every group shows what the phone has. A friend row
  opens `GroupPage(directGroupId)` when there is a direct split, else it is not tappable. **New group**
  (`NewGroupViewModel`, 26) prefills `NewGroup.peopleKeys` and `NewGroup.newFriends` (friends added on Choose people,
  in no group yet) switched on; **Add friend** (`AddFriendViewModel`, 27) hands an `AddedFriend` back under
  `ADDED_FRIEND_KEY`, or adds the friend to a group and leaves (a group a sync removed meanwhile: it just leaves).
- **Home** (`HomeViewModel`): "Owed to you" / "You owe" tiles while signed in and splitting with someone, in tracking
  mode only (02 manual mode draws none); "Last time you split ..." from the split rule; the offline banner while
  signed in. Since 1.0.0 it shows one currency, the open one: the month's spending with its income under it, the
  payment card with "Lent or paid back" while borrowed money is open, the question "Is this income?" in the card's
  place when no payment waits, both sides of Lent and borrowed; outside rupees no Family side, groups, card bills or
  Split. Its KDoc has the rules of each part. **Activity** (`ActivityViewModel`): the open currency's rows, "From
  splits", the Splits filter and split rows; Search (0.3.3, 72-75: `ActivitySearchQuery` matches payee, note, category
  or amount, never the SMS text). The list is worked out on `dispatchers.default` while the field's text goes straight
  to the state, so typing never waits for it (a field given an older text puts the next key in the wrong place); while
  search is open the list reads the newest 10,000 payments instead of 500.
- **Group page** (`GroupPageViewModel`, 22-25, 40-43) and **Group settings** (`GroupSettingsViewModel`, 25, 45, 46).
  The placeholders show while the group is `LOADING` (nothing pulled yet). "This month" lists oldest first, as 24 and
  42 draw it. Not saved rows (43): Try again runs `RejectedChanges.retry(id)` as one transaction (read, make again,
  forget), so a double tap makes one expense; it is hidden when the refused change cannot be read, no longer adds up,
  or names a payer or share who left (an edit may keep people the stored expense already has:
  `RejectedChanges.canRetry(change, members, stored)`).
- **Split flow** (`SplitViewModel`, `ChoosePeopleViewModel`, `SplitAddedViewModel`, `SameSplitViewModel`; 09-14, 48):
  Choose people's "Make a group" opens `NewGroup.with(pickedKeys(), pickedNewFriends())`. On Split. Sorted., a direct
  split's Balance Row reads "Rahul" / "owes you" (or "you owe"), as the Groups tab's friend rows do. `AutoSplitter`
  splits payments with an automatic rule. Add expense (`AddExpenseViewModel`) and Expense detail
  (`ExpenseDetailViewModel`) gained Paid by, Split this and the split row.
- **Settling up** (`SettleUpViewModel`, `MarkAsPaidViewModel`, `PaymentMatchViewModel`, `BalanceClearedViewModel`,
  `RemindViewModel`; 03-getting-paid-back/00-03, 05, 07) and `SettlementMatcher` (docs/server.md 9.5). A Send or Copy
  tap on Remind while its link is still being made runs once the link arrives.
- **You, Account, Sign in and Join group** (`YouViewModel`, `YouAccountViewModel`, `SignInViewModel`,
  `SignInNameViewModel`, `JoinGroupViewModel`). On Account, Back (top bar and system) waits while Save, Sign out or
  Delete runs, and each of them finishes even if the screen goes another way (a link opened on a fresh stack).

## Family screens (docs/family.md 1 and 8.3 to 8.6; design 06-family)

In `ui/screens/family/` unless named otherwise; each is a stateless screen with a ViewModel, registered from
`FamilyNav.kt`. Samples for previews and tests are in `FamilySamples`; the debug previews are "family-<frame>"
(`FamilyScreenPreviews.kt`).

- **Home, Family side** (`HomeViewModel` with `FamilyRepository` and the app-scoped `AppContainer.homeView`; Home's
  `HomeFamily.kt` draws the parts). Without a family: the person's own Family rows at their full amount (51) and the
  `FamilyCard.SetUp` card under the Balance Card ("Set up Family" opens `SetUpFamily`). With one:
  `HomeContent.FamilyMonth` (By person, Top categories hidden at none, Latest or the empty card; the placeholder shapes
  while `LoadState.LOADING`), label "Family spent in November", caption `FamilyCaption.Alone` or `Together`, the card
  `FamilyCard.Waiting` or `Invite` (both open `FamilySettings(sendLink = true)`), no payment card and no split tiles.
  Own rows open Expense detail; the partner's are not tappable. The Balance Card opens `FamilyMonthView`. Offline, the
  banner says the family month syncs when back online. The parts shared with Month view (Family) are in
  `FamilyMonthSections.kt`.
- **Set up Family** (`SetUpFamilyViewModel`, 00, 09 to 12): name (blank: error, "Invite partner" off), the facts, and
  "Earlier Family expenses" when `FamilyRepository.observeShareableEarlier()` is above 0. "Invite partner" (online only)
  creates the family, makes the link, opens the share sheet (`FamilyShare`, `Intent.createChooser`) with
  `FamilyInvite.message` and opens Home on the Family side; a created family whose link failed only makes the link on
  the next tap; `AlreadyInFamily` or a family already on the phone opens Home on the Family side. Back waits while it runs.
- **Join Family** (`JoinGroupViewModel` with `FamilyRepository`; `JoinGroupUiState.ReadyFamily` and `AlreadyInFamily`
  drawn by `JoinFamilyScreen` and `AlreadyInFamilyScreen`, 01, 13 to 16): a preview of kind FAMILY. "Join Family" goes
  through `FamilyRepository.join`, then `JoinGroupEffect.OpenFamily` opens Home on the Family side (loading).
- **Family settings** (`FamilySettingsViewModel`, 17 to 24): rename queued (on leaving the field or the screen), the
  partner row (owner: remove confirm; invite out: the invite sheet with Send link again and Cancel invite; none: Invite
  partner), Leave Family with its confirm; online actions show the Offline or Problem banner. `sendLink = true` shares
  the link once when the screen opens. Leave done: `FamilySettingsUiState.Left`, Home on the Family side; the family
  gone otherwise: `Gone`, the screen leaves.
- **Month view (Family)** (`FamilyMonthViewModel`, v0.3.3 03 and 05): the top bar "Family month", the month card
  (`MonthCard`: round Previous and Next around the month's name and its hint, Family spent and the count; the Last month
  tile was removed in 0.3.3), By person, By category, every family expense by day; months move as Month view's do.
  Previous stops at the India month of the family's first expense (`FamilyRepository.observeFirstMonth`), Next at the
  current month; at either end the button is a flat ring.
- **Statistics** (`ui/screens/stats`, v0.3.3 group 08; `docs/product.md` "Statistics"): `StatsViewModel` keeps whose
  (`StatsScope`: Me, Family, a group), the days (`StatsRange` with its `StatsPreset`) and the view (`StatsView`) in
  saved state and reads, per scope, `ExpenseRepository.observeAddedBetween(from, to, currency)` (the month rule cut at
  India midnight, in the open currency; a month read so gives Month view's rows; outside rupees Me is the only scope),
  `FamilyRepository.observeRange(from, to)` (full amounts, who paid) or `GroupsRepository.observeGroup(id)` (stored
  shares; settlements are never read), and `GroupsRepository.observeStatsGroups()` for "Show statistics for".
  `StatsBuilder` turns the rows into the figures and `StatsMath` holds the arithmetic (bars by day, week or month,
  largest-remainder percentages, "A day"), both plain Kotlin covered by JVM tests. Charts are Compose (`BarChart`,
  `ShareRow`), no chart library.
- **App update** (`update/` and `ui/screens/update`, v0.3.3 group 09; `docs/product.md` "App update",
  `docs/releasing.md` "In-app updates"): `AppUpdates` (made by the container) plans `UpdateCheckWorker` (unique periodic
  `app_update_check` every 12 hours and `app_update_check_start` at each start, both with a connection, only after
  onboarding and while the switch is on); `UpdateChecker` applies the 24-hour rule (`UpdateRules.isCheckDue`), the store
  rule (`checksOnByDefault`) and who is offered a release (`offers`), and keeps what it found in `UpdateStore` (its own
  DataStore file, `app_update`). `HttpUpdateSource` reads `latest.json`, `SHA256SUMS` and `sumbuddy.apk` from
  `BuildConfig.UPDATE_RELEASES_URL/latest/download/` with the plain client (no https to http redirect, the APK without
  the call limit). `UpdateDownloadWorker` (expedited, `app_update_download`) runs `UpdateDownloader`: the file goes to
  `cacheDir/updates` and is kept only when its SHA-256 is the `sumbuddy.apk` line and `UpdateRules.archiveFits`.
  `UpdateInstaller` writes it into a `PackageInstaller` session; `UpdateInstallReceiver` gets Android's answer and App
  update starts Android's dialog while open. `UpdateViewModel` adds the one-time "Allow SumBuddy to install updates"
  step. Notifications: channel `app_updates` (`UpdateNotifications`), all opening `AppLink.Update`.
- **You**: the FAMILY row (`YouFamily`): Set up Family without a family, Family settings with one. **Sign in**
  `forFamily` (08). **Add to expenses**: "Swiggy is always Food · Family" when Family is chosen (25). **Expense
  detail**: the family delete body when the row is shared (`ExpenseDetails.inFamilyMonth`, 26).

A person across groups is `personKeyOf(member)` (`groups.data`): the user id, else the phone number, else "name:" and
the name in lower case. `FriendBalance.key`, `Person.key`, credit matching and avatar colours all use it, and
`directGroupWith` finds an existing direct split with a friend known only by name. `GroupsRepository.observeLoad` is
`LOADING` only until the first page of a group's first pull is in: a later pull, or one cut off offline, keeps the
stored data on show.

## Threading

- Room DAOs are main-safe (`suspend` and `Flow` run on Room's executors). Repositories add no dispatcher.
- DataStore is main-safe.
- Parsing many messages and reading the SMS provider: `withContext(dispatchers.default / io)`.
- ViewModels collect repository flows and expose `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)`.
  A screen that follows the open currency shares with `keptInItsCurrency(open, 5_000) { currency of its value }` instead:
  its ViewModel can outlive a switch, and what it kept of the currency before goes back to `initial`, as does a state that
  closes the screen (`closes`). Home and Activity guard in their routes (`HomeInOpenCurrency`).
- Work that must outlive a screen (a scan after onboarding, the notification receiver) uses WorkManager or
  `AppContainer.appScope`, never `GlobalScope`.

## Reading SMS: workers

- `ScanWorker.startOnboardingScan(context, from)` (unique, REPLACE): first drops everything read from SMS before
  `from` (payments, card bills, review items, `read_sms` rows and accounts nothing refers to), so going back and
  picking a later start leaves nothing from before it. A failed scan ends FAILED; Scanning SMS then offers Try
  again. Only a successful scan up to now stores `lastScanAt`.
- `ScanWorker.startOlderScan(context, newStart, oldStart)` ("Add older payments"): reads `[newStart, oldStart)` and
  moves the tracking start to `newStart` only when it succeeded, even if the screen was closed.
- `IncomingSmsWorker.enqueue(context, arrivedAt, sentAt)` after each new SMS reads from `lastScanAt` (or the tracking
  start when there is none) less 30 minutes, never before the tracking start. Its input is only times: the arrival
  time, and the service-centre times of the SMS's parts (`SmsMessage.getTimestampMillis()` from the broadcast, the
  time the default SMS app records as `date_sent`), which `SmsReceivedReceiver` takes from the broadcast without
  keeping its text; a try adds only its number. The default SMS app may write the message to the inbox a moment after the broadcast, so the
  worker may run first. It takes the SMS as read only when this run read for the first time (`IngestResult.firstRead`:
  the messages this `ingest` call marked read itself; the scan keeps only those that may be this SMS) a message that
  arrived at most 2 minutes before the broadcast, or one whose `date_sent` is one of the broadcast's service-centre
  times, however early the SMS app dated it. A `date_sent` that does not match never rules a message out. A message
  read before does not count, however close: a bank SMS and a UPI SMS for one payment often arrive seconds apart.
  Otherwise it tries again up to 5 times, 10, 20, 30, 40 and 50 s apart (about 2.5 minutes in all), then stops. A try
  is not a WorkManager retry: the run ends with success and queues the next try (`IncomingSmsWorker.nextTry`) as new
  work that is not expedited, with the same times, the try's number (`try`, 1 to 5) and an initial delay of 10 s times
  that number; after the fifth try nothing is queued. So only the first run is expedited, on every Android version,
  and the system may hold the tries back (about 4 minutes on the emulator). On Android 11 and older WorkManager runs
  expedited work as a foreground service (every run of it, retries included), so the quiet "Reading SMS" notification
  shows for the first run only, not for each try. When another read took the SMS first, those tries find nothing new
  and post no "Payment detected".
  Another SMS read for the first time within the 2 minutes ends the wait too, on purpose: when two SMS arrive a second
  or so apart, each read often finds only the other one, and the read still trying reads the later one. Asking for a
  matching `date_sent` there (0.3.1 before its final check) made both reads use every try, 12 runs for a pair instead
  of 3. Still open, rare: an unread message with no read of its own (it came during an app update, or before
  onboarding was done) that arrived within the 2 minutes ends the wait as well, and the SMS waits for the next SMS or
  app start.
  `IncomingSmsWorker.catchUp(context)` (unique, KEEP) runs the same read without a new SMS and never tries again;
  `ExpensesApplication` queues it when the app starts with SMS tracking on and whenever tracking begins.
- Turning SMS tracking on again (`turnSmsTrackingOn`) moves the tracking start and the last scan to now; the time
  it was off can be read with "Add older payments".

## Reading payment notifications

Part of 1.0.0, off until the person turns it on (docs/product.md "Small payments after the bank SMS cut"). Package
`com.expenses.app.notify`.

- **The listener.** `PaymentNotificationListener` is a `NotificationListenerService` that only Android can bind, once
  the person gives notification access in Android's settings (`NotificationAccess` opens the page and asks whether
  access is there). It takes alerting and silent notifications only. Its first line drops every app not in
  `PaymentApps`, SumBuddy itself included, and every notification of another profile, before anything but the package
  is read. It never dismisses or answers one. While the feature is off it asks Android to disconnect it; each time it
  connects it reads what the listed apps still have in the shade, once.
- **The gates.** `PaymentNotificationReader` checks, in this order, before it touches the text: a listed app that is
  on this phone; the feature on and onboarding done; the app not switched off; not a group summary, not ongoing, not a
  foreground service's, and in a payment or bank app not a chat (a messaging style or the message category: a person's
  own words are no alert); not posted before the feature, or that app, was turned on. Only then are the title and the
  text put together in memory, with the lines the alert shows beside them that they do not repeat (`AppNotification.alsoShown`), and handed to `NotificationIngest`. It never goes through WorkManager, an intent or a
  file.
- **The apps.** `PaymentApps` is a fixed list of 13 packages in the code, each with its `AppKind` (email, payment app
  or bank app), for a bank's app the bank, and for the three with known alerts `knownAs`; a debug build adds Android's
  shell, for trying it with `adb shell cmd notification post`. The manifest's `<queries>` names the same 13. Adding one needs both, and tests of
  `NotificationParser` with made-up texts.
- **Storing.** `SmsIngestPipeline.ingestNotification`, one transaction: a post read before stores nothing; the same
  alert posted again with the same facts within 10 minutes is a DUPLICATE; so is a payment a stored row already is
  (`Duplicates.compare`: a notification never rewrites a stored row, a bank's SMS that comes later does), with one
  exception: a waiting payment or money in that could only ask so far (`PAYMENT_UNSURE`) is taken over by a plain alert,
  unless that names another payee; an alert its app completes in place ("Tap to view." comes a moment after the title) takes
  its own row over so. It is updated in place, as a bank's SMS would. A plain copy also names a stored SMS that names nobody and
  that the person did not change: the row stays the SMS's, and the hooks and the income rules look at it once more. A bank's email the
  mail app posts twice under two keys is a copy when it says the same and prints the same time, or none. No copy is money in that a plain alert says another
  payer sent (or any payment app's alert beside another payment app's), an alert with another UPI reference, or a plain
  alert after one the person ignored. Anything else is a new row, DETECTED for
  money out and ADDED for money in, with `notificationApp` and no text. It uses an account only when the phone knows it
  already, and never makes one. What could not be read is counted (`UNREADABLE`) and not kept for Needs review, which would
  mean keeping its text. Then `NewPaymentsFollowUp`, as after an SMS.
- An email or a payment app's notification is never enough for Home to ask "Is this income?", and only a plain
  alert counts as income by itself (`IncomeAsk`). A bank app's alert may be asked about.

## Reading a photo

Fill in from a photo on Add expense (1.0.0; docs/product.md "Photo entry"). Package `com.expenses.app.photo`; the
form's part is `AddExpensePhotoRow.kt`, `PhotoSheet.kt` and `AddExpenseViewModel`.

- **The files.** `PhotoFiles` has two folders in the app's private storage: `cacheDir/photos` for the photo in the form
  (deleted with the form; what a stopped app left there goes the next time the app is opened on a later day) and
  `filesDir/expense-photos` for one kept with an expense, at most 1,600 pixels on its long side, JPEG quality 80,
  written anew without its location or camera data. File names are made here and nothing else is ever opened. "Take a
  photo" hands the camera app one empty cache file through `PhotoFileProvider`, so the app has no camera permission;
  "Choose from your photos" uses Android's photo picker, so it asks for no permission either. A form has one photo: the
  one before goes as the next comes in, and one still being copied when the form goes on to Split it is given up.
  Deleting an expense deletes its photo, and `KeptPhotoSweep` clears once a day what was left behind: at each start of
  the app, and as it comes to the front on another day than the last sweep (`AppContainer.onForeground`). Not on the
  return from a form's own camera or photo picker, nor while an expense is being added with its photo: the open forms
  say so (`PhotoForms`).
- **The reader.** `PhotoReader` is the interface, `MlKitPhotoReader` the only class that knows ML Kit. Nothing of ML
  Kit runs before `prepare()`, on the first tap of the photo row: its start-up provider is taken out of the manifest.
  `prepare()` asks Google Play services for the models, which it downloads once; `readiness` says where that is, or
  why photos cannot be read here (no Play services). `read(file)` recognises text and labels on the phone, within 10
  seconds.
- **What it may fill.** `ReceiptRules` turns the lines and labels into a `PhotoRead`: an amount (a bill's total, the one
  price of a slip, or a printed price, which the form says), what for, a category and a date of the last 31 days.
  `PhotoTilt` sets the lines of a photo held askew straight first, `BillRows` puts labels and numbers together,
  `BillWords` says what a label means and `BillTotal` what the bill comes to. There is no Android in them and they are
  tested with made-up text. The form fills only a field that is empty or that an earlier photo filled, never an amount
  in another currency, and says what to check. Nothing is added by itself.
- `PhotoText`, `PhotoLine`, `PhotoLabel` and `PhotoRead` print only counts and flags in `toString`, so no log can hold
  what a photo says.

## Privacy rules for messages, notifications and photos

- SMS text is never logged (no `Log`, no `println`, no crash messages with the body), never sent off the phone, and
  never put in notifications beyond amount, merchant and account.
- SMS text is stored in exactly two places: `ReviewItem.body` while the item is open (cleared on resolve) and
  `Expense.originalMessage` for Expense detail. Nothing else stores text; `ReadSms` stores only ids and outcomes.
- The text of a notification is never stored and never logged, not even in Needs review. Of a payment read from one
  the row keeps what was read (amount and currency, direction, payee, UPI ID, time, how it was paid, reference, the
  last digits of the card whose bill it pays), the app's package and a link to the account when the phone knows it
  already; the digits of an account it does not know are kept nowhere. `read_notifications` keeps the app's package,
  the times, the outcome and hashes.
- A photo, the text read from it and its labels never leave the phone and are never logged. What is kept is what the
  person adds from it, and the photo itself while "Keep this photo" is on. ML Kit runs on the phone; from the first
  tap of the photo row it sends Google its own usage details (`PRIVACY.md` says so), never a photo or its text.
- OTPs, promotions and every other `Skipped` message are never stored.
- The database and settings stay on the phone: `android:allowBackup="false"`, `android:fullBackupContent="false"`
  and `res/xml/data_extraction_rules.xml`, which excludes every domain from cloud backup and device-to-device
  transfer (Android 12 and later).
- An IGNORED payment and a payment of an untracked account keep no SMS text.
- Permissions declared in the manifest: `READ_SMS`, `RECEIVE_SMS`, `POST_NOTIFICATIONS`, for splitting and the update
  check `INTERNET` and `ACCESS_NETWORK_STATE`, and for the in-app update `REQUEST_INSTALL_PACKAGES`. Photos and
  payment notifications add none: Android gives notification access on its own page, and
  `check<Variant>NoCameraPermission` stops a build that asks for `CAMERA`. Receivers and workers are added by the
  ingestion and notification features.
- Nothing of the SMS reaches the server: the API only takes group expenses the person split (description, category,
  amount, date, shares), and a split of a person-to-person UPI payment is described by its category, never its UPI ID
  or a long number (`GroupText.descriptionFor`). `DtoPrivacyTest` checks the field names of every request body.
- The session (refresh and access tokens, user id, profile) is stored encrypted with an Android Keystore key
  (`KeystoreCipher`, alias `groups_auth_v1`); a new process reuses the stored access token until a minute before it
  expires. Cleartext HTTP only in debug builds, only to `10.0.2.2`.

## Card bills (docs/card-bills.md)

Package `com.expenses.app.cardbill`, made in `AppContainer` (`cardBillReader`, `cardBillReminders`). Everything stays
on the phone; the server gets nothing new.

- `CardBillMath`: the pure rules (2.2): statement date (the earlier of the first SMS day and due date − 15), the cycle
  (the month ending on it), the cycle's split card payments, what each friend owes (`min(shares, pairBalance now)`,
  removed members 0), friends' part, own part (at least ₹0), the bar (at most full), paid (the card's credits after
  the statement up to due + 7 add up to the bill), `BillState`, the current bill of a card, Home's list and the
  reminder time (`fireAt`: 09:00 three days before, never in 21:00 to 09:00).
- `CardBillReader`: `observeBill(id)` (`CardBillDetail`; null for a bill deleted, with no card, or on a switched-off
  card), `observeHomeBills(today)` (`CardBillSummary` rows), `detail(id)`. It combines the bill, its account and the
  other bills of the card, `ExpenseRepository.observeOnAccount(accountId, from, to)`, `GroupsRepository.observeOwedOn`
  (one `OwedPart` per group and friend of the cycle's split payments), the session and the tracking mode.
- `CardBillReminders`: `sync()` enqueues unique work `card_bill_reminder_<billId>` (tag `card_bill_reminder`, REPLACE,
  initial delay to `fireAt`, a `card_bill_fire_at_<millis>` tag so a second sync changes nothing) for each bill due a
  reminder, cancels every other bill's work (a running one is left to finish, never cancelled or replaced), and
  removes the posted notification of a bill now paid, replaced, deleted or switched off. `remind(billId)` is what `CardBillReminderWorker` runs: it checks everything again, waits
  again when it ran early or into quiet hours, posts, and sets `remindedAt`. `sync()` runs at every start and whenever
  the reminders switch, the tracking mode, a card's tracking or the bills change (`ExpensesApplication`, after
  onboarding), and after an SMS read that stored card bills or credits (`IncomingSmsWorker`, `ScanWorker`).
  WorkManager keeps the work across reboots by itself.
- `CardBillNotifications`: channel `card_bills` ("Card bills"), tag `card_bill`, id `billId.hashCode()`; "HDFC
  Millennia bill due in 3 days" / "Friends owe you ₹8,200 of the ₹24,300." with "Remind friends" (`AppLink.CardBill(id,
  remind = true)`) only when friends owe part, or "Pay ₹24,300 by 21 Nov.". Nothing posts without notifications
  allowed.
- Screens: `ui/screens/cardbill/` (`CardBillScreen`, `CardBillViewModel`, `CardBillUiState`, `CardBillNav`,
  `CardBillSamples`). Remind everyone pushes once per group to friends on the app who owe part, with the Group page's
  banners, then opens Remind on WhatsApp for the friend without the app who owes the most. Home shows CARD BILLS
  (`HomeUiState.cardBills`) on the Me side in SMS mode.
- See the code: `openInBrowser` / `openSourceCode` in `ui/nav/ExternalLinks.kt` (`ACTION_VIEW`, `CATEGORY_BROWSABLE`;
  nothing happens with no browser). The address is only in `strings.xml` (`source_code_url`), checked by
  `BuildRulesTest`.
