package com.expenses.app.ui.screens.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.expenses.app.ExpensesApplication
import com.expenses.app.di.appViewModel
import com.expenses.app.ui.nav.AppUpdate
import com.expenses.app.ui.nav.leave

/**
 * Registers App update (v0.3.3 group 09). Opened from You (the banner and the App version row) and from the update
 * notifications ([AppUpdate.install] from "ready to install").
 */
fun NavGraphBuilder.updateDestinations(navController: NavController) {
    composable<AppUpdate> { entry ->
        val install = entry.toRoute<AppUpdate>().install
        val viewModel = appViewModel { app -> UpdateViewModel(app.appUpdates.overview, app.appUpdates, app.clock, install) }
        val updates = (LocalContext.current.applicationContext as ExpensesApplication).container.appUpdates
        val state by viewModel.state.collectAsStateWithLifecycle()
        val context = LocalContext.current

        // While the screen is shown no update notification shows, and a step waiting for "Install unknown apps" carries
        // on when the person comes back from Android's settings.
        LifecycleResumeEffect(updates) {
            updates.screenOpen(true)
            viewModel.onResumed()
            onPauseOrDispose { updates.screenOpen(false) }
        }
        // Android's install dialog, started from here so it opens over the app.
        val confirm by updates.confirmations.collectAsStateWithLifecycle(minActiveState = Lifecycle.State.RESUMED)
        LaunchedEffect(confirm) {
            val dialog = confirm ?: return@LaunchedEffect
            updates.confirmStarted()
            try {
                context.startActivity(dialog)
            } catch (_: ActivityNotFoundException) {
                // No installer to ask: the update stays ready, Install tries again.
            } catch (_: SecurityException) {
                // As above.
            }
        }
        BackHandler(enabled = state?.allowStep == true) { viewModel.onEvent(UpdateEvent.CloseAllowStep) }

        state?.let { shown ->
            UpdateScreen(
                state = shown,
                onEvent = { event ->
                    when (event) {
                        UpdateEvent.Back -> navController.leave(entry)
                        UpdateEvent.OpenSettings -> openInstallSettings(context)
                        else -> viewModel.onEvent(event)
                    }
                },
            )
        }
    }
}

/** Android's "Install unknown apps" page for this app; its list of apps when the page for one app is not there. */
private fun openInstallSettings(context: Context) {
    val forApp = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
    try {
        context.startActivity(forApp)
    } catch (_: ActivityNotFoundException) {
        runCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)) }
    }
}
