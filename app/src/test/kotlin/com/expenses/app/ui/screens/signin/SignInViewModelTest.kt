package com.expenses.app.ui.screens.signin

import android.app.Activity
import androidx.credentials.GetCredentialRequest
import androidx.lifecycle.SavedStateHandle
import com.expenses.app.groups.FakeCredentials
import com.expenses.app.groups.GroupsTestEnv
import com.expenses.app.groups.ME_USER
import com.expenses.app.groups.api.AuthResponse
import com.expenses.app.groups.api.UserDto
import com.expenses.app.groups.auth.GoogleSignIn
import com.expenses.app.groups.googleCredential
import com.expenses.app.groups.json
import com.expenses.app.ui.screens.you.MainThreadViewModels
import com.expenses.app.ui.screens.you.YouJoinTestAuth
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/**
 * Sign in with Google's sheet (01-onboarding/02), on a real session over the fake server. The ViewModel runs on a real
 * main thread, so what it waits for takes real time ([MainThreadViewModels]).
 */
@RunWith(RobolectricTestRunner::class)
class SignInViewModelTest {
    private val env = GroupsTestEnv()
    private val folder: File = Files.createTempDirectory("sign-in").toFile()
    private val main = MainThreadViewModels()
    private var session: YouJoinTestAuth? = null

    @Before fun setUp() = main.start()

    @After fun tearDown() {
        main.finish(close = env::close, idle = { session?.idle() ?: true })
        folder.deleteRecursively()
    }

    private fun GetCredentialRequest.nonce(): String? = when (val option = credentialOptions.single()) {
        is GetGoogleIdOption -> option.nonce
        is GetSignInWithGoogleOption -> option.nonce
        else -> error("not a Google option")
    }

    /**
     * The sheet that Sign in offers by itself was closed by a notification or Quick add. "Continue with Google" does
     * nothing while that sheet is on its way or open, and opens Google's page at once when the person is back.
     */
    @Test fun continueWithGoogleWorksAtOnceAfterTheSheetWasClosedFromOutside() = runTest {
        val credentials = FakeCredentials(CompletableDeferred<Any>(), googleCredential("""{"sub":"1","name":"Arjun"}"""))
        val session = YouJoinTestAuth(env, backgroundScope, folder, google = GoogleSignIn("1234-web", credentials, backgroundScope))
        this@SignInViewModelTest.session = session
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""), json(200, """{"nonce":"n-2"}"""))
        env.fake.on("POST", "/v1/auth/google", json(200, AuthResponse.serializer(), AuthResponse(UserDto(ME_USER, "Arjun"), true, "a1", FAR, "r1", FAR)))
        val vm = main.kept { SignInViewModel(session.auth, SavedStateHandle()) }
        val screen = Robolectric.buildActivity(Activity::class.java).setup()

        vm.offerAutomatically(screen.get())
        credentials.asked.receive()
        vm.continueWithGoogle(screen.get())
        screen.pause()
        vm.continueWithGoogle(screen.get())
        main.drain()
        assertEquals("one sheet", 1, env.fake.requestsTo("POST", "/v1/auth/nonce").size)

        screen.resume()
        vm.continueWithGoogle(screen.get())
        assertNotNull("the page opens again", withContext(Dispatchers.Default) { withTimeoutOrNull(5_000) { credentials.asked.receive() } })
        assertEquals(SignInEffect.SignedIn(isNew = true), vm.effect.first())
        assertEquals(listOf("n-1", "n-2"), credentials.requests.map { it.nonce() })
        assertEquals("Google's call is left alone", 0, credentials.cancelled)
        assertEquals(false, vm.state.value.busy)
    }

    private companion object {
        /** A time no test reaches. */
        const val FAR = 4_000_000_000_000L
    }
}
