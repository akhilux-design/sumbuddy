package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.data.model.Expense
import com.expenses.app.data.repository.ExpenseRepository
import com.expenses.app.data.repository.TransactionRunner
import com.expenses.app.groups.auth.PhotoDecoder
import com.expenses.app.photo.PhotoFiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the photo viewer (1.0.0 part F, build/keep/v1.0.0/spec-F.md F 177, F 178) shows. */
sealed interface ExpensePhotoUiState {
    /** The expense and its photo are being read. */
    data object Loading : ExpensePhotoUiState

    /** The expense is gone, or keeps no photo now (removed elsewhere, swept): the caller goes back. */
    data object Gone : ExpensePhotoUiState

    /** "Remove photo" took the photo off its expense and deleted it (F 178): the caller plays `haptic/confirm` and goes back. */
    data object Removed : ExpensePhotoUiState

    /**
     * The photo (F 177), and "Remove this photo?" over it while [confirmingRemove] (F 178).
     *
     * @param photo the kept photo, decoded whole; null when its file is gone or cannot be decoded (not drawn: "This
     * photo cannot be shown.", and Remove photo still clears it).
     * @param payee what the expense was for or who was paid ("Apollo Pharmacy"), or null when the person typed nothing.
     * @param amountMinor the expense's amount, in [currency]'s minor units.
     * @param currency the expense's own currency, which the screen reads its amount in.
     * @param confirmingRemove true while "Remove this photo?" asks.
     */
    @Immutable
    data class Shown(
        val photo: ImageBitmap?,
        val payee: String?,
        val amountMinor: Long,
        val currency: String = Expense.INR,
        val confirmingRemove: Boolean = false,
    ) : ExpensePhotoUiState
}

/** Everything the person can do on the photo viewer. */
sealed interface ExpensePhotoEvent {
    /** Back in the top bar: handled by the caller. */
    data object Back : ExpensePhotoEvent

    /** "Remove photo" in the footer: asks first (F 178). */
    data object Remove : ExpensePhotoEvent

    /** "Remove photo" in the dialog: the photo comes off the expense and is deleted. */
    data object ConfirmRemove : ExpensePhotoEvent

    /** "Keep it", Back or a tap on the scrim: the dialog goes, nothing changes. */
    data object KeepPhoto : ExpensePhotoEvent
}

/**
 * Takes a kept photo off its expense (spec-F.md b10, F 178): `photoFile` is cleared first, in one transaction with
 * reading it, then the file is deleted, so no row ever names a file that is gone. The rest of the expense is unchanged.
 * Nothing else is sent anywhere: a photo was never part of what groups or Family get.
 *
 * Prepared for the viewer (W5 lane 2); S15 (spec-F.md F4) may move it into `ExpenseRepository.removePhoto` beside
 * Delete expense's photo deletion.
 *
 * @param expenses where the expense is read and written.
 * @param transactions so the read and the write are one.
 * @param files the kept photos' folder.
 */
class KeptPhotoRemover(
    private val expenses: ExpenseRepository,
    private val transactions: TransactionRunner,
    private val files: PhotoFiles,
) {
    /** Removes the photo of [expenseId]; false when the expense is gone or keeps no photo. */
    suspend fun remove(expenseId: Long): Boolean {
        val name = transactions.run {
            val expense = expenses.get(expenseId)
            val file = expense?.photoFile
            if (expense != null && file != null) expenses.update(expense.copy(photoFile = null))
            file
        } ?: return false
        files.deleteKept(name)
        return true
    }
}

/**
 * The photo viewer of one expense (spec-F.md F 177, F 178; route `ExpensePhoto`): the photo kept with [expenseId], read
 * from the kept photos' folder and decoded off the main thread whenever the expense names another file, with the
 * expense's payee and amount for the screen reader; "Remove photo" asks, then [KeptPhotoRemover] takes it off. The
 * removal finishes even if the screen closes meanwhile. Nothing of the photo is logged.
 *
 * @param expenseId the expense whose photo is shown.
 * @param expenses where the expense is read.
 * @param files the kept photos' folder ([PhotoFiles.kept]).
 * @param remover takes the photo off on "Remove photo".
 * @param decoder turns the file into what is drawn (a `BitmapPhotoDecoder` that keeps a kept photo whole).
 * @param io where the file is read and decoded.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ExpensePhotoViewModel(
    private val expenseId: Long,
    expenses: ExpenseRepository,
    private val files: PhotoFiles,
    private val remover: KeptPhotoRemover,
    private val decoder: PhotoDecoder,
    private val io: CoroutineDispatcher,
) : ViewModel() {
    /** Where "Remove photo" is: not asked, asking, removing, done. */
    private enum class Removal { None, Asking, Removing, Done }

    private val removal = MutableStateFlow(Removal.None)

    private val expense: Flow<Expense?> = expenses.observe(expenseId).map { it?.expense }.distinctUntilChanged()

    /** The file the expense names, decoded; null until the first is. Decoded again only when the name changes. */
    private val decoded: Flow<DecodedPhoto?> = expense.map { it?.photoFile }
        .distinctUntilChanged()
        .mapLatest { name -> name?.let { DecodedPhoto(it, withContext(io) { files.kept(it)?.let(decoder::decode) }) } }
        .onStart { emit(null) }

    /** The screen's state. */
    val state: StateFlow<ExpensePhotoUiState> = combine(expense, decoded, removal) { expense, decoded, removal ->
        val name = expense?.photoFile
        when {
            removal == Removal.Done -> ExpensePhotoUiState.Removed
            // While removing, the expense already names no file: the screen keeps what it showed until it is done.
            expense == null || name == null -> if (removal == Removal.Removing) null else ExpensePhotoUiState.Gone
            decoded == null || decoded.name != name -> ExpensePhotoUiState.Loading
            else -> ExpensePhotoUiState.Shown(
                photo = decoded.photo,
                payee = expense.counterparty,
                amountMinor = expense.amountMinor,
                currency = expense.currency,
                confirmingRemove = removal == Removal.Asking,
            )
        }
    }.filterNotNull().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), ExpensePhotoUiState.Loading)

    /** Handles the dialog and the removal; Back is the caller's. */
    fun onEvent(event: ExpensePhotoEvent) {
        when (event) {
            ExpensePhotoEvent.Back -> Unit
            ExpensePhotoEvent.Remove -> removal.compareAndSet(Removal.None, Removal.Asking)
            ExpensePhotoEvent.KeepPhoto -> removal.compareAndSet(Removal.Asking, Removal.None)
            ExpensePhotoEvent.ConfirmRemove -> if (removal.compareAndSet(Removal.Asking, Removal.Removing)) {
                viewModelScope.launch {
                    // Not cut short when the screen closes: the row and the file go together.
                    val removed = withContext(NonCancellable) { remover.remove(expenseId) }
                    // Nothing to remove (it went meanwhile): the expense names no file, so the screen is Gone.
                    removal.value = if (removed) Removal.Done else Removal.None
                }
            }
        }
    }

    /** The photo [name] names, decoded, or null when it cannot be shown. */
    private class DecodedPhoto(val name: String, val photo: ImageBitmap?)

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
