package com.expenses.app.preview

import androidx.compose.runtime.Composable
import com.expenses.app.preview.components.appButtonPreviews
import com.expenses.app.preview.components.appChipPreviews
import com.expenses.app.preview.components.appInputPreviews
import com.expenses.app.preview.components.appSwitchPreviews
import com.expenses.app.preview.components.avatarPreviews
import com.expenses.app.preview.components.balanceCardPreviews
import com.expenses.app.preview.components.balanceRowPreviews
import com.expenses.app.preview.components.bannerPreviews
import com.expenses.app.preview.components.bottomNavPreviews
import com.expenses.app.preview.components.expenseRowPreviews
import com.expenses.app.preview.components.incomeLinePreviews
import com.expenses.app.preview.components.infoRowPreviews
import com.expenses.app.preview.components.optionCardPreviews
import com.expenses.app.preview.components.overlayPreviews
import com.expenses.app.preview.components.patternsPreviews
import com.expenses.app.preview.components.segmentedTogglePreviews
import com.expenses.app.preview.components.settingRowPreviews
import com.expenses.app.preview.components.statTilePreviews
import com.expenses.app.preview.components.tagPreviews
import com.expenses.app.preview.components.topBarPreviews
import com.expenses.app.preview.screens.activityScreenPreviews
import com.expenses.app.preview.screens.addIncomePreviews
import com.expenses.app.preview.screens.addTabPreviews
import com.expenses.app.preview.screens.cardBillScreenPreviews
import com.expenses.app.preview.screens.categoryScreenPreviews
import com.expenses.app.preview.screens.currencyPreviews
import com.expenses.app.preview.screens.currencyTabsPreviews
import com.expenses.app.preview.screens.currencyPaymentPreviews
import com.expenses.app.preview.screens.currencyScreenPreviews
import com.expenses.app.preview.screens.familyScreenPreviews
import com.expenses.app.preview.screens.groupPageScreenPreviews
import com.expenses.app.preview.screens.groupsScreenPreviews
import com.expenses.app.preview.screens.homeScreenPreviews
import com.expenses.app.preview.screens.incomeMonthActivityPreviews
import com.expenses.app.preview.screens.incomeScreenPreviews
import com.expenses.app.preview.screens.joinScreenPreviews
import com.expenses.app.preview.screens.lendScreenPreviews
import com.expenses.app.preview.screens.lentAndBorrowedHomePreviews
import com.expenses.app.preview.screens.onboardingScreenPreviews
import com.expenses.app.preview.screens.payNotifScreenPreviews
import com.expenses.app.preview.screens.payNotifWiringPreviews
import com.expenses.app.preview.screens.payBackWiringPreviews
import com.expenses.app.preview.screens.paymentScreenPreviews
import com.expenses.app.preview.screens.photoScreenPreviews
import com.expenses.app.preview.screens.profilePictureScreenPreviews
import com.expenses.app.preview.screens.quickAddScreenPreviews
import com.expenses.app.preview.screens.restrictedScreenPreviews
import com.expenses.app.preview.screens.reviewScreenPreviews
import com.expenses.app.preview.screens.settleScreenPreviews
import com.expenses.app.preview.screens.signInScreenPreviews
import com.expenses.app.preview.screens.smsCutNoteScreenPreviews
import com.expenses.app.preview.screens.sourceWordsPreviews
import com.expenses.app.preview.screens.splitScreenPreviews
import com.expenses.app.preview.screens.splitwiseScreenPreviews
import com.expenses.app.preview.screens.statsScreenPreviews
import com.expenses.app.preview.screens.updateScreenPreviews
import com.expenses.app.preview.screens.youScreenPreviews

/**
 * One thing that can be shown alone in [PreviewActivity].
 *
 * @param name lower-case id used on the command line, for example "button" or "screen-home".
 * @param fullScreen true for whole screens, which draw under the system bars themselves. Components are shown
 * inside padding on the canvas colour.
 * @param content what the preview draws.
 */
class PreviewEntry(val name: String, val fullScreen: Boolean = false, val content: @Composable () -> Unit)

/** Every preview in the debug build. Each feature file exposes a list; add it to [entries]. */
object PreviewRegistry {
    val entries: List<PreviewEntry> by lazy {
        listOf(
            // Components
            appButtonPreviews,
            appChipPreviews,
            appInputPreviews,
            appSwitchPreviews,
            avatarPreviews,
            balanceCardPreviews,
            balanceRowPreviews,
            bannerPreviews,
            bottomNavPreviews,
            expenseRowPreviews,
            infoRowPreviews,
            optionCardPreviews,
            overlayPreviews,
            patternsPreviews,
            segmentedTogglePreviews,
            settingRowPreviews,
            statTilePreviews,
            tagPreviews,
            topBarPreviews,
            // Screens
            activityScreenPreviews,
            cardBillScreenPreviews,
            categoryScreenPreviews,
            // 1.0.0 part G step 1 (S5): the money look with a fake open currency.
            currencyPreviews,
            currencyTabsPreviews,
            familyScreenPreviews,
            groupPageScreenPreviews,
            groupsScreenPreviews,
            homeScreenPreviews,
            joinScreenPreviews,
            lendScreenPreviews,
            onboardingScreenPreviews,
            paymentScreenPreviews,
            profilePictureScreenPreviews,
            quickAddScreenPreviews,
            restrictedScreenPreviews,
            reviewScreenPreviews,
            settleScreenPreviews,
            signInScreenPreviews,
            smsCutNoteScreenPreviews,
            splitScreenPreviews,
            splitwiseScreenPreviews,
            statsScreenPreviews,
            updateScreenPreviews,
            youScreenPreviews,
            // 1.0.0 part A (S6): Payment notifications' intro and settings.
            payNotifScreenPreviews,
            // 1.0.0 part A (S8): part A on You, Home, Review payments, Expense detail, Add to expenses, What we've read.
            payNotifWiringPreviews,
            // 1.0.0 part G1 prepared (W4 lane 2): the Currency sheet and Add a currency.
            currencyScreenPreviews,
            // 1.0.0 W4 review: Money received, All square, All sorted and Lent or paid back for money read from a notification.
            sourceWordsPreviews,
            // 1.0.0 part E2 wired in (S12): paying back on Home, Review, Add to expenses, Expense detail, Activity, Month view.
            payBackWiringPreviews,
            // 1.0.0 part F prepared (W5 lane 2): the photo sheets and the photo viewer.
            photoScreenPreviews,
            // 1.0.0 part E3 (S13b): Home's LENT AND BORROWED and GROUPS, You's "Lent and borrowed", the H frames.
            lentAndBorrowedHomePreviews,
            // 1.0.0 part G6 (S18): the payment screens with currencies, G 212 to G 228.
            currencyPaymentPreviews,
            // 1.0.0 part I (S21): money in's page, the income page, the Count as income sheet, I 283 to I 296; the Income line.
            incomeScreenPreviews,
            incomeLinePreviews,
            // 1.0.0 part I (S22): Add income, I 266 to I 274.
            addIncomePreviews,
            // 1.0.0 part J (S26): the Add tab, J 300 to J 302.
            addTabPreviews,
            // 1.0.0 part I (S24): Your month and Activity with income, I 275 to I 282, E 127, G 210, G 226.
            incomeMonthActivityPreviews,
        ).flatten().sortedBy { it.name }
    }

    /** Returns the entry called [name], or null when there is none, so the list of previews is shown instead. */
    fun find(name: String?): PreviewEntry? = entries.firstOrNull { it.name == name }
}
