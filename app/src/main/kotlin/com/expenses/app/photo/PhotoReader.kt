package com.expenses.app.photo

import java.io.File
import kotlinx.coroutines.flow.StateFlow

/**
 * Reads a photo of a bill, a price tag or an item on this phone (1.0.0 part F, `spec-F.md` b5 and b6), so Add expense can
 * fill in its fields. [MlKitPhotoReader] is the real one: Google's ML Kit through Google Play services. Nothing of the
 * photo, the text read from it or its labels ever leaves the phone, and none of it is logged (b11).
 *
 * The reader does nothing until [prepare]: the first tap of the photo row in a process. Nothing of ML Kit runs before.
 */
interface PhotoReader {
    /** Whether photos can be read now (b5). [PhotoReadiness.NotStarted] until [prepare]; never stored. */
    val readiness: StateFlow<PhotoReadiness>

    /**
     * True when Google Play services can run the reader on this phone (installed, enabled, new enough). A local check
     * that starts nothing of ML Kit, so Add expense may ask it when it opens.
     */
    fun playServicesAvailable(): Boolean

    /**
     * Gets the reader ready (b5): on the first tap of the photo row, and again on a tap while it [PhotoReadiness.Failed]
     * or is [PhotoReadiness.Offline]. Starts the one-time download of the models when they are not on the phone yet, so
     * it runs while the person takes the photo. Does nothing while the reader is ready, getting ready, or cannot run.
     */
    fun prepare()

    /**
     * Reads the photo in [file] (b6): straightened by its EXIF orientation, scaled, then text recognition and image
     * labelling, within 10 seconds in all. [PhotoReadResult.NotReady] unless [readiness] is [PhotoReadiness.Ready].
     * What it reads is only handed back: [ReceiptRules] turns it into the values the form may fill.
     */
    suspend fun read(file: File): PhotoReadResult
}

/** Whether the reader can read photos (`spec-F.md` b5). */
sealed interface PhotoReadiness {
    /** Nothing asked yet in this process: the photo row was not tapped. */
    data object NotStarted : PhotoReadiness

    /**
     * Getting ready: checking whether the models are on the phone, or downloading them once (F 163).
     *
     * @param percent how much of the download is done, 0 to 100, or null while it is not known.
     */
    data class Downloading(val percent: Int?) : PhotoReadiness

    /** The models are on the phone: photos can be read. */
    data object Ready : PhotoReadiness

    /** The download failed, or 60 seconds passed with no news of it (F 171). A tap tries again. */
    data object Failed : PhotoReadiness

    /** No working internet when the download started or failed (F 171, "needs internet once"). A tap tries again. */
    data object Offline : PhotoReadiness

    /** Google Play services is missing, turned off or too old (F 172): photos cannot be read; typing still works. */
    data object NeedsPlayServices : PhotoReadiness
}

/** What reading one photo gave. */
sealed interface PhotoReadResult {
    /** The photo was read: its lines of text and labels, for [ReceiptRules]. Kept in memory only. */
    class Read(val text: PhotoText) : PhotoReadResult {
        override fun toString(): String = "Read($text)"
    }

    /** The photo could not be decoded, the reader failed, or 10 seconds passed (F 170). */
    data object CouldNotRead : PhotoReadResult

    /** The reader was not ready; [PhotoReader.readiness] says why. */
    data object NotReady : PhotoReadResult
}

/**
 * What the reader found in one photo. It never leaves the phone, is never stored, never put in saved state and never
 * logged: [toString] gives only counts.
 *
 * @param lines the lines of text, each with its box in the upright photo's pixels.
 * @param labels what the photo shows ("Coffee", "Shoe"), most likely first.
 */
class PhotoText(val lines: List<PhotoLine>, val labels: List<PhotoLabel> = emptyList()) {
    override fun toString(): String = "PhotoText(${lines.size} lines, ${labels.size} labels)"
}

/**
 * One line of text read from a photo, with its box in pixels of the upright photo (left and top included, right and
 * bottom not).
 *
 * @param angle how far the line is turned, in degrees, above 0 when its right end is lower; null when not known.
 */
class PhotoLine(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int, val angle: Float? = null) {
    /** The box's height: the size of the line's letters. */
    val height: Int get() = (bottom - top).coerceAtLeast(0)

    /** The middle of the box, top to bottom. */
    val centerY: Int get() = (top + bottom) / 2

    override fun toString(): String = "PhotoLine(${text.length} characters)"
}

/**
 * One thing the photo shows, as ML Kit's image labelling names it ("Coffee", "Mobile phone").
 *
 * @param confidence from 0 to 1.
 */
class PhotoLabel(val name: String, val confidence: Float) {
    override fun toString(): String = "PhotoLabel(confidence $confidence)"
}
