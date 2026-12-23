package com.expenses.app.data.category

import androidx.annotation.StringRes
import com.expenses.app.R
import com.expenses.app.ui.icons.AppIcon

/**
 * The categories an expense can have, in the order the Choose category screen lists them
 * (design 02-everyday/06-choose-category; v0.3.3 20-choose-category). The names are stored in the database and the
 * spending names are sent to the server (income names never are: [forGroups]), so never rename one. A new spending
 * category goes just before [OTHER], so the quick chips (the first three of [spending]) stay the same and Other stays
 * last in [spending]. [MEDICAL] and [CARD_BILL] came in 0.3.3.
 *
 * **Income** (1.0.0 part I, build/keep/v1.0.0/spec-I.md c1): the five after [OTHER] are what money in counts as when
 * it is income ([isIncome], [income]). They are only ever written on money in (`direction = CREDIT`), never on a
 * payment, and are never spending ([countsAsSpending]). Every screen that lists categories to choose for a payment
 * uses [spending]; only an income's own screens use [income].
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
    OTHER(AppIcon.Plus, R.string.category_other, R.string.category_other_examples),

    /** Income: pay from an employer. Since 1.0.0. */
    SALARY(AppIcon.Bank, R.string.income_category_salary, R.string.income_category_salary_examples),

    /** Income: money from family. Since 1.0.0. */
    POCKET_MONEY(AppIcon.Heart, R.string.income_category_pocket_money, R.string.income_category_pocket_money_examples),

    /** Income: money given to the person. Since 1.0.0. */
    GIFT(AppIcon.Gift, R.string.income_category_gift, R.string.income_category_gift_examples),

    /** Income: interest from a bank or a deposit. Since 1.0.0. */
    INTEREST(AppIcon.Sprout, R.string.income_category_interest, R.string.income_category_interest_examples),

    /** Income: freelance work, rent received, anything else. Since 1.0.0. */
    OTHER_INCOME(AppIcon.Sparkle, R.string.income_category_other, R.string.income_category_other_examples);

    /**
     * True for the five income categories (1.0.0 part I). Money in counts as income only in one of them, and only by
     * the one rule of `ExpenseDao.observeIncome` (spec-I.md b1).
     */
    val isIncome: Boolean
        get() = this == SALARY || this == POCKET_MONEY || this == GIFT || this == INTEREST || this == OTHER_INCOME

    /**
     * True when an expense in this category counts as spending: in the month's total, the category totals, Family and
     * splitting. False for [CARD_BILL] and for the five income categories ([isIncome]).
     */
    val countsAsSpending: Boolean get() = this != CARD_BILL && !isIncome

    /**
     * The category a group or family expense takes for this one: a card bill payment is never split or shared, so a
     * group expense typed or guessed as [CARD_BILL] is [OTHER]. An income category is [OTHER] too, so the server can
     * never receive an income name. Every other category stays.
     */
    val forGroups: Category get() = if (countsAsSpending) this else OTHER

    companion object {
        /**
         * The categories a payment can have, in Choose category's order: every one but the income ones, Other last.
         * Card bill is among them (a payment's category that is not spending).
         */
        val spending: List<Category> = entries.filterNot { it.isIncome }

        /** The five income categories, in the order their chips and rows show (I 284, I 296). */
        val income: List<Category> = entries.filter { it.isIncome }
    }
}
