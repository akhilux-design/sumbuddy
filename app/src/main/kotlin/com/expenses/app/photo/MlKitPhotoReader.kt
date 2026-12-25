package com.expenses.app.photo

import android.content.Context
import android.graphics.Point
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallClient
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.mlkit.common.MlKit
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabel
import com.google.mlkit.vision.label.ImageLabeler
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.File
import kotlin.math.atan2
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * [PhotoReader] with Google's ML Kit, unbundled: text recognition (Latin) and image labelling run on the phone, from
 * models Google Play services downloads once (`spec-F.md` decision 4, b5, b6). Nothing of the photo leaves the phone.
 *
 * Nothing of ML Kit runs until [prepare] (the first tap of the photo row): its start-up provider is removed from the
 * manifest, so `MlKit.initialize` runs here, and only then are its clients made (decision 11). From that tap on, ML
 * Kit sends Google its usage details (decision 12). Making this object starts nothing.
 *
 * @param context any context; only its application context is kept.
 * @param scope where getting ready runs: it outlives the screen, so the download goes on while the camera is open.
 * @param work where photos are decoded.
 */
class MlKitPhotoReader(
    context: Context,
    private val scope: CoroutineScope,
    private val work: CoroutineDispatcher,
) : PhotoReader {
    private val app: Context = context.applicationContext
    private val machine = PhotoReaderReadiness(scope, online = ::online)

    @Volatile private var clients: Clients? = null
    private var listener: InstallStatusListener? = null

    override val readiness: StateFlow<PhotoReadiness> = machine.state

    override fun playServicesAvailable(): Boolean =
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(app) == ConnectionResult.SUCCESS

    override fun prepare() {
        if (!machine.mayStart()) return
        if (!playServicesAvailable()) {
            machine.needsPlayServices()
            return
        }
        val attempt = machine.started()
        scope.launch {
            try {
                val readers = clients()
                val modules = ModuleInstall.getClient(app)
                if (modules.areModulesAvailable(readers.text, readers.labels).await().areModulesAvailable()) {
                    machine.ready()
                    return@launch
                }
                machine.downloadStarting(attempt)
                val request = ModuleInstallRequest.newBuilder()
                    .addApi(readers.text)
                    .addApi(readers.labels)
                    .setListener(listen(modules, attempt))
                    .build()
                if (modules.installModules(request).await().areModulesAlreadyInstalled()) {
                    stopListening(modules)
                    machine.ready()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                machine.failed(attempt)
            }
        }
    }

    override suspend fun read(file: File): PhotoReadResult {
        if (readiness.value != PhotoReadiness.Ready) return PhotoReadResult.NotReady
        val readers = clients ?: return PhotoReadResult.NotReady
        return try {
            withTimeoutOrNull(READ_LIMIT_MILLIS) {
                val photo = withContext(work) { PhotoImage.decodeForReading(file) } ?: return@withTimeoutOrNull PhotoReadResult.CouldNotRead
                val text = coroutineScope {
                    val lines = async { readers.text.process(InputImage.fromBitmap(photo.text, photo.rotationDegrees)).await() }
                    val labels = async { readers.labels.process(InputImage.fromBitmap(photo.labels, photo.rotationDegrees)).await() }
                    photoTextOf(lines.await(), labels.await())
                }
                // Freed only once both readers are done: a read cut off by the time limit leaves them to the collector.
                photo.recycle()
                PhotoReadResult.Read(text)
            } ?: PhotoReadResult.CouldNotRead
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            PhotoReadResult.CouldNotRead
        }
    }

    /** ML Kit's two clients, made on first use, after ML Kit is started by hand. */
    private class Clients(val text: TextRecognizer, val labels: ImageLabeler)

    @Synchronized
    private fun clients(): Clients = clients ?: run {
        MlKit.initialize(app)
        Clients(
            text = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS),
            labels = ImageLabeling.getClient(
                ImageLabelerOptions.Builder().setConfidenceThreshold(PhotoLabels.MIN_CONFIDENCE).build(),
            ),
        ).also { clients = it }
    }

    /** A listener for attempt [attempt]'s download, in place of an earlier attempt's. */
    @Synchronized
    private fun listen(modules: ModuleInstallClient, attempt: Int): InstallStatusListener {
        listener?.let { modules.unregisterListener(it) }
        return object : InstallStatusListener {
            override fun onInstallStatusUpdated(update: ModuleInstallStatusUpdate) {
                when (update.installState) {
                    InstallState.STATE_COMPLETED -> {
                        stopListening(modules)
                        machine.ready()
                    }
                    InstallState.STATE_FAILED, InstallState.STATE_CANCELED -> {
                        stopListening(modules)
                        machine.failed(attempt)
                    }
                    // Paused (waiting for a network, say) is no news: the 60 seconds keep running.
                    InstallState.STATE_DOWNLOAD_PAUSED, InstallState.STATE_UNKNOWN -> Unit
                    else -> machine.progress(attempt, percentOf(update))
                }
            }
        }.also { listener = it }
    }

    @Synchronized
    private fun stopListening(modules: ModuleInstallClient) {
        listener?.let { modules.unregisterListener(it) }
        listener = null
    }

    /** True while the phone has a network that reached the internet (validated). */
    private fun online(): Boolean {
        val manager = app.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private companion object {
        /** Decoding and both readers together (b6); past it the photo "could not be read". */
        const val READ_LIMIT_MILLIS = 10_000L

        fun percentOf(update: ModuleInstallStatusUpdate): Int? {
            val progress = update.progressInfo ?: return null
            val total = progress.totalBytesToDownload
            if (total <= 0) return null
            return (progress.bytesDownloaded * 100 / total).toInt().coerceIn(0, 100)
        }

        /** ML Kit's answer as the app's own [PhotoText]: every line with its box and angle, every label with its confidence. */
        fun photoTextOf(text: Text, labels: List<ImageLabel>): PhotoText = PhotoText(
            lines = text.textBlocks.flatMap { block ->
                block.lines.mapNotNull { line ->
                    val box = line.boundingBox ?: return@mapNotNull null
                    PhotoLine(line.text, box.left, box.top, box.right, box.bottom, line.cornerPoints?.let(::angleOf))
                }
            },
            labels = labels.map { PhotoLabel(it.text, it.confidence) },
        )

        /** How far a line is turned, from its [corners]: top left and top right first. In the box's own pixels, unlike ML Kit's angle. */
        private fun angleOf(corners: Array<Point>): Float? {
            if (corners.size < 2 || corners[0] == corners[1]) return null
            val (start, end) = corners
            return Math.toDegrees(atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())).toFloat()
        }
    }
}
