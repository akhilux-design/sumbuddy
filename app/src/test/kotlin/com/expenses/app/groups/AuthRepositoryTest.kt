package com.expenses.app.groups

import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.credentials.exceptions.NoCredentialException
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.expenses.app.data.category.Category
import com.expenses.app.data.settings.SettingsRepository
import com.expenses.app.groups.api.ApiJson
import com.expenses.app.groups.api.ApiResult
import com.expenses.app.groups.api.AuthResponse
import com.expenses.app.groups.api.GroupsApi
import com.expenses.app.groups.api.SetTo
import com.expenses.app.groups.api.TokenPair
import com.expenses.app.groups.api.UserDto
import com.expenses.app.groups.auth.AuthHooks
import com.expenses.app.groups.auth.AuthRepository
import com.expenses.app.groups.auth.AuthState
import com.expenses.app.groups.auth.DEV_PICTURE_URL
import com.expenses.app.groups.auth.DevSignIn
import com.expenses.app.groups.auth.GoogleIdTokens
import com.expenses.app.groups.auth.GooglePicture
import com.expenses.app.groups.auth.GoogleResult
import com.expenses.app.groups.auth.GoogleSignIn
import com.expenses.app.groups.auth.SentPushToken
import com.expenses.app.groups.auth.SignInResult
import com.expenses.app.groups.auth.SignOutResult
import com.expenses.app.groups.auth.TokenStore
import com.expenses.app.groups.auth.ValueCipher
import com.expenses.app.groups.auth.devSignIn
import com.expenses.app.groups.data.GroupExpenseDraft
import com.expenses.splits.SplitMethod
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import java.io.File
import java.nio.file.Files
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

/** Values marked as encrypted, so a test can see that nothing is stored in the clear. */
private object MarkingCipher : ValueCipher {
    override fun encrypt(plain: String): String = "enc:" + plain.reversed()

    override fun decrypt(stored: String): String? = stored.removePrefix("enc:").reversed()
}

/** A clock the test moves. */
private class MovableClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneId.of("Asia/Kolkata")

    override fun withZone(zone: ZoneId?): Clock = this

    override fun instant(): Instant = now
}

private class FakeGoogle(
    override val configured: Boolean = true,
    private val result: GoogleResult = GoogleResult.Token("google-id-token"),
    private val calls: MutableList<String> = mutableListOf(),
) : GoogleIdTokens {
    var nonce: String? = null

    /** The autoSelect of each request, in order. */
    val autoSelects = mutableListOf<Boolean>()

    var cleared = 0

    /** What Google answers when asked for the picture of someone already signed in. */
    var picture: GooglePicture = GooglePicture.None

    /** How often it was asked for that picture. */
    var pictureAsks = 0

    override suspend fun picture(activity: Activity): GooglePicture {
        pictureAsks++
        return picture
    }

    override suspend fun idToken(activity: Activity, nonce: String, auto: Boolean, autoSelect: Boolean): GoogleResult {
        this.nonce = nonce
        autoSelects += autoSelect
        return result
    }

    override suspend fun clearState() {
        cleared++
        calls += "clearState"
    }
}

/** The development sign-in of a release build: never available (`NoDevSignIn`, which only release builds hold). */
private object ReleaseDevSignIn : DevSignIn {
    override val available: Boolean = false

    override val fakePictureUrl: String? = null

    override suspend fun signIn(devUser: String, name: String, installationId: String): ApiResult<AuthResponse> = error("a release build has no dev sign-in")
}

private class FakeHooks : AuthHooks {
    /** clearAppData, and whatever a test adds, in order. */
    val calls = mutableListOf<String>()
    var flushed = true
    var signedIn = 0
    var signedOut = 0
    var cleared = 0
    var switched = 0

    override suspend fun flushOutbox(): Boolean = flushed

    override suspend fun clearGroupData() {
        cleared++
    }

    override suspend fun switchAccount() {
        switched++
    }

    override suspend fun onSignedIn() {
        signedIn++
    }

    override suspend fun onSignedOut() {
        signedOut++
    }

    override fun clearAppData() {
        calls += "clearAppData"
    }
}

@RunWith(RobolectricTestRunner::class)
class AuthRepositoryTest {
    private val env = GroupsTestEnv()
    private val folder: File = Files.createTempDirectory("auth").toFile()
    private val clock = MovableClock(Instant.parse("2026-11-16T06:30:00Z"))
    private val hooks = FakeHooks()
    private lateinit var store: TokenStore
    private lateinit var authPrefs: DataStore<Preferences>
    private lateinit var settings: SettingsRepository

    @After fun close() {
        env.close()
        folder.deleteRecursively()
    }

    private fun TestScope.auth(google: GoogleIdTokens = FakeGoogle(), client: OkHttpClient = OkHttpClient()): AuthRepository {
        authPrefs = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "auth.preferences_pb") }
        store = TokenStore(authPrefs, MarkingCipher)
        settings = SettingsRepository(PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder, "settings.preferences_pb") })
        return newProcess(google, client)
    }

    /** Runs [block] in real time, not the test's virtual time, giving up after 5 s. */
    private suspend fun inRealTime(block: suspend () -> Unit) = withContext(Dispatchers.Default) { withTimeout(5_000) { block() } }

    /**
     * Another [AuthRepository] on the same stored session: what a new process of the app starts with.
     *
     * @param dev the build's development sign-in: the debug build's by default (these tests are built as debug);
     * [releaseProcess] passes a release build's.
     */
    private fun TestScope.newProcess(
        google: GoogleIdTokens = FakeGoogle(),
        client: OkHttpClient = OkHttpClient(),
        dev: DevSignIn? = null,
    ): AuthRepository {
        lateinit var repo: AuthRepository
        val api = GroupsApi(env.server.url("/").toString(), client, { repo })
        repo = AuthRepository(api, store, google, dev ?: devSignIn(api), settings, hooks, clock, backgroundScope)
        return repo
    }

    /** [newProcess] of a release build, which has no dev sign-in: the build that asks Google for the picture (OW-8). */
    private fun TestScope.releaseProcess(google: GoogleIdTokens): AuthRepository = newProcess(google, dev = ReleaseDevSignIn)

    private fun signedIn(user: String, access: String = "a1", accessLife: Long = 86_400_000, refresh: String = "r1", isNew: Boolean = true) =
        json(
            200, AuthResponse.serializer(),
            AuthResponse(UserDto(user, user.replaceFirstChar(Char::titlecase)), isNew, access, clock.millis() + accessLife, refresh, clock.millis() + 60L * 86_400_000),
        )

    private fun pair(access: String, refresh: String) =
        json(200, TokenPair.serializer(), TokenPair(access, clock.millis() + 86_400_000, refresh, clock.millis() + 60L * 86_400_000))

    @Test fun devSignInStoresTheSessionEncrypted() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))

        assertEquals(SignInResult.Success(isNew = true, name = "Alice", phone = null), auth.signInDev("alice", "Alice"))

        assertEquals(AuthState.SignedIn("alice", "Alice"), auth.state.first { it is AuthState.SignedIn })
        assertEquals("r1", store.current().refreshToken)
        assertEquals(1, hooks.signedIn)
        assertEquals("a1", auth.accessToken())
        val body = ApiJson.parseToJsonElement(env.fake.requests.single().body.readUtf8()).jsonObject
        assertEquals("alice", body["devUser"]!!.jsonPrimitive.content)
        assertEquals(auth.installationId(), body["installationId"]!!.jsonPrimitive.content)
        // Nothing of the session is written in the clear.
        val raw = File(folder, "auth.preferences_pb").readText(Charsets.ISO_8859_1)
        assertTrue(!raw.contains("alice") && !raw.contains("Alice"))
    }

    @Test fun theProfileWithAUpiIdIsOneRequestAndIsKept() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        auth.signInDev("alice", "Alice")
        env.fake.on("PATCH", "/v1/me", json(200, UserDto.serializer(), UserDto("alice", "Alice M", "+919876543210", "alice@okaxis")))

        assertEquals(null, auth.saveProfile("Alice M", "+919876543210", upiId = SetTo("alice@okaxis")))

        val body = ApiJson.parseToJsonElement(env.fake.requestsTo("PATCH", "/v1/me").single().body.readUtf8()).jsonObject
        assertEquals(setOf("name", "phone", "upiId"), body.keys)
        assertEquals("alice@okaxis", body["upiId"]!!.jsonPrimitive.content)
        assertEquals("alice@okaxis", auth.profile()!!.upiId)
        // Without a UPI ID argument the field is left as it is on the server.
        auth.saveProfile("Alice M", null)
        val second = ApiJson.parseToJsonElement(env.fake.requestsTo("PATCH", "/v1/me").last().body.readUtf8()).jsonObject
        assertEquals(setOf("name", "phone"), second.keys)
    }

    @Test fun anAccessTokenNearItsEndIsRefreshedOnceForEveryone() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice", accessLife = 30_000))
        env.fake.on("POST", "/v1/auth/refresh", pair("a2", "r2"))
        auth.signInDev("alice", "Alice")

        val tokens = (1..5).map { async { auth.accessToken() } }.awaitAll()

        assertEquals(List(5) { "a2" }, tokens)
        assertEquals(1, env.fake.requestsTo("POST", "/v1/auth/refresh").size)
        assertEquals("r2", store.current().refreshToken)
    }

    @Test fun aLostRefreshAnswerKeepsTheTokenForTheNextTry() = runTest {
        // OkHttp would otherwise repeat the request by itself, which the server also accepts (10 minute window).
        val auth = auth(client = OkHttpClient.Builder().retryOnConnectionFailure(false).build())
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice", accessLife = 0))
        env.fake.on(
            "POST", "/v1/auth/refresh",
            MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST),
            pair("a2", "r2"),
        )
        auth.signInDev("alice", "Alice")

        assertNull(auth.accessToken())
        assertEquals("r1", store.current().refreshToken)
        assertTrue(store.current().signedIn)
        assertEquals("a2", auth.accessToken())

        val sent = env.fake.requestsTo("POST", "/v1/auth/refresh").map {
            ApiJson.parseToJsonElement(it.body.readUtf8()).jsonObject["refreshToken"]!!.jsonPrimitive.content
        }
        // The server takes the previous token again within 10 minutes and answers with a new pair.
        assertEquals(listOf("r1", "r1"), sent)
        assertEquals("r2", store.current().refreshToken)
    }

    @Test fun aNewProcessReusesTheStoredAccessTokenWithoutARefresh() = runTest {
        auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice", access = "a1", accessLife = 86_400_000))
        env.fake.on("GET", "/v1/me", json(200, UserDto.serializer(), UserDto("alice", "Alice")))
        env.fake.on("POST", "/v1/auth/refresh", pair("a2", "r2"))
        newProcess().signInDev("alice", "Alice")

        // The app is opened again in a new process (a push, the periodic sync): the stored token still has a day.
        val later = newProcess()
        val api = GroupsApi(env.server.url("/").toString(), OkHttpClient(), { later })
        assertTrue(api.me() is ApiResult.Ok)

        assertEquals("Bearer a1", env.fake.requestsTo("GET", "/v1/me").single().getHeader("Authorization"))
        assertTrue(env.fake.requestsTo("POST", "/v1/auth/refresh").isEmpty())
        // Near its end it is refreshed as before, and the new one is stored.
        clock.now = clock.now.plusMillis(86_400_000 - 30_000)
        assertEquals("a2", newProcess().accessToken())
        assertEquals("a2", store.current().accessToken)
        assertEquals(1, env.fake.requestsTo("POST", "/v1/auth/refresh").size)
    }

    @Test fun aRefreshThatFailsForNowIsNotASignOut() = runTest {
        val auth = auth(client = OkHttpClient.Builder().retryOnConnectionFailure(false).build())
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice", accessLife = 0))
        env.fake.on(
            "POST", "/v1/auth/refresh",
            error(503, "internal"),
            MockResponse().setResponseCode(429).setBody("<html>Cloudflare</html>"),
            MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST),
        )
        auth.signInDev("alice", "Alice")
        val api = GroupsApi(env.server.url("/").toString(), OkHttpClient(), { auth })

        val serverError = (api.me() as ApiResult.Error).error
        assertEquals(503, serverError.status)
        assertTrue(serverError.isTransient && !serverError.needsSignIn)
        val notOurs = (api.me() as ApiResult.Error).error
        assertTrue(notOurs.isTransient && !notOurs.needsSignIn)
        assertTrue((api.me() as ApiResult.Error).error.isOffline)

        assertTrue(env.fake.requestsTo("GET", "/v1/me").isEmpty())
        assertTrue(auth.isSignedIn())
        assertEquals("r1", store.current().refreshToken)
        assertEquals(0, hooks.signedOut)
    }

    @Test fun theAuthenticatorTurnsARefreshThatFailsForNowIntoAnOfflineError() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("GET", "/v1/me", error(401, "token_expired"))
        env.fake.on("POST", "/v1/auth/refresh", error(502, "internal"))
        auth.signInDev("alice", "Alice")
        val api = GroupsApi(env.server.url("/").toString(), OkHttpClient(), { auth })

        val error = (api.me() as ApiResult.Error).error

        assertTrue(error.isOffline)
        assertTrue(auth.isSignedIn())
        assertEquals(0, hooks.signedOut)
    }

    @Test fun aRefusedRefreshTokenNeedsSignInButKeepsGroupsAndTheOutbox() = runTest {
        val google = FakeGoogle()
        val auth = auth(google)
        env.seedGroup()
        env.groups.addGroupExpense(
            G1,
            GroupExpenseDraft("Dinner", Category.FOOD, 30_000, LocalDate.of(2026, 11, 12), M_RAHUL, SplitMethod.EQUAL, mapOf(M_ME to null, M_RAHUL to null)),
        )
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice", accessLife = 0))
        env.fake.on("POST", "/v1/auth/refresh", error(401, "refresh_invalid"))
        auth.signInDev("alice", "Alice")

        assertNull(auth.accessToken())

        assertEquals(AuthState.SignedOut, auth.state.first { it is AuthState.SignedOut })
        assertNull(store.current().refreshToken)
        assertEquals("alice", store.current().lastUserId)
        assertEquals(1, env.outbox.entries().size)
        assertNotNull(env.db.groupDao().getGroup(G1))
        assertEquals(0, hooks.cleared)
        assertEquals(1, hooks.signedOut)
        // Not a sign-out the person chose: Google's state stays, and its sheet may still sign them in without a tap.
        assertEquals(0, google.cleared)
        assertFalse(store.current().signedOutByUser)
        // Signing in again as the same person goes on with the same data.
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice", refresh = "r3", isNew = false))
        auth.signInDev("alice", "Alice")
        assertEquals(0, hooks.switched)
    }

    @Test fun theAuthenticatorRefreshesOnceAfterA401AndRepeatsTheRequest() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("GET", "/v1/me", error(401, "token_expired"), json(200, UserDto.serializer(), UserDto("alice", "Alice")))
        env.fake.on("POST", "/v1/auth/refresh", pair("a2", "r2"))
        auth.signInDev("alice", "Alice")
        val api = GroupsApi(env.server.url("/").toString(), OkHttpClient(), { auth })

        val me = api.me()

        assertTrue(me is ApiResult.Ok)
        val calls = env.fake.requests.drop(1).map { "${it.method} ${it.requestUrl!!.encodedPath} ${it.getHeader("Authorization")}" }
        assertEquals(listOf("GET /v1/me Bearer a1", "POST /v1/auth/refresh null", "GET /v1/me Bearer a2"), calls)
    }

    @Test fun aDifferentAccountDropsTheOldAccountsGroupDataFirst() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("POST", "/v1/auth/signout", MockResponse().setResponseCode(204))
        auth.signInDev("alice", "Alice")
        assertEquals(SignOutResult.DONE, auth.signOut())
        assertEquals(1, hooks.cleared)
        env.fake.on("POST", "/v1/auth/dev", signedIn("bob"))
        auth.signInDev("bob", "Bob")
        assertEquals(1, hooks.switched)
        assertEquals("bob", store.current().lastUserId)
    }

    @Test fun signOutWithUnsentChangesAsksFirst() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("POST", "/v1/auth/signout", MockResponse().setResponseCode(204))
        auth.signInDev("alice", "Alice")
        hooks.flushed = false

        assertEquals(SignOutResult.UNSENT_CHANGES, auth.signOut())
        assertTrue(auth.isSignedIn())
        assertEquals(SignOutResult.DONE, auth.signOut(force = true))
        assertTrue(!auth.isSignedIn())
        assertEquals(1, env.fake.requestsTo("POST", "/v1/auth/signout").size)
    }

    @Test fun googleSignInSendsTheIdTokenWithTheServersNonce() = runTest {
        val google = FakeGoogle()
        val auth = auth(google)
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-123","expiresAt":0}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("google-user"))
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        val result = auth.signInWithGoogle(activity, auto = false)

        assertTrue(result is SignInResult.Success)
        assertEquals("n-123", google.nonce)
        val body = ApiJson.parseToJsonElement(env.fake.requestsTo("POST", "/v1/auth/google").single().body.readUtf8()).jsonObject
        assertEquals("google-id-token", body["idToken"]!!.jsonPrimitive.content)
        assertEquals("n-123", body["nonce"]!!.jsonPrimitive.content)
    }

    /** Google sign-in as the app has it, over [credentials]. */
    private fun TestScope.googleOver(credentials: FakeCredentials) = GoogleSignIn(WEB_CLIENT_ID, credentials, backgroundScope)

    /** The nonce the server gave for each request of [credentials], in order. */
    private fun nonces(credentials: FakeCredentials) =
        credentials.requests.map { (it.credentialOptions.single() as GetSignInWithGoogleOption).nonce }

    /** The ID token of each sign-in the server was asked for, in order. */
    private fun idTokensSent() = env.fake.requestsTo("POST", "/v1/auth/google")
        .map { ApiJson.parseToJsonElement(it.body.readUtf8()).jsonObject["idToken"]!!.jsonPrimitive.content }

    /**
     * A notification or Quick add tapped while Google's page shows closes that page, and then Google never answers: both
     * Continue with Google buttons waited for it until the app was restarted. Once the app is in front again without an
     * answer it is as if the person closed the page, and the next tap opens it again. Google's call is not cancelled:
     * Credential Manager says so on a page of its own, over what the person types by then.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun aGooglePageClosedFromOutsideIsCancelledOnceTheAppIsInFrontAgain() = runTest {
        val second = googleCredential("""{"sub":"1","name":"Alice"}""")
        val credentials = FakeCredentials(CompletableDeferred<Any>(), second)
        val auth = auth(googleOver(credentials))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""), json(200, """{"nonce":"n-2"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("google-user"))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()

        val first = async { auth.signInWithGoogle(screen.get(), auto = false) }
        credentials.asked.receive()
        screen.pause()
        // The page may stay open as long as the person likes.
        advanceTimeBy(10 * 60_000)
        runCurrent()
        assertTrue("still open", first.isActive)

        screen.resume()
        assertEquals(SignInResult.Cancelled, withContext(Dispatchers.Default) { withTimeoutOrNull(5_000) { first.await() } })
        assertEquals(0, hooks.signedIn)
        assertEquals("Google's call is left alone", 0, credentials.cancelled)

        val next = withContext(Dispatchers.Default) { withTimeoutOrNull(5_000) { auth.signInWithGoogle(screen.get(), auto = false) } }
        assertTrue("the next tap signs in: $next", next is SignInResult.Success)
        assertEquals(listOf("n-1", "n-2"), nonces(credentials))
    }

    /** The next tap does not wait until the old page counts as closed: it opens a new one at once, with its own nonce. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun theNextTapAfterAGooglePageClosedFromOutsideOpensItAtOnce() = runTest {
        val oldPage = CompletableDeferred<Any>()
        val newPage = CompletableDeferred<Any>()
        val credentials = FakeCredentials(oldPage, newPage)
        val auth = auth(googleOver(credentials))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""), json(200, """{"nonce":"n-2"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("google-user"))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()
        val first = async { auth.signInWithGoogle(screen.get(), auto = false) }
        credentials.asked.receive()
        screen.pause().resume()

        // On this screen or another one with the button.
        val second = async { auth.signInWithGoogle(screen.get(), auto = false) }
        runCurrent()
        assertFalse("the old page is not waited for", first.isActive)
        assertEquals(SignInResult.Cancelled, first.await())
        credentials.asked.receive()
        assertEquals(listOf("n-1", "n-2"), nonces(credentials))
        assertEquals("Google's call is left alone", 0, credentials.cancelled)

        oldPage.complete(googleCredential("""{"sub":"old","name":"Bob"}"""))
        runCurrent()
        assertEquals("a late answer is dropped", emptyList<String>(), idTokensSent())
        val chosen = googleCredential("""{"sub":"new","name":"Alice"}""")
        newPage.complete(chosen)
        assertTrue(second.await() is SignInResult.Success)
        assertEquals(listOf(chosen.idToken), idTokensSent())
    }

    /** The page closed from outside answers after all, while the page of the next tap is open. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun aLateAnswerOfAnOldGooglePageSignsNobodyIn() = runTest {
        val oldPage = CompletableDeferred<Any>()
        val newPage = CompletableDeferred<Any>()
        val credentials = FakeCredentials(oldPage, newPage)
        val auth = auth(googleOver(credentials))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""), json(200, """{"nonce":"n-2"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("google-user"))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()
        val first = async { auth.signInWithGoogle(screen.get(), auto = false) }
        credentials.asked.receive()
        screen.pause().resume()
        assertEquals(SignInResult.Cancelled, first.await())

        val second = async { auth.signInWithGoogle(screen.get(), auto = false) }
        credentials.asked.receive()
        screen.pause()
        oldPage.complete(googleCredential("""{"sub":"old","name":"Bob"}"""))
        advanceTimeBy(60_000)
        runCurrent()
        assertTrue("the new page is still open", second.isActive)
        assertEquals(emptyList<String>(), idTokensSent())

        val chosen = googleCredential("""{"sub":"new","name":"Alice"}""")
        newPage.complete(chosen)
        assertTrue(second.await() is SignInResult.Success)
        assertEquals(listOf(chosen.idToken), idTokensSent())
        assertEquals(1, hooks.signedIn)
    }

    /** The app comes to the front just before Google's answer does, and the page may close and open again on its way. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun anAnswerRightAfterGooglesPageClosedStillSignsIn() = runTest {
        val page = CompletableDeferred<Any>()
        val credentials = FakeCredentials(page)
        val auth = auth(googleOver(credentials))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("google-user"))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()

        val answer = async { auth.signInWithGoogle(screen.get(), auto = true) }
        credentials.asked.receive()
        screen.pause().resume()
        advanceTimeBy(1_000)
        // A second page of Google's: the one before it closed a moment ago.
        screen.pause()
        advanceTimeBy(10 * 60_000)
        runCurrent()
        assertTrue("the second page is open", answer.isActive)
        screen.resume()
        advanceTimeBy(1_000)
        runCurrent()
        assertTrue("waiting for the answer", answer.isActive)
        page.complete(googleCredential("""{"sub":"1","name":"Alice"}"""))

        assertTrue(answer.await() is SignInResult.Success)
    }

    /** A slow phone or network: Google's page is gone for some seconds before its answer is here. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun aSlowAnswerFromGoogleStillSignsIn() = runTest {
        val page = CompletableDeferred<Any>()
        val credentials = FakeCredentials(page)
        val auth = auth(googleOver(credentials))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("google-user"))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()

        val answer = async { auth.signInWithGoogle(screen.get(), auto = false) }
        credentials.asked.receive()
        screen.pause().resume()
        advanceTimeBy(9_000)
        runCurrent()
        assertTrue("waiting for the answer", answer.isActive)
        page.complete(googleCredential("""{"sub":"1","name":"Alice"}"""))

        assertTrue(answer.await() is SignInResult.Success)
    }

    /**
     * A second MainActivity over Google's page, which is still open: a pay link was tapped, or the app that a link had
     * opened was started again from the launcher. Back leads to the page, and an account picked there signs in, however
     * long that took.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun aSecondActivityOverAnOpenGooglePageDoesNotEndIt() = runTest {
        val page = CompletableDeferred<Any>()
        val credentials = FakeCredentials(page)
        val auth = auth(googleOver(credentials))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("google-user"))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()

        val answer = async { auth.signInWithGoogle(screen.get(), auto = false) }
        credentials.asked.receive()
        screen.pause().stop()
        val second = Robolectric.buildActivity(Activity::class.java).setup()
        advanceTimeBy(60_000)
        runCurrent()
        assertTrue("Google's page is still open", answer.isActive)
        second.pause().stop().destroy()
        page.complete(googleCredential("""{"sub":"1","name":"Alice"}"""))

        assertTrue(answer.await() is SignInResult.Success)
    }

    /** That second activity has the button too, and its tap opens a page of its own: it does not wait for the first. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun continueWithGoogleInASecondActivityDoesNotWaitForTheFirstOnesPage() = runTest {
        val credentials = FakeCredentials(CompletableDeferred<Any>(), googleCredential("""{"sub":"1","name":"Alice"}"""))
        val auth = auth(googleOver(credentials))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""), json(200, """{"nonce":"n-2"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("google-user"))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()
        val first = async { auth.signInWithGoogle(screen.get(), auto = false) }
        credentials.asked.receive()
        screen.pause().stop()
        val second = Robolectric.buildActivity(Activity::class.java).setup()

        val tap = async { auth.signInWithGoogle(second.get(), auto = false) }
        runCurrent()
        assertEquals(SignInResult.Cancelled, first.takeIf { !it.isActive }?.await())
        assertTrue(tap.await() is SignInResult.Success)
        assertEquals(listOf("n-1", "n-2"), nonces(credentials))
    }

    /** The phone was turned while Google's page showed, and turned back: the app in front again is a new activity. */
    @Test fun aPageClosedFromOutsideAfterThePhoneWasTurnedIsCancelledToo() = runTest {
        val credentials = FakeCredentials(CompletableDeferred<Any>())
        val auth = auth(googleOver(credentials))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()

        val first = async { auth.signInWithGoogle(screen.get(), auto = false) }
        credentials.asked.receive()
        screen.pause().stop().destroy()
        Robolectric.buildActivity(Activity::class.java).setup().pause().stop().destroy()
        Robolectric.buildActivity(Activity::class.java).setup()

        assertEquals(SignInResult.Cancelled, withContext(Dispatchers.Default) { withTimeoutOrNull(5_000) { first.await() } })
        assertEquals(0, credentials.cancelled)
    }

    @Test fun aRefusedGoogleSignInChangesNothing() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", error(401, "google_token_invalid"))
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        assertEquals(SignInResult.Failed, auth.signInWithGoogle(activity, auto = false))
        // The sheet that opens by itself fails silently.
        assertEquals(SignInResult.Cancelled, auth.signInWithGoogle(activity, auto = true))
        assertEquals(AuthState.SignedOut, auth.state.first { it != AuthState.Loading })
        assertEquals(0, hooks.signedIn)
    }

    @Test fun withoutAGoogleClientIdSignInSaysSo() = runTest {
        val auth = auth(FakeGoogle(configured = false))
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        assertEquals(SignInResult.NotConfigured, auth.signInWithGoogle(activity, auto = false))
        assertTrue(env.fake.requests.isEmpty())
    }

    @Test fun signOutClearsGooglesStateAndTheNextAutomaticSheetWaitsForATap() = runTest {
        val google = FakeGoogle()
        val auth = auth(google)
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("alice", isNew = false))
        env.fake.on("POST", "/v1/auth/signout", MockResponse().setResponseCode(204))
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        // A new install: the automatic sheet may pick the one account used before.
        assertTrue(auth.signInWithGoogle(activity, auto = true) is SignInResult.Success)
        assertEquals(SignOutResult.DONE, auth.signOut())
        assertEquals(1, google.cleared)
        assertTrue(store.current().signedOutByUser)

        // After a sign-out it waits for a tap, also in a new process; the button never picks by itself.
        assertTrue(newProcess(google).signInWithGoogle(activity, auto = true) is SignInResult.Success)
        assertFalse(store.current().signedOutByUser)
        assertTrue(auth.signInWithGoogle(activity, auto = true) is SignInResult.Success)
        assertTrue(auth.signInWithGoogle(activity, auto = false) is SignInResult.Success)
        assertEquals(listOf(true, false, true, false), google.autoSelects)
    }

    @Test fun signOutWithUnsentChangesKeepsGooglesState() = runTest {
        val google = FakeGoogle()
        val auth = auth(google)
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        auth.signInDev("alice", "Alice")
        hooks.flushed = false

        assertEquals(SignOutResult.UNSENT_CHANGES, auth.signOut())

        assertEquals(0, google.cleared)
        assertFalse(store.current().signedOutByUser)
    }

    @Test fun signOutForgetsThePushTokenTheServerHad() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("POST", "/v1/auth/signout", MockResponse().setResponseCode(204))
        auth.signInDev("alice", "Alice")
        store.saveSentPushToken(SentPushToken("alice", "fcm-1", sentAt = 0))

        auth.signOut()

        assertNull(store.sentPushToken())
    }

    @Test fun deleteAccountClearsGooglesStateBeforeTheAppData() = runTest {
        val google = FakeGoogle(calls = hooks.calls)
        val auth = auth(google)
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("DELETE", "/v1/me", MockResponse().setResponseCode(204))
        auth.signInDev("alice", "Alice")

        assertNull(auth.deleteAccount())

        // Clearing the app data ends the process, so Google's state must be cleared first.
        assertEquals(listOf("clearState", "clearAppData"), hooks.calls)
    }

    @Test fun aRefusedAccountDeletionKeepsGooglesState() = runTest {
        val google = FakeGoogle(calls = hooks.calls)
        val auth = auth(google)
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("DELETE", "/v1/me", error(409, "has_balances"))
        auth.signInDev("alice", "Alice")

        assertNotNull(auth.deleteAccount())

        assertTrue(hooks.calls.isEmpty())
        assertTrue(auth.isSignedIn())
    }

    @Test fun theProfileIsReadAgainFromTheServer() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        auth.signInDev("alice", "Alice")
        // Alice changed her profile on her other phone.
        val changed = UserDto("alice", "Alice Mehta", "+919876543210", "alice@okaxis")
        env.fake.on("GET", "/v1/me", json(200, UserDto.serializer(), changed))

        assertEquals(changed, auth.refreshProfile())

        assertEquals(changed, auth.profile())
        assertEquals(AuthState.SignedIn("alice", "Alice Mehta"), auth.state.first { it == AuthState.SignedIn("alice", "Alice Mehta") })
        // A rename reaches the name used on Home, as a save on this phone does.
        assertEquals("Alice Mehta", settings.settings.first().userName)
        assertEquals(1, env.fake.requestsTo("GET", "/v1/me").size)
    }

    @Test fun theSameNameOnTheServerLeavesTheHomeNameAsItIs() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        auth.signInDev("alice", "Alice")
        // The name used on Home was changed on this phone only.
        settings.setUserName("Ali")
        env.fake.on("GET", "/v1/me", json(200, UserDto.serializer(), UserDto("alice", "Alice", null, "alice@ybl")))

        assertEquals("alice@ybl", auth.refreshProfile()!!.upiId)

        assertEquals("Ali", settings.settings.first().userName)
    }

    @Test fun theAppsStartReadsTheProfileAtMostOnceInTenMinutes() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("GET", "/v1/me", json(200, UserDto.serializer(), UserDto("alice", "Alice")))
        fun reads() = env.fake.requestsTo("GET", "/v1/me").size
        auth.signInDev("alice", "Alice")

        // The sign-in gave the profile just now.
        clock.now = clock.now.plusSeconds(9 * 60)
        assertNull(auth.refreshProfile(onlyIfDue = true))
        assertEquals(0, reads())

        clock.now = clock.now.plusSeconds(60)
        assertNotNull(auth.refreshProfile(onlyIfDue = true))
        assertEquals(1, reads())
        assertNull(auth.refreshProfile(onlyIfDue = true))
        // Also in a new process: the time is stored.
        clock.now = clock.now.plusSeconds(5 * 60)
        assertNull(newProcess().refreshProfile(onlyIfDue = true))
        assertEquals(1, reads())

        // A read that got no answer counts too.
        clock.now = clock.now.plusSeconds(5 * 60)
        env.fake.on("GET", "/v1/me", error(503, "internal"))
        assertNull(auth.refreshProfile(onlyIfDue = true))
        assertEquals(2, reads())
        clock.now = clock.now.plusSeconds(60)
        assertNull(auth.refreshProfile(onlyIfDue = true))
        assertEquals(2, reads())

        // Account asks every time it opens.
        env.fake.on("GET", "/v1/me", json(200, UserDto.serializer(), UserDto("alice", "Alice")))
        assertNotNull(auth.refreshProfile())
        assertEquals(3, reads())

        // A clock set back does not hold the next read off.
        clock.now = clock.now.minusSeconds(60 * 60)
        assertNotNull(auth.refreshProfile(onlyIfDue = true))
        assertEquals(4, reads())
    }

    @Test fun nothingIsReadWhileSignedOut() = runTest {
        val auth = auth()

        assertNull(auth.refreshProfile())
        assertNull(auth.refreshProfile(onlyIfDue = true))

        assertTrue(env.fake.requests.isEmpty())
    }

    @Test fun aSaveThatLandsWhileTheProfileIsReadIsKept() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        auth.signInDev("alice", "Alice")
        // The server read the profile before the save reached it, and its answer is slow.
        env.fake.on("GET", "/v1/me", json(200, UserDto.serializer(), UserDto("alice", "Alice")).setHeadersDelay(1, TimeUnit.SECONDS))
        val saved = UserDto("alice", "Alice M", null, "alice@okaxis")
        env.fake.on("PATCH", "/v1/me", json(200, UserDto.serializer(), saved))

        val read = async { auth.refreshProfile() }
        inRealTime { while (env.fake.requestsTo("GET", "/v1/me").isEmpty()) delay(10) }
        assertNull(auth.saveProfile("Alice M", null, SetTo("alice@okaxis")))

        assertNull(read.await())
        assertEquals(saved, auth.profile())
        assertEquals("Alice M", settings.settings.first().userName)
    }

    @Test fun aProfileThatComesAfterSignOutIsDropped() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        env.fake.on("POST", "/v1/auth/signout", MockResponse().setResponseCode(204))
        auth.signInDev("alice", "Alice")
        env.fake.on("GET", "/v1/me", json(200, UserDto.serializer(), UserDto("alice", "Alice M", "+919876543210", null)).setHeadersDelay(1, TimeUnit.SECONDS))

        val read = async { auth.refreshProfile() }
        inRealTime { while (env.fake.requestsTo("GET", "/v1/me").isEmpty()) delay(10) }
        assertEquals(SignOutResult.DONE, auth.signOut())

        assertNull(read.await())
        assertNull(auth.profile())
        val stored = store.current()
        assertNull(stored.name)
        assertNull(stored.phone)
    }

    @Test fun aRefreshIsNotCutOffWhenItsCallerGoes() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice", accessLife = 0))
        env.fake.on("POST", "/v1/auth/refresh", pair("a2", "r2").setHeadersDelay(500, TimeUnit.MILLISECONDS))
        auth.signInDev("alice", "Alice")

        // A screen asks for something, then closes while the refresh is on its way.
        val caller = launch { auth.accessToken() }
        inRealTime { while (env.fake.requestsTo("POST", "/v1/auth/refresh").isEmpty()) delay(10) }
        caller.cancel()

        // The server has turned r1 over: the new pair is kept, or only the old token would be left.
        inRealTime { while (store.current().refreshToken != "r2") delay(10) }
        assertEquals("a2", store.current().accessToken)
        assertEquals("a2", auth.accessToken())
        assertEquals(1, env.fake.requestsTo("POST", "/v1/auth/refresh").size)
    }

    @Test fun eachInstallHasOneId() = runTest {
        val auth = auth()
        val first = auth.installationId()
        assertEquals(first, auth.installationId())
        assertNotEquals("", first)
    }

    // ---- v0.3.3, 07 Profile picture: the address is kept on this phone only. ----

    @Test fun aGoogleSignInKeepsThePictureOnThePhoneOnly() = runTest {
        val picture = "https://lh3.googleusercontent.com/a/photo-1=s96-c"
        val auth = auth(FakeGoogle(result = GoogleResult.Token("google-id-token", picture)))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("alice"))
        val activity = Robolectric.buildActivity(Activity::class.java).get()

        assertTrue(auth.signInWithGoogle(activity, auto = false) is SignInResult.Success)

        assertEquals(picture, auth.pictureUrl.first { it != null })
        assertEquals(picture, store.current().pictureUrl)
        // The server gets the ID token, the nonce and the install id: never the picture.
        val body = env.fake.requestsTo("POST", "/v1/auth/google").single().body.readUtf8()
        assertEquals(setOf("idToken", "nonce", "installationId"), ApiJson.parseToJsonElement(body).jsonObject.keys)
        assertFalse(body.contains("googleusercontent"))
        // Stored encrypted, like the rest of the session.
        assertFalse(File(folder, "auth.preferences_pb").readText(Charsets.ISO_8859_1).contains("googleusercontent"))
    }

    @Test fun signOutForgetsThePictureAtOnce() = runTest {
        val auth = auth(FakeGoogle(result = GoogleResult.Token("google-id-token", "https://lh3.googleusercontent.com/a/p")))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("alice"))
        env.fake.on("POST", "/v1/auth/signout", MockResponse().setResponseCode(204))
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        auth.signInWithGoogle(activity, auto = false)
        auth.pictureUrl.first { it != null }

        assertEquals(SignOutResult.DONE, auth.signOut())

        assertNull(auth.pictureUrl.first())
        assertNull(store.current().pictureUrl)
    }

    @Test fun anAccountWithNoPictureReplacesThePictureOfTheOneBefore() = runTest {
        val google = FakeGoogle(result = GoogleResult.Token("google-id-token", "https://lh3.googleusercontent.com/a/alice"))
        val auth = auth(google)
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("alice"), signedIn("bob"))
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        auth.signInWithGoogle(activity, auto = false)
        assertEquals("https://lh3.googleusercontent.com/a/alice", store.current().pictureUrl)

        // Bob signs in on the same phone (without signing Alice out first) with an account that has no picture.
        newProcess(FakeGoogle(result = GoogleResult.Token("google-id-token"))).signInWithGoogle(activity, auto = false)

        assertEquals("bob", store.current().userId)
        assertNull(store.current().pictureUrl)
        assertNull(auth.pictureUrl.first())
    }

    @Test fun aRefusedRefreshTokenHidesThePicture() = runTest {
        val auth = auth(FakeGoogle(result = GoogleResult.Token("google-id-token", "https://lh3.googleusercontent.com/a/p")))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("alice", accessLife = 0))
        env.fake.on("POST", "/v1/auth/refresh", error(401, "refresh_invalid"))
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        auth.signInWithGoogle(activity, auto = false)
        auth.pictureUrl.first { it != null }

        assertNull(auth.accessToken())

        assertNull(auth.pictureUrl.first { it == null })
    }

    @Test fun devSignInHasNoPictureUnlessItAsksForTheMadeUpOne() = runTest {
        val auth = auth()
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"), signedIn("alice", isNew = false))

        auth.signInDev("alice", "Alice")
        assertNull(auth.pictureUrl.first())

        auth.signInDev("alice", "Alice", withPicture = true)
        assertEquals(DEV_PICTURE_URL, auth.pictureUrl.first { it != null })
        // The made-up address is never sent either.
        assertFalse(env.fake.requests.any { it.body.readUtf8().contains("invalid") })
    }

    // ---- 1.0.0, OW-8: someone signed in before pictures were kept gets theirs without signing in again. ----

    /** Signs Alice in with Google, with [picture] or none, and returns the activity used. */
    private suspend fun TestScope.aliceSignedIn(picture: String? = null): Activity {
        val auth = auth(FakeGoogle(result = GoogleResult.Token("google-id-token", picture)))
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("alice"))
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        assertTrue(auth.signInWithGoogle(activity, auto = false) is SignInResult.Success)
        return activity
    }

    /** Makes the stored session what a sign-in before 1.0.0 left: nothing says Google was asked for the picture. */
    private suspend fun asSignedInBefore() {
        authPrefs.edit { prefs -> prefs.remove(stringPreferencesKey("picture_ask")) }
        assertFalse(store.current().pictureAsked)
    }

    @Test fun someoneSignedInBeforePicturesWereKeptGetsTheirsWithoutSigningInAgain() = runTest {
        val picture = "https://lh3.googleusercontent.com/a/photo-1=s96-c"
        val activity = aliceSignedIn()
        asSignedInBefore()
        val before = env.fake.requests.size
        val google = FakeGoogle().apply { this.picture = GooglePicture.Found(picture) }
        val auth = releaseProcess(google)

        auth.askForPicture(activity)

        assertEquals(picture, auth.pictureUrl.first { it != null })
        assertEquals(picture, store.current().pictureUrl)
        assertEquals("alice", store.current().userId)
        // Nothing is asked of the server or sent to it, and the address is stored encrypted.
        assertEquals(before, env.fake.requests.size)
        assertFalse(File(folder, "auth.preferences_pb").readText(Charsets.ISO_8859_1).contains("googleusercontent"))
        // Once: not again in this start of the app, and not at the next.
        auth.askForPicture(activity)
        assertEquals(1, google.pictureAsks)
        val next = FakeGoogle()
        releaseProcess(next).askForPicture(activity)
        assertEquals(0, next.pictureAsks)
    }

    @Test fun aSignInWithThisVersionIsItselfTheAsk() = runTest {
        val activity = aliceSignedIn()
        assertTrue(store.current().pictureAsked)
        val google = FakeGoogle().apply { picture = GooglePicture.Found("https://lh3.googleusercontent.com/a/other") }

        releaseProcess(google).askForPicture(activity)

        assertEquals(0, google.pictureAsks)
        assertNull(store.current().pictureUrl)
    }

    @Test fun aClosedSheetIsNotAskedAgain() = runTest {
        val activity = aliceSignedIn()
        asSignedInBefore()
        val google = FakeGoogle().apply { picture = GooglePicture.None }

        releaseProcess(google).askForPicture(activity)

        assertEquals(1, google.pictureAsks)
        assertNull(store.current().pictureUrl)
        assertTrue(store.current().pictureAsked)
        val next = FakeGoogle().apply { picture = GooglePicture.Found("https://lh3.googleusercontent.com/a/late") }
        releaseProcess(next).askForPicture(activity)
        assertEquals(0, next.pictureAsks)
    }

    @Test fun noCredentialFromGoogleIsAFailedTryAndTheNextStartAsksAgain() = runTest {
        val picture = "https://lh3.googleusercontent.com/a/photo-3=s96-c"
        val activity = aliceSignedIn()
        asSignedInBefore()

        // "No credential" is what no account looks like, and also a passing failure of Play services (an internal error,
        // a timeout): through the real GoogleSignIn it must not end the asking.
        val first = FakeCredentials(NoCredentialException())
        releaseProcess(googleOver(first)).askForPicture(activity)
        assertEquals(1, first.requests.size)
        assertFalse(store.current().pictureAsked)
        assertEquals(1, store.current().pictureTries)
        assertNull(store.current().pictureUrl)

        val second = FakeCredentials(googleCredential("""{"sub":"1","name":"Alice","picture":"$picture"}"""))
        releaseProcess(googleOver(second)).askForPicture(activity)

        assertEquals(1, second.requests.size)
        assertEquals(picture, store.current().pictureUrl)
        assertTrue(store.current().pictureAsked)
    }

    @Test fun aFailedAskIsTriedAtTheNextStartButOnlyThreeTimes() = runTest {
        val activity = aliceSignedIn()
        asSignedInBefore()

        for (tries in 1..3) {
            val google = FakeGoogle().apply { picture = GooglePicture.Failed }
            val auth = releaseProcess(google)
            auth.askForPicture(activity)
            auth.askForPicture(activity)
            assertEquals("once in start $tries", 1, google.pictureAsks)
            assertEquals(tries, store.current().pictureTries)
            assertFalse(store.current().pictureAsked)
        }

        val fourth = FakeGoogle().apply { picture = GooglePicture.Found("https://lh3.googleusercontent.com/a/late") }
        releaseProcess(fourth).askForPicture(activity)
        assertEquals(0, fourth.pictureAsks)
        assertNull(store.current().pictureUrl)
    }

    @Test fun aSecondTryThatWorksKeepsThePicture() = runTest {
        val picture = "https://lh3.googleusercontent.com/a/photo-2=s96-c"
        val activity = aliceSignedIn()
        asSignedInBefore()
        releaseProcess(FakeGoogle().apply { this.picture = GooglePicture.Failed }).askForPicture(activity)

        releaseProcess(FakeGoogle().apply { this.picture = GooglePicture.Found(picture) }).askForPicture(activity)

        assertEquals(picture, store.current().pictureUrl)
        assertTrue(store.current().pictureAsked)
        assertEquals(0, store.current().pictureTries)
    }

    @Test fun thePictureIsNotAskedWhileSignedOutWithOneKeptOrWithoutAWebClientId() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        auth()
        val signedOut = FakeGoogle().apply { picture = GooglePicture.Found("https://lh3.googleusercontent.com/a/p") }
        releaseProcess(signedOut).askForPicture(activity)
        assertEquals(0, signedOut.pictureAsks)

        // Signed in with a picture kept (0.3.3 to 0.4.0): there is nothing to ask for.
        env.fake.on("POST", "/v1/auth/nonce", json(200, """{"nonce":"n-1"}"""))
        env.fake.on("POST", "/v1/auth/google", signedIn("alice"))
        val kept = "https://lh3.googleusercontent.com/a/kept"
        newProcess(FakeGoogle(result = GoogleResult.Token("google-id-token", kept))).signInWithGoogle(activity, auto = false)
        asSignedInBefore()
        val withPicture = FakeGoogle().apply { picture = GooglePicture.Found("https://lh3.googleusercontent.com/a/other") }
        releaseProcess(withPicture).askForPicture(activity)
        assertEquals(0, withPicture.pictureAsks)
        assertEquals(kept, store.current().pictureUrl)

        // A build with no web client id (app.googleWebClientId empty, which no build we give out is): never.
        authPrefs.edit { prefs -> prefs.remove(stringPreferencesKey("picture_url")) }
        val noGoogle = FakeGoogle(configured = false)
        releaseProcess(noGoogle).askForPicture(activity)
        assertEquals(0, noGoogle.pictureAsks)

        // The server ended the session (the refresh token was refused): the user id stays and the tokens go, so
        // nobody is signed in and Google is not asked.
        store.forgetTokens()
        assertEquals("alice", store.current().userId)
        val ended = FakeGoogle().apply { picture = GooglePicture.Found("https://lh3.googleusercontent.com/a/p") }
        releaseProcess(ended).askForPicture(activity)
        assertEquals(0, ended.pictureAsks)
    }

    @Test fun aDebugBuildNeverAsksGoogleForThePicture() = runTest {
        val activity = Robolectric.buildActivity(Activity::class.java).get()
        val auth = auth()
        // A Dev sign-in session an older debug build left: no Google account is behind it.
        env.fake.on("POST", "/v1/auth/dev", signedIn("alice"))
        auth.signInDev("alice", "Alice")
        asSignedInBefore()
        val google = FakeGoogle().apply { picture = GooglePicture.Found("https://lh3.googleusercontent.com/a/real") }

        // The debug build's own dev sign-in, which is available: debug builds carry the web client id too.
        newProcess(google).askForPicture(activity)

        assertEquals(0, google.pictureAsks)
        assertNull(store.current().pictureUrl)
        assertFalse(store.current().pictureAsked)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun anAskGoogleNeverAnswersEndsAfterTwoMinutesAndGivesSignInBack() = runTest {
        val activity = aliceSignedIn()
        asSignedInBefore()
        env.fake.on("POST", "/v1/auth/signout", MockResponse().setResponseCode(204))
        val page = CompletableDeferred<Any>()
        val credentials = FakeCredentials(page, googleCredential("""{"sub":"1","name":"Alice"}"""))
        val auth = releaseProcess(googleOver(credentials))

        // Google's sheet was started where it cannot show (the app had just been left), so no answer ever comes.
        val ask = launch { auth.askForPicture(activity) }
        credentials.asked.receive()
        // Google's account chooser may be open this long while the person reads it: it is not cut off.
        advanceTimeBy(119_000)
        runCurrent()
        assertTrue("still waiting just under two minutes", ask.isActive)

        advanceTimeBy(2_000)
        val ended = withContext(Dispatchers.Default) { withTimeoutOrNull(5_000) { ask.join() } }
        assertNotNull("the ask ends when Google never answers", ended)
        assertEquals("Google's call is left alone", 0, credentials.cancelled)
        // One failed try: asked again at another start of the app.
        assertEquals(1, store.current().pictureTries)
        assertFalse(store.current().pictureAsked)
        // An account picked on the chooser after that is dropped.
        page.complete(googleCredential("""{"sub":"1","name":"Alice","picture":"https://lh3.googleusercontent.com/a/late"}"""))
        runCurrent()
        assertNull(store.current().pictureUrl)
        // The sign-in lock is given back: signing out and Continue with Google work in the same start of the app.
        assertEquals(SignOutResult.DONE, auth.signOut(force = true))
        val again = withContext(Dispatchers.Default) { withTimeoutOrNull(5_000) { auth.signInWithGoogle(activity, auto = false) } }
        assertTrue("Continue with Google after the ask: $again", again is SignInResult.Success)
    }

    /**
     * Google's sheet for the picture was closed by a notification or Quick add tapped while it showed. That is no answer of
     * the person's, so it is a failed try; Continue with Google does not have to wait for the two minutes to pass.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun aPictureSheetClosedFromOutsideIsAFailedTryAndGivesSignInBackSoon() = runTest {
        aliceSignedIn()
        asSignedInBefore()
        val page = CompletableDeferred<Any>()
        val credentials = FakeCredentials(page, googleCredential("""{"sub":"1","name":"Alice"}"""))
        val auth = releaseProcess(googleOver(credentials))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()

        val ask = launch { auth.askForPicture(screen.get()) }
        credentials.asked.receive()
        screen.pause()
        advanceTimeBy(30_000)
        screen.resume()
        advanceTimeBy(15_000)
        runCurrent()

        assertFalse("the ask is over", ask.isActive)
        assertEquals(1, store.current().pictureTries)
        assertFalse(store.current().pictureAsked)
        assertEquals("Google's call is left alone", 0, credentials.cancelled)
        page.complete(googleCredential("""{"sub":"1","name":"Alice","picture":"https://lh3.googleusercontent.com/a/late"}"""))
        runCurrent()
        assertNull("a late answer is dropped", store.current().pictureUrl)
        val again = withContext(Dispatchers.Default) { withTimeoutOrNull(5_000) { auth.signInWithGoogle(screen.get(), auto = false) } }
        assertTrue("Continue with Google after the ask: $again", again is SignInResult.Success)
    }

    /** Someone who signs out right after that sheet closed can sign in again at once. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test fun continueWithGoogleDoesNotWaitForAPictureSheetClosedFromOutside() = runTest {
        aliceSignedIn()
        asSignedInBefore()
        val credentials = FakeCredentials(CompletableDeferred<Any>(), googleCredential("""{"sub":"1","name":"Alice"}"""))
        val auth = releaseProcess(googleOver(credentials))
        val screen = Robolectric.buildActivity(Activity::class.java).setup()
        val ask = async { auth.askForPicture(screen.get()) }
        credentials.asked.receive()
        screen.pause().resume()
        val back = currentTime

        val tap = async { auth.signInWithGoogle(screen.get(), auto = false) }
        // The failed try is written to the disk, in real time; the test's clock stands still.
        inRealTime { while (ask.isActive) delay(10) }
        assertEquals(back, currentTime)

        assertTrue(tap.await() is SignInResult.Success)
        assertEquals("Google's call is left alone", 0, credentials.cancelled)
    }

    @Test fun thePictureIsNotAskedOverAScreenThatIsNoLongerShowing() = runTest {
        val picture = "https://lh3.googleusercontent.com/a/photo-4=s96-c"
        aliceSignedIn()
        asSignedInBefore()
        val screen = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val google = FakeGoogle().apply { this.picture = GooglePicture.Found(picture) }
        val auth = releaseProcess(google)

        // The app was left while the ask waited its turn: Google's sheet would come up over another app, or never.
        screen.pause()
        auth.askForPicture(screen.get())
        assertEquals(0, google.pictureAsks)
        // A screen that is closing, or gone.
        auth.askForPicture(Robolectric.buildActivity(Activity::class.java).setup().get().apply { finish() })
        auth.askForPicture(Robolectric.buildActivity(Activity::class.java).setup().destroy().get())
        assertEquals(0, google.pictureAsks)
        assertEquals(0, store.current().pictureTries)
        assertFalse(store.current().pictureAsked)

        // None of them was a try: back on screen in the same start of the app, Google is asked.
        screen.resume()
        auth.askForPicture(screen.get())
        assertEquals(1, google.pictureAsks)
        assertEquals(picture, store.current().pictureUrl)
    }

    @Test fun anAnswerForSomeoneNoLongerSignedInIsDropped() = runTest {
        aliceSignedIn()
        asSignedInBefore()

        // Another account's answer.
        store.savePictureAsk("bob", done = true, pictureUrl = "https://lh3.googleusercontent.com/a/bob")
        assertNull(store.current().pictureUrl)
        assertFalse(store.current().pictureAsked)

        // An answer that comes after the server ended the session: the user id is still Alice's, the tokens are gone.
        store.forgetTokens()
        store.savePictureAsk("alice", done = true, pictureUrl = "https://lh3.googleusercontent.com/a/alice")
        assertEquals("alice", store.current().userId)
        assertNull(store.current().pictureUrl)
        assertFalse(store.current().pictureAsked)

        // An answer that comes after the sign-out.
        store.clearSession()
        store.savePictureAsk("alice", done = true, pictureUrl = "https://lh3.googleusercontent.com/a/alice")
        assertNull(store.current().pictureUrl)
        assertFalse(store.current().pictureAsked)
    }

    private companion object {
        const val WEB_CLIENT_ID = "1234-web.apps.googleusercontent.com"
    }
}
