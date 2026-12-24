package com.expenses.app.groups

import android.graphics.Bitmap
import android.graphics.Color
import com.expenses.app.groups.auth.HttpPhotoSource
import com.expenses.app.groups.auth.PhotoFetch
import com.expenses.app.groups.auth.PhotoSource
import com.expenses.app.groups.auth.ProfilePhotoStore
import com.expenses.app.groups.auth.sizedPictureUrl
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** A source that answers from [answers] by address and counts what it was asked. */
private class FakeSource(val answers: MutableMap<String, PhotoFetch> = mutableMapOf()) : PhotoSource {
    val asked = mutableListOf<String>()

    override suspend fun fetch(url: String): PhotoFetch {
        asked += url
        return answers[url] ?: PhotoFetch.Failed
    }
}

/** v0.3.3, 07 Profile picture: the picture is downloaded once, kept on the phone, and gone at sign-out. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfilePhotoStoreTest {
    private val dir: File = Files.createTempDirectory("profile").toFile()
    private val server = MockWebServer()
    private val scopes = mutableListOf<CoroutineScope>()

    @After fun close() {
        scopes.forEach { it.cancel() }
        server.shutdown()
        dir.deleteRecursively()
    }

    private fun png(side: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.MAGENTA) }
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }

    /**
     * A store on [urls] whose work all runs on the test's scheduler (so `advanceUntilIdle` finishes it), started as the
     * app's screens start it.
     */
    private fun TestScope.store(urls: MutableStateFlow<String?>, source: PhotoSource): ProfilePhotoStore {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val scope = CoroutineScope(dispatcher + Job()).also { scopes += it }
        val store = ProfilePhotoStore(urls, dir, source, dispatcher, scope)
        scope.launch { store.photo.collect {} }
        return store
    }

    private fun files(): List<String> = dir.listFiles().orEmpty().map { it.name }.sorted()

    @Test fun aPictureIsDownloadedOnceThenKeptAndShown() = runTest {
        val source = FakeSource(mutableMapOf(ALICE to PhotoFetch.Bytes(png(256))))
        val urls = MutableStateFlow<String?>(ALICE)
        val store = store(urls, source)
        advanceUntilIdle()

        assertEquals(256, store.photo.value!!.width)
        assertEquals(listOf(ALICE), source.asked)
        assertEquals(1, files().size)
        assertTrue(files().single().startsWith("photo-"))
        // The address itself is not written in the file name.
        assertTrue(files().none { "googleusercontent" in it })

        // The app opened again: the kept file is shown and nothing is asked.
        val again = store(MutableStateFlow(ALICE), source)
        advanceUntilIdle()
        assertNotNull(again.photo.value)
        assertEquals(1, source.asked.size)
    }

    @Test fun signingOutDeletesThePicture() = runTest {
        val urls = MutableStateFlow<String?>(ALICE)
        val store = store(urls, FakeSource(mutableMapOf(ALICE to PhotoFetch.Bytes(png(96)))))
        advanceUntilIdle()
        assertNotNull(store.photo.value)

        urls.value = null
        advanceUntilIdle()

        assertNull(store.photo.value)
        assertEquals(emptyList<String>(), files())
    }

    @Test fun anotherAccountsPictureReplacesTheOneBefore() = runTest {
        val source = FakeSource(mutableMapOf(ALICE to PhotoFetch.Bytes(png(96)), BOB to PhotoFetch.Failed))
        val urls = MutableStateFlow<String?>(ALICE)
        val store = store(urls, source)
        advanceUntilIdle()
        val alices = files()

        // Bob's picture cannot be had yet: Alice's is not shown in the meantime, and her file is gone.
        urls.value = BOB
        advanceUntilIdle()
        assertNull(store.photo.value)
        assertEquals(emptyList<String>(), files())

        // Signed in again later, when the picture can be had.
        source.answers[BOB] = PhotoFetch.Bytes(png(128))
        urls.value = null
        advanceUntilIdle()
        urls.value = BOB
        advanceUntilIdle()
        assertEquals(128, store.photo.value!!.width)
        assertEquals(1, files().size)
        assertTrue(files() != alices)
    }

    @Test fun anAddressWithNoPictureIsNotAskedAgainButOneThatFailedIs() = runTest {
        val source = FakeSource(mutableMapOf(ALICE to PhotoFetch.Gone))
        store(MutableStateFlow(ALICE), source)
        advanceUntilIdle()
        store(MutableStateFlow(ALICE), source)
        advanceUntilIdle()
        assertEquals(listOf(ALICE), source.asked)
        assertTrue(files().single().startsWith("none-"))

        // Offline: asked again the next time the app starts.
        dir.deleteRecursively()
        source.answers[ALICE] = PhotoFetch.Failed
        store(MutableStateFlow(ALICE), source)
        advanceUntilIdle()
        val later = store(MutableStateFlow(ALICE), source)
        advanceUntilIdle()
        assertEquals(3, source.asked.size)
        assertNull(later.photo.value)
    }

    @Test fun bytesThatAreNotAPictureShowTheInitial() = runTest {
        val source = FakeSource(mutableMapOf(ALICE to PhotoFetch.Bytes("<html>nope</html>".toByteArray())))
        val store = store(MutableStateFlow(ALICE), source)
        advanceUntilIdle()

        assertNull(store.photo.value)
        assertTrue(files().none { it.startsWith("photo-") || it.startsWith("part-") })
    }

    @Test fun aLargePictureIsScaledDownToWhatTheAvatarNeeds() = runTest {
        val store = store(MutableStateFlow(ALICE), FakeSource(mutableMapOf(ALICE to PhotoFetch.Bytes(png(1024)))))
        advanceUntilIdle()

        assertEquals(256, store.photo.value!!.width)
    }

    @Test fun googlesSizeIsSetToWhatTheAvatarNeeds() {
        assertEquals("https://lh3.googleusercontent.com/a/ACg8oc=s256-c", sizedPictureUrl("https://lh3.googleusercontent.com/a/ACg8oc=s96-c"))
        assertEquals("https://lh3.googleusercontent.com/a/ACg8oc=s256-c", sizedPictureUrl("https://lh3.googleusercontent.com/a/ACg8oc=s96"))
        assertEquals(
            "https://lh3.googleusercontent.com/-x/AAAAAAAAAAI/AAAAAAAAAAA/abc/s256-c/photo.jpg",
            sizedPictureUrl("https://lh3.googleusercontent.com/-x/AAAAAAAAAAI/AAAAAAAAAAA/abc/s96-c/photo.jpg"),
        )
        assertEquals("https://example.com/me.png", sizedPictureUrl("https://example.com/me.png"))
    }

    // ---- The download itself ----

    @Test fun theDownloadSendsNothingOfTheSession() = runTest {
        server.enqueue(MockResponse().setBody(Buffer().write(png(64))))
        server.startHere()

        val fetched = HttpPhotoSource(OkHttpClient()).fetch(server.url("/a/photo=s96-c").toString())

        assertTrue(fetched is PhotoFetch.Bytes)
        val request = server.takeRequest()
        assertEquals("/a/photo=s256-c", request.path)
        assertNull(request.getHeader("Authorization"))
        assertNull(request.getHeader("Cookie"))
    }

    @Test fun answersThatAreNotAPictureAreGoneOrTriedAgain() = runTest {
        server.enqueue(MockResponse().setResponseCode(404))
        server.enqueue(MockResponse().setResponseCode(503))
        server.enqueue(MockResponse().setResponseCode(429))
        server.enqueue(MockResponse().setBody(Buffer().write(ByteArray(1_048_577))))
        server.enqueue(MockResponse().setResponseCode(200))
        server.startHere()
        val source = HttpPhotoSource(OkHttpClient())
        val url = server.url("/a/photo").toString()

        assertEquals(PhotoFetch.Gone, source.fetch(url))
        assertEquals(PhotoFetch.Failed, source.fetch(url))
        assertEquals(PhotoFetch.Failed, source.fetch(url))
        // More than 1 MB, or nothing at all.
        assertEquals(PhotoFetch.Gone, source.fetch(url))
        assertEquals(PhotoFetch.Gone, source.fetch(url))

        server.shutdown()
        assertEquals(PhotoFetch.Failed, source.fetch(url))
    }

    private companion object {
        const val ALICE = "https://lh3.googleusercontent.com/a/alice=s96-c"
        const val BOB = "https://lh3.googleusercontent.com/a/bob=s96-c"
    }
}
