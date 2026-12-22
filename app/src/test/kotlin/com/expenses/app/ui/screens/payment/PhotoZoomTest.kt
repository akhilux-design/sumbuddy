package com.expenses.app.ui.screens.payment

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The photo viewer's zoom (1.0.0 part F, build/keep/v1.0.0/spec-F.md F 177): pinch up to 4x and never below the fitted
 * photo, about the fingers; a double tap to 2x about the tap and back; the photo never pulled off its edge.
 */
class PhotoZoomTest {
    /** F 177's body, 360 by 593, with the Sample Photo (3:4) fitted: 360 by 480. */
    private val box = Size(360f, 593f)
    private val fitted = PhotoZoom.fitted(photo = Size(1200f, 1600f), box = box)

    private fun assertNear(expected: Offset, actual: Offset) {
        assertEquals(expected.x, actual.x, 0.01f)
        assertEquals(expected.y, actual.y, 0.01f)
    }

    private fun assertNear(expected: Size, actual: Size) {
        assertEquals(expected.width, actual.width, 0.01f)
        assertEquals(expected.height, actual.height, 0.01f)
    }

    @Test fun aPhotoIsFittedWholeInTheBox() {
        assertNear(Size(360f, 480f), fitted)
        assertNear(Size(296.5f, 593f), PhotoZoom.fitted(photo = Size(800f, 1600f), box = box))
        assertEquals(Size.Zero, PhotoZoom.fitted(photo = Size(0f, 0f), box = box))
    }

    @Test fun pinchingStopsAtFourTimes() {
        val zoom = PhotoZoom().transformed(box.center(), Offset.Zero, zoomChange = 10f, box, fitted)
        assertEquals(PhotoZoom.MAX_SCALE, zoom.scale)
    }

    @Test fun pinchingOutStopsAtTheFittedPhotoAndCentresIt() {
        val zoomed = PhotoZoom(scale = 2f, offset = Offset(100f, 50f))
        val zoom = zoomed.transformed(Offset(40f, 40f), Offset.Zero, zoomChange = 0.1f, box, fitted)
        assertEquals(1f, zoom.scale)
        assertEquals(Offset.Zero, zoom.offset)
        assertFalse(zoom.zoomedIn)
    }

    @Test fun pinchingKeepsThePointUnderTheFingersUnderThem() {
        // Fingers 60 right of and 40 above the centre: the photo's point there stays there at 2x.
        val fingers = box.center() + Offset(60f, -40f)
        val zoom = PhotoZoom().transformed(fingers, Offset.Zero, zoomChange = 2f, box, fitted)
        assertEquals(2f, zoom.scale)
        assertNear(Offset(-60f, 40f), zoom.offset)
    }

    @Test fun aDragMovesAZoomedPhotoButNotPastItsEdge() {
        val zoomed = PhotoZoom(scale = 2f)
        val moved = zoomed.transformed(box.center(), Offset(30f, -20f), zoomChange = 1f, box, fitted)
        assertNear(Offset(30f, -20f), moved.offset)
        // At 2x the photo is 720 by 960: it can move 180 sideways and 183.5 up or down, no further.
        val far = zoomed.transformed(box.center(), Offset(1000f, -1000f), zoomChange = 1f, box, fitted)
        assertNear(Offset(180f, -183.5f), far.offset)
    }

    @Test fun aFittedPhotoCannotBeDragged() {
        val zoom = PhotoZoom().transformed(box.center(), Offset(50f, 50f), zoomChange = 1f, box, fitted)
        assertEquals(Offset.Zero, zoom.offset)
    }

    @Test fun aSideSmallerThanTheBoxStaysCentred() {
        // At 1.1x the photo is 396 by 528: wider than the box, still shorter than it.
        val zoom = PhotoZoom().transformed(box.center(), Offset(5f, 40f), zoomChange = 1.1f, box, fitted)
        assertNear(Offset(5f, 0f), zoom.offset)
    }

    @Test fun aDoubleTapZoomsToTwiceAboutTheTapAndBack() {
        val tap = box.center() + Offset(-50f, 30f)
        val zoomed = PhotoZoom().doubleTapped(tap, box, fitted)
        assertEquals(PhotoZoom.DOUBLE_TAP_SCALE, zoomed.scale)
        assertNear(Offset(50f, -30f), zoomed.offset)
        assertTrue(zoomed.zoomedIn)
        assertEquals(PhotoZoom(), zoomed.doubleTapped(tap, box, fitted))
    }

    @Test fun aDoubleTapNearAnEdgeStopsAtTheEdge() {
        val zoomed = PhotoZoom().doubleTapped(Offset(0f, 0f), box, fitted)
        assertNear(Offset(180f, 183.5f), zoomed.offset)
    }

    @Test fun aPinchedPhotoGoesBackToFittedOnADoubleTap() {
        val pinched = PhotoZoom(scale = 3.5f, offset = Offset(20f, 10f))
        assertEquals(PhotoZoom(), pinched.doubleTapped(box.center(), box, fitted))
    }

    @Test fun theSpringMovesBetweenTwoZooms() {
        val from = PhotoZoom()
        val to = PhotoZoom(scale = 2f, offset = Offset(100f, -40f))
        assertEquals(from, from.towards(to, 0f))
        assertEquals(to, from.towards(to, 1f))
        val half = from.towards(to, 0.5f)
        assertEquals(1.5f, half.scale)
        assertNear(Offset(50f, -20f), half.offset)
    }

    private fun Size.center(): Offset = Offset(width / 2f, height / 2f)
}
