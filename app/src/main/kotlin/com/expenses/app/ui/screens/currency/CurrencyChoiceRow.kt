package com.expenses.app.ui.screens.currency

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.expenses.app.ui.components.core.AppText
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.theme.AppTheme
import com.expenses.app.ui.theme.Radius
import com.expenses.app.ui.theme.Space

/** A row of a currency sheet: 64 high (G 182, G 227). */
private val ChoiceRowHeight = 64.dp

/**
 * One currency to choose on a sheet with the Currency sheet's look (1.0.0 part G, S18; "Moved to which currency?",
 * design/spec/README.md G 227): its Currency Tile on the raised sheet and its name in Body/L, "US dollar"; 64 high, 16
 * between the parts. A button: a tap chooses it.
 *
 * @param code the currency's ISO 4217 code.
 * @param onClick called when it is tapped.
 */
@Composable
fun CurrencyChoiceRow(code: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ChoiceRowHeight)
            .clip(RoundedCornerShape(Radius.lg))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Space.s12, vertical = Space.s8),
        horizontalArrangement = Arrangement.spacedBy(Space.s16),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CurrencyTile(code = code, onRaised = true)
        AppText(
            text = CurrencyInfo.of(code).title,
            style = AppTheme.type.bodyL,
            color = AppTheme.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}
