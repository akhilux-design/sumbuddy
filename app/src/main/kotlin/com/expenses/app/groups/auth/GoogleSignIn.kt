package com.expenses.app.groups.auth

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.MutableContextWrapper
import android.os.Bundle
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CredentialOption
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.expenses.app.groups.api.ApiJson
import com.expenses.app.groups.api.ApiResult
import com.expenses.app.groups.api.AuthResponse
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import java.util.Base64
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What asking Google for an ID token gave. */
sealed interface GoogleResult {
    /**
     * The person chose an account; [idToken] goes to `/v1/auth/google`. [pictureUrl] is the account's profile picture
     * (an https address, or null when the account has none): it is kept on this phone only and never stored or used by
     * the server (it is a claim in the ID token, which the server ignores) (v0.3.3, 07 Profile picture).
     */
    data class Token(val idToken: String, val pictureUrl: String? = null) : GoogleResult

    /** The person closed the sheet, or (for the automatic sheet) the phone has no account to offer. */
    data object Cancelled : GoogleResult

    /**
     * Google's page was closed from outside, by a notification or Quick add tapped while it showed
     * ([com.expenses.app.MainActivity.openLinkIntent]), and then Google never answers.
     */
    data object NoAnswer : GoogleResult

    /** Credential Manager failed. Nothing about the error is kept. */
    data object Failed : GoogleResult
}

/** What asking Google for the signed-in person's picture gave ([GoogleIdTokens.picture]). */
sealed interface GooglePicture {
    /** Google answered for an account: [url] is its profile picture (an https address), or null when it has none. */
    data class Found(val url: String?) : GooglePicture

    /**
     * The person closed Google's sheet: that is their answer, so it is not asked again. Also what a build with no web
     * client id gives, which has nobody to ask.
     */
    data object None : GooglePicture

    /**
     * No answer this time: Google's page was closed from outside ([GoogleResult.NoAnswer]), Credential Manager failed
     * (offline, for one), or it said there is no credential. That is what a phone with no account that signed in to the
     * app before gives, and also what a passing failure of Play services gives (an internal error, a timeout, "blocked
     * for now": androidx.credentials 1.6.0 reports every failed begin-sign-in but a network error as "no credential"), so
     * the two cannot be told apart. Nothing about the error is kept; it is asked again another time, a few times in all.
     * Asking a phone with no such account shows nothing.
     */
    data object Failed : GooglePicture
}

/**
 * Gets a Google ID token for the app's web client id. [GoogleSignIn] is the real one; tests pass a fake.
 *
 * A caller that stops waiting (its screen closed, its time is up) ends only its own wait: Google's page is left alone,
 * and what it answers later is dropped.
 */
interface GoogleIdTokens {
    /** False while no web client id is set (no Google project yet): sign-in fails at once. */
    val configured: Boolean

    /**
     * Shows Google's account sheet over [activity] and returns the chosen account's ID token, bound to [nonce].
     *
     * @param auto true for the sheet that may appear by itself when Sign in opens; false for the "Continue with
     * Google" button.
     * @param autoSelect for the automatic sheet only: true lets Google sign in with the one account that signed in to
     * the app before, without a tap. False after the person signed out.
     */
    suspend fun idToken(activity: Activity, nonce: String, auto: Boolean, autoSelect: Boolean): GoogleResult

    /**
     * The profile picture of the Google account that signed in to the app on this phone, for someone who is signed in
     * without one (1.0.0; owner, 23 Dec 2026, questions.md OW-8). Asks Google only for accounts
     * that signed in to the app before, never for every account on the phone: with one such account Google answers by
     * itself, with several it asks which. The ID token Google gives is read here for its picture and dropped: it goes
     * nowhere, so it has no server nonce. Google's sheet has no time limit of its own: the caller sets one.
     */
    suspend fun picture(activity: Activity): GooglePicture = GooglePicture.None

    /**
     * Ends the wait for Google's answer when the person is back in the app without one, because they ask for the page
     * again: what waited gets [GoogleResult.NoAnswer] at once. An answer that is here already stands.
     *
     * @return false, with nothing changed, when nothing is waited for or Google's page is on its way or open.
     */
    fun stopWaitingIfBack(): Boolean = false

    /**
     * The person signed out or deleted the account: tells every credential provider to forget this app's session, so
     * Google's sheet does not pick the account by itself next time. Never fails; an error is dropped and not logged.
     */
    suspend fun clearState()
}

/** The two Credential Manager calls of [GoogleSignIn]. [AndroidCredentials] is the real one; tests pass a fake. */
interface CredentialCalls {
    /** Shows the sheet for [request] over the activity [context] is, and returns the credential chosen. */
    suspend fun get(context: Context, request: GetCredentialRequest): Credential

    /** `clearCredentialState`: every provider forgets this app's session. */
    suspend fun clear()
}

/** [CredentialCalls] through Android's Credential Manager. Only the application context is kept. */
class AndroidCredentials(context: Context) : CredentialCalls {
    private val appContext: Context = context.applicationContext

    override suspend fun get(context: Context, request: GetCredentialRequest): Credential =
        CredentialManager.create(appContext).getCredential(context, request).credential

    override suspend fun clear() {
        CredentialManager.create(appContext).clearCredentialState(ClearCredentialStateRequest())
    }
}

/**
 * Google sign-in through Android's Credential Manager (docs/server.md 9.2), as Android's guide describes it. The
 * automatic sheet asks twice with [GetGoogleIdOption]: first only for accounts that signed in to the app before (one
 * of them is picked without a tap unless the person signed out), then, when there is none, for every Google account
 * on the phone. The button uses [GetSignInWithGoogleOption], which also works on phones where the automatic sheet has
 * nothing to show.
 *
 * @param webClientId the OAuth web client id (`BuildConfig.GOOGLE_WEB_CLIENT_ID`); blank turns sign-in off.
 * @param scope lives as long as the process: a call to Credential Manager stays in it when nobody waits for it any more.
 */
class GoogleSignIn(
    private val webClientId: String,
    private val credentials: CredentialCalls,
    private val scope: CoroutineScope,
) : GoogleIdTokens {
    /** The wait for the page that is open now, or that was closed with no answer so far; null when nothing is asked. */
    @Volatile private var waiting: PageWait? = null

    override val configured: Boolean get() = webClientId.isNotBlank()

    override fun stopWaitingIfBack(): Boolean = waiting?.endIfBack() == true

    override suspend fun idToken(activity: Activity, nonce: String, auto: Boolean, autoSelect: Boolean): GoogleResult {
        if (!configured) return GoogleResult.Failed
        if (!auto) return ask(activity, GetSignInWithGoogleOption.Builder(webClientId).setNonce(nonce).build()) ?: GoogleResult.Failed
        // The same nonce for both: the server's nonce is good for 5 minutes and used up only by a sign-in.
        return ask(activity, googleIdOption(nonce, authorisedOnly = true, autoSelect = autoSelect))
            ?: ask(activity, googleIdOption(nonce, authorisedOnly = false, autoSelect = false))
            ?: GoogleResult.Cancelled
    }

    override suspend fun picture(activity: Activity): GooglePicture {
        if (!configured) return GooglePicture.None
        return when (val result = ask(activity, googleIdOption(nonce = null, authorisedOnly = true, autoSelect = true))) {
            is GoogleResult.Token -> GooglePicture.Found(result.pictureUrl)
            GoogleResult.Cancelled -> GooglePicture.None
            // "No credential" (null) is not an answer: a passing failure of Play services looks the same.
            null, GoogleResult.Failed, GoogleResult.NoAnswer -> GooglePicture.Failed
        }
    }

    override suspend fun clearState() {
        try {
            withTimeoutOrNull(CLEAR_TIMEOUT_MS) { credentials.clear() }
        } catch (_: ClearCredentialException) {
            // A provider that cannot clear (no Play services, for one) must not stop the sign-out.
        }
    }

    /** @param nonce the server's nonce for a sign-in; null for a token that is not sent anywhere ([picture]). */
    private fun googleIdOption(nonce: String?, authorisedOnly: Boolean, autoSelect: Boolean): GetGoogleIdOption =
        GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(authorisedOnly)
            .setAutoSelectEnabled(autoSelect)
            .apply { if (nonce != null) setNonce(nonce) }
            .build()

    /** One request. Null when the phone has no account to offer for it, so the caller can ask more widely. */
    private suspend fun ask(activity: Activity, option: CredentialOption): GoogleResult? {
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val credential = answer(activity, request) ?: return GoogleResult.NoAnswer
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                val picture = pictureClaim(google.idToken) ?: safePictureUrl(google.profilePictureUri?.toString())
                GoogleResult.Token(google.idToken, picture)
            } else {
                GoogleResult.Failed
            }
        } catch (_: GetCredentialCancellationException) {
            GoogleResult.Cancelled
        } catch (_: NoCredentialException) {
            null
        } catch (_: GetCredentialException) {
            GoogleResult.Failed
        } catch (_: GoogleIdTokenParsingException) {
            GoogleResult.Failed
        }
    }

    /**
     * What Credential Manager answers to [request], whose page opens over [activity]; null when that page was closed from
     * outside, which is once [activity] has been in front again for [RETURN_WAIT_MS] with no answer, or sooner when the person
     * asks for the page again ([stopWaitingIfBack]).
     *
     * The call is never cancelled, whatever ends the wait for it: Credential Manager answers a cancel with a page of its
     * own that says so, over what the person is doing in the app by then. So it runs in [scope], and its answer, or its
     * error, goes nowhere when nobody waits for it any more.
     */
    private suspend fun answer(activity: Activity, request: GetCredentialRequest): Credential? {
        val page = PageContext(activity)
        val wait = PageWait(activity)
        val answer = wait.answer
        waiting = wait
        try {
            return wait.outcome(closedAfter = RETURN_WAIT_MS) {
                // Undispatched: the call starts on the caller's thread, the main one. It holds the answer, not the wait,
                // which holds the activity.
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    answer.complete(runCatching { credentials.get(page, request) })
                }
            }?.getOrThrow()
        } finally {
            if (waiting === wait) waiting = null
            page.letGo()
        }
    }

    private companion object {
        /**
         * How long the app is in front again before Google's page counts as closed with no answer. An answer mostly comes
         * just after the page is gone; on a slow phone or network it may take seconds more, and it must not be lost. Counted
         * for each request, so the second automatic sheet has all of it.
         */
        const val RETURN_WAIT_MS = 10_000L

        /** Sign-out and account deletion wait at most this long for the providers. */
        const val CLEAR_TIMEOUT_MS = 5_000L
    }
}

/**
 * The activity as Credential Manager gets it, which keeps it until it answers, and that may be never. Once nobody waits
 * for the answer, [letGo] takes the activity out, so it can be freed, and a page still on its way does not open: an
 * account picked on it would do nothing.
 */
private class PageContext(activity: Activity) : MutableContextWrapper(activity) {
    @Volatile private var over = false

    fun letGo() {
        over = true
        setBaseContext(applicationContext)
    }

    /** The application's Credential Manager: an activity's own keeps the activity, and is itself kept by the call. */
    override fun getSystemService(name: String): Any? =
        if (name == CREDENTIAL_SERVICE) applicationContext.getSystemService(name) else super.getSystemService(name)

    override fun startIntentSender(intent: IntentSender?, fillInIntent: Intent?, flagsMask: Int, flagsValues: Int, extraFlags: Int) {
        notWhenOver()
        super.startIntentSender(intent, fillInIntent, flagsMask, flagsValues, extraFlags)
    }

    override fun startIntentSender(
        intent: IntentSender?,
        fillInIntent: Intent?,
        flagsMask: Int,
        flagsValues: Int,
        extraFlags: Int,
        options: Bundle?,
    ) {
        notWhenOver()
        super.startIntentSender(intent, fillInIntent, flagsMask, flagsValues, extraFlags, options)
    }

    /** The exception Credential Manager handles for a page that does not open. */
    private fun notWhenOver() {
        if (over) throw IntentSender.SendIntentException("Nobody waits for this page any more")
    }
}

/**
 * The wait for the answer of a page that opens over [activity]. Listens to the whole app: turning the phone makes a new
 * activity of the same class, while the screens Google's libraries open in the app's process are of other classes.
 *
 * The page counts as closed only once the activity it opened over is back in front. Another one of the class may stand
 * over the page while it is still open (a pay link was tapped, or the app was started again from the launcher), and Back
 * leads to it.
 */
private class PageWait(activity: Activity) : Application.ActivityLifecycleCallbacks {
    /** What the page answered, or null when the wait ended without it: whichever is first counts. */
    val answer = CompletableDeferred<Result<Credential>?>()

    private val app = activity.application
    private val screen = activity.javaClass

    /** The activity under the page: the one that asked, or the one made in its place. Null once destroyed, until then. */
    private var under: Activity? = activity.takeUnless { it.isDestroyed }

    /** True once [under] came back to the front, until it leaves it again. */
    private val back = MutableStateFlow(false)

    /** True once any activity of the class came to the front: the person is in the app, not on the page. */
    @Volatile private var inApp = false

    /** Runs [ask], then waits for [answer]: null once [under] is back in front and stayed there for [closedAfter] ms. */
    suspend fun outcome(closedAfter: Long, ask: () -> Unit): Result<Credential>? = coroutineScope {
        app.registerActivityLifecycleCallbacks(this@PageWait)
        val count = launch {
            back.collectLatest { isBack ->
                if (isBack) {
                    delay(closedAfter)
                    answer.complete(null)
                }
            }
        }
        try {
            ask()
            answer.await()
        } finally {
            count.cancel()
            app.unregisterActivityLifecycleCallbacks(this@PageWait)
        }
    }

    /** Ends the wait if the person is back in the app with no answer. True when this ended it. */
    fun endIfBack(): Boolean = inApp && answer.complete(null)

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
        if (under == null && activity.javaClass == screen) under = activity
    }

    override fun onActivityResumed(activity: Activity) {
        if (activity.javaClass != screen) return
        if (under == null) under = activity
        inApp = true
        if (activity === under) back.value = true
    }

    override fun onActivityPaused(activity: Activity) {
        if (activity.javaClass != screen) return
        inApp = false
        if (activity === under) back.value = false
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (activity === under) under = null
    }

    override fun onActivityStarted(activity: Activity) = Unit
    override fun onActivityStopped(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
}

/**
 * The `picture` claim of a Google ID token: the address of the account's profile picture, or null when the token has
 * none or it is not an https address. The token is not checked here (the server checks it for the sign-in); the address
 * is only used to show the picture on this phone.
 */
internal fun pictureClaim(idToken: String): String? {
    val payload = idToken.split('.').getOrNull(1) ?: return null
    val claims = runCatching {
        ApiJson.parseToJsonElement(String(Base64.getUrlDecoder().decode(payload), Charsets.UTF_8)) as? JsonObject
    }.getOrNull() ?: return null
    val picture = runCatching { claims["picture"]?.jsonPrimitive?.contentOrNull }.getOrNull()
    return safePictureUrl(picture)
}

/** [url] when it is an https address of a sensible length, else null: nothing else is ever asked for. */
internal fun safePictureUrl(url: String?): String? {
    if (url == null || url.length > MAX_PICTURE_URL_CHARS) return null
    val parsed = url.toHttpUrlOrNull() ?: return null
    return if (parsed.isHttps) parsed.toString() else null
}

/** A longer picture address is not taken. Google's are about 100 characters. */
private const val MAX_PICTURE_URL_CHARS = 2_048

/**
 * Sign-in against the local development server without Google (docs/server.md 4.4 `/v1/auth/dev`). The real one
 * lives in `src/debug`; release builds get one that is never [available] and contain no code that calls the route.
 */
interface DevSignIn {
    /** True in debug builds. */
    val available: Boolean

    /**
     * Debug builds: the address of a made-up profile picture that the debug build draws itself (never fetched), so the
     * picture can be tried without Google (v0.3.3, 07). Null in release builds.
     */
    val fakePictureUrl: String?

    /** Signs in as the development user [devUser] (`^[a-z0-9]{1,20}$`), made with [name] the first time. */
    suspend fun signIn(devUser: String, name: String, installationId: String): ApiResult<AuthResponse>
}
