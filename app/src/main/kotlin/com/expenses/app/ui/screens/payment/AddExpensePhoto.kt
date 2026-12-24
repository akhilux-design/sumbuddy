package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.photo.PhotoFiles
import com.expenses.app.photo.PhotoForms
import com.expenses.app.photo.PhotoRead
import com.expenses.app.photo.PhotoReader
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

/**
 * What the photo row of Add expense shows (1.0.0 part F, build/keep/v1.0.0/spec-F.md (c) and (d), "The photo row's
 * states"; design/spec/v1.0.0 F 158, F 163 to F 172). Every state says what it is in words; the thumbnail of the form's
 * photo ([AddExpenseUiState.photoName]) shows in every state a photo is in.
 */
sealed interface PhotoUi {
    /** "Fill in from a photo" / "Best with a bill or price tag" (F 158). A tap opens the photo sheet. */
    data object Idle : PhotoUi

    /**
     * "Getting the photo reader ready…" (F 163): a photo is in and the reader is being set up, the first time.
     *
     * @param percent how much of the download is done, or null while not known.
     */
    data class GettingReady(val percent: Int?) : PhotoUi

    /** "Reading your photo…" (F 164). */
    data object Reading : PhotoUi

    /** "Filled in from your photo" (F 165, F 167): a tap opens "Change the photo" (F 169). */
    data class Filled(val note: FilledNote) : PhotoUi

    /** "Could not read this photo" (F 170): a tap opens the photo sheet again. */
    data object CouldNotRead : PhotoUi

    /** "Could not set up photo reading" (F 171): a tap tries the set-up again, then reads the same photo. */
    data object SetupFailed : PhotoUi

    /** "Photo reading needs internet once" (F 171's words): a tap tries again. */
    data object Offline : PhotoUi

    /** "Photo reading needs Google Play services" (F 172): not a button; typing works as always. */
    data object NeedsPlayServices : PhotoUi

    /** The ways of handling a tap on the row. */
    companion object {
        /** True when the row is a button: it opens a sheet or tries the set-up again (the row then ends in a chevron). */
        fun canTap(photo: PhotoUi): Boolean = when (photo) {
            Idle, is Filled, CouldNotRead, SetupFailed, Offline -> true
            is GettingReady, Reading, NeedsPlayServices -> false
        }

        /** True while the reader works: the row is a polite live region (spec-F.md "Accessibility names"). */
        fun isBusy(photo: PhotoUi): Boolean = photo is GettingReady || photo == Reading
    }
}

/** What the filled row's second line says (spec-F.md (c) `FilledNote`). */
enum class FilledNote {
    /** "Check the details below": an amount was read (in the form's currency or another). */
    ALL,

    /** "No price found. Type the amount." (F 167): the photo gave no amount at all. */
    NO_AMOUNT,
}

/** A field of the form a photo may fill (spec-F.md b7); the field then says so in words. */
enum class PhotoField {
    /** The amount: Tag "FROM PHOTO" under it. */
    AMOUNT,

    /** "What was it for?": the helper "From your photo". */
    WHAT_FOR,

    /** The category: Tag "FROM PHOTO" on the CATEGORY line. */
    CATEGORY,

    /** The date: the Date row's line "From your photo · tap to change". */
    DATE,
}

/** What the route must start for the form, once: the phone's camera app or Android's photo picker (spec-F.md b4). */
sealed interface PhotoLaunch {
    /**
     * The camera app, which writes the photo into the empty cache file at [uri] (`ActivityResultContracts.TakePicture`).
     */
    data class Camera(val uri: String) : PhotoLaunch

    /** Android's photo picker, images only (`PickVisualMedia(ImageOnly)`), which hands over only the photo picked. */
    data object Picker : PhotoLaunch
}

/**
 * What screen readers are told once after a read (spec-F.md b7): the fields filled, or that the photo could not be read.
 *
 * @param fields the fields the photo filled, or null for "Could not read this photo.".
 * @param id a new number for each read, so two reads with the same outcome are each told.
 */
@Immutable
data class PhotoNews(val fields: Set<PhotoField>?, val id: Int)

/**
 * What Add expense needs to fill itself in from a photo (spec-F.md b4 to b9).
 *
 * @param reader reads the photo on the phone; nothing of ML Kit starts before the photo row's first tap.
 * @param files the form's photo in the cache and the kept photos.
 * @param canTakePhoto true when the phone has a camera (`PackageManager.FEATURE_CAMERA_ANY`): the sheet offers "Take a
 * photo" only then (F 161).
 * @param cleanup outlives the form: the form's photo is deleted there once the form is gone (b9).
 * @param work where the reading rules run, off the main thread (b6).
 * @param words the app's words for a [com.expenses.app.photo.PhotoWhatFor.Word] ("Coffee", "Petrol").
 * @param forms where the form says that it still needs a photo file, so no sweep takes it.
 */
class PhotoTools(
    val reader: PhotoReader,
    val files: PhotoFiles,
    val canTakePhoto: Boolean,
    val cleanup: CoroutineScope,
    val work: CoroutineDispatcher,
    val words: (Int) -> String,
    val forms: PhotoForms = PhotoForms(),
)

/** True while the amount is empty or 0: a photo may fill it (spec-F.md b7). */
internal val AddExpenseUiState.amountIsEmpty: Boolean get() = amountText.none { it in '1'..'9' }

/**
 * The form with every field that still carries a photo's words put back to its empty value (spec-F.md b7, "Clear what
 * the photo filled", F 169): amount empty, what-for empty, category Other, date the day the form started on (today, but
 * for a form opened on a past month's day). What the person typed or tapped stays. The photo itself stays; the caller
 * removes it when it must go.
 *
 * @param keepCategory true once a chip was tapped by hand: the category stays whatever its tag says (W6 review, BW6-1).
 * @param keepDate true once the date is the person's: the date stays whatever its tag says.
 */
internal fun AddExpenseUiState.withoutPhotoValues(keepCategory: Boolean = false, keepDate: Boolean = false): AddExpenseUiState {
    val category = PhotoField.CATEGORY in photoFilled && !keepCategory
    return copy(
        amountText = if (PhotoField.AMOUNT in photoFilled) "" else amountText,
        whatFor = if (PhotoField.WHAT_FOR in photoFilled) "" else whatFor,
        category = if (category) Category.OTHER else this.category,
        customCategoryId = if (category) null else customCategoryId,
        date = if (PhotoField.DATE in photoFilled && !keepDate) startDate else date,
        photoFilled = emptySet(),
        printedPrice = false,
        billCurrency = null,
        billAmountMinor = null,
    )
}

/**
 * The form after a photo's [read] filled what it may (spec-F.md b7, b8). An earlier photo's values go first
 * ([withoutPhotoValues]: the tags then mean this photo, questions.md BS14-2), then:
 * - **the amount** when it is empty or 0 and the bill is in [currency] (another currency leaves it, with the line that
 *   names the bill's currency, F 173); a printed price (MRP) is marked;
 * - **what it was for** ([whatFor], the read words) when it is empty;
 * - **the category** unless a chip was tapped by hand ([categoryByHand]) or the photo found none (Other);
 * - **the date** unless it was picked by hand ([dateByHand]); never after today.
 * Paid by, Paid with, Split this and Count it in are never filled, and what the photo says never changes Keep this
 * photo (on with any photo unless the person turned it off, OW-6). The row then says "Filled in from your photo", or
 * "No price found. Type the amount." when the photo gave no amount at all.
 */
internal fun AddExpenseUiState.filledFrom(
    read: PhotoRead,
    whatFor: String?,
    currency: String,
    categoryByHand: Boolean,
    dateByHand: Boolean,
): AddExpenseUiState {
    var form = withoutPhotoValues(keepCategory = categoryByHand, keepDate = dateByHand)
    val filled = mutableSetOf<PhotoField>()
    val amount = read.amountIn(currency)
    if (amount != null && form.amountIsEmpty) {
        // Plain digits, which the field draws grouped, "₹1,299" (F 168; W6 review, BW6-5): a comma in the value would be
        // read as a decimal comma once the last digit is deleted (W11 review, BW11-10).
        form = form.copy(amountText = amountFieldText(amount, currency), amountError = false)
        filled += PhotoField.AMOUNT
    }
    if (whatFor != null && form.whatFor.isBlank()) {
        form = form.copy(whatFor = whatFor)
        filled += PhotoField.WHAT_FOR
    }
    if (!categoryByHand && read.category != CategoryChoice(Category.OTHER)) {
        form = form.copy(category = read.category.category, customCategoryId = read.category.customId)
        filled += PhotoField.CATEGORY
    }
    val date = read.date
    if (!dateByHand && date != null) {
        form = form.copy(date = minOf(date, today))
        filled += PhotoField.DATE
    }
    return form.copy(
        photoFilled = filled,
        printedPrice = read.printedPrice && PhotoField.AMOUNT in filled,
        billCurrency = read.billCurrency?.takeIf { read.isInAnotherCurrency(currency) },
        photo = PhotoUi.Filled(if (read.amountMinor == null) FilledNote.NO_AMOUNT else FilledNote.ALL),
    )
}
