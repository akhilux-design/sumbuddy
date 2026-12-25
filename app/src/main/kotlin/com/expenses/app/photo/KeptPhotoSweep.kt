package com.expenses.app.photo

import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The sweep of photo files (1.0.0 part F4, build/keep/v1.0.0/spec-F.md b9, b10; step S15), the safety net behind every
 * delete that already takes a photo with it. It runs at app start ([run]), and when the app comes to the front on another
 * day than it last ran ([runOnANewDay]):
 * - each time, photo cache files last written before today go ([PhotoFiles.sweepCache]): a form's photo left by a
 *   process Android stopped, or by a draft in the Add tab when the app was closed (1.0.0 part J, spec-J.md R31);
 * - at app start only, the photo of a split that was added goes on any day, as a split never keeps its photo
 *   ([PhotoFiles.sweepFinished]): Android stopped the app on Split. Sorted. before its form could take the photo along. The
 *   one photo that stays is that of a page that came back with its Undo ([photoForUndo]);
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
 * @param photoForUndo the photo of an added split whose page came back with its Undo, or null for none; waits until that is
 * known (`PhotoForms.photoForUndo`).
 */
class KeptPhotoSweep(
    private val files: PhotoFiles,
    private val namedPhotos: suspend () -> Set<String>,
    private val forgetPhotos: suspend (Set<String>) -> Unit,
    private val lastDay: suspend () -> LocalDate?,
    private val rememberDay: suspend (LocalDate) -> Unit,
    private val clock: Clock,
    private val photoForUndo: suspend () -> String? = { null },
) {
    /** One sweep at a time: the one at app start and the one as the app comes to the front meet on a cold start. */
    private val sweeping = Mutex()

    /** The day the photo cache was last swept in this process, or null before. */
    private var cacheSweptOn: LocalDate? = null

    /**
     * The sweep at app start: the photo cache, the kept photos once a day, and the photos of finished forms, also when the
     * sweep before them failed. True when the kept photos were swept this time.
     */
    suspend fun run(): Boolean = try {
        sweeping.withLock { sweep() }
    } finally {
        files.sweepFinished(except = photoForUndo())
    }

    /**
     * [run] for the app coming to the front in a process that lives on: nothing on the day of the last sweep. Without it a
     * photo left in the cache stayed while the process did, and the privacy policy says that a photo of an unfinished form
     * goes "at the latest the next time you open" the app on a later day (build/keep/v1.0.0/questions.md BW12-11, BS19-1).
     */
    suspend fun runOnANewDay(): Boolean = sweeping.withLock { if (cacheSweptOn == LocalDate.now(clock)) false else sweep() }

    private suspend fun sweep(): Boolean {
        val today = LocalDate.now(clock)
        files.sweepCache()
        cacheSweptOn = today
        if (lastDay() == today) return false
        val gone = files.sweepKept(namedPhotos())
        forgetPhotos(gone)
        // Only a sweep that finished counts: one stopped half way runs again at the next start.
        rememberDay(today)
        return true
    }
}
