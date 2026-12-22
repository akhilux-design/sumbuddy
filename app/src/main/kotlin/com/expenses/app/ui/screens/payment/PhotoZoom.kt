package com.expenses.app.ui.screens.payment

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.util.lerp
import kotlin.math.max
import kotlin.math.min

/**
 * How far the photo viewer (1.0.0 part F, build/keep/v1.0.0/spec-F.md F 177) has zoomed into a photo: [scale] times
 * its fitted size, 1 (the whole photo fitted) to [MAX_SCALE], and [offset], how far its centre moved from the box's
 * centre, in pixels. Drawn with `graphicsLayer` (scale about the centre, then the offset).
 *
 * The rules: pinch zooms about the fingers up to 4x, never below the fitted size; a double tap zooms to 2x about the
 * tap, and back to the fitted photo; the photo is never moved so far that the box shows past its edge on a side where it
 * is larger than the box, and stays centred on a side where it is smaller.
 */
@Immutable
data class PhotoZoom(val scale: Float = 1f, val offset: Offset = Offset.Zero) {
    /** True when zoomed in past the fitted photo. */
    val zoomedIn: Boolean get() = scale > 1f + ZOOMED_EPSILON

    /**
     * After a pinch or drag: scaled by [zoomChange] about [centroid] (box pixels, from the top left), then moved by
     * [pan], within the rules.
     *
     * @param box the viewer's box.
     * @param fitted the photo fitted in [box] at scale 1.
     */
    fun transformed(centroid: Offset, pan: Offset, zoomChange: Float, box: Size, fitted: Size): PhotoZoom {
        val newScale = (scale * zoomChange).coerceIn(MIN_SCALE, MAX_SCALE)
        val fromCentre = centroid - box.center
        // The photo's point under the fingers stays under them: (g - c - t) / s is that point; it is drawn at
        // c + point * s' + t'.
        val moved = fromCentre - (fromCentre - offset) * (newScale / scale) + pan
        return PhotoZoom(newScale, kept(moved, newScale, box, fitted))
    }

    /**
     * After a double tap at [tap] (box pixels): back to the fitted photo when zoomed in, otherwise [DOUBLE_TAP_SCALE]
     * with the tapped point kept under the finger, as far as the rules allow.
     */
    fun doubleTapped(tap: Offset, box: Size, fitted: Size): PhotoZoom {
        if (zoomedIn) return PhotoZoom()
        val fromCentre = tap - box.center
        val moved = fromCentre - (fromCentre - offset) * (DOUBLE_TAP_SCALE / scale)
        return PhotoZoom(DOUBLE_TAP_SCALE, kept(moved, DOUBLE_TAP_SCALE, box, fitted))
    }

    /** The zoom [fraction] of the way from this one to [target] (0 is this, 1 is [target]), for the double tap's spring. */
    fun towards(target: PhotoZoom, fraction: Float): PhotoZoom = PhotoZoom(
        scale = lerp(scale, target.scale, fraction),
        offset = Offset(lerp(offset.x, target.offset.x, fraction), lerp(offset.y, target.offset.y, fraction)),
    )

    /** The rules' numbers, and the photo fitted in a box. */
    companion object {
        /** The fitted photo. */
        const val MIN_SCALE: Float = 1f

        /** Pinch zooms up to this (spec-F.md F 177). */
        const val MAX_SCALE: Float = 4f

        /** A double tap zooms to this (spec-F.md F 177). */
        const val DOUBLE_TAP_SCALE: Float = 2f

        /** A scale this close to 1 counts as fitted (a pinch rarely lands exactly on 1). */
        private const val ZOOMED_EPSILON = 0.01f

        /** A photo of [photo] fitted whole in [box] (ContentScale.Fit), centred; zero for an empty one. */
        fun fitted(photo: Size, box: Size): Size {
            if (photo.width <= 0f || photo.height <= 0f || box.width <= 0f || box.height <= 0f) return Size.Zero
            val k = min(box.width / photo.width, box.height / photo.height)
            return Size(photo.width * k, photo.height * k)
        }

        /** [offset] kept so a photo of [fitted] size at [scale] never shows the box past its edge (centred where smaller). */
        fun kept(offset: Offset, scale: Float, box: Size, fitted: Size): Offset {
            val reachX = max(0f, (fitted.width * scale - box.width) / 2f)
            val reachY = max(0f, (fitted.height * scale - box.height) / 2f)
            return Offset(within(offset.x, reachX), within(offset.y, reachY))
        }

        /** [value] within [reach] either way; exactly 0 (never -0) when there is no room, so a fitted photo equals [PhotoZoom]. */
        private fun within(value: Float, reach: Float): Float = if (reach == 0f) 0f else value.coerceIn(-reach, reach)
    }
}
