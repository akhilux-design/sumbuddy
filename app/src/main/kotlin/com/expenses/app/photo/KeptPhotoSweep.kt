package com.expenses.app.photo

import java.time.Clock
import java.time.LocalDate

/**
 * The sweep of photo files at app start (1.0.0 part F4, build/keep/v1.0.0/spec-F.md b9, b10; step S15), the safety net
 * behind every delete that already takes a photo with it:
 * - at every start, photo cache files last written before today go ([PhotoFiles.sweepCache]): a form's photo left by a
 *   process Android stopped, or by a draft in the Add tab when the app was closed (1.0.0 part J, spec-J.md R31);
 * - at most once a day ([lastDay], [rememberDay]), every kept photo no expense names goes, except one written in the
 *   last hour, whose expense may be being added ([PhotoFiles.sweepKept]), and every expense that names a kept photo whose
 *   file is gone forgets it ([forgetPhotos]), so Expense detail never offers a photo that cannot be shown.
 *
 * Runs off the main thread (the app's scope). Nothing of it is logged, and nothing leaves the phone.
 *
 * @param files the photo cache and the kept photos.
 * @param namedPhotos the file name of every kept photo an expense names (`ExpenseRepository.keptPhotoNames`).
 * @param forgetPhotos takes those names off the expenses that name them (`ExpenseRepository.forgetPhotos`).
 * @param lastDay the day of the last sweep of kept photos, or null before the first (`AppSettings.photoSweepDay`).
 * @param rememberDay stores the day of a sweep that finished (`SettingsRepository.setPhotoSweepDay`).
 * @param clock today, in the app's time zone.
 */
class KeptPhotoSweep(
    private val files: PhotoFiles,
    private val namedPhotos: suspend () -> Set<String>,
    private val forgetPhotos: suspend (Set<String>) -> Unit,
    private val lastDay: suspend () -> LocalDate?,
    private val rememberDay: suspend (LocalDate) -> Unit,
    private val clock: Clock,
) {
    /** Sweeps the photo cache, then the kept photos once a day; true when the kept photos were swept this time. */
    suspend fun run(): Boolean {
        files.sweepCache()
        val today = LocalDate.now(clock)
        if (lastDay() == today) return false
        val gone = files.sweepKept(namedPhotos())
        forgetPhotos(gone)
        // Only a sweep that finished counts: one stopped half way runs again at the next start.
        rememberDay(today)
        return true
    }
}
