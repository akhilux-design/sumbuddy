package com.expenses.app.photo

import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A [PhotoReader] for previews and tests (debug builds only): no ML Kit, no Play services. [state] is set by the test;
 * [read] answers [result] while ready and [PhotoReadResult.NotReady] otherwise.
 *
 * @param initial the readiness it starts with.
 * @param result what every read gives.
 * @param playServices what [playServicesAvailable] answers; [prepare] without it gives NeedsPlayServices.
 * @param readyOnPrepare true when [prepare] makes it ready at once (the models already on the phone).
 */
class FakePhotoReader(
    initial: PhotoReadiness = PhotoReadiness.NotStarted,
    var result: PhotoReadResult = PhotoReadResult.Read(PhotoSamples.bill),
    var playServices: Boolean = true,
    var readyOnPrepare: Boolean = true,
) : PhotoReader {
    /** The readiness, for a test to move. */
    val state: MutableStateFlow<PhotoReadiness> = MutableStateFlow(initial)

    /** How many times [prepare] was called. */
    var prepared: Int = 0
        private set

    /** The files read, in order. */
    val readFiles: MutableList<File> = mutableListOf()

    override val readiness: StateFlow<PhotoReadiness> = state

    override fun playServicesAvailable(): Boolean = playServices

    override fun prepare() {
        prepared += 1
        state.value = when {
            !playServices -> PhotoReadiness.NeedsPlayServices
            state.value == PhotoReadiness.Ready || readyOnPrepare -> PhotoReadiness.Ready
            else -> PhotoReadiness.Downloading(null)
        }
    }

    override suspend fun read(file: File): PhotoReadResult {
        if (state.value != PhotoReadiness.Ready) return PhotoReadResult.NotReady
        readFiles += file
        return result
    }
}
