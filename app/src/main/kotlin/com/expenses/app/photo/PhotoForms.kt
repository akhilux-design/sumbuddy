package com.expenses.app.photo

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The open forms of Add expense, as far as the sweep of photo files must know them (build/keep/v1.0.0/questions.md
 * BW12-11): whether one still needs a photo file that a sweep on a new day would delete ([KeptPhotoSweep.runOnANewDay]).
 * That is a form whose own camera or photo picker is open, as over midnight its photo still comes in, and one that is
 * being added, whose photo is still being kept. Any other form of an earlier day loses its photo then anyway.
 *
 * At a start of the app it also knows the one photo of a finished form that may still be asked for ([photoForUndo]).
 *
 * The forms are the main thread's only.
 */
class PhotoForms {
    private val forms = mutableSetOf<() -> Boolean>()

    /** True while any open form needs a photo file of its own. */
    val anyNeedsItsPhoto: Boolean get() = forms.any { it() }

    /** A form opened, which [needsItsPhoto] asks; close the result once the form is gone. */
    fun opened(needsItsPhoto: () -> Boolean): AutoCloseable {
        forms += needsItsPhoto
        return AutoCloseable { forms -= needsItsPhoto }
    }

    /** What the app's pages came back to as they opened: the photo Undo would need, or null for none. */
    private class Pages(val photoForUndo: String?)

    private val pages = MutableStateFlow<Pages?>(null)

    /**
     * The app's pages show, as they were before Android stopped the app or afresh. [photoForUndo] is the photo of the form
     * under Split. Sorted. when that page came back with its Undo; null for any other page.
     */
    fun pagesShow(photoForUndo: String?) {
        pages.value = Pages(photoForUndo)
    }

    /**
     * The photo of a finished form that Undo may still ask for at a start of the app's process; null when none may. Waits
     * until the pages show. A process started for a message or a reminder shows none ([foregrounds] stays 0): nobody came
     * back, so no photo waits for them.
     */
    suspend fun photoForUndo(foregrounds: Flow<Int>): String? {
        withTimeoutOrNull(OPENS_WITHIN_MILLIS) { foregrounds.first { it > 0 } } ?: return null
        return pages.filterNotNull().first().photoForUndo
    }

    private companion object {
        /** An app that a person opens comes to the front well within this time after its process started. */
        const val OPENS_WITHIN_MILLIS = 5_000L
    }
}
