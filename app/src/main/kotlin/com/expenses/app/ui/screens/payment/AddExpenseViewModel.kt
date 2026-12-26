package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.ExpenseScope
import com.expenses.app.data.model.OpenCurrency
import com.expenses.app.data.model.PaidWith
import com.expenses.app.data.model.payee
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.groups.data.GroupDetail
import com.expenses.app.groups.data.GroupsRepository
import com.expenses.app.photo.KeepResult
import com.expenses.app.photo.PhotoReadResult
import com.expenses.app.photo.PhotoReadiness
import com.expenses.app.photo.PhotoText
import com.expenses.app.photo.PhotoWhatFor
import com.expenses.app.photo.ReceiptRules
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.format.shortName
import com.expenses.app.ui.screens.currency.CurrencyCatalog
import com.expenses.app.ui.screens.split.TypedExpense
import com.expenses.app.ui.nav.AddRequest
import com.expenses.app.ui.state.keepForm
import com.expenses.parser.Direction
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What Add expense (design 02-everyday/15-add-expense) shows: an expense typed in by hand, the person's own, or, with
 * "Split this" on, one to split on the next step.
 *
 * @param amountText the amount as typed, digits with an optional point.
 * @param amountError true after Add with an amount that is empty, zero or not a number; the screen says so.
 * @param refusedSubmits how many times Add (or Next) was refused for the amount; each one shakes the amount and plays
 * the reject haptic. A count, not a flag: a second refused tap does not change [amountError] but must shake again.
 * @param whatFor the "What was it for?" field as typed.
 * @param category the chosen category; guessed from [whatFor] until the person picks one.
 * @param paidWith Cash, UPI or Card.
 * @param date the day it was paid.
 * @param today today's date, the last day the date picker allows.
 * @param scope Just me or Family.
 * @param pickingDate true while the system date picker is open.
 * @param saving true while the expense is stored; Add ignores more taps.
 * @param addedId the id of the stored expense once it is added; the caller then opens Expense added.
 * @param splitThis true while "Split this" is on: the footer reads "Next: choose split".
 * @param payers the "Paid by" chips after "You": the active members of the group the expense is for, once a group is
 * known (opened from a Group page) and "Split this" is on; empty otherwise (not designed: Paid by then shows only
 * You).
 * @param paidBy who paid: one of [payers], by member id, or null for the person.
 * @param customCategoryId the person's own category chosen, with [category] Other; null for a built-in one.
 * @param customCategories the person's own categories, chips after the built-in ones.
 * @param photo 1.0.0 part F (spec-F.md (c)): what the photo row shows.
 * @param photoName the form's photo, a file name in the photo cache, or null while no photo is in: the thumbnail and the
 * Keep row show while it is set.
 * @param photoFilled the fields that still hold a photo's values and say so ("FROM PHOTO", "From your photo"); a field
 * leaves the set when the person changes it.
 * @param printedPrice true when the amount the photo filled is a printed price (MRP): the line under it says so while
 * the amount still holds it.
 * @param billCurrency the currency the photo's bill is in when it is not the form's (an ISO 4217 code, or
 * [ReceiptRules.UNKNOWN_CURRENCY]): the line under the amount names it (F 173).
 * @param keepPhotoChoice what the person did with Keep this photo in this form (owner, 23 Dec, questions.md OW-6;
 * spec-J.md 9.1): null while they have not touched it, so it is on with any photo; false once they turned it off, which
 * holds for this form through another photo, Clear, Split this, a currency chip and Android stopping the app; true once
 * they turned it on by hand, the only Keep that holds Split this off when the rupee chip would give it back (K7). Never
 * remembered for the next form. [keepPhoto] is what the switch shows.
 * @param canTakePhoto true when the phone has a camera: the photo sheet offers "Take a photo".
 * @param sheet the photo sheet open over the form, or null.
 * @param launch the camera or the photo picker the route must start, once, or null.
 * @param news what screen readers are told once after a read, until the screen told it ([AddExpenseEvent.NewsTold]).
 * @param focusAmount true once a read asks for the amount to be focused with the keyboard up (no amount was filled,
 * F 167, F 170, F 173), until the screen did it ([AddExpenseEvent.AmountFocused]).
 * @param photoNotKept true once the expense was added without its photo although Keep this photo was on (b9), as it is
 * unless the person turned it off: the phone is full, or the photo could not be kept for another reason (gone, cannot
 * be decoded, its folder cannot be made). Expense added says so (S15, spec-F.md F4; questions.md CL-4).
 * @param photoPhoneFull with [photoNotKept]: the reason was a full phone, which Expense added names.
 * @param currency 1.0.0 part G (S18, spec-G.md b5, G 216, G 217): this payment's currency, an ISO 4217 code. It starts on
 * the open currency (rupees from a group) and a chip changes it for this payment only, never the open currency.
 * Outside rupees Paid by, UPI, Split this and Count it in are not offered: the payment is the person's own, Just me.
 * @param currencies the chips: the added currencies in the Currency sheet's order, shown while there are two or more;
 * empty from a group, which stays in rupees.
 * @param decimalsCut true while the last chip moved to a currency with fewer decimals and digits were cut: the amount's
 * error line says how many decimals it has ("US dollars have 2 decimals"), until the amount changes.
 * @param billAmountMinor the amount a bill in another currency gave, in its own currency's minor units, for "Use US
 * dollars" (G 219); in memory only, never in saved state (what a photo read is not kept).
 * @param fromGroup true when opened from a Group page: the payment is in rupees and no chip can change it, so a bill in
 * another currency is "not in rupees", never one to add in You (W9 review, BW9-13).
 * @param rupeeChoices what was chosen in rupees that a chip to another currency took away (Family, UPI, Split this), so
 * the rupee chip gives it back (W9 review, BW9-14); null in rupees and when nothing was taken.
 * @param income 1.0.0 part I (S22, spec-I.md b5, I 266 to I 273): true while the switch is on Income. The amount, the
 * currency, the date and [whatFor] ("Where did it come from?" there) are one for both sides; everything else of the
 * expense side stays as it was and comes back with it, but for a photo, which goes.
 * @param incomeCategory the income's category, one of [Category.income]; guessed from [whatFor] until a chip is tapped.
 * @param cameInAs how the income came in: Cash, UPI (rupees only) or Bank.
 * @param alreadyIncome an income of the same amount within 3 days that is counted already, told under the amount, or
 * null. It never stops "Add income".
 * @param startDate the day the form started on (today, or a past month's last day from Your month): where the date goes
 * back to when a photo's date is cleared.
 * @param opened 1.0.0 part J (S26): the number of the opening of the Add tab this form was last made ready for
 * ([AddRequest.number]), or 0: the tab draws the form once it is that of the opening it shows. 0 on a page of its own.
 * @param formNumber 1.0.0 part J: which form this is in the tab, one more each time it is made fresh: a new form is
 * scrolled to its top, a kept draft where it was left.
 * @param focusOnOpen 1.0.0 part J (R17): true once the tab opened with the amount empty, until the screen focused it with
 * the keyboard up ([AddExpenseEvent.OpenFocused]). Unlike [focusAmount] it leaves the form where it is scrolled to.
 */
@Immutable
data class AddExpenseUiState(
    val amountText: String,
    val amountError: Boolean,
    val whatFor: String,
    val category: Category,
    val paidWith: PaidWith,
    val date: LocalDate,
    val today: LocalDate,
    val scope: ExpenseScope,
    val pickingDate: Boolean,
    val saving: Boolean,
    val addedId: Long?,
    val splitThis: Boolean = false,
    val payers: List<Payer> = emptyList(),
    val paidBy: String? = null,
    val refusedSubmits: Int = 0,
    val customCategoryId: Long? = null,
    val customCategories: List<CustomCategory> = emptyList(),
    val photo: PhotoUi = PhotoUi.Idle,
    val photoName: String? = null,
    val photoFilled: Set<PhotoField> = emptySet(),
    val printedPrice: Boolean = false,
    val billCurrency: String? = null,
    val keepPhotoChoice: Boolean? = null,
    val canTakePhoto: Boolean = false,
    val sheet: PhotoSheetKind? = null,
    val launch: PhotoLaunch? = null,
    val news: PhotoNews? = null,
    val focusAmount: Boolean = false,
    val photoNotKept: Boolean = false,
    val photoPhoneFull: Boolean = false,
    val currency: String = Expense.INR,
    val currencies: List<String> = emptyList(),
    val decimalsCut: Boolean = false,
    val billAmountMinor: Long? = null,
    val rupeeChoices: RupeeChoices? = null,
    val fromGroup: Boolean = false,
    val income: Boolean = false,
    val incomeCategory: Category = Category.OTHER_INCOME,
    val cameInAs: PaidWith = PaidWith.CASH,
    val alreadyIncome: AlreadyIncome? = null,
    val startDate: LocalDate = today,
    val opened: Int = 0,
    val formNumber: Int = 0,
    val focusOnOpen: Boolean = false,
) {
    /** The category chosen, as one value. */
    val choice: CategoryChoice get() = CategoryChoice(category, customCategoryId)

    /** The month the expense counts in, for "Add to November". */
    val month: YearMonth get() = YearMonth.from(date)

    /** True when someone else paid: "Paid with" is then not asked (not designed). */
    val someoneElsePaid: Boolean get() = paidBy != null

    /** The month the photo's date counts in when it is not this month ("counts in October", F 174), or null. */
    val otherMonth: YearMonth? get() = month.takeIf { PhotoField.DATE in photoFilled && it != YearMonth.from(today) }

    /**
     * Keep this photo, as its switch shows it (spec-F.md b9; owner, 23 Dec, OW-6; spec-J.md 9.1 K1 to K5): on whenever a
     * photo is in the form, read or not, unless the person turned it off in this form ([keepPhotoChoice]); never on while
     * "Split this" is on, as a split never keeps its photo. Worked out here only, so a photo, Split this and a currency
     * chip all give the same answer.
     */
    val keepPhoto: Boolean get() = photoName != null && !splitThis && keepPhotoChoice != false

    /** True while the amount holds a printed price the photo filled: "Printed price (MRP)…" shows under it (F 168). */
    val showsPrintedPrice: Boolean get() = printedPrice && PhotoField.AMOUNT in photoFilled

    /** 1.0.0 part G: true while the payment is in rupees; Paid by, UPI, Split this and Count it in are offered only then. */
    val inRupees: Boolean get() = currency == Expense.INR

    /**
     * 1.0.0 part I: the Expense | Income switch shows on every way in but a group's form (spec-J.md R19), with Family
     * chosen too: an income is always the person's own.
     */
    val showsSides: Boolean get() = !fromGroup

    /** True while Next opens Split it: Split this is on, and the switch is on Expense. */
    val splits: Boolean get() = splitThis && !income

    /**
     * 1.0.0 part J (R25): true while the expense counts in Family: Count it in, which is there in rupees with Split this
     * off, is on Family. An income never does.
     */
    val countsInFamily: Boolean get() = scope == ExpenseScope.FAMILY && inRupees && !splitThis && !income

    /** 1.0.0 part G: the chip row shows with two or more added currencies (never from a group, G 216). */
    val showsCurrencies: Boolean get() = currencies.size > 1

    /**
     * 1.0.0 part G (G 219): the currency the photo's bill is in while it is not this payment's, or null: the line under the
     * amount names it while the amount is empty.
     */
    val otherBillCurrency: String? get() = billCurrency?.takeIf { it != currency }

    /** 1.0.0 part G (G 219): true when "Use US dollars" is offered: the bill's currency is one of the chips. */
    val canUseBillCurrency: Boolean get() = otherBillCurrency?.let { it in currencies } == true

    /** Making the first state. */
    companion object {
        /** The empty form for [today]: no amount, Other, Cash, today, Just me. */
        fun empty(today: LocalDate): AddExpenseUiState = AddExpenseUiState(
            amountText = "",
            amountError = false,
            whatFor = "",
            category = Category.OTHER,
            paidWith = PaidWith.CASH,
            date = today,
            today = today,
            scope = ExpenseScope.ME,
            pickingDate = false,
            saving = false,
            addedId = null,
        )
    }
}

/**
 * What Add expense had in rupees when a chip moved it to another currency, which offers none of Family, UPI or Split
 * this (1.0.0 part G, W9 review BW9-14): the rupee chip gives them back, as a currency change never meant to undo them.
 *
 * @param scope Count it in as it was in rupees.
 * @param paidWith Paid with as it was in rupees.
 * @param splitThis Split this as it was in rupees.
 * @param cameInAs 1.0.0 part I: Came in as, on the Income side, as it was in rupees (UPI is rupees only).
 */
@Immutable
data class RupeeChoices(
    val scope: ExpenseScope,
    val paidWith: PaidWith,
    val splitThis: Boolean,
    val cameInAs: PaidWith = PaidWith.CASH,
)

/**
 * One "Paid by" chip after "You": a member of the group the expense is for.
 *
 * @param memberId their member id in the group.
 * @param name their name.
 */
@Immutable
data class Payer(val memberId: String, val name: String)

/** Everything the person can do on Add expense. */
sealed interface AddExpenseEvent {
    /** The amount field changed to [text]. */
    data class AmountChanged(val text: String) : AddExpenseEvent

    /** "What was it for?" changed to [text]. */
    data class WhatForChanged(val text: String) : AddExpenseEvent

    /**
     * A category chip was tapped: the expense's, or the income's while the switch is on Income.
     *
     * @param customId the person's own category, with [category] Other; null for a built-in one.
     */
    data class CategoryChosen(val category: Category, val customId: Long? = null) : AddExpenseEvent

    /** A "Paid by" chip was tapped: [memberId], or null for "You". */
    data class PaidByChosen(val memberId: String?) : AddExpenseEvent

    /** Cash, UPI or Card was tapped. */
    data class PaidWithChosen(val paidWith: PaidWith) : AddExpenseEvent

    /** Just me or Family was tapped. */
    data class ScopeChosen(val scope: ExpenseScope) : AddExpenseEvent

    /** The date row was tapped: open the system date picker. */
    data object PickDate : AddExpenseEvent

    /** [date] was picked in the date picker. */
    data class DatePicked(val date: LocalDate) : AddExpenseEvent

    /** The date picker closed. */
    data object DatePickerClosed : AddExpenseEvent

    /** "Split this" was switched to [on]. */
    data class SplitThisChanged(val on: Boolean) : AddExpenseEvent

    /** "Add to <month>" was tapped. */
    data object Add : AddExpenseEvent

    /**
     * "Next: choose split" was tapped: the caller asks [AddExpenseViewModel.splitDraft] and opens Split it with it.
     */
    data object Next : AddExpenseEvent

    /** The back button was tapped. */
    data object Back : AddExpenseEvent

    /**
     * 1.0.0 part F (spec-F.md b4, b5): the photo row was tapped. It opens the photo sheet (and starts getting the reader
     * ready), or "Change the photo" after a photo; after a failed set-up it tries the set-up again.
     */
    data object PhotoRowTapped : AddExpenseEvent

    /** "Take a photo" on the sheet: an empty cache file is made for the camera app, which the route starts. */
    data object TakePhoto : AddExpenseEvent

    /** "Choose from your photos" on the sheet: the route starts Android's photo picker. */
    data object ChoosePhoto : AddExpenseEvent

    /** The route started what [AddExpenseUiState.launch] asked for. */
    data object PhotoLaunched : AddExpenseEvent

    /** No camera app answered (`ActivityNotFoundException`): the photo picker opens instead, with no message. */
    data object CameraNotFound : AddExpenseEvent

    /** The camera app came back. [taken] is its answer, which is not trusted: the file decides (b4). */
    data class PhotoTaken(val taken: Boolean) : AddExpenseEvent

    /** The photo picker came back with [uri] (a `content://` address), or null when nothing was picked. */
    data class PhotoPicked(val uri: String?) : AddExpenseEvent

    /** "Clear what the photo filled" on the sheet after a photo (F 169). */
    data object ClearPhoto : AddExpenseEvent

    /** Keep this photo was switched to [on]. */
    data class KeepPhotoChanged(val on: Boolean) : AddExpenseEvent

    /** The photo sheet closed: Cancel, Back, the scrim or a drag down. Nothing changes. */
    data object SheetClosed : AddExpenseEvent

    /** The screen focused the amount a read asked for ([AddExpenseUiState.focusAmount]). */
    data object AmountFocused : AddExpenseEvent

    /** 1.0.0 part J: the screen focused the empty amount the tab opened with ([AddExpenseUiState.focusOnOpen]). */
    data object OpenFocused : AddExpenseEvent

    /** The screen told screen readers the outcome of a read ([AddExpenseUiState.news]). */
    data object NewsTold : AddExpenseEvent

    /** 1.0.0 part G (S18, G 216, G 217): the chip of currency [code] was tapped: this payment is in it. */
    data class CurrencyChosen(val code: String) : AddExpenseEvent

    /** 1.0.0 part G (S18, G 219): "Use US dollars" under a bill's line: its chip is chosen and its amount filled. */
    data object UseBillCurrency : AddExpenseEvent

    /** 1.0.0 part I (S22, I 266, I 267): the switch moved to Income ([income]) or back to Expense. */
    data class SideChosen(val income: Boolean) : AddExpenseEvent

    /** 1.0.0 part I (S22, I 267): Cash, UPI or Bank was tapped under CAME IN AS. */
    data class CameInAsChosen(val way: PaidWith) : AddExpenseEvent
}

/** The ways of paying offered on Add expense, in the design's order. */
internal val ManualPaidWith: List<PaidWith> = listOf(PaidWith.CASH, PaidWith.UPI, PaidWith.CARD)

/** 1.0.0 part G (G 216): outside rupees Add expense offers Cash and Card only (UPI is rupees only). */
internal val ManualPaidWithAbroad: List<PaidWith> = listOf(PaidWith.CASH, PaidWith.CARD)

/** The ways of paying Add expense offers for a payment in [currency]. */
internal fun manualPaidWith(currency: String): List<PaidWith> =
    if (currency == Expense.INR) ManualPaidWith else ManualPaidWithAbroad

/**
 * 1.0.0 part G (spec-G.md b5, edge case 17): the amount [text] typed in [from] read again in [currency] when a chip moves
 * to it: the digits stay, decimals beyond what [currency] has are cut (none for yen, so "12.505" becomes "12"; two for
 * rupees). A decimal comma typed in [from] ("12,50" in US dollars) is its point here, so yen cut it to "12" and rupees
 * keep "12.50", never ₹1,250 (W9 review, BW9-8; [amountTextReadIn]).
 */
internal fun amountTextIn(text: String, currency: String, from: String = currency): String {
    val cleaned = cleanAmountText(amountTextReadIn(text, from, currency), currency)
    val point = cleaned.indexOf('.')
    val scale = CurrencyInfo.of(currency).scale
    // Rupees keep extra decimals while typing (they are refused on Add); a chip cuts them as for any currency.
    return if (point < 0 || cleaned.length - point - 1 <= scale) cleaned else cleaned.substring(0, point + 1 + scale)
}

/**
 * Add expense: stores an expense the person typed in by hand. It counts at once (status ADDED, source MANUAL). With
 * "Split this" on, nothing is stored here: "Next: choose split" hands the typed expense to Split it
 * ([splitDraft], [com.expenses.app.ui.nav.SplitTyped]), which makes the group expense.
 *
 * Paid by is You until a group is known. Opened from a Group page ([groupId]) the form starts with "Split this" on and
 * lists that group's people after You; turning "Split this" off puts Paid by back to You. From Home or Activity the
 * payer is You (not designed: the group is chosen on the next step, so its people are not known here).
 *
 * Opened from Home's Family side ([AddRequest.family]; 1.0.0, build/keep/v1.0.0/spec-F.md b1, F 159) Count it in starts
 * on Family; the person can still choose Just me. Family is rupees only (spec-G.md R5), so outside rupees the form starts
 * on Just me as from anywhere else.
 *
 * **Fill in from a photo** (1.0.0 part F, spec-F.md b4 to b9, with [photoTools]): the photo row opens the photo sheet;
 * the camera app or the photo picker hands one photo to the photo cache; the reader reads it off the main thread and
 * [ReceiptRules] turns what it read into values, which fill only fields that are empty or still hold a photo's values,
 * each saying so in words ([PhotoField]). The photo never adds the expense by itself. Keep this photo is on whenever a
 * photo is in, unless the person turned it off in this form (OW-6): "Add to <month>" then keeps a smaller copy with the
 * expense; a split never keeps it. The form's photo is deleted once the form is
 * gone ([onCleared]). Nothing read from the photo is logged or put in saved state: only the values filled are kept, as
 * typed values are.
 *
 * @param groupId the group the expense is for (a Group page's "Add"), or null.
 * @param expenses where the expense is stored and the category is guessed.
 * @param groups the group's people for "Paid by".
 * @param clock for today's date, the time of day and the time zone.
 * @param savedState where the form is kept while Android stops the app in the background.
 * @param customCategories the person's own categories (`CustomCategoryRepository.observeAll`).
 * @param openCurrency 1.0.0: the open currency's code when the form opened (the app root's, read with the settings
 * before the first screen), so the first frame is already in it.
 * @param photoTools 1.0.0 part F: the reader and the photo files; null for a form without the photo row's actions.
 * @param currencies 1.0.0 part G (S18): the open currency and the added ones (`SettingsRepository.openCurrency`), for
 * the chip row (spec-G.md b5); by default only [openCurrency], so no chips.
 * @param income 1.0.0 part I (spec-I.md b5): the switch starts on Income ([com.expenses.app.ui.nav.AddExpense.income]);
 * ignored from a group, which has no switch.
 * @param day 1.0.0 part I: the epoch day the form starts on ([com.expenses.app.ui.nav.AddExpense.day]: a past month's
 * last day, I 273), or null for today. Never after today.
 * @param foregrounds 1.0.0 part J: how many times the app came to the front (`AppContainer.foregrounds`).
 *
 * **One payment in another currency** (1.0.0 part G, S18; spec-G.md b5, G 216, G 217, G 219): with two or more added
 * currencies a chip row under the amount chooses this payment's currency; it starts on the open currency. Moving to a
 * chip keeps the digits typed and cuts decimals the currency does not have ([amountTextIn]). Outside rupees the
 * payment is the person's own: Split this goes off, Paid by goes back to You, UPI becomes Cash and Count it in Just me.
 * A bill in another currency ([AddExpenseUiState.billCurrency]) offers "Use US dollars" when that currency is added:
 * its chip is chosen and the amount the bill gave filled.
 *
 * **Income** (1.0.0 part I, S22; spec-I.md b5, I 266 to I 273): the switch first in the form ([AddExpenseEvent.SideChosen])
 * makes it Add income, in place. The amount, the currency, the date and the first field's text are one for both sides;
 * each side keeps its own category and way (Paid with, Came in as), and only the side shown is saved. Moving to Income
 * drops a photo that is in or on its way, with what it filled; moving back does not bring it back. The income's category
 * is guessed from who it came from (a payer rule of that name, then [IncomeWords]) until a chip is tapped. "Add income"
 * stores money in (`Direction.CREDIT`) that is the person's own, Just me, whatever Count it in says, with no photo: no
 * spending figure can hold it. An income of the same amount counted within 3 days is told under the amount
 * ([AddExpenseUiState.alreadyIncome]) and never stops it.
 *
 * **The Add tab** (1.0.0 part J, S26; build/keep/v1.0.0/spec-J.md R17, R20, R21, R26 to R34a). The tab's form is kept
 * while other tabs show, so it decides itself, each time the tab opens ([shown]), whether it is still a draft: one with an
 * amount, a word in the first field or a photo, made today, in a currency the person still has, and not added. Any other
 * is made fresh in place, as the opening asks ([AddRequest]): Family from Home's Family side in rupees, or on Income, in
 * the open currency, today. A draft opens as it was left; only a way in for income moves one with no photo in it to
 * Income. The form is also asked each time the app comes to the front ([foregrounds]), whichever tab shows: on another
 * day than it was made on, it is made fresh and its photo deleted; not when the app comes back from the form's own camera
 * or photo picker. A page of its own is no draft: on a later day only its photo goes.
 *
 * **Added once** (R34a). A form whose save started is never kept: once the row is written nothing of the form stays in
 * saved state and its photo is deleted, whichever screen shows by then. The moment of the tap is kept in saved state while
 * the save runs, so when Android stopped the app in between, the form looks for that very row: written, the form is as
 * added; not written, it is there again with what was typed. What Android keeps of a tab is from the moment it was left,
 * so a form left before its save ended comes back as still being added long after: [rememberAdded] notes the moment with
 * the row's id outside the form, and [addedRow] finds it then, also when the row was changed or deleted since (W12 review,
 * BW12-7).
 *
 * @param addedRow the id of the row that the form typed at a moment (epoch milliseconds) was added as, or null.
 * @param rememberAdded keeps, for the moment a form was typed at, the id of its row.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AddExpenseViewModel(
    private val groupId: String?,
    private val expenses: ExpenseRepository,
    groups: GroupsRepository,
    private val clock: Clock,
    private val savedState: SavedStateHandle,
    customCategories: Flow<List<CustomCategory>> = flowOf(emptyList()),
    private val openCurrency: String = Expense.INR,
    private val photoTools: PhotoTools? = null,
    private val currencies: Flow<OpenCurrency> = flowOf(OpenCurrency.of(openCurrency, setOf(openCurrency))),
    private val income: Boolean = false,
    private val day: Long? = null,
    private val foregrounds: StateFlow<Int> = MutableStateFlow(0),
    private val addedRow: suspend (typedAt: Long) -> Long? = { null },
    private val rememberAdded: suspend (typedAt: Long, expenseId: Long) -> Unit = { _, _ -> },
) : ViewModel() {
    /** True once the person picked a category; the guess from "What was it for?" then stops. */
    private var categoryChosenByHand = savedState[BY_HAND_KEY] ?: false

    /** The same for the income's category, guessed from "Where did it come from?". */
    private var incomeCategoryByHand = savedState[INCOME_BY_HAND_KEY] ?: false

    /**
     * True once the person picked a date, or opened the date picker on a date no photo filled: a photo's date then never
     * fills it (b7). Never true while the date still says "From your photo" (W6 review, BW6-1).
     */
    private var dateByHand = savedState[DATE_BY_HAND_KEY] ?: false

    /** 1.0.0 part J: the day the form was made (R31); a page's form: the day its photo is of. */
    private var madeOn: LocalDate = savedState.get<Long>(MADE_ON_KEY)?.let(LocalDate::ofEpochDay) ?: LocalDate.now(clock)

    private val form = MutableStateFlow(restore(savedState, LocalDate.now(clock)))

    private val group: Flow<GroupDetail?> = if (groupId == null) flowOf(null) else groups.observeGroup(groupId)

    /** The chips (1.0.0 part G): the added currencies in the Currency sheet's order; none from a group (rupees only). */
    private val chips: Flow<List<String>> =
        if (groupId != null) flowOf(emptyList()) else currencies.map { CurrencyCatalog.sheetOrder(it.added) }.distinctUntilChanged()

    /**
     * The income counted already that looks like the one typed (spec-I.md b5, I 270), looked for once the amount and the
     * date rest a moment ([REST_MILLIS]), so the line does not come and go while an amount is typed. Not looked for once
     * the income is being added: it would find itself.
     */
    private val alreadyIncome: Flow<AlreadyIncome?> = form
        .map { form -> if (form.income) Triple(parseAmountMinor(form.amountText, form.currency), form.currency, form.date) else null }
        .distinctUntilChanged()
        .transformLatest { typed ->
            val amount = typed?.first ?: return@transformLatest emit(null)
            delay(REST_MILLIS)
            val found = expenses.countedIncomeNear(amount, typed.second, typed.third)
            if (form.value.saving || form.value.addedId != null) return@transformLatest
            emit(found?.let { AlreadyIncome(it.amountMinor, it.currency, it.payee, it.occurredAt.atZone(clock.zone).toLocalDate()) })
        }
        .onStart { emit(null) }

    /** The screen's state. */
    val state: StateFlow<AddExpenseUiState> = combine(
        form, group, customCategories, chips, alreadyIncome,
    ) { form, group, custom, chips, already ->
        // One of the person's own deleted meanwhile is its fallback, Other.
        val known = form.customCategoryId?.let { id -> custom.any { it.id == id } } != false
        withPayers(form, group).copy(
            customCategories = custom,
            customCategoryId = form.customCategoryId.takeIf { known },
            currencies = chips,
            alreadyIncome = already?.takeIf {
                form.income && it.isAbout(parseAmountMinor(form.amountText, form.currency), form.currency, form.date)
            },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), form.value)

    private var guess: Job? = null

    /** The income's category being guessed. */
    private var incomeGuess: Job? = null

    /**
     * The picked photo being copied into the cache, until the form takes it in (W10 review, BW10-5): its file's name, or
     * null when there is nothing to take. It runs outside the form's scope, so Back right after Add does not take the
     * photo from the expense; [onCleared] ends it otherwise.
     */
    private var copying: Deferred<String?>? = null

    /** What the photo row showed before [copying] began: shown again when there is nothing to take. */
    private var photoBeforeCopy: PhotoUi = PhotoUi.Idle

    /** Getting the reader ready and reading the form's photo; cancelled by a new photo, Clear, Add and leaving. */
    private var reading: Job? = null

    /** The expense being added, which goes on when the form is left meanwhile (OW-6). */
    private var adding: Job? = null

    /** Cache files this form made and has not deleted yet, its photo's too: all are deleted once the form is gone. */
    private val owned = mutableSetOf<String>()

    /** Numbers [AddExpenseUiState.news]. */
    private var newsCount = 0

    /** 1.0.0 part J: what the Add tab was last opened with, or null for a page of its own, which never asks. */
    private var request: AddRequest? = null

    /**
     * The opening the form that Android stopped was shown for: its number once more is the person coming back to it, not
     * an opening (R32), so what they chose stays, also with nothing typed yet.
     */
    private var shownBefore: Int? = savedState[OPENED_KEY]

    /** Making the form ready for [request]. */
    private var opening: Job? = null

    /** After Android stopped the app while the form was being added: finding out whether its row was written. */
    private var settling: Job? = null

    /** True from the moment the camera app or the photo picker starts until it answers. */
    private var photoAppOpen = false

    /**
     * How many times the app had come to the front when the camera or the picker last answered: the return from them is
     * one of these, and no reason to look at the day (R31).
     */
    private var answeredAt = 0

    /** True while a photo from the form's own camera or picker is still to come, also after Android stopped the app. */
    private val photoOnItsWay: Boolean
        get() = photoAppOpen || form.value.launch != null || savedState.get<String>(PENDING_PHOTO_KEY) != null

    init {
        savedState.keepForm(viewModelScope, form) {
            // Added: nothing of it is kept (part J, R34a).
            if (it.addedId != null) return@keepForm forget()
            set(MADE_ON_KEY, madeOn.toEpochDay())
            set(FORM_NUMBER_KEY, it.formNumber)
            set(OPENED_KEY, it.opened)
            set(AMOUNT_KEY, it.amountText)
            set(WHAT_FOR_KEY, it.whatFor)
            set(CATEGORY_KEY, it.choice.encode())
            set(PAID_WITH_KEY, it.paidWith.name)
            set(DATE_KEY, it.date.toEpochDay())
            set(SCOPE_KEY, it.scope.name)
            set(PICKING_KEY, it.pickingDate)
            set(BY_HAND_KEY, categoryChosenByHand)
            set(SPLIT_KEY, it.splitThis)
            set(PAID_BY_KEY, it.paidBy)
            // 1.0.0 part F (spec-F.md (c)): the photo's file and the fields it filled, never what was read from it.
            set(PHOTO_FILE_KEY, it.photoName)
            set(PHOTO_OUTCOME_KEY, outcomeOf(it.photo))
            set(PHOTO_FILLED_KEY, ArrayList(it.photoFilled.map(PhotoField::name)))
            set(PRINTED_PRICE_KEY, it.printedPrice)
            set(PHOTO_CURRENCY_KEY, it.billCurrency)
            // What the person did with the switch, not what it shows: nothing while they have not touched it (OW-6).
            set(KEEP_PHOTO_CHOICE_KEY, it.keepPhotoChoice)
            set(DATE_BY_HAND_KEY, dateByHand)
            // 1.0.0 part G (S18): the payment's currency, a code; never the amount a bill gave.
            set(CURRENCY_KEY, it.currency)
            // W9 review (BW9-14): what rupees had, for the rupee chip.
            set(RUPEE_SCOPE_KEY, it.rupeeChoices?.scope?.name)
            set(RUPEE_PAID_WITH_KEY, it.rupeeChoices?.paidWith?.name)
            set(RUPEE_SPLIT_KEY, it.rupeeChoices?.splitThis)
            // 1.0.0 part I (S22): the side, and what only the Income side has.
            set(INCOME_SIDE_KEY, it.income)
            set(INCOME_CATEGORY_KEY, it.incomeCategory.name)
            set(INCOME_BY_HAND_KEY, incomeCategoryByHand)
            set(CAME_IN_AS_KEY, it.cameInAs.name)
            set(RUPEE_CAME_IN_AS_KEY, it.rupeeChoices?.cameInAs?.name)
        }
        val savingAt = savedState.get<Long>(SAVING_KEY)
        if (savingAt != null) settling = viewModelScope.launch { settle(savingAt) }
        form.value.photoName?.let(::restorePhoto)
        viewModelScope.launch { foregrounds.drop(1).collect(::cameToFront) }
        photoTools?.forms?.opened { photoOnItsWay || form.value.saving }?.let(::addCloseable)
    }

    // ---- 1.0.0 part J: the Add tab (spec-J.md R26 to R34a) ----

    /**
     * The Add tab shows this form for [request]. Once for each opening (its number), so not again when the phone is turned
     * or the person comes back from the split pages, and once after Android stopped the app. [AddExpenseUiState.opened]
     * is the request's number when the form is ready.
     */
    fun shown(request: AddRequest) {
        if (request == this.request) return
        this.request = request
        val cameBack = shownBefore == request.number
        shownBefore = null
        opening?.cancel()
        opening = viewModelScope.launch {
            settling?.join()
            // The open currency and the added ones, read as one: the form starts in the one and asks for the others.
            val open = currencies.first()
            val now = form.value
            when {
                // Back before the save ended: Expense added comes when it has, as if the tab had never been left.
                now.saving -> Unit
                now.addedId != null || !isOfToday(open) || !(cameBack || isDraft()) -> startFresh(request, open)
                // "Add income" with a draft no photo is in, or filled: the switch moves, what was typed stays (R30).
                request.income && !cameBack && !hasPhoto() && now.photoFilled.isEmpty() -> sideChosen(true)
            }
            form.update { it.copy(opened = request.number, focusOnOpen = it.amountText.isEmpty() && !it.saving && !photoOnItsWay) }
        }
    }

    /** Whether the form may stay (R31): made today, and in a currency the person has. */
    private fun isOfToday(open: OpenCurrency): Boolean = madeOn == LocalDate.now(clock) && form.value.currency in open.added

    /**
     * Whether something is in the form, so it is a draft (R29): an amount, a word or a photo. A photo the camera is still
     * taking is something: the app was stopped meanwhile, and the photo comes in now.
     */
    private fun isDraft(): Boolean = form.value.let { it.amountText.isNotEmpty() || it.whatFor.isNotBlank() } || hasPhoto()

    /** True while a photo is in the form or on its way into it. */
    private fun hasPhoto(): Boolean = form.value.photoName != null || copying != null || photoOnItsWay

    /**
     * Makes the form the one [request] asks for, in place (R20, R21, R29): nothing typed, today, in the open currency,
     * scrolled to its top. The photo of the one before, read, being read or being taken, is deleted.
     */
    private fun startFresh(request: AddRequest, open: OpenCurrency) {
        guess?.cancel()
        incomeGuess?.cancel()
        dropPhotoFiles()
        savedState.remove<Long>(SAVING_KEY)
        categoryChosenByHand = false
        incomeCategoryByHand = false
        dateByHand = false
        val today = LocalDate.now(clock)
        madeOn = today
        form.update {
            AddExpenseUiState.empty(today).copy(
                scope = if (request.family && open.isRupees) ExpenseScope.FAMILY else ExpenseScope.ME,
                currency = open.code,
                income = request.income,
                photo = noPhoto(photoTools),
                canTakePhoto = photoTools?.canTakePhoto ?: false,
                opened = it.opened,
                formNumber = it.formNumber + 1,
            )
        }
    }

    /** Ends what is being done with a photo and deletes every photo file of the form, the camera's empty one too. */
    private fun dropPhotoFiles() {
        reading?.cancel()
        copying?.cancel()
        copying = null
        photoAppOpen = false
        (owned + listOfNotNull(savedState.remove<String>(PENDING_PHOTO_KEY))).forEach(::discard)
    }

    /**
     * The app came to the front for the [count]th time (R31). On another day than the form was made on, the tab's form is
     * made fresh, seen or not; on a page of its own only the photo goes, and what it filled stays, as after a stop by
     * Android ([restorePhoto]). Nothing while the form is being added, nor on the return from its own camera or picker.
     */
    private suspend fun cameToFront(count: Int) {
        if (photoOnItsWay || count <= answeredAt || madeOn == LocalDate.now(clock)) return
        opening?.join()
        val open = currencies.first()
        val now = form.value
        val today = LocalDate.now(clock)
        if (now.saving || now.addedId != null || photoOnItsWay || madeOn == today) return
        val asked = request
        if (asked != null) {
            startFresh(asked, open)
        } else if (madeOn < today) {
            madeOn = today
            savedState[MADE_ON_KEY] = today.toEpochDay()
            if (now.photoName == null && copying == null) return
            dropPhotoFiles()
            form.update { it.copy(photoName = null, photo = noPhoto(photoTools), sheet = null, news = null) }
        }
    }

    /**
     * The form comes back after Android stopped the app while it was being added at [savingAt] (R34a): its row was either
     * written, and the form is as added; or the save never got to it, and the form is as it was typed. Written is what was
     * noted then ([rememberAdded]), or, when the app was stopped before that, a row of the very moment it was typed at.
     */
    private suspend fun settle(savingAt: Long) {
        val now = form.value
        val amount = parseAmountMinor(now.amountText, now.currency)
        val written = noted { addedRow(savingAt) }
            ?: amount?.let { expenses.typedAt(Instant.ofEpochMilli(savingAt), it, now.currency) }
        if (written != null) {
            added(written, photoNotKept = false, phoneFull = false)
        } else {
            savedState.remove<Long>(SAVING_KEY)
            form.update { it.copy(saving = false) }
        }
    }

    /** The row [id] is written: the form is added, nothing of it is kept, and its photo is deleted (R34a). */
    private fun added(id: Long, photoNotKept: Boolean, phoneFull: Boolean) {
        form.update { it.copy(saving = false, addedId = id, photoNotKept = photoNotKept, photoPhoneFull = phoneFull) }
        forget()
        dropPhotoFiles()
    }

    /** What [act] says of the forms that were added; null when it cannot be read or kept: the row itself is looked for then. */
    private suspend fun <T> noted(act: suspend () -> T): T? = try {
        act()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Takes everything the form keeps out of saved state, but for its number. */
    private fun forget() = FORM_KEYS.forEach { savedState.remove<Any?>(it) }

    /** Handles what the person did. Next and Back are handled by the caller and ignored here. */
    fun onEvent(event: AddExpenseEvent) {
        when (event) {
            is AddExpenseEvent.AmountChanged -> form.update {
                val text = cleanAmountText(event.text, it.currency)
                it.copy(
                    amountText = text,
                    amountError = false,
                    decimalsCut = it.decimalsCut && text == it.amountText,
                    photoFilled = it.photoFilled.changed(PhotoField.AMOUNT, text != it.amountText),
                )
            }
            is AddExpenseEvent.WhatForChanged -> whatForChanged(event.text)
            is AddExpenseEvent.CategoryChosen -> {
                // Too late for the expense being added, which has the category its chip showed at Add.
                if (form.value.saving || form.value.addedId != null) return
                // A chip of the side the switch just left.
                if (event.category.isIncome != form.value.income) return
                if (event.category.isIncome) {
                    incomeCategoryByHand = true
                    // Kept here too: a tap on the chip the guess chose already changes nothing in the form, so the form
                    // is not saved again (W11 review, BW11-3).
                    savedState[INCOME_BY_HAND_KEY] = true
                    incomeGuess?.cancel()
                    form.update { it.copy(incomeCategory = event.category) }
                    return
                }
                categoryChosenByHand = true
                savedState[BY_HAND_KEY] = true
                guess?.cancel()
                val choice = CategoryChoice(event.category, event.customId)
                // A tap is the person's choice, even on the chip the photo chose: the tag goes, so a second photo or
                // Clear never changes it (W6 review, questions.md BW6-1).
                form.update {
                    it.copy(category = choice.category, customCategoryId = choice.customId, photoFilled = it.photoFilled - PhotoField.CATEGORY)
                }
            }
            is AddExpenseEvent.PaidByChosen -> form.update { f -> f.copy(paidBy = if (f.splitThis) event.memberId else null) }
            is AddExpenseEvent.PaidWithChosen -> form.update {
                if (event.paidWith in manualPaidWith(it.currency)) it.copy(paidWith = event.paidWith) else it
            }
            // Count it in is rupees only (Family is rupees only, spec-G.md R5).
            is AddExpenseEvent.ScopeChosen -> form.update { if (it.inRupees) it.copy(scope = event.scope) else it }
            AddExpenseEvent.PickDate -> {
                // Opening the picker on today keeps a photo off the date; on a photo's date, which keeps its words
                // when the picker is cancelled, only a date picked makes it the person's (W6 review, BW6-1).
                if (PhotoField.DATE !in form.value.photoFilled) dateByHand = true
                form.update { it.copy(pickingDate = true) }
            }
            is AddExpenseEvent.DatePicked -> {
                dateByHand = true
                form.update {
                    it.copy(date = minOf(event.date, it.today), pickingDate = false, photoFilled = it.photoFilled - PhotoField.DATE)
                }
            }
            AddExpenseEvent.DatePickerClosed -> form.update { it.copy(pickingDate = false) }
            // Without a split nobody else can have paid: Paid by goes back to You. A split never keeps its photo
            // (spec-F.md b9): Keep this photo goes off while Split this is on, and comes back on when it is turned off,
            // unless the person turned Keep off (spec-J.md 9.1 K5). A Keep turned on by hand before is forgotten: they
            // chose Split this after it.
            // Split this is rupees only (spec-G.md R2): it cannot be turned on for a payment in another currency.
            is AddExpenseEvent.SplitThisChanged -> form.update {
                if (event.on && !it.inRupees) return@update it
                it.copy(
                    splitThis = event.on,
                    paidBy = if (event.on) it.paidBy else null,
                    keepPhotoChoice = it.keepPhotoChoice.takeUnless { keep -> event.on && keep == true },
                )
            }
            AddExpenseEvent.Add -> add()
            AddExpenseEvent.Next, AddExpenseEvent.Back -> Unit
            AddExpenseEvent.PhotoRowTapped -> photoRowTapped()
            AddExpenseEvent.TakePhoto -> takePhoto()
            AddExpenseEvent.ChoosePhoto -> form.update { it.copy(sheet = null, launch = PhotoLaunch.Picker) }
            AddExpenseEvent.PhotoLaunched -> {
                photoAppOpen = true
                form.update { it.copy(launch = null) }
            }
            AddExpenseEvent.CameraNotFound -> cameraNotFound()
            is AddExpenseEvent.PhotoTaken -> {
                photoAppAnswered()
                photoTaken()
            }
            is AddExpenseEvent.PhotoPicked -> {
                photoAppAnswered()
                photoPicked(event.uri)
            }
            AddExpenseEvent.ClearPhoto -> clearPhoto()
            // The person's choice for this form: their Off holds through another photo (OW-6, BS14-6).
            is AddExpenseEvent.KeepPhotoChanged -> form.update {
                if (it.photoName != null && !it.splitThis) it.copy(keepPhotoChoice = event.on) else it
            }
            AddExpenseEvent.SheetClosed -> form.update { it.copy(sheet = null) }
            AddExpenseEvent.AmountFocused -> form.update { it.copy(focusAmount = false) }
            AddExpenseEvent.OpenFocused -> form.update { it.copy(focusOnOpen = false) }
            AddExpenseEvent.NewsTold -> form.update { it.copy(news = null) }
            is AddExpenseEvent.CurrencyChosen -> currencyChosen(event.code)
            AddExpenseEvent.UseBillCurrency -> state.value.takeIf { it.canUseBillCurrency }?.otherBillCurrency?.let(::currencyChosen)
            is AddExpenseEvent.SideChosen -> sideChosen(event.income)
            is AddExpenseEvent.CameInAsChosen -> form.update {
                if (event.way in cameInAsWays(it.currency)) it.copy(cameInAs = event.way) else it
            }
        }
    }

    /**
     * The switch moved (1.0.0 part I, spec-I.md b5), in place: the amount, the currency, the date and the first field's
     * text stay, and each side has its own category and way. Moving to Income drops a photo that is in, being copied or
     * read, and clears what it filled, as "Clear what the photo filled" does. The side shown guesses its category from
     * the text as it is now, unless the person tapped one there.
     */
    private fun sideChosen(income: Boolean) {
        val current = form.value
        if (current.fromGroup || current.income == income || current.saving || current.addedId != null) return
        if (income) clearPhoto()
        form.update { it.copy(income = income, sheet = null, launch = null) }
        guessCategory()
    }

    /**
     * This payment is in [code] now (spec-G.md b5): only a chip the row shows, never from a group. The digits stay, read
     * in [code] ([amountTextIn]); the error line says so when decimals were cut. An amount a bill in the currency left
     * behind gave goes, so its line and "Use …" show again; a bill in [code] fills the empty amount (G 219). Outside
     * rupees the payment is the person's own, Just me, paid with Cash or Card; what that took away comes back with the
     * rupee chip (W9 review, BW9-14: [RupeeChoices]), but a way of paying chosen meanwhile stays.
     */
    private fun currencyChosen(code: String) {
        val current = state.value
        if (code == current.currency || code !in current.currencies || current.saving || current.addedId != null) return
        form.update { f ->
            // An amount a photo filled is in the currency the form had then: a rupee bill read in rupees has no
            // billCurrency, so it is that one ("This bill looks like rupees." / "Use rupees" in dollars, G 219).
            val fromBill = PhotoField.AMOUNT in f.photoFilled
            val billCurrency = f.billCurrency ?: f.currency.takeIf { fromBill }
            val billMinor = f.billAmountMinor ?: parseAmountMinor(f.amountText, f.currency).takeIf { fromBill }
            val kept = if (fromBill) "" else amountTextIn(f.amountText, code, from = f.currency)
            val cut = !fromBill && kept.count(Char::isDigit) < f.amountText.count(Char::isDigit)
            val billAmount = billMinor?.takeIf { billCurrency == code && it <= CurrencyInfo.of(code).capMinor }
            val filled = billAmount != null && kept.isEmpty()
            val rupees = code == Expense.INR
            // Leaving rupees keeps what they had; coming back gives it back.
            val stash = if (f.currency == Expense.INR) RupeeChoices(f.scope, f.paidWith, f.splitThis, f.cameInAs) else f.rupeeChoices
            val back = stash.takeIf { rupees }
            val abroadPaidWith = if (f.paidWith in manualPaidWith(code)) f.paidWith else PaidWith.CASH
            f.copy(
                currency = code,
                billCurrency = billCurrency,
                billAmountMinor = billMinor,
                amountText = if (filled) amountFieldText(billAmount, code) else kept,
                amountError = false,
                decimalsCut = cut,
                photoFilled = when {
                    filled -> f.photoFilled + PhotoField.AMOUNT
                    fromBill -> f.photoFilled - PhotoField.AMOUNT
                    else -> f.photoFilled
                },
                // Split this comes back with the rest, and its photo is then not kept, as the Keep row says. Only a Keep
                // this photo turned on by hand wins over it: it is on by itself with every photo (spec-J.md 9.1 K7).
                splitThis = if (back != null) back.splitThis && !(f.keepPhoto && f.keepPhotoChoice == true) else f.splitThis && rupees,
                paidBy = f.paidBy.takeIf { rupees },
                // The rupee way of paying comes back only if the one a chip put in its place was not changed since.
                paidWith = when {
                    back != null && f.paidWith == abroadOf(back.paidWith) -> back.paidWith
                    else -> abroadPaidWith
                },
                // Came in as goes the same way on the Income side: UPI is rupees only (I 271).
                cameInAs = when {
                    back != null && f.cameInAs == cashForUpi(back.cameInAs) -> back.cameInAs
                    rupees -> f.cameInAs
                    else -> cashForUpi(f.cameInAs)
                },
                scope = back?.scope ?: if (rupees) f.scope else ExpenseScope.ME,
                rupeeChoices = stash.takeUnless { rupees },
            )
        }
    }

    /** The way of paying a chip out of rupees puts in place of [rupee]: itself, or Cash for UPI. */
    private fun abroadOf(rupee: PaidWith): PaidWith = if (rupee in ManualPaidWithAbroad) rupee else PaidWith.CASH

    /** The way an income came in that a chip out of rupees puts in place of [rupee]: itself, or Cash for UPI. */
    private fun cashForUpi(rupee: PaidWith): PaidWith = if (rupee == PaidWith.UPI) PaidWith.CASH else rupee

    /**
     * The typed expense for Split it ("Next: choose split"), or null when the amount is not right (the screen then
     * says so) or "Split this" is off, or the switch is on Income. It never carries the photo (spec-F.md b9).
     */
    fun splitDraft(): TypedExpense? {
        val current = form.value
        if (!current.splits || current.saving) return null
        val amount = parseAmountMinor(current.amountText, current.currency)
        if (amount == null) {
            form.update { it.copy(amountError = true, refusedSubmits = it.refusedSubmits + 1) }
            return null
        }
        // Only someone the "Paid by" chips show: a member who left meanwhile is no longer offered.
        val paidBy = current.paidBy?.takeIf { id -> state.value.payers.any { it.memberId == id } }
        return TypedExpense(
            amountMinor = amount,
            whatFor = current.whatFor.trim(),
            category = current.category,
            epochDay = current.date.toEpochDay(),
            customCategoryId = state.value.customCategoryId,
            paidByMemberId = paidBy,
            paidWith = current.paidWith,
            groupId = groupId,
            currency = current.currency,
        )
    }

    /** [form] with the group's people as "Paid by" chips, while "Split this" is on. */
    private fun withPayers(form: AddExpenseUiState, group: GroupDetail?): AddExpenseUiState {
        if (!form.splitThis || group == null) return form.copy(payers = emptyList(), paidBy = null)
        // First names, as 15 draws the chips; whole names where two clash.
        val everyone = group.members.map { it.member.name }
        val payers = group.members
            .filter { !it.isMe && !it.member.removed }
            .map { Payer(it.member.id, shortName(it.member.name, everyone)) }
        return form.copy(payers = payers, paidBy = form.paidBy?.takeIf { id -> payers.any { it.memberId == id } })
    }

    private fun whatForChanged(text: String) {
        form.update { it.copy(whatFor = text, photoFilled = it.photoFilled.changed(PhotoField.WHAT_FOR, text != it.whatFor)) }
        guessCategory()
    }

    /** Guesses the category of the side shown from the first field, unless the person tapped a chip on that side. */
    private fun guessCategory() {
        val current = form.value
        when {
            current.income -> if (!incomeCategoryByHand) guessIncomeFrom(current.whatFor)
            !categoryChosenByHand -> guessFrom(current.whatFor)
        }
    }

    /**
     * Guesses the income's category from who it came from, [text], unless the text changed meanwhile (spec-I.md b5): the
     * payer rule of that name first ("Every time from …"), then its words ([IncomeWords]), else Other income. A rule that
     * says never to count that payer by itself names no category, so the words decide.
     */
    private fun guessIncomeFrom(text: String) {
        incomeGuess?.cancel()
        incomeGuess = viewModelScope.launch {
            val rule = if (text.isBlank()) null else expenses.incomeRuleFor(text)
            val guessed = rule?.takeIf { it.isIncome } ?: IncomeWords.guess(text)
            form.update { if (it.whatFor == text) it.copy(incomeCategory = guessed) else it }
        }
    }

    /**
     * Guesses the category from what it was for, [text], unless the text changed meanwhile. A guess that names no
     * category keeps one a photo chose (questions.md BS14-4); one that names another category replaces it, and the
     * category's tag goes.
     */
    private fun guessFrom(text: String) {
        guess?.cancel()
        guess = viewModelScope.launch {
            val guessed = if (text.isBlank()) CategoryChoice(Category.OTHER) else expenses.guessChoice(text)
            form.update {
                when {
                    it.whatFor != text -> it
                    PhotoField.CATEGORY in it.photoFilled && guessed == CategoryChoice(Category.OTHER) -> it
                    else -> it.copy(
                        category = guessed.category,
                        customCategoryId = guessed.customId,
                        photoFilled = it.photoFilled.changed(PhotoField.CATEGORY, guessed != it.choice),
                    )
                }
            }
        }
    }

    private fun add() {
        val current = form.value
        if (current.saving || current.addedId != null || current.splits) return
        val amount = parseAmountMinor(current.amountText, current.currency)
        if (amount == null) {
            form.update { it.copy(amountError = true, refusedSubmits = it.refusedSubmits + 1) }
            return
        }
        guess?.cancel()
        incomeGuess?.cancel()
        // Nothing the photo reads may change the form once it is being added.
        reading?.cancel()
        // Today is now; another day has the time of day it is typed at.
        val occurredAt = current.date.atTime(LocalTime.now(clock)).atZone(clock.zone).toInstant()
        // Kept until the row is written: Android may stop the app in between, and the form must then not be added again
        // ([settle]; part J, R34a).
        savedState[SAVING_KEY] = occurredAt.toEpochMilli()
        form.update { it.copy(saving = true) }
        // Not cancelled when the form is left: keeping the photo comes first and takes a moment, on every photo now that
        // Keep is on by default (OW-6), and the expense the person added must not be lost with it.
        adding = viewModelScope.launch { withContext(NonCancellable) { save(current, amount, occurredAt) } }
    }

    /**
     * Adds what [current] says (the form as it was at the tap; nothing done to it since counts), [amount] in its currency,
     * at [occurredAt]: the income while the switch is on Income, else the expense. The row is noted for [settle].
     */
    private suspend fun save(current: AddExpenseUiState, amount: Long, occurredAt: Instant) {
        val id = if (current.income) saveIncome(current, amount, occurredAt) else saveExpense(current, amount, occurredAt)
        // After Expense added is on its way: writing it down must not hold that up.
        noted { rememberAdded(occurredAt.toEpochMilli(), id) }
    }

    /**
     * Adds the income [current] says (1.0.0 part I, spec-I.md b5): money in, in its income category, the person's own
     * whatever Count it in says. Nothing of the expense side goes with it: no photo, no split, no category of its own.
     * Returns the row's id.
     */
    private suspend fun saveIncome(current: AddExpenseUiState, amount: Long, occurredAt: Instant): Long {
        val id = expenses.addManual(
            amountMinor = amount,
            counterparty = current.whatFor,
            category = current.incomeCategory,
            occurredAt = occurredAt,
            paidWith = current.cameInAs,
            scope = ExpenseScope.ME,
            currency = current.currency,
            direction = Direction.CREDIT,
        )
        added(id, photoNotKept = false, phoneFull = false)
        return id
    }

    /** Adds the expense [current] says, with its photo when Keep this photo is on. Returns the row's id. */
    private suspend fun saveExpense(current: AddExpenseUiState, amount: Long, occurredAt: Instant): Long {
        val tools = photoTools
        val copy = copying
        // Keep this photo (spec-F.md b9): a smaller copy without EXIF in the kept photos' folder, named by the row.
        val kept = when {
            tools == null -> null
            copy == null -> current.photoName?.takeIf { current.keepPhoto }?.let { keepOrFailed(tools, it) }
            // A picked photo is still on its way in (BW10-5). Not wanted: it goes. Else it is the expense's photo, never
            // the one before it, and one that does not come in time is told like any other that was not kept.
            current.keepPhotoChoice == false -> null.also { copy.cancel() }
            else -> copiedInTime(copy)?.let { keepOrFailed(tools, it) } ?: KeepResult.Failed
        }
        val photoFile = (kept as? KeepResult.Kept)?.fileName
        val id = try {
            expenses.addManual(
                amountMinor = amount,
                counterparty = current.whatFor,
                category = current.category,
                occurredAt = occurredAt,
                paidWith = current.paidWith,
                scope = current.scope,
                // With [current]'s category, never the one a chip tapped since gives (W10 review, BW10-14).
                customCategoryId = current.customCategoryId,
                // 1.0.0 part G (S18, G 216 to G 218): the chip's currency; Just me outside rupees.
                currency = current.currency,
                photoFile = photoFile,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // The row was not written: its photo goes too (b9).
            if (tools != null && photoFile != null) tools.cleanup.launch { tools.files.deleteKept(photoFile) }
            throw e
        }
        // Keep was on (it is unless turned off, OW-6) but the photo was not kept, for any reason: Expense added says so,
        // naming a full phone (b9; CL-4).
        added(id, photoNotKept = kept != null && kept !is KeepResult.Kept, phoneFull = kept == KeepResult.NoSpace)
        return id
    }

    /**
     * Keeps the form's photo [name] with the expense being added. Anything that goes wrong while keeping it is
     * [KeepResult.Failed]: Keep this photo is on by default (OW-6), so a photo that cannot be kept must never cost the
     * person the expense. Expense added then says the photo was not kept.
     */
    private suspend fun keepOrFailed(tools: PhotoTools, name: String): KeepResult = try {
        tools.files.keep(name)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        KeepResult.Failed
    } catch (_: OutOfMemoryError) {
        // The photo is decoded whole to make its copy.
        KeepResult.Failed
    }

    // ---- 1.0.0 part F: fill in from a photo (spec-F.md b4 to b9) ----

    private fun photoRowTapped() {
        val tools = photoTools ?: return
        val current = form.value
        when (current.photo) {
            PhotoUi.Idle, PhotoUi.CouldNotRead, is PhotoUi.Filled -> {
                // The first tap starts getting the reader ready, so a first-use download runs while the camera is open
                // (b5). It does nothing once ready, while getting ready, or when Play services cannot run it.
                tools.reader.prepare()
                if (current.photoName == null && tools.reader.readiness.value == PhotoReadiness.NeedsPlayServices) {
                    form.update { it.copy(photo = PhotoUi.NeedsPlayServices) }
                    return
                }
                // "Change the photo" while anything still holds a photo's values, so it can be cleared (BS14-3).
                val after = current.photo is PhotoUi.Filled || current.photoFilled.isNotEmpty()
                form.update { it.copy(sheet = if (after) PhotoSheetKind.AfterPhoto else PhotoSheetKind.Choose) }
            }
            // Tries the set-up again; the same photo is read once the reader is ready (b5).
            PhotoUi.SetupFailed, PhotoUi.Offline -> {
                tools.reader.prepare()
                val name = current.photoName
                if (name != null && reading?.isActive != true) read(name)
            }
            is PhotoUi.GettingReady, PhotoUi.Reading, PhotoUi.NeedsPlayServices -> Unit
        }
    }

    private fun takePhoto() {
        val tools = photoTools ?: return
        form.update { it.copy(sheet = null) }
        viewModelScope.launch {
            val file = tools.files.newCameraFile() ?: return@launch
            // The switch moved to Income meanwhile, which has no photo.
            if (form.value.income) return@launch discard(file.name)
            owned += file.name
            // Kept before the camera starts: Android may stop the app while the camera is open (b4).
            savedState[PENDING_PHOTO_KEY] = file.name
            form.update { it.copy(launch = PhotoLaunch.Camera(file.uri)) }
        }
    }

    /** The camera or the picker answered: the return from it is not looked at for the day (part J, R31). */
    private fun photoAppAnswered() {
        photoAppOpen = false
        answeredAt = foregrounds.value
    }

    private fun cameraNotFound() {
        savedState.remove<String>(PENDING_PHOTO_KEY)?.let(::discard)
        form.update { it.copy(launch = PhotoLaunch.Picker) }
    }

    /** The camera app came back: the file holds the photo, or it is empty and the shot was cancelled (b4). */
    private fun photoTaken() {
        val tools = photoTools ?: return
        val name = savedState.remove<String>(PENDING_PHOTO_KEY) ?: return
        owned += name
        viewModelScope.launch {
            if (!tools.files.hasPhoto(name) || form.value.income) return@launch discard(name)
            copying?.cancel()
            copying = null
            arrived(name)
        }
    }

    /**
     * The photo picker came back: the photo is copied at once, as its address lasts only until the app restarts. One that
     * is not on the phone (a cloud photo) can take a while, so the row says "Reading" from the pick on, and Add waits for
     * it ([copiedInTime]). A second pick takes the place of one still being copied.
     */
    private fun photoPicked(uri: String?) {
        val tools = photoTools ?: return
        val current = form.value
        if (uri == null || current.income || current.saving || current.addedId != null) return
        if (copying == null) photoBeforeCopy = current.photo
        copying?.cancel()
        form.update { it.copy(photo = PhotoUi.Reading, news = null) }
        val copy = tools.cleanup.async { copyOrNull(tools, uri) }
        copying = copy
        viewModelScope.launch {
            val name = copy.nameOrNull()
            // Another photo took its place, or the photo was cleared: one that was copied all the same goes.
            if (copying !== copy) {
                name?.let(::discard)
                return@launch
            }
            copying = null
            arrived(name)
        }
    }

    /** A photo is in the cache as [name] for the form to take in, or there was nothing to copy (null). */
    private fun arrived(name: String?) {
        if (name == null) {
            form.update { if (it.photo == PhotoUi.Reading && reading?.isActive != true) it.copy(photo = photoBeforeCopy) else it }
            return
        }
        owned += name
        val now = form.value
        when {
            // Added already: its photo is its own copy, and nothing of the form stays (part J, R34a).
            now.addedId != null -> discard(name)
            // While the expense is being added nothing is read and nothing is filled: [save] takes the photo as it is.
            now.saving -> form.update { it.copy(photoName = name) }
            else -> takeIn(name)
        }
    }

    /** [PhotoFiles.copyIntoCache], with null for anything that goes wrong in the app that hands the photo over. */
    private suspend fun copyOrNull(tools: PhotoTools, uri: String): String? = try {
        tools.files.copyIntoCache(uri)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** The name [this] copy gives, or null when it was cancelled. */
    private suspend fun Deferred<String?>.nameOrNull(): String? = try {
        await()
    } catch (_: CancellationException) {
        // This coroutine's own end is not the copy's.
        currentCoroutineContext().ensureActive()
        null
    }

    /**
     * The photo of the expense being added, once [copy] has it: at most [COPY_WAIT_MILLIS], as a photo that does not come
     * must never cost the person the expense. Null when it did not come; the copy then ends.
     */
    private suspend fun copiedInTime(copy: Deferred<String?>): String? {
        val name = withTimeoutOrNull(COPY_WAIT_MILLIS) { copy.nameOrNull() }
        if (name == null) copy.cancel() else owned += name
        return name
    }

    /**
     * [name] is the form's photo now, and the one before is deleted at once: nothing uses it any more, and only this form knows
     * it. It must not wait for this one to be read, which can take a download, and Android may stop the app before.
     */
    private fun takeIn(name: String) {
        val previous = form.value.photoName
        form.update { it.copy(photoName = name, photo = PhotoUi.Reading, news = null) }
        read(name)
        if (previous != null && previous != name) discard(previous)
    }

    private fun read(name: String) {
        val tools = photoTools ?: return
        reading?.cancel()
        reading = viewModelScope.launch { readPhoto(tools, name) }
    }

    /**
     * The name of the form's photo as it goes on to Split it, or null for none: the pages above the form delete it with the
     * split. A photo still being copied is given up, or it would come into the form under the split, where they do not know it.
     */
    fun photoForSplit(): String? {
        if (copying != null) {
            copying?.cancel()
            copying = null
            arrived(null)
        }
        return form.value.photoName
    }

    /** Waits until the reader is ready, showing how getting ready goes, then reads [name] and fills the form (b5, b6). */
    private suspend fun readPhoto(tools: PhotoTools, name: String) {
        tools.reader.prepare()
        while (true) {
            tools.reader.readiness.onEach(::showReadiness).first { it == PhotoReadiness.Ready }
            form.update { it.copy(photo = PhotoUi.Reading) }
            val file = tools.files.cacheFile(name)
            val result = if (file == null) PhotoReadResult.CouldNotRead else tools.reader.read(file)
            when (result) {
                is PhotoReadResult.Read -> return filled(tools, result.text)
                PhotoReadResult.CouldNotRead -> return couldNotRead()
                // Not ready after all: wait again, unless the reader still says it is ready.
                PhotoReadResult.NotReady -> if (tools.reader.readiness.value == PhotoReadiness.Ready) return couldNotRead()
            }
        }
    }

    private fun showReadiness(readiness: PhotoReadiness) {
        val shown = when (readiness) {
            PhotoReadiness.NotStarted -> PhotoUi.GettingReady(null)
            is PhotoReadiness.Downloading -> PhotoUi.GettingReady(readiness.percent)
            PhotoReadiness.Ready -> PhotoUi.Reading
            PhotoReadiness.Failed -> PhotoUi.SetupFailed
            PhotoReadiness.Offline -> PhotoUi.Offline
            PhotoReadiness.NeedsPlayServices -> PhotoUi.NeedsPlayServices
        }
        form.update { it.copy(photo = shown) }
    }

    /**
     * The one handler of a read (spec-F.md b8, Reviewer 15): a running guess from what it was for is cancelled, the
     * person's own category rule is awaited inside [ReceiptRules.read], and the category is set once, so a late guess
     * cannot overwrite it.
     */
    private suspend fun filled(tools: PhotoTools, text: PhotoText) {
        guess?.cancel()
        // 1.0.0 part G (S18): the payment's currency, so a bill in it fills the amount and one in another names it.
        val currency = form.value.currency
        val read = withContext(tools.work) {
            ReceiptRules.read(
                text,
                today = form.value.today,
                formCurrency = currency,
                maxMinor = CurrencyInfo.of(currency).capMinor,
                ownChoice = { name -> expenses.guessChoice(name) },
            )
        }
        guess?.cancel()
        // A chip moved the payment to another currency while the bill was read (W9 review, BW9-12): the bill is read
        // again for the currency it is in now, so a rupee bill never fills a dollar amount.
        if (form.value.currency != currency) return filled(tools, text)
        if (read.foundNothing) return couldNotRead()
        val words = when (val whatFor = read.whatFor) {
            is PhotoWhatFor.Read -> whatFor.text
            is PhotoWhatFor.Word -> tools.words(whatFor.word)
            null -> null
        }
        val categoryWas = PhotoField.CATEGORY in form.value.photoFilled
        form.update {
            val next = it.filledFrom(read, words, currency, categoryChosenByHand, dateByHand)
            next.copy(
                // In memory only (G 219): what "Use US dollars" fills.
                billAmountMinor = read.amountMinor.takeIf { next.billCurrency != null },
                news = PhotoNews(next.photoFilled, ++newsCount),
                focusAmount = next.amountIsEmpty,
            )
        }
        // An earlier photo's category went and this one found none: a rule for the words the person typed may apply
        // again, as after "Clear what the photo filled" (b7).
        val now = form.value
        if (categoryWas && PhotoField.CATEGORY !in now.photoFilled && PhotoField.WHAT_FOR !in now.photoFilled && !categoryChosenByHand) {
            guessFrom(now.whatFor)
        }
    }

    /** "Could not read this photo" (F 170): nothing is filled; the amount is focused when it is empty. */
    private fun couldNotRead() {
        form.update {
            it.copy(
                photo = PhotoUi.CouldNotRead,
                news = PhotoNews(null, ++newsCount),
                focusAmount = it.amountIsEmpty,
            )
        }
    }

    /**
     * "Clear what the photo filled" (F 169), and moving to Income (1.0.0 part I): every field still carrying a photo's
     * words goes back to empty (the category to Other unless a rule applies to the words the person typed); the photo and
     * the Keep row go; what was typed stays, and so does the person's own choice on Keep this photo, for a new photo in
     * this form (OW-6).
     */
    private fun clearPhoto() {
        val tools = photoTools ?: return
        reading?.cancel()
        copying?.cancel()
        copying = null
        val before = form.value
        form.update {
            it.withoutPhotoValues(keepCategory = categoryChosenByHand, keepDate = dateByHand).copy(
                photoName = null,
                photo = noPhoto(tools),
                sheet = null,
                news = null,
            )
        }
        before.photoName?.let(::discard)
        if (PhotoField.CATEGORY in before.photoFilled && !categoryChosenByHand) guessFrom(form.value.whatFor)
    }

    /**
     * The photo row with no photo in: "Fill in from a photo", or that it needs Google Play services on a phone without
     * them (F 172), where the reader cannot say so before its first tap (W11 review, BW11-2).
     */
    private fun noPhoto(tools: PhotoTools?): PhotoUi {
        val reader = tools?.reader ?: return PhotoUi.Idle
        val needsPlayServices = reader.readiness.value == PhotoReadiness.NeedsPlayServices || !reader.playServicesAvailable()
        return if (needsPlayServices) PhotoUi.NeedsPlayServices else PhotoUi.Idle
    }

    /**
     * After Android stopped the app: the form's photo comes back from the cache, read again if its read had not ended;
     * when the file is gone, the row goes back to the camera and the Keep row goes, and the filled values keep their words.
     */
    private fun restorePhoto(name: String) {
        val tools = photoTools ?: return
        owned += name
        viewModelScope.launch {
            settling?.join()
            val there = tools.files.hasPhoto(name)
            // Cleared meanwhile, or the switch moved to Income, or the form was added after all.
            if (form.value.photoName != name || form.value.addedId != null) return@launch
            if (!there) {
                owned -= name
                form.update { it.copy(photoName = null, photo = noPhoto(tools)) }
            } else if (savedState.get<String>(PHOTO_OUTCOME_KEY) == null) {
                read(name)
            }
        }
    }

    /** Deletes the cache file [name], outside this form's scope so it happens even as the form goes. */
    private fun discard(name: String) {
        val tools = photoTools ?: return
        owned -= name
        tools.cleanup.launch { tools.files.deleteFromCache(name) }
    }

    /**
     * The form is gone (Add, Back, Split's Done): its photo is deleted, read or not (spec-F.md b9, b6), once an expense
     * still being added has made its own copy of it.
     */
    override fun onCleared() {
        val tools = photoTools ?: return
        val names = owned + listOfNotNull(savedState.get<String>(PENDING_PHOTO_KEY))
        owned.clear()
        val copy = copying
        if (names.isEmpty() && copy == null) return
        // Nothing waits for it unless the expense is still being added (its job is cancelled by now, but goes on); a copy
        // that ends early deletes its own file.
        if (adding?.isCompleted != false) copy?.cancel()
        tools.cleanup.launch {
            adding?.join()
            copy?.cancel()
            (names + listOfNotNull(copy?.nameOrNull())).forEach { tools.files.deleteFromCache(it) }
        }
    }

    /**
     * The form as it was kept in [savedState], or the empty form for [today] ("Split this" on for a group, on Income and
     * the day asked for from Your month).
     */
    private fun restore(savedState: SavedStateHandle, today: LocalDate): AddExpenseUiState {
        // From a group the payment is in rupees (spec-G.md b5: no chips); otherwise it starts on the open currency.
        val startCurrency = if (groupId != null) Expense.INR else openCurrency
        val empty = AddExpenseUiState.empty(today).copy(currency = startCurrency, fromGroup = groupId != null)
        val startDate = day?.let(LocalDate::ofEpochDay)?.let { minOf(it, today) } ?: today
        val photoName = savedState.get<String>(PHOTO_FILE_KEY)
        val tools = photoTools
        return empty.copy(
            amountText = savedState[AMOUNT_KEY] ?: empty.amountText,
            whatFor = savedState[WHAT_FOR_KEY] ?: empty.whatFor,
            category = CategoryChoice.decode(savedState[CATEGORY_KEY])?.category ?: empty.category,
            customCategoryId = CategoryChoice.decode(savedState[CATEGORY_KEY])?.customId,
            paidWith = savedState.get<String>(PAID_WITH_KEY)?.let(PaidWith::valueOf) ?: empty.paidWith,
            date = savedState.get<Long>(DATE_KEY)?.let(LocalDate::ofEpochDay)?.let { minOf(it, today) } ?: startDate,
            startDate = startDate,
            scope = savedState.get<String>(SCOPE_KEY)?.let(ExpenseScope::valueOf) ?: empty.scope,
            pickingDate = savedState[PICKING_KEY] ?: false,
            // Being added when Android stopped the app: Add waits until it is known whether the row was written.
            saving = savedState.get<Long>(SAVING_KEY) != null,
            formNumber = savedState[FORM_NUMBER_KEY] ?: 0,
            splitThis = savedState[SPLIT_KEY] ?: (groupId != null),
            paidBy = savedState[PAID_BY_KEY],
            photo = when {
                tools != null && photoName != null -> photoOf(savedState[PHOTO_OUTCOME_KEY]) ?: PhotoUi.Reading
                else -> noPhoto(tools)
            },
            photoName = photoName.takeIf { tools != null },
            photoFilled = savedState.get<ArrayList<String>>(PHOTO_FILLED_KEY).orEmpty()
                .mapNotNullTo(mutableSetOf()) { name -> PhotoField.entries.firstOrNull { it.name == name } },
            printedPrice = savedState[PRINTED_PRICE_KEY] ?: false,
            billCurrency = savedState[PHOTO_CURRENCY_KEY],
            // Nothing kept means not touched, so on with the photo; the person's own Off, kept as false, stays off (OW-6).
            keepPhotoChoice = savedState[KEEP_PHOTO_CHOICE_KEY],
            canTakePhoto = tools?.canTakePhoto ?: false,
            currency = savedState.get<String>(CURRENCY_KEY)?.takeIf { groupId == null } ?: empty.currency,
            rupeeChoices = rupeeChoicesOf(savedState).takeIf { groupId == null },
            income = groupId == null && (savedState[INCOME_SIDE_KEY] ?: income),
            incomeCategory = Category.income.firstOrNull { it.name == savedState.get<String>(INCOME_CATEGORY_KEY) } ?: empty.incomeCategory,
            cameInAs = paidWithOf(savedState[CAME_IN_AS_KEY]) ?: empty.cameInAs,
        )
    }

    /** The way of paying called [name] in saved state, or null. */
    private fun paidWithOf(name: String?): PaidWith? = PaidWith.entries.firstOrNull { it.name == name }

    /** The [RupeeChoices] kept in [savedState], or null when none were. */
    private fun rupeeChoicesOf(savedState: SavedStateHandle): RupeeChoices? {
        val scope = savedState.get<String>(RUPEE_SCOPE_KEY)?.let { name -> ExpenseScope.entries.firstOrNull { it.name == name } }
        val paidWith = paidWithOf(savedState[RUPEE_PAID_WITH_KEY])
        val split = savedState.get<Boolean>(RUPEE_SPLIT_KEY)
        val cameInAs = paidWithOf(savedState[RUPEE_CAME_IN_AS_KEY]) ?: PaidWith.CASH
        return if (scope != null && paidWith != null && split != null) RupeeChoices(scope, paidWith, split, cameInAs) else null
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** How long Add waits for a picked photo that is still being copied (W10 review, BW10-5). */
        const val COPY_WAIT_MILLIS = 10_000L
        const val AMOUNT_KEY = "amount"
        const val WHAT_FOR_KEY = "what_for"
        const val CATEGORY_KEY = "category"
        const val PAID_WITH_KEY = "paid_with"

        /** Not "day": that is the route's own value in the same saved state ([day]), which must stay the day it opened on. */
        const val DATE_KEY = "date"
        const val SCOPE_KEY = "scope"
        const val PICKING_KEY = "picking"
        const val BY_HAND_KEY = "category_by_hand"
        const val SPLIT_KEY = "split_this"
        const val PAID_BY_KEY = "paid_by"

        // 1.0.0 part F (spec-F.md (c)). Never the text read from a photo.
        const val PHOTO_FILE_KEY = "photo_file"
        const val PENDING_PHOTO_KEY = "photo_pending"
        const val PHOTO_FILLED_KEY = "photo_filled"
        const val PHOTO_OUTCOME_KEY = "photo_outcome"
        const val PRINTED_PRICE_KEY = "photo_printed_price"
        const val PHOTO_CURRENCY_KEY = "photo_bill_currency"
        const val KEEP_PHOTO_CHOICE_KEY = "photo_keep_choice"
        const val DATE_BY_HAND_KEY = "date_by_hand"

        // 1.0.0 part G (S18): the payment's currency.
        const val CURRENCY_KEY = "currency"
        const val RUPEE_SCOPE_KEY = "rupee_scope"
        const val RUPEE_PAID_WITH_KEY = "rupee_paid_with"
        const val RUPEE_SPLIT_KEY = "rupee_split_this"

        // 1.0.0 part I (S22). Not "income": that is the route's own value, the side the form opened on.
        const val INCOME_SIDE_KEY = "side_income"
        const val INCOME_CATEGORY_KEY = "income_category"
        const val INCOME_BY_HAND_KEY = "income_category_by_hand"
        const val CAME_IN_AS_KEY = "came_in_as"
        const val RUPEE_CAME_IN_AS_KEY = "rupee_came_in_as"

        // 1.0.0 part J (S26): the day the form was made, its number in the tab, and while it is being added the moment
        // its row carries.
        const val MADE_ON_KEY = "made_on"
        const val FORM_NUMBER_KEY = "form_number"
        const val SAVING_KEY = "saving_at"
        const val OPENED_KEY = "opened"

        /** Everything of the form in saved state: gone once it is added ([forget]). Never the camera's file, which is deleted. */
        val FORM_KEYS = listOf(
            AMOUNT_KEY, WHAT_FOR_KEY, CATEGORY_KEY, PAID_WITH_KEY, DATE_KEY, SCOPE_KEY, PICKING_KEY, BY_HAND_KEY, SPLIT_KEY, PAID_BY_KEY,
            PHOTO_FILE_KEY, PHOTO_FILLED_KEY, PHOTO_OUTCOME_KEY, PRINTED_PRICE_KEY, PHOTO_CURRENCY_KEY, KEEP_PHOTO_CHOICE_KEY,
            DATE_BY_HAND_KEY, CURRENCY_KEY, RUPEE_SCOPE_KEY, RUPEE_PAID_WITH_KEY, RUPEE_SPLIT_KEY, INCOME_SIDE_KEY, INCOME_CATEGORY_KEY,
            INCOME_BY_HAND_KEY, CAME_IN_AS_KEY, RUPEE_CAME_IN_AS_KEY, MADE_ON_KEY, SAVING_KEY, OPENED_KEY,
        )

        /** How long the amount and the date rest before an income counted already is looked for. */
        const val REST_MILLIS = 300L

        const val OUTCOME_FILLED = "filled"
        const val OUTCOME_NO_AMOUNT = "no_amount"
        const val OUTCOME_COULD_NOT_READ = "could_not_read"

        /** How a read ended, for saved state: null while it has not ended (it is read again after a restore). */
        fun outcomeOf(photo: PhotoUi): String? = when (photo) {
            is PhotoUi.Filled -> if (photo.note == FilledNote.NO_AMOUNT) OUTCOME_NO_AMOUNT else OUTCOME_FILLED
            PhotoUi.CouldNotRead -> OUTCOME_COULD_NOT_READ
            else -> null
        }

        /** The row of a read that ended with [outcome], or null when it had not ended. */
        fun photoOf(outcome: String?): PhotoUi? = when (outcome) {
            OUTCOME_FILLED -> PhotoUi.Filled(FilledNote.ALL)
            OUTCOME_NO_AMOUNT -> PhotoUi.Filled(FilledNote.NO_AMOUNT)
            OUTCOME_COULD_NOT_READ -> PhotoUi.CouldNotRead
            else -> null
        }

        /** The set without [field] when [changed]: a field the person changed no longer says it came from a photo. */
        fun Set<PhotoField>.changed(field: PhotoField, changed: Boolean): Set<PhotoField> = if (changed) this - field else this
    }
}
