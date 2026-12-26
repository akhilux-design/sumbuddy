package com.expenses.app.groups

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.IntentSender
import android.net.Uri
import androidx.credentials.Credential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import com.expenses.app.groups.auth.CredentialCalls
import com.expenses.app.groups.auth.GooglePicture
import com.expenses.app.groups.auth.GoogleResult
import com.expenses.app.groups.auth.GoogleSignIn
import com.expenses.app.groups.auth.pictureClaim
import com.expenses.app.groups.auth.safePictureUrl
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.util.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/**
 * Credential Manager as the test sets it: each request gets the next answer, a credential or an exception to throw, or a
 * [CompletableDeferred] of one of them for a page that stays open until then. Every request is kept.
 */
internal class FakeCredentials(vararg answers: Any) : CredentialCalls {
    private val answers = ArrayDeque(answers.toList())

    /** Every request, in order. */
    val requests = mutableListOf<GetCredentialRequest>()

    /** What each request was given as the activity to open its page over, in order. */
    val contexts = mutableListOf<Context>()

    /** One for each request, once it is made. */
    val asked = Channel<Unit>(Channel.UNLIMITED)

    /** How many calls were cancelled. The real one then shows a page of its own over the app that says so. */
    var cancelled = 0

    /** What [clear] does: nothing by default. */
    var onClear: suspend () -> Unit = {}

    var clears = 0

    override suspend fun get(context: Context, request: GetCredentialRequest): Credential {
        requests += request
        contexts += context
        asked.trySend(Unit)
        val next = answers.removeFirst()
        val answer = try {
            if (next is CompletableDeferred<*>) next.await() else next
        } catch (e: CancellationException) {
            cancelled++
            throw e
        }
        when (answer) {
            is Credential -> return answer
            is Exception -> throw answer
            else -> error("not an answer: $answer")
        }
    }

    override suspend fun clear() {
        clears++
        onClear()
    }
}

/** What Credential Manager gives for a Google account: an ID token, shaped like a JWT, with [claims] as its payload. */
internal fun googleCredential(claims: String): GoogleIdTokenCredential {
    val token = listOf("""{"alg":"RS256","typ":"JWT"}""", claims, "signature")
        .joinToString(".") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) }
    return GoogleIdTokenCredential.Builder().setId("alice@example.com").setIdToken(token).build()
}

/** An activity whose own Credential Manager is not to be used. */
class ActivityWithoutCredentialManager : Activity() {
    override fun getSystemService(name: String): Any? = if (name == CREDENTIAL_SERVICE) null else super.getSystemService(name)
}

@RunWith(RobolectricTestRunner::class)
class GoogleSignInTest {
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).get()

    /** Shaped like a JWT, which the Google library checks; the server checks the rest. */
    private val idToken = listOf("""{"alg":"RS256","typ":"JWT"}""", """{"sub":"1","email":"alice@example.com"}""", "signature")
        .joinToString(".") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) }
    private val token = GoogleIdTokenCredential.Builder().setId("alice@example.com").setIdToken(idToken).build()

    private fun GetCredentialRequest.googleId(): GetGoogleIdOption = credentialOptions.single() as GetGoogleIdOption

    @Test fun theAutomaticSheetFirstOffersAccountsThatSignedInBefore() = runTest {
        val credentials = FakeCredentials(token)
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        assertEquals(GoogleResult.Token(idToken), google.idToken(activity, "n-1", auto = true, autoSelect = true))

        val option = credentials.requests.single().googleId()
        assertTrue(option.filterByAuthorizedAccounts)
        assertTrue(option.autoSelectEnabled)
        assertEquals("n-1", option.nonce)
        assertEquals(CLIENT_ID, option.serverClientId)
    }

    @Test fun afterASignOutTheAutomaticSheetDoesNotPickByItself() = runTest {
        val credentials = FakeCredentials(token)
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        google.idToken(activity, "n-1", auto = true, autoSelect = false)

        val option = credentials.requests.single().googleId()
        assertTrue(option.filterByAuthorizedAccounts)
        assertFalse(option.autoSelectEnabled)
    }

    @Test fun withNoAccountUsedBeforeItOffersEveryAccountWithTheSameNonce() = runTest {
        val credentials = FakeCredentials(NoCredentialException(), token)
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        assertEquals(GoogleResult.Token(idToken), google.idToken(activity, "n-1", auto = true, autoSelect = true))

        val (first, second) = credentials.requests.map { it.googleId() }
        assertTrue(first.filterByAuthorizedAccounts && first.autoSelectEnabled)
        assertFalse(second.filterByAuthorizedAccounts)
        assertFalse(second.autoSelectEnabled)
        assertEquals("n-1", second.nonce)
    }

    @Test fun aPhoneWithNoGoogleAccountGivesCancelledSilently() = runTest {
        val credentials = FakeCredentials(NoCredentialException(), NoCredentialException())
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        assertEquals(GoogleResult.Cancelled, google.idToken(activity, "n-1", auto = true, autoSelect = true))
        assertEquals(2, credentials.requests.size)
    }

    @Test fun closingTheFirstSheetDoesNotAskAgain() = runTest {
        val credentials = FakeCredentials(GetCredentialCancellationException())
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        assertEquals(GoogleResult.Cancelled, google.idToken(activity, "n-1", auto = true, autoSelect = true))
        assertEquals(1, credentials.requests.size)
    }

    @Test fun theButtonAsksOnceWithSignInWithGoogle() = runTest {
        val credentials = FakeCredentials(token, NoCredentialException())
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        assertEquals(GoogleResult.Token(idToken), google.idToken(activity, "n-1", auto = false, autoSelect = false))
        val option = credentials.requests.single().credentialOptions.single() as GetSignInWithGoogleOption
        assertEquals("n-1", option.nonce)
        assertEquals(CLIENT_ID, option.serverClientId)

        // No account for the button is a failure the screen shows, and it is not asked again.
        assertEquals(GoogleResult.Failed, google.idToken(activity, "n-2", auto = false, autoSelect = false))
        assertEquals(2, credentials.requests.size)
    }

    @Test fun withoutAClientIdNothingIsAsked() = runTest {
        val credentials = FakeCredentials()
        val google = GoogleSignIn("", credentials, backgroundScope)

        assertEquals(GoogleResult.Failed, google.idToken(activity, "n-1", auto = true, autoSelect = true))
        assertTrue(credentials.requests.isEmpty())
    }

    @Test fun clearingTheStateNeverFails() = runTest {
        val credentials = FakeCredentials()
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        google.clearState()
        credentials.onClear = { throw ClearCredentialUnknownException() }
        google.clearState()
        // A provider that never answers does not hold up the sign-out.
        credentials.onClear = { awaitCancellation() }
        google.clearState()

        assertEquals(3, credentials.clears)
    }

    // ---- v0.3.3, 07 Profile picture ----

    /** A JWT-shaped token with [claims] as its payload. */
    private fun tokenWith(claims: String): String = listOf("""{"alg":"RS256","typ":"JWT"}""", claims, "signature")
        .joinToString(".") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray()) }

    @Test fun thePictureComesFromTheTokensPictureClaim() = runTest {
        val picture = "https://lh3.googleusercontent.com/a/ACg8ocJ-x_y=s96-c"
        val withPicture = tokenWith("""{"sub":"1","name":"Alice","picture":"$picture"}""")
        val credentials = FakeCredentials(GoogleIdTokenCredential.Builder().setId("alice@example.com").setIdToken(withPicture).build())
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        assertEquals(GoogleResult.Token(withPicture, picture), google.idToken(activity, "n-1", auto = false, autoSelect = false))
    }

    @Test fun withoutAClaimThePictureOfTheCredentialIsUsed() = runTest {
        val picture = "https://lh3.googleusercontent.com/a/other=s96-c"
        val credential = GoogleIdTokenCredential.Builder()
            .setId("alice@example.com")
            .setIdToken(idToken)
            .setProfilePictureUri(Uri.parse(picture))
            .build()
        val google = GoogleSignIn(CLIENT_ID, FakeCredentials(credential), backgroundScope)

        assertEquals(GoogleResult.Token(idToken, picture), google.idToken(activity, "n-1", auto = false, autoSelect = false))
    }

    @Test fun onlyAnHttpsPictureIsTaken() {
        assertNull(pictureClaim(tokenWith("""{"picture":"http://lh3.googleusercontent.com/a/p"}""")))
        assertNull(pictureClaim(tokenWith("""{"picture":"javascript:alert(1)"}""")))
        assertNull(pictureClaim(tokenWith("""{"picture":42}""")))
        assertNull(pictureClaim(tokenWith("""{"picture":null}""")))
        assertNull(pictureClaim(tokenWith("""{"sub":"1"}""")))
        assertNull(pictureClaim("not a token"))
        assertNull(pictureClaim("a.%%%.c"))
        assertNull(safePictureUrl("https://lh3.googleusercontent.com/" + "a".repeat(2_100)))
        assertNull(safePictureUrl("file:///sdcard/photo.jpg"))
        assertEquals("https://lh3.googleusercontent.com/a/p=s96-c", safePictureUrl("https://lh3.googleusercontent.com/a/p=s96-c"))
    }

    // ---- A page closed from outside, or that nobody waits for any more ----

    /** The page of the first of the two asks was closed from outside: that ends both, also when its answer comes late. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun aClosedAutomaticSheetNeverOpensTheSheetOfEveryAccountLater() = runTest {
        val page = CompletableDeferred<Any>()
        val credentials = FakeCredentials(page, token)
        val screen = Robolectric.buildActivity(Activity::class.java).setup()

        val answer = async { GoogleSignIn(CLIENT_ID, credentials, backgroundScope).idToken(screen.get(), "n-1", auto = true, autoSelect = true) }
        credentials.asked.receive()
        screen.pause().resume()
        assertEquals(GoogleResult.NoAnswer, answer.await())

        page.complete(NoCredentialException())
        runCurrent()
        assertEquals(1, credentials.requests.size)
        assertEquals(0, credentials.cancelled)
    }

    /** The app is in front between the two automatic asks, and maybe during the second one, which has its own ten seconds. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun theSecondAutomaticSheetHasTheWholeWaitForItself() = runTest {
        val first = CompletableDeferred<Any>()
        val second = CompletableDeferred<Any>()
        val credentials = FakeCredentials(first, second)
        val screen = Robolectric.buildActivity(Activity::class.java).setup()
        val answer = async { GoogleSignIn(CLIENT_ID, credentials, backgroundScope).idToken(screen.get(), "n-1", auto = true, autoSelect = true) }
        credentials.asked.receive()
        screen.pause().resume()
        advanceTimeBy(9_000)
        first.complete(NoCredentialException())
        credentials.asked.receive()

        // Its page takes a while to open.
        advanceTimeBy(9_000)
        runCurrent()
        assertTrue("the second sheet is on its way", answer.isActive)
        screen.pause().resume()
        advanceTimeBy(9_000)
        runCurrent()
        assertTrue("waiting for its answer", answer.isActive)

        second.complete(token)
        assertEquals(GoogleResult.Token(idToken), answer.await())
    }

    /**
     * Credential Manager keeps what it was given for as long as it does not answer: not the activity once nobody waits,
     * and a page still on its way does not open over the screen the person went to.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun aScreenThatClosesLeavesGooglesCallAloneAndTakesItsActivityBack() = runTest {
        val credentials = FakeCredentials(CompletableDeferred<Any>())
        val screen = Robolectric.buildActivity(ActivityWithoutCredentialManager::class.java).setup().get()

        val answer = async { GoogleSignIn(CLIENT_ID, credentials, backgroundScope).idToken(screen, "n-1", auto = false, autoSelect = false) }
        credentials.asked.receive()
        val context = credentials.contexts.single() as ContextWrapper
        assertSame("its page opens over the activity", screen, context.baseContext)
        // Android's Credential Manager holds the context it was made for, and the call holds the Credential Manager.
        assertNotNull("the application's, not the activity's", context.getSystemService(Context.CREDENTIAL_SERVICE))

        answer.cancel()
        runCurrent()

        assertEquals("the call goes on", 0, credentials.cancelled)
        assertSame(screen.application, context.baseContext)
        assertThrows(IntentSender.SendIntentException::class.java) { context.startIntentSender(null, null, 0, 0, 0) }
        assertThrows(IntentSender.SendIntentException::class.java) { context.startIntentSender(null, null, 0, 0, 0, null) }
    }

    /** An error of any kind that nobody waits for any more goes nowhere: in the app's own scope it would close the app. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun anErrorNobodyWaitsForGoesNowhere() = runTest {
        val page = CompletableDeferred<Any>()
        val credentials = FakeCredentials(page, token)
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)
        val answer = async { google.idToken(activity, "n-1", auto = false, autoSelect = false) }
        credentials.asked.receive()
        answer.cancel()
        runCurrent()

        page.complete(IllegalStateException("Credential Manager broke"))
        runCurrent()

        assertEquals(GoogleResult.Token(idToken), google.idToken(activity, "n-2", auto = false, autoSelect = false))
    }

    // ---- 1.0.0, OW-8: the picture of someone already signed in ----

    @Test fun thePictureIsAskedOnlyOfAccountsThatSignedInBeforeAndWithoutANonce() = runTest {
        val picture = "https://lh3.googleusercontent.com/a/ACg8ocJ-x_y=s96-c"
        val withPicture = tokenWith("""{"sub":"1","name":"Alice","picture":"$picture"}""")
        val credentials = FakeCredentials(GoogleIdTokenCredential.Builder().setId("alice@example.com").setIdToken(withPicture).build())
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        assertEquals(GooglePicture.Found(picture), google.picture(activity))

        val option = credentials.requests.single().googleId()
        assertTrue(option.filterByAuthorizedAccounts)
        assertTrue(option.autoSelectEnabled)
        assertNull(option.nonce)
        assertEquals(CLIENT_ID, option.serverClientId)
    }

    @Test fun anAccountWithNoPictureIsStillAnAnswer() = runTest {
        val google = GoogleSignIn(CLIENT_ID, FakeCredentials(token), backgroundScope)

        assertEquals(GooglePicture.Found(null), google.picture(activity))
    }

    @Test fun noCredentialForThePictureIsAFailedTryAndNeverTheSheetOfEveryAccount() = runTest {
        val credentials = FakeCredentials(NoCredentialException())
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        // Not an answer: "no credential" is what no account used before looks like, and also what a passing failure of
        // Play services looks like (an internal error, a timeout), so it is tried again another time.
        assertEquals(GooglePicture.Failed, google.picture(activity))
        // One request: never the sheet of every Google account on the phone, which a sign-in falls back to.
        assertTrue(credentials.requests.single().googleId().filterByAuthorizedAccounts)
    }

    @Test fun closingGooglesSheetForThePictureIsAnAnswerAndAFailureIsNot() = runTest {
        val credentials = FakeCredentials(GetCredentialCancellationException(), GetCredentialUnknownException())
        val google = GoogleSignIn(CLIENT_ID, credentials, backgroundScope)

        assertEquals(GooglePicture.None, google.picture(activity))
        assertEquals(GooglePicture.Failed, google.picture(activity))
    }

    @Test fun withoutAClientIdThePictureIsNotAsked() = runTest {
        val credentials = FakeCredentials()

        assertEquals(GooglePicture.None, GoogleSignIn("", credentials, backgroundScope).picture(activity))
        assertTrue(credentials.requests.isEmpty())
    }

    private companion object {
        const val CLIENT_ID = "1234-web.apps.googleusercontent.com"
    }
}
