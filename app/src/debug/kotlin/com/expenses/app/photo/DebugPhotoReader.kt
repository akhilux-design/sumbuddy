package com.expenses.app.photo

import android.content.Context
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The reader Add expense uses in debug builds (1.0.0 part F, S14): [real], unless the file `files/debug-photo-reader`
 * names a made-up reading, for checks on an emulator where ML Kit's models cannot be downloaded. The camera, the
 * picker and the photo files stay real; only the reading is made up, from [PhotoSamples] (never a real bill).
 *
 *     adb shell "run-as <debug app id> sh -c 'echo bill > files/debug-photo-reader'"
 *     adb shell am force-stop <debug app id>
 *
 * The file is read once per process. What it may say:
 * - `bill`, `coffee`, `tag`, `dollar`, `nothing`, `month` (the bill dated the last day of last month): ready at once;
 *   each read takes 1.5 s, so "Reading your photo…" can be seen, then gives that reading. The bill is dated yesterday,
 *   so its date fills the form on any day;
 * - `download`: getting ready takes a while, its percentage going up (F 163), then reads the bill;
 * - `failed`: getting ready fails (F 171); `offline`: it needs the internet (F 171's other words);
 * - `noplay`: no Google Play services (F 172); `unreadable`: every read fails (F 170).
 * Remove the file (and stop the app) for the real reader.
 */
internal fun debugPhotoReader(context: Context, real: PhotoReader): PhotoReader {
    val mode = File(context.filesDir, FLAG_FILE).takeIf { it.isFile }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
    return if (mode == null) real else MadeUpPhotoReader(mode)
}

/** The flag file under the app's files folder. */
private const val FLAG_FILE = "debug-photo-reader"

/** How long a made-up read takes. */
private const val READ_MILLIS = 1_500L

/** How long a made-up download waits before it knows its size, and between its steps. */
private const val DOWNLOAD_START_MILLIS = 1_500L
private const val DOWNLOAD_STEP_MILLIS = 500L
private const val DOWNLOAD_STEP_PERCENT = 7

/** A made-up reader that answers [mode] (see [debugPhotoReader]). */
private class MadeUpPhotoReader(private val mode: String) : PhotoReader {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val state = MutableStateFlow<PhotoReadiness>(PhotoReadiness.NotStarted)

    override val readiness: StateFlow<PhotoReadiness> = state

    override fun playServicesAvailable(): Boolean = mode != "noplay"

    override fun prepare() {
        val now = state.value
        if (now == PhotoReadiness.Ready || now is PhotoReadiness.Downloading) return
        when (mode) {
            "noplay" -> state.value = PhotoReadiness.NeedsPlayServices
            "offline" -> state.value = PhotoReadiness.Offline
            "failed" -> scope.launch {
                state.value = PhotoReadiness.Downloading(null)
                delay(DOWNLOAD_START_MILLIS)
                state.value = PhotoReadiness.Failed
            }
            "download" -> scope.launch {
                state.value = PhotoReadiness.Downloading(null)
                delay(DOWNLOAD_START_MILLIS)
                var percent = 0
                while (percent < WHOLE) {
                    state.value = PhotoReadiness.Downloading(percent)
                    delay(DOWNLOAD_STEP_MILLIS)
                    percent += DOWNLOAD_STEP_PERCENT
                }
                state.value = PhotoReadiness.Ready
            }
            else -> state.value = PhotoReadiness.Ready
        }
    }

    override suspend fun read(file: File): PhotoReadResult {
        if (state.value != PhotoReadiness.Ready) return PhotoReadResult.NotReady
        delay(READ_MILLIS)
        val text = when (mode) {
            "coffee" -> PhotoSamples.coffee
            "tag" -> PhotoSamples.priceTag
            "dollar" -> PhotoSamples.dollarBill
            "nothing" -> PhotoSamples.nothing
            "month" -> billOn(today().withDayOfMonth(1).minusDays(1))
            "unreadable" -> return PhotoReadResult.CouldNotRead
            else -> billOn(today().minusDays(1))
        }
        return PhotoReadResult.Read(text)
    }

    private companion object {
        const val WHOLE = 100
    }
}

/** Today in India time, the app's zone. */
private fun today(): LocalDate = LocalDate.now(ZoneId.of("Asia/Kolkata"))

/** The sample bill ([PhotoSamples.bill]: ₹612.40, "Apollo Pharmacy", Medical) dated [day] in place of 15/11/26. */
internal fun billOn(day: LocalDate): PhotoText = PhotoText(
    lines = PhotoSamples.bill.lines.map { line ->
        val printed = day.format(DateTimeFormatter.ofPattern("dd/MM/yy"))
        if ("15/11/26" in line.text) PhotoLine(line.text.replace("15/11/26", printed), line.left, line.top, line.right, line.bottom) else line
    },
    labels = PhotoSamples.bill.labels,
)
