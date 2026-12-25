package com.expenses.app.photo

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The files of photo entry (`spec-F.md` b4, b9, b10): the camera's file, the picker's copy, the re-encoded kept photo
 * with no EXIF, and the two sweeps. Photos are drawn here (plain colours), never real ones.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PhotoFilesTest {
    private val root: File = Files.createTempDirectory("photos").toFile()
    private val now = Instant.parse("2026-11-16T10:00:00Z")
    private val picked = mutableMapOf<String, ByteArray>()
    private val files = DevicePhotoFiles(
        cacheRoot = File(root, "cache"),
        filesRoot = File(root, "files"),
        io = Dispatchers.Unconfined,
        clock = Clock.fixed(now, ZoneOffset.UTC),
        open = { uri -> picked[uri]?.let(::ByteArrayInputStream) },
        uriOf = { file -> "content://test.photos/photos/${file.name}" },
    )

    @After fun clean() {
        root.deleteRecursively()
    }

    /** A drawn photo of [width] x [height] saved as JPEG at [file], with a made-up location and camera in its EXIF. */
    private fun drawnPhoto(file: File, width: Int, height: Int, orientation: Int = ExifInterface.ORIENTATION_NORMAL) {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.rgb(240, 236, 228))
        // A dark band on the left half, so a turn can be seen.
        for (x in 0 until width / 2) for (y in 0 until height) bitmap.setPixel(x, y, Color.rgb(20, 20, 20))
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file).apply {
            setLatLong(18.5204, 73.8567)
            setAttribute(ExifInterface.TAG_MAKE, "MadeUpCam")
            setAttribute(ExifInterface.TAG_MODEL, "Test 1")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:11:15 18:30:00")
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
    }

    @Test fun theCameraGetsANewEmptyFileAndItsAddress() = runTest {
        val camera = files.newCameraFile()
        assertNotNull(camera)
        val file = files.cacheFile(camera!!.name)!!
        assertTrue(file.isFile)
        assertEquals(0L, file.length())
        assertEquals(File(root, "cache/photos"), file.parentFile)
        assertEquals("content://test.photos/photos/${camera.name}", camera.uri)
        assertFalse("an empty camera file is a cancel", files.hasPhoto(camera.name))
        file.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(files.hasPhoto(camera.name))
    }

    @Test fun aNameThatIsNotOursNeverLeavesTheFolders() = runTest {
        assertNull(files.cacheFile("../files/expense-photos/a.jpg"))
        assertNull(files.cacheFile("photo.jpg"))
        assertNull(files.kept("../../secret.jpg"))
        assertFalse(files.hasPhoto("../x"))
        assertTrue(DevicePhotoFiles.isOurs("0f8fad5b-d9cb-469f-a165-70867728950e.jpg"))
    }

    @Test fun aPickedPhotoIsCopiedIntoTheCacheAtOnce() = runTest {
        picked["content://media/picker/1"] = byteArrayOf(9, 8, 7)
        val name = files.copyIntoCache("content://media/picker/1")!!
        assertTrue(DevicePhotoFiles.isOurs(name))
        assertEquals(listOf<Byte>(9, 8, 7), files.cacheFile(name)!!.readBytes().toList())
        assertNull("nothing to read is a cancel", files.copyIntoCache("content://media/picker/gone"))
        picked["content://media/picker/empty"] = ByteArray(0)
        assertNull(files.copyIntoCache("content://media/picker/empty"))
        assertEquals("the cancelled copies left nothing", 1, File(root, "cache/photos").listFiles()!!.size)
    }

    /**
     * W10 review, BW10-6: the form is left while the photo is still being read (a cloud photo). The stream cannot be
     * interrupted, so the copy ends only after it; what it wrote goes then, not a day later.
     */
    @Test fun aCopyWhoseCallerLeftLeavesNoFile() = runBlocking {
        val reading = CountDownLatch(1)
        val release = CountDownLatch(1)
        val slow = object : InputStream() {
            private var parts = 0
            override fun read(): Int = throw UnsupportedOperationException()
            override fun read(b: ByteArray, off: Int, len: Int): Int = when (parts++) {
                0 -> 3.also { b.fill(7, off, off + 3) }
                1 -> {
                    reading.countDown()
                    release.await()
                    3.also { b.fill(8, off, off + 3) }
                }
                else -> -1
            }
        }
        val cloud = DevicePhotoFiles(
            cacheRoot = File(root, "cache"), filesRoot = File(root, "files"), io = Dispatchers.IO,
            clock = Clock.fixed(now, ZoneOffset.UTC), open = { slow }, uriOf = { it.name },
        )
        val copy = launch(Dispatchers.Default) { cloud.copyIntoCache("content://media/picker/cloud") }
        withContext(Dispatchers.IO) { reading.await() }
        assertEquals("part of it is there while it is copied", 1, cloud.cacheDir.listFiles()!!.size)

        copy.cancel()
        release.countDown()
        copy.join()

        assertEquals(emptyList<String>(), cloud.cacheDir.listFiles()!!.map { it.name })
    }

    @Test fun keepingReEncodesSmallerAndDropsEveryExifTag() = runTest {
        val camera = files.newCameraFile()!!
        drawnPhoto(files.cacheFile(camera.name)!!, width = 3_200, height = 2_400)
        assertNotNull("the drawn photo has a location", ExifInterface(files.cacheFile(camera.name)!!).latLong)

        val result = files.keep(camera.name)

        val kept = files.kept((result as KeepResult.Kept).fileName)!!
        assertEquals(File(root, "files/expense-photos"), kept.parentFile)
        val exif = ExifInterface(kept)
        assertNull(exif.latLong)
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MAKE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNull(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(kept.path, bounds)
        assertEquals(1_600, maxOf(bounds.outWidth, bounds.outHeight))
        assertEquals(1_200, minOf(bounds.outWidth, bounds.outHeight))
        assertTrue("the form deletes the cache file, not keep", files.cacheFile(camera.name)!!.isFile)
        assertTrue("no half-written file is left", kept.parentFile!!.listFiles()!!.none { it.name.endsWith(".part") })
    }

    @Test fun aKeptPhotoIsTurnedUprightBecauseItsOrientationTagIsGone() = runTest {
        val camera = files.newCameraFile()!!
        drawnPhoto(files.cacheFile(camera.name)!!, width = 800, height = 600, orientation = ExifInterface.ORIENTATION_ROTATE_90)

        val kept = files.kept((files.keep(camera.name) as KeepResult.Kept).fileName)!!

        val bitmap = BitmapFactory.decodeFile(kept.path)
        assertEquals("turned: portrait now", 600, bitmap.width)
        assertEquals(800, bitmap.height)
        // The dark left half is the top half once turned 90 degrees clockwise.
        assertTrue(Color.red(bitmap.getPixel(300, 100)) < 80)
        assertTrue(Color.red(bitmap.getPixel(300, 700)) > 180)
    }

    @Test fun aPhotoThatCannotBeDecodedIsNotKept() = runTest {
        val camera = files.newCameraFile()!!
        files.cacheFile(camera.name)!!.writeText("not a picture")
        assertEquals(KeepResult.Failed, files.keep(camera.name))
        assertEquals(KeepResult.Failed, files.keep("0f8fad5b-d9cb-469f-a165-70867728950e.jpg"))
        assertTrue(File(root, "files/expense-photos").listFiles().orEmpty().isEmpty())
    }

    /** Photo files whose kept photos' writes fail with [error] while the folder has [free] bytes left. */
    private fun filesWritingInto(error: IOException?, free: Long) = DevicePhotoFiles(
        cacheRoot = File(root, "cache"),
        filesRoot = File(root, "files"),
        io = Dispatchers.Unconfined,
        clock = Clock.fixed(now, ZoneOffset.UTC),
        open = { null },
        uriOf = { file -> "content://test.photos/photos/${file.name}" },
        writeSynced = { file, bytes ->
            // Some bytes land before the disk is full, as on a phone.
            file.writeBytes(bytes.copyOf(minOf(bytes.size, 16)))
            if (error != null) throw error
            file.writeBytes(bytes)
        },
        usableSpace = { free },
    )

    /** A drawn photo in the photo cache of [files], ready to keep; its name. */
    private suspend fun cameraPhoto(files: DevicePhotoFiles): String {
        val camera = files.newCameraFile()!!
        drawnPhoto(files.cacheFile(camera.name)!!, width = 800, height = 600)
        return camera.name
    }

    @Test fun aFullPhoneWhileTheKeptPhotoIsWrittenIsNoSpace() = runTest {
        // What FileOutputStream throws when the disk fills (b9's "this phone is full", edge case 20). Bitmap.compress
        // would swallow it, so the photo is encoded in memory first and this write is where it shows.
        val full = filesWritingInto(IOException("write failed: ENOSPC (No space left on device)"), free = 0)
        assertEquals(KeepResult.NoSpace, full.keep(cameraPhoto(full)))
        assertTrue("nothing half-written is left", File(root, "files/expense-photos").listFiles().orEmpty().isEmpty())
    }

    @Test fun aWriteThatFailsInAFullFolderIsNoSpaceWhateverItSays() = runTest {
        // 0 bytes left in a folder that exists is a full phone, not "not known".
        val full = filesWritingInto(IOException("I/O error"), free = 0)
        assertEquals(KeepResult.NoSpace, full.keep(cameraPhoto(full)))
    }

    @Test fun aWriteThatFailsWithRoomLeftIsFailed() = runTest {
        val roomy = filesWritingInto(IOException("I/O error"), free = 1L shl 32)
        assertEquals(KeepResult.Failed, roomy.keep(cameraPhoto(roomy)))
    }

    @Test fun lessThanTwoMegabytesLeftIsNoSpaceBeforeAnythingIsWritten() = runTest {
        val almostFull = filesWritingInto(error = null, free = 1_024)
        assertEquals(KeepResult.NoSpace, almostFull.keep(cameraPhoto(almostFull)))
        val roomy = filesWritingInto(error = null, free = 1L shl 32)
        assertTrue(roomy.keep(cameraPhoto(roomy)) is KeepResult.Kept)
    }

    @Test fun theSweepDeletesOrphansAndKeepsNamedFiles() = runTest {
        val dir = File(root, "files/expense-photos").apply { mkdirs() }
        val named = "11111111-1111-1111-1111-111111111111.jpg"
        val orphan = "22222222-2222-2222-2222-222222222222.jpg"
        val gone = "33333333-3333-3333-3333-333333333333.jpg"
        val young = "44444444-4444-4444-4444-444444444444.jpg"
        val dayAgo = now.toEpochMilli() - 24 * 60 * 60 * 1000L
        File(dir, named).apply { writeBytes(byteArrayOf(1)) }.setLastModified(dayAgo)
        File(dir, orphan).apply { writeBytes(byteArrayOf(2)) }.setLastModified(dayAgo)
        File(dir, "$orphan.part").apply { writeBytes(byteArrayOf(3)) }.setLastModified(dayAgo)
        // Kept ten minutes ago: its expense may be being added while the sweep runs.
        File(dir, young).apply { writeBytes(byteArrayOf(4)) }.setLastModified(now.toEpochMilli() - 10 * 60 * 1000L)

        val missing = files.sweepKept(setOf(named, gone))

        assertEquals(setOf(gone), missing)
        assertEquals(setOf(named, young), dir.listFiles()!!.map { it.name }.toSet())
        assertNotNull(files.kept(named))
        assertNull(files.kept(orphan))
    }

    /** 1.0.0 part J (S26, spec-J.md R31): a draft's photo left by a closed app goes at the first start on a later day. */
    @Test fun cacheFilesOfYesterdayGoAtTheSweep() = runTest {
        val old = files.newCameraFile()!!
        val fresh = files.newCameraFile()!!
        files.cacheFile(old.name)!!.setLastModified(Instant.parse("2026-11-15T10:00:00Z").toEpochMilli())
        files.cacheFile(fresh.name)!!.setLastModified(now.toEpochMilli() - 60_000)

        files.sweepCache()

        assertFalse(files.cacheFile(old.name)!!.exists())
        assertTrue(files.cacheFile(fresh.name)!!.exists())
    }

    /** The day counts, not the hours: twenty minutes over midnight is yesterday, in the phone's own time zone. */
    @Test fun aCacheFileOfTenToMidnightGoesTenPastMidnight() = runTest {
        val zone = ZoneId.of("Asia/Kolkata")
        fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant()
        val night = DevicePhotoFiles(
            cacheRoot = File(root, "cache"),
            filesRoot = File(root, "files"),
            io = Dispatchers.Unconfined,
            clock = Clock.fixed(at("2026-11-17T00:10:00"), zone),
            open = { null },
            uriOf = { file -> "content://test.photos/photos/${file.name}" },
        )
        val yesterday = night.newCameraFile()!!
        val today = night.newCameraFile()!!
        night.cacheFile(yesterday.name)!!.setLastModified(at("2026-11-16T23:50:00").toEpochMilli())
        night.cacheFile(today.name)!!.setLastModified(at("2026-11-17T00:00:00").toEpochMilli())

        night.sweepCache()

        assertFalse(night.cacheFile(yesterday.name)!!.exists())
        assertTrue(night.cacheFile(today.name)!!.exists())
    }

    /** A finished photo goes at the sweep of a start, whatever its day; one taken back, or not finished, stays. */
    @Test fun finishedPhotosGoAndOthersStay() = runTest {
        val (added, undone, unfinished, page) = List(4) { files.newCameraFile()!!.name }
        for (name in listOf(added, undone, page)) files.setFinished(name, finished = true)
        files.setFinished(undone, finished = false)
        assertTrue("a mark is no delete", files.cacheFile(added)!!.exists())

        files.sweepFinished(except = page)
        assertEquals(setOf(undone, unfinished, page), files.cacheDir.list()!!.filter { it.endsWith(".jpg") }.toSet())

        // The mark of the page that came back is still there for the next start.
        files.sweepFinished(except = null)
        assertEquals(setOf(undone, unfinished), files.cacheDir.list()!!.toSet())
    }

    /** A mark goes with its photo, and a photo that is gone, or a name that is not ours, gets none. */
    @Test fun aMarkNeverOutlivesItsPhoto() = runTest {
        val photo = files.newCameraFile()!!.name
        files.setFinished(photo, finished = true)
        files.deleteFromCache(photo)
        files.setFinished(photo, finished = true)
        files.setFinished("../files", finished = true)
        assertEquals(emptySet<String>(), files.cacheDir.list()!!.toSet())
        assertFalse(File(root, "files.finished").exists())
    }

    @Test fun deletingRemovesOnlyThatFile() = runTest {
        val a = files.newCameraFile()!!
        val b = files.newCameraFile()!!
        files.deleteFromCache(a.name)
        assertFalse(files.cacheFile(a.name)!!.exists())
        assertTrue(files.cacheFile(b.name)!!.exists())
        files.deleteFromCache("../files")
        assertTrue(root.exists())
    }

    @Test fun aLargePhotoIsDecodedBySamplingNotWhole() {
        // A 50 MP photo (8,160 x 6,120) is decoded at a quarter (2,040 x 1,530), then scaled to 1,600.
        assertEquals(4, PhotoImage.sampleSize(8_160, 6_120, PhotoImage.TEXT_LONG_SIDE))
        assertEquals(1_600 to 1_200, PhotoImage.scaledSize(2_040, 1_530, PhotoImage.TEXT_LONG_SIDE))
        assertEquals(1, PhotoImage.sampleSize(1_200, 900, PhotoImage.TEXT_LONG_SIDE))
        assertEquals(1_200 to 900, PhotoImage.scaledSize(1_200, 900, PhotoImage.TEXT_LONG_SIDE))
        assertEquals(640 to 480, PhotoImage.scaledSize(1_600, 1_200, PhotoImage.LABEL_LONG_SIDE))
    }

    @Test fun aPhotoIsReadWithItsTurnAndALabellersCopy() {
        val file = File(root, "cache/photos/0f8fad5b-d9cb-469f-a165-70867728950e.jpg")
        drawnPhoto(file, width = 2_000, height = 1_500, orientation = ExifInterface.ORIENTATION_ROTATE_270)

        val photo = PhotoImage.decodeForReading(file)!!

        assertEquals(270, photo.rotationDegrees)
        assertEquals(1_600, photo.text.width)
        assertEquals(1_200, photo.text.height)
        assertEquals(640, photo.labels.width)
        photo.recycle()
        file.writeText("HEIC on Android 8 cannot be decoded either")
        assertNull(PhotoImage.decodeForReading(file))
    }
}
