package com.expenses.app.data.category

import androidx.annotation.StringRes
import com.expenses.app.R
import com.expenses.app.ui.icons.AppIcon

/**
 * The categories an expense can have, in the order the Choose category screen lists them
 * (design 02-everyday/06-choose-category; v0.3.3 20-choose-category). The names are stored in the database and sent
 * to the server, so never rename one. New ones go just before [OTHER], so the quick chips (the first three) stay the
 * same and Other stays last. [MEDICAL] and [CARD_BILL] came in 0.3.3.
 *
 * @param icon the icon drawn for the category; rows and tiles use its 3D art.
 * @param label the category's name.
 * @param examples the line under the name on Choose category ("Swiggy, Zomato, restaurants").
 */
enum class Category(val icon: AppIcon, @StringRes val label: Int, @StringRes val examples: Int) {
    /** Restaurants and food delivery. */
    FOOD(AppIcon.Food, R.string.category_food, R.string.category_food_examples),

    /** Groceries and quick commerce. */
    GROCERIES(AppIcon.Cart, R.string.category_groceries, R.string.category_groceries_examples),

    /** Cabs, trains, flights, fuel and metro. */
    TRAVEL(AppIcon.Car, R.string.category_travel, R.string.category_travel_examples),

    /** Rent, electricity, phone, broadband and other bills. */
    RENT_AND_BILLS(AppIcon.Home, R.string.category_rent_and_bills, R.string.category_rent_and_bills_examples),

    /** Online and offline shopping. */
    SHOPPING(AppIcon.Bag, R.string.category_shopping, R.string.category_shopping_examples),

    /** Movies, events and subscriptions. */
    FUN(AppIcon.Film, R.string.category_fun, R.string.category_fun_examples),

    /** Pharmacy, doctor, hospital and tests. Since 0.3.3. */
    MEDICAL(AppIcon.Medical, R.string.category_medical, R.string.category_medical_examples),

    /**
     * A payment of a credit card bill. Not spending: what the card bought is already counted from the card's own
     * payments, so an expense in this category is left out of the month's total, the category totals, Family and
     * splitting, and is listed as "Not counted" ([countsAsSpending]). Since 0.3.3.
     */
    CARD_BILL(AppIcon.Card, R.string.category_card_bill, R.string.category_card_bill_examples),

    /** Anything else. The category of a payment no keyword matches. */
    OTHER(AppIcon.Plus, R.string.category_other, R.string.category_other_examples);

    /**
     * True when an expense in this category counts as spending: in the month's total, the category totals, Family and
     * splitting. False only for [CARD_BILL].
     */
    val countsAsSpending: Boolean get() = this != CARD_BILL

    /**
     * The category a group or family expense takes for this one: a card bill payment is never split or shared, so a
     * group expense typed or guessed as [CARD_BILL] is [OTHER]. Every other category stays.
     */
    val forGroups: Category get() = if (countsAsSpending) this else OTHER
}
