package com.expenses.app.ui.screens.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expenses.app.update.DownloadState
import com.expenses.app.update.UpdateActions
import com.expenses.app.update.UpdateOverview
import java.time.Clock
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What waits for "Install unknown apps" to be allowed. */
enum class AfterAllow {
    /** "Download and install" (or "Try again"). */
    DOWNLOAD,

    /** "Install". */
    INSTALL,
}

/**
 * Holds App update (v0.3.3 60 to 68). The update itself lives in `AppUpdates` (the download carries on when the screen
 * closes); this adds the one-time Android step: "Download and install" and "Install" first need "Install unknown apps"
 * for the app, and while it is not allowed the screen explains it (63). Back from Android's settings with it allowed,
 * the step that waited carries on by itself ([onResumed]).
 *
 * A download that ends while the screen is open goes straight on to Android's install dialog (the person asked to
 * "Download and install"); so does opening the screen from "ready to install" ([installOnOpen]).
 *
 * @param overview the update's state (`AppUpdates.overview`).
 * @param actions what the screen can ask for (`AppUpdates`).
 * @param clock gives "now" and the time zone for "Checked today, 9:12 am".
 * @param installOnOpen true when opened from "ready to install".
 */
class UpdateViewModel(
    overview: Flow<UpdateOverview>,
    private val actions: UpdateActions,
    private val clock: Clock,
    installOnOpen: Boolean = false,
) : ViewModel() {
    private val allow = MutableStateFlow<AfterAllow?>(null)
    private var latest: UpdateOverview? = null

    /** What the screen shows; null until the update's state is first read. */
    val state: StateFlow<UpdateUiState?> = combine(overview, allow) { shown, waiting ->
        updateUiState(shown, allowStep = waiting != null, now = LocalDateTime.now(clock), zone = clock.zone)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    init {
        viewModelScope.launch {
            var wasDownloading = false
            var installAsked = installOnOpen
            overview.collect { now ->
                latest = now
                val downloading = now.download is DownloadState.Running
                // The download the person started here just ended with a checked file, or "ready to install" was tapped.
                if ((wasDownloading && !downloading && now.ready) || (installAsked && now.ready)) {
                    installAsked = false
                    install()
                } else if (installAsked && now.release == null) {
                    installAsked = false
                }
                wasDownloading = downloading
            }
        }
    }

    /** Handles a tap; Back, "Not now" and "Open settings" are the caller's. */
    fun onEvent(event: UpdateEvent) {
        when (event) {
            is UpdateEvent.SetChecks -> actions.setChecksOn(event.on)
            is UpdateEvent.Footer -> when (event.footer) {
                UpdateFooter.DOWNLOAD -> download()
                UpdateFooter.TRY_AGAIN -> if (latest?.ready == true) install() else download()
                UpdateFooter.INSTALL -> install()
                UpdateFooter.CANCEL -> actions.cancelDownload()
                UpdateFooter.CHECK_NOW -> actions.checkNow()
                UpdateFooter.CHECKING -> Unit
            }
            UpdateEvent.CloseAllowStep -> allow.value = null
            UpdateEvent.Back, UpdateEvent.OpenSettings -> Unit
        }
    }

    /** The screen is shown again (after Android's settings, say): a step waiting for the permission carries on. */
    fun onResumed() {
        val waiting = allow.value ?: return
        if (!actions.canInstallPackages()) return
        allow.value = null
        when (waiting) {
            AfterAllow.DOWNLOAD -> actions.download()
            AfterAllow.INSTALL -> actions.install()
        }
    }

    private fun download() {
        if (actions.canInstallPackages()) actions.download() else allow.value = AfterAllow.DOWNLOAD
    }

    private fun install() {
        if (actions.canInstallPackages()) actions.install() else allow.value = AfterAllow.INSTALL
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
