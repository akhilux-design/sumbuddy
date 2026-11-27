package com.expenses.app.update

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * What the update check keeps on the phone (its own DataStore file, `app_update`). Nothing here leaves the phone.
 *
 * @param checksOn the "Check for updates" switch as the person set it, or null until they first flip it (the default
 * then follows the installer, [UpdateRules.checksOnByDefault]).
 * @param lastTryAt when the daily check last asked GitHub, whatever came back: the once-a-day rule counts from here.
 * @param lastCheckAt when a check last got an answer ("Checked today, 9:12 am"), or null before the first.
 * @param notifiedCode the newest version code the person was told about by a notification (or saw in the app), so each
 * version is announced once.
 * @param release the newer release the last check found, kept so You and App update show it offline; null when the app
 * is up to date.
 * @param readyCode the version code of the APK that was downloaded and checked and waits in the cache, or 0.
 */
data class UpdatePrefs(
    val checksOn: Boolean? = null,
    val lastTryAt: Instant? = null,
    val lastCheckAt: Instant? = null,
    val notifiedCode: Int = 0,
    val release: ReleaseInfo? = null,
    val readyCode: Int = 0,
)

/** Reads and writes [UpdatePrefs]. Writes are main-safe. */
class UpdateStore(private val store: DataStore<Preferences>) {
    /** The current values; emits again on every change. */
    val prefs: Flow<UpdatePrefs> = store.data.map { prefs ->
        UpdatePrefs(
            checksOn = prefs[CHECKS_ON],
            lastTryAt = prefs[LAST_TRY_AT]?.let(Instant::ofEpochMilli),
            lastCheckAt = prefs[LAST_CHECK_AT]?.let(Instant::ofEpochMilli),
            notifiedCode = prefs[NOTIFIED_CODE] ?: 0,
            release = prefs[RELEASE]?.let(LatestJson::parse),
            readyCode = prefs[READY_CODE] ?: 0,
        )
    }.distinctUntilChanged()

    /** The current values, once. */
    suspend fun read(): UpdatePrefs = prefs.first()

    /** Keeps the person's choice for "Check for updates". */
    suspend fun setChecksOn(on: Boolean) {
        store.edit { it[CHECKS_ON] = on }
    }

    /** Notes that a check asked GitHub at [at] (the once-a-day rule). */
    suspend fun setTried(at: Instant) {
        store.edit { it[LAST_TRY_AT] = at.toEpochMilli() }
    }

    /**
     * The daily check's claim on a try at [at]: when it is due ([UpdateRules.isCheckDue] from the last try) the try is
     * noted and true comes back, otherwise nothing changes and false comes back. One edit does both, and edits run one
     * after another, so of two checks started together (the periodic job and the start job) only one may ask.
     */
    suspend fun claimTry(at: Instant): Boolean {
        var claimed = false
        store.edit {
            claimed = UpdateRules.isCheckDue(it[LAST_TRY_AT]?.let(Instant::ofEpochMilli), at)
            if (claimed) it[LAST_TRY_AT] = at.toEpochMilli()
        }
        return claimed
    }

    /** Notes that a check got an answer at [at] and keeps the newer [release] it found, or none. */
    suspend fun setChecked(at: Instant, release: ReleaseInfo?) {
        store.edit {
            it[LAST_CHECK_AT] = at.toEpochMilli()
            if (release == null) it.remove(RELEASE) else it[RELEASE] = LatestJson.encode(release)
        }
    }

    /** Forgets the release found (the check was switched off, or the update is installed). */
    suspend fun clearRelease() {
        store.edit {
            it.remove(RELEASE)
            it.remove(READY_CODE)
        }
    }

    /** Remembers that version [code] was announced. */
    suspend fun setNotified(code: Int) {
        store.edit { it[NOTIFIED_CODE] = maxOf(code, it[NOTIFIED_CODE] ?: 0) }
    }

    /** Remembers that the APK of version [code] is downloaded and checked; 0 when there is none. */
    suspend fun setReady(code: Int) {
        store.edit { if (code <= 0) it.remove(READY_CODE) else it[READY_CODE] = code }
    }

    /** Keeps [release] as the release found, with its APK downloaded and checked as version [code]. */
    suspend fun setReady(release: ReleaseInfo, code: Int) {
        store.edit {
            it[RELEASE] = LatestJson.encode(release)
            it[READY_CODE] = code
        }
    }

    private companion object {
        val CHECKS_ON = booleanPreferencesKey("checks_on")
        val LAST_TRY_AT = longPreferencesKey("last_try_at")
        val LAST_CHECK_AT = longPreferencesKey("last_check_at")
        val NOTIFIED_CODE = intPreferencesKey("notified_code")
        val RELEASE = stringPreferencesKey("release")
        val READY_CODE = intPreferencesKey("ready_code")
    }
}
