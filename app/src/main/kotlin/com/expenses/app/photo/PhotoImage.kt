package com.expenses.app.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A photo decoded for reading (`spec-F.md` b6): [text] at most [PhotoImage.TEXT_LONG_SIDE] pixels on its long side for
 * text recognition, [labels] a [PhotoImage.LABEL_LONG_SIDE] copy for image labelling, both still as stored; turn them by
 * [rotationDegrees] (0, 90, 180 or 270, clockwise) to see them upright.
 */
class DecodedPhoto(val text: Bitmap, val labels: Bitmap, val rotationDegrees: Int) {
    /** Frees both bitmaps. Only once nothing reads them any more. */
    fun recycle() {
        if (labels !== text) labels.recycle()
        text.recycle()
    }
}

/**
 * Decoding photos of any size without holding them whole in memory (a 50 MP photo is about 200 MB as a bitmap): the
 * EXIF orientation is read with `androidx.exifinterface` on every Android version (BitmapFactory never applies it), the
 * photo is decoded by a power of two to no less than the size needed, then scaled to it. A photo Android cannot decode
 * (HEIC on Android 8 and 8.1, a damaged file) gives null.
 */
object PhotoImage {
    /** The long side of the photo read for text, and of a kept photo (b6, b9). */
    const val TEXT_LONG_SIDE: Int = 1_600

    /** The long side of the image labeller's copy (b6). */
    const val LABEL_LONG_SIDE: Int = 640

    /** A side Android will not be asked to decode, even by sampling: no camera makes it. */
    private const val MAX_SIDE: Int = 30_000

    /** How [file]'s pixels must turn to be upright: degrees clockwise, and whether they are mirrored. */
    class Orientation(val rotationDegrees: Int, val flipped: Boolean)

    /** [file]'s EXIF orientation; upright when it has none or cannot be read. */
    fun orientationOf(file: File): Orientation = try {
        val exif = ExifInterface(file)
        Orientation(exif.rotationDegrees, exif.isFlipped)
    } catch (_: IOException) {
        Orientation(0, false)
    } catch (_: RuntimeException) {
        Orientation(0, false)
    }

    /**
     * The largest power of two to divide a [width] x [height] photo by while its long side stays at least [longSide]
     * (1 for a photo that is already small).
     */
    fun sampleSize(width: Int, height: Int, longSide: Int): Int {
        val long = max(width, height)
        var sample = 1
        while (long / (sample * 2) >= longSide) sample *= 2
        return sample
    }

    /** The size of a [width] x [height] picture scaled down to [longSide] on its long side; unchanged when not larger. */
    fun scaledSize(width: Int, height: Int, longSide: Int): Pair<Int, Int> {
        val long = max(width, height)
        if (long <= longSide) return width to height
        val scale = longSide.toDouble() / long
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }

    /** [file] decoded at most [longSide] pixels on its long side, as stored (not turned), or null. */
    fun decode(file: File, longSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(width, height, longSide)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(file.path, options) ?: return null
        return scaledDown(decoded, longSide)
    }

    /**
     * [file] decoded for reading: the text copy, the labeller's copy and how to turn them. A mirrored photo (rare: some
     * front cameras) is turned and mirrored in its pixels, as a reader takes only a turn.
     */
    fun decodeForReading(file: File): DecodedPhoto? {
        val orientation = orientationOf(file)
        var text = decode(file, TEXT_LONG_SIDE) ?: return null
        var rotation = orientation.rotationDegrees
        if (orientation.flipped) {
            text = upright(text, orientation)
            rotation = 0
        }
        val labels = scaledCopy(text, LABEL_LONG_SIDE)
        return DecodedPhoto(text, labels, rotation)
    }

    /** [file] decoded at most [longSide] on its long side and turned upright in its pixels (for a kept photo), or null. */
    fun decodeUpright(file: File, longSide: Int): Bitmap? {
        val orientation = orientationOf(file)
        val bitmap = decode(file, longSide) ?: return null
        return upright(bitmap, orientation)
    }

    /** [bitmap] turned (and mirrored) by [orientation]; [bitmap] itself when it is upright. Recycles [bitmap] otherwise. */
    private fun upright(bitmap: Bitmap, orientation: Orientation): Bitmap {
        if (orientation.rotationDegrees == 0 && !orientation.flipped) return bitmap
        // As EXIF defines it (and Glide does it): turn first, then mirror; TRANSPOSE is 90 and mirrored.
        val matrix = Matrix().apply {
            postRotate(orientation.rotationDegrees.toFloat())
            if (orientation.flipped) postScale(-1f, 1f)
        }
        val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (turned !== bitmap) bitmap.recycle()
        return turned
    }

    /** [bitmap] scaled down to [longSide]; [bitmap] itself when not larger. Recycles [bitmap] when it made a copy. */
    private fun scaledDown(bitmap: Bitmap, longSide: Int): Bitmap {
        val (width, height) = scaledSize(bitmap.width, bitmap.height, longSide)
        if (width == bitmap.width && height == bitmap.height) return bitmap
        val scaled = Bitmap.createScaledBitmap(bitmap, width, height, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    /** A copy of [bitmap] at most [longSide] on its long side; [bitmap] itself when not larger (never recycled). */
    private fun scaledCopy(bitmap: Bitmap, longSide: Int): Bitmap {
        val (width, height) = scaledSize(bitmap.width, bitmap.height, longSide)
        if (width == bitmap.width && height == bitmap.height) return bitmap
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }
}
