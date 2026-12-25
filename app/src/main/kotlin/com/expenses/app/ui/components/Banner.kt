package com.expenses.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import com.expenses.app.ui.components.core.IconBubbleSize
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** The fill of a [Banner]. */
enum class BannerTone {
    /** `color/accent/yellow-soft`: something to notice (Home offline, 02-everyday/03; someone joined, 40). */
    Notice,

    /** `color/bg/surface`: a quiet result (Join undone, 02-everyday/41). */
    Plain,
}

/**
 * A banner at the top of a screen's body, as the design draws its "Offline banner", "Joined banner" and "Undone
 * banner" frames (02-everyday/03, 40, 41): radius 16, 12 padding, an Info Row with a 3D icon, and, when given, an
 * action after it 12dp away (40's Secondary Medium "Undo"). Screen readers read the title and the subtitle as one
 * item and announce it when it appears; the action stays a separate button. Where a word or an amount of the texts would
 * break beside the action (a large text size, a narrow phone), the action goes under them, 12dp below and where they start
 * (W14 review, BW14-32; not drawn in the design).
 *
 * @param title the first line, for example "You're offline".
 * @param subtitle the explanation, for example "Your own expenses still work. Splits sync when you are back online.".
 * @param icon the 3D icon of the Info Row.
 * @param modifier layout changes from the caller.
 * @param tone the fill.
 * @param action the button at the end, or null for none.
 * @param spoken what screen readers say for the title and the subtitle together, when it differs from what is written
 * (1.0.0 part I: "+₹12,000" is said "plus ₹12,000"); null reads them as written.
 */
@Composable
fun Banner(
    title: String,
    subtitle: String,
    icon: AppIcon,
    modifier: Modifier = Modifier,
    tone: BannerTone = BannerTone.Notice,
    spoken: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    // One node that holds the title and the explanation, so the announcement has something to read.
    val words = if (spoken == null) {
        Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
    } else {
        Modifier.clearAndSetSemantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = spoken
        }
    }
    Layout(
        contents = listOf(
            { Box(modifier = words) { InfoRow(title = title, subtitle = subtitle, icon = icon) } },
            { action?.invoke() },
        ),
        modifier = modifier
            .fillMaxWidth()
            .background(tone.fill(), RoundedCornerShape(Radius.lg))
            .padding(Space.s12),
    ) { (rows, actions), constraints ->
        val gap = Space.s12.roundToPx()
        val width = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val row = rows.single()
        val button = actions.firstOrNull()?.measure(loose)
        val beside = if (button == null) width else (width - gap - button.width).coerceAtLeast(0)
        val under = button != null && row.minIntrinsicWidth(Constraints.Infinity) > beside
        val rowPart = row.measure(loose.copy(minWidth = if (under) width else beside, maxWidth = if (under) width else beside))
        val actionTop = rowPart.height + gap
        val height = constraints.constrainHeight(
            if (under && button != null) actionTop + button.height else maxOf(rowPart.height, button?.height ?: 0),
        )
        layout(width, height) {
            rowPart.placeRelative(0, if (under) 0 else Alignment.CenterVertically.align(rowPart.height, height))
            when {
                button == null -> Unit
                // Where the texts start, unless the action is too wide to stand there.
                under -> button.placeRelative(minOf(IconBubbleSize.roundToPx() + gap, (width - button.width).coerceAtLeast(0)), actionTop)
                else -> button.placeRelative(width - button.width, Alignment.CenterVertically.align(button.height, height))
            }
        }
    }
}

@Composable
private fun BannerTone.fill(): Color = when (this) {
    BannerTone.Notice -> AppTheme.colors.accentYellowSoft
    BannerTone.Plain -> AppTheme.colors.bgSurface
}
