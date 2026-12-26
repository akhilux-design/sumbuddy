package com.expenses.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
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
 * **Larger text** (1.0.0). Above the normal text size, and only when a word would otherwise be broken in the middle
 * ("3 expense" / "s"), the amount goes where an [ExpenseRow] puts it ([AmountPlace]): beside the title with the second
 * line and the percent under both, or under the second line when a word of the title does not fit beside it. The bar stays
 * under all of it. A row where no word breaks does not change.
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
        if (LocalDensity.current.fontScale <= NormalFontScale) {
            AmountAtTheEnd(title, subtitle, amount, percent, leading)
        } else {
            BoxWithConstraints {
                when (val place = amountPlace(title, subtitle, amount, meta = percent)) {
                    AmountPlace.AtTheEnd -> AmountAtTheEnd(title, subtitle, amount, percent, leading)
                    else -> AmountWithTheTitle(
                        title = title,
                        subtitle = subtitle,
                        amount = amount,
                        beside = place == AmountPlace.BesideTheTitle,
                        leading = { Leading(leading) },
                        note = { Percent(percent) },
                    )
                }
            }
        }
        ProgressBar(done = amountMinor, total = totalMinor, height = ShareBarHeight)
    }
}

/** What is over the bar, as the design draws it: the amount at the end with its percent under it, in the middle of the height. */
@Composable
private fun AmountAtTheEnd(title: String, subtitle: String, amount: String, percent: String, leading: ShareRowLeading) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.s12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Leading(leading)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
            AppText(text = title, style = AppTheme.type.title, color = AppTheme.colors.textPrimary)
            AppText(text = subtitle, style = AppTheme.type.caption, color = AppTheme.colors.textSecondary)
        }
        Column(verticalArrangement = Arrangement.spacedBy(Space.s2), horizontalAlignment = Alignment.End) {
            RowAmount(amount)
            Percent(percent, TextAlign.End)
        }
    }
}

/** The icon or the avatar, both as wide as an Expense Row's icon. */
@Composable
private fun Leading(leading: ShareRowLeading) {
    when (leading) {
        is ShareRowLeading.Icon -> IconBubble(icon = leading.icon)
        is ShareRowLeading.Avatar -> Avatar(
            initial = leading.initial,
            color = leading.color,
            size = ShareAvatarSize,
            photo = leading.photo,
        )
    }
}

/** The share in numbers. */
@Composable
private fun Percent(percent: String, textAlign: TextAlign = TextAlign.Unspecified) {
    AppText(
        text = percent,
        style = AppTheme.type.caption,
        color = AppTheme.colors.textSecondary,
        textAlign = textAlign,
        maxLines = 1,
    )
}
