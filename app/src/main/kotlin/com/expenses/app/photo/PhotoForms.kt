package com.expenses.app.photo

/**
 * The open forms of Add expense, as far as the sweep of photo files must know them (build/keep/v1.0.0/questions.md
 * BW12-11): whether one still needs a photo file that a sweep on a new day would delete ([KeptPhotoSweep.runOnANewDay]).
 * That is a form whose own camera or photo picker is open, as over midnight its photo still comes in, and one that is
 * being added, whose photo is still being kept. Any other form of an earlier day loses its photo then anyway.
 *
 * Main thread only.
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
}
