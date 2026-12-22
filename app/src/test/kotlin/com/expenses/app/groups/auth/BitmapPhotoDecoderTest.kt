package com.expenses.app.groups.auth

import android.graphics.Bitmap
import android.graphics.Color
import com.expenses.app.photo.PhotoImage
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The decoder the profile picture and the photo viewer share: scaled down by powers of two to no less than the short
 * side asked for (256 for the avatar by default; a kept photo, at most 1,600 long, whole for the viewer, spec-F.md F 177).
 * Pictures here are drawn, never real ones.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BitmapPhotoDecoderTest {
    private val dir: File = Files.createTempDirectory("decoder").toFile()

    @After fun clean() {
        dir.deleteRecursively()
    }

    /** A drawn JPEG of [width] x [height]. */
    private fun drawn(width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(240, 236, 228)) }
        val file = File(dir, "${width}x$height.jpg")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return file
    }

    @Test fun byDefaultItKeepsWhatTheAvatarNeeds() {
        val picture = BitmapPhotoDecoder().decode(drawn(1200, 1600))!!
        assertEquals(300, picture.width)
        assertEquals(400, picture.height)
    }

    @Test fun theViewerGetsAKeptPhotoWhole() {
        val photo = BitmapPhotoDecoder(shortSidePx = PhotoImage.TEXT_LONG_SIDE).decode(drawn(1200, 1600))!!
        assertEquals(1200, photo.width)
        assertEquals(1600, photo.height)
    }

    @Test fun aLargerPictureIsHalvedOnlyWhileItStaysAsLargeAsAsked() {
        val photo = BitmapPhotoDecoder(shortSidePx = 1_000).decode(drawn(2400, 3200))!!
        assertEquals(1200, photo.width)
    }

    @Test fun somethingThatIsNotAPictureGivesNothing() {
        val file = File(dir, "not-a-photo.jpg").apply { writeText("not a photo") }
        assertNull(BitmapPhotoDecoder(shortSidePx = PhotoImage.TEXT_LONG_SIDE).decode(file))
    }
}
