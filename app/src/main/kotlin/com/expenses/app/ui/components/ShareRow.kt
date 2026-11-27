package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.components.core.IconBubble
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Space

/** The share bar under the row (the Share Row's Bar: 8 high, so four rows and the top of a fifth fit a screen). */
private val ShareBarHeight = 8.dp

/** The avatar of the Leading=Avatar variant: 44, so names line up with the icon rows. */
private val ShareAvatarSize = 44.dp

/** What sits at the start of a [ShareRow]: the Figma property `Leading`. */
sealed interface ShareRowLeading {
    /**
     * Leading=Icon: a 3D icon in the 44dp bubble (a category, Just you, Family, an account).
     *
     * @param icon the icon.
     */
    data class Icon(val icon: AppIcon) : ShareRowLeading

    /**
     * Leading=Avatar: a 44dp initial (a person, a group, a friend).
     *
     * @param initial the letter.
     * @param color the colour behind it.
     * @param photo the person's own picture, or null for the initial.
     */
    data class Avatar(val initial: String, val color: AvatarColor, val photo: ImageBitmap? = null) : ShareRowLeading
}

/**
 * The v0.3.3 Share Row (Statistics): an Expense Row's layout with a share bar under it, on `color/bg/surface`, radius
 * 16, padding 12, 8 between the row and the bar. The title and its second line on the left; the amount (Amount/M) and
 * its percent (Caption, `color/text/secondary`) on the right; under them an 8dp bar filled `color/brand/primary` on
 * `color/bg/surface-raised` to [amountMinor] of [totalMinor]. The percent is written, so the share never shows by the
 * bar alone. Screen readers read the row as one item; a row with [onClick] is a button.
 *
 * @param title the name ("Rent and bills", "Arjun (you)", "HDFC Bank").
 * @param subtitle the second line ("2 expenses", "Paid ₹3,200", "Savings ••4521").
 * @param amount the amount, formatted.
 * @param percent the share, formatted ("44%").
 * @param amountMinor the amount in paise, for the bar.
 * @param totalMinor the whole the bar is a part of, in paise.
 * @param leading the icon or avatar at the start.
 * @param modifier outer modifier. The row fills the width it is given.
 * @param onClick called when the row is tapped, or null for a row that opens nothing.
 */
@Composable
fun ShareRow(
    title: String,
    subtitle: String,
    amount: String,
    percent: String,
    amountMinor: Long,
    totalMinor: Long,
    leading: ShareRowLeading,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .flatRowSurface(AppTheme.colors.bgSurface)
            .rowClick(onClick)
            .padding(Space.s12),
        verticalArrangement = Arrangement.spacedBy(Space.s8),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Space.s12),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (leading) {
                is ShareRowLeading.Icon -> IconBubble(icon = leading.icon)
                is ShareRowLeading.Avatar -> Avatar(
                    initial = leading.initial,
                    color = leading.color,
                    size = ShareAvatarSize,
                    photo = leading.photo,
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                AppText(text = title, style = AppTheme.type.title, color = AppTheme.colors.textPrimary)
                AppText(text = subtitle, style = AppTheme.type.caption, color = AppTheme.colors.textSecondary)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.s2), horizontalAlignment = Alignment.End) {
                AppText(text = amount, style = AppTheme.type.amountM, color = AppTheme.colors.textPrimary, maxLines = 1)
                AppText(
                    text = percent,
                    style = AppTheme.type.caption,
                    color = AppTheme.colors.textSecondary,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                )
            }
        }
        ProgressBar(done = amountMinor, total = totalMinor, height = ShareBarHeight)
    }
}
