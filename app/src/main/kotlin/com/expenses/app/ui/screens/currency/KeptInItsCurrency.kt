package com.expenses.app.ui.screens.currency

import com.expenses.app.data.model.OpenCurrency
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine

/**
 * How a screen shares a state read in the open currency (1.0.0 part G; W14, CL-14): as
 * `SharingStarted.WhileSubscribed([stopTimeoutMillis])`, read while the screen shows and for that long after, then kept
 * as it was, but kept only while the currency it was read in stays open. Once another one is, the state goes back to its
 * first value (loading), so the screen starts as when it is opened new.
 *
 * A screen's ViewModel can live on while another currency is opened: a tab, and any screen put away with its tab when a
 * notification, a link or the Add expense tile opened one over Home (`openLink`). Before, the tab brought it back with
 * all it kept of the old currency, and that was drawn, and could be tapped, until the new one was read. While no other
 * currency was opened, a screen still shows what it kept at once; once one was, what it kept is gone, so it starts new also
 * when the currency it was left in is open again by then.
 *
 * A state that closes the screen is never kept ([closes]), in no currency: on return it would close the screen before the
 * first read, though there may be something to show by then.
 *
 * Home and Activity do the same in their routes (`HomeInOpenCurrency`), which draw no state of another currency at all.
 * That does not fit a screen the currency can change under: You would go blank under its Currency sheet, and a Review
 * payments card on its way out would be cut off. Here a state being watched is never taken away.
 *
 * @param open the open currency.
 * @param stopTimeoutMillis how long the reads go on after the screen left.
 * @param closes whether the state kept now closes the screen (nothing waits, the person is gone).
 * @param readIn the code of the currency the state kept now was read in, or null when it is of none (loading, or
 * something that is in rupees whatever is open).
 */
internal fun keptInItsCurrency(
    open: Flow<OpenCurrency>,
    stopTimeoutMillis: Long,
    closes: () -> Boolean = { false },
    readIn: () -> String?,
): SharingStarted =
    SharingStarted { watching ->
        combine(SharingStarted.WhileSubscribed(stopTimeoutMillis).command(watching), open) { command, now ->
            if (command == SharingCommand.STOP && (closes() || (readIn() ?: now.code) != now.code)) {
                SharingCommand.STOP_AND_RESET_REPLAY_CACHE
            } else {
                command
            }
        }
    }
