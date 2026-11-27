package com.expenses.app.data.settings

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import androidx.core.content.edit

/**
 * A copy of the person's [ThemeChoice] that can be read before the settings load, so the first frame and Android's own
 * launch screen come up in the chosen theme (v0.3.3, Theme switch). The settings ([SettingsRepository.setTheme]) stay
 * the home of the choice: `MainActivity` writes here every value it reads from them, which also mends this copy if it
 * ever falls behind.
 *
 * - A SharedPreferences file "theme" with one key, read synchronously when the activity starts (the settings are a
 *   DataStore, which cannot be read without waiting).
 * - On Android 12 and later also the app's own night mode (`UiModeManager.setApplicationNightMode`). Android keeps it
 *   for the app and uses it for the launch screen it draws before the app's first frame, and for the app's
 *   configuration. Light and Dark set it to no and yes; following the phone sets it back to automatic. `MainActivity`
 *   handles the uiMode change itself (`android:configChanges` in the manifest), so this never restarts it.
 *
 * @param context any context; only its application context is kept.
 */
class ThemeMirror(context: Context) {
    private val appContext: Context = context.applicationContext
    private val prefs = appContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The last choice written here, or [ThemeChoice.SYSTEM] when there is none (a new install, or 0.3.2 and before). */
    fun read(): ThemeChoice =
        prefs.getString(KEY, null)?.let { name -> ThemeChoice.entries.firstOrNull { it.name == name } }
            ?: ThemeChoice.SYSTEM

    /**
     * Keeps [choice] for the next start and, on Android 12 and later, makes it the app's night mode. Writing the same
     * choice again changes nothing.
     */
    fun write(choice: ThemeChoice) {
        if (read() != choice) prefs.edit { putString(KEY, choice.name) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(UiModeManager::class.java)?.setApplicationNightMode(choice.nightMode())
        }
    }

    private companion object {
        const val FILE = "theme"
        const val KEY = "theme"

        /** The app night mode that shows [this] choice: automatic follows the phone. */
        fun ThemeChoice.nightMode(): Int = when (this) {
            ThemeChoice.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            ThemeChoice.LIGHT -> UiModeManager.MODE_NIGHT_NO
            ThemeChoice.DARK -> UiModeManager.MODE_NIGHT_YES
        }
    }
}
