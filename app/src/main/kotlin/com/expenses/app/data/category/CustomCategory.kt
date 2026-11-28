package com.expenses.app.data.category

import androidx.annotation.StringRes
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.expenses.app.R
import com.expenses.app.ui.icons.AppIcon
import java.text.BreakIterator

/**
 * A category of the person's own ("Pets", "Gym"; v0.3.3 group 05, docs/product.md "Categories"). It has a name and one
 * of the 3D icons of [CustomCategoryIcons], no colour and no "counts as". It lives on this phone only and never leaves
 * it: an expense in it stores the built-in fallback [Category.OTHER] in `expenses.category` and points here with
 * `expenses.customCategoryId`, so groups, Family, the friends' page and the server see Other.
 *
 * @param id row id, 0 before the row is inserted. Your own categories are listed in this order (oldest first).
 * @param name the name as the person typed it, trimmed, with runs of spaces made one ([CustomCategoryNames.clean]).
 * @param icon the icon's key in [CustomCategoryIcons] ("heart"), the name of its file in `design/icons/svg`. A key
 * no longer in the list draws the Other icon ([appIcon]).
 */
@Entity(tableName = "custom_categories")
data class CustomCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val icon: String,
) {
    /** The icon drawn for this category: its [icon], or Other's when the key is unknown. */
    val appIcon: AppIcon get() = CustomCategoryIcons.iconFor(icon)
}

/**
 * One icon a category of your own can have: [key] is what is stored ([CustomCategory.icon]), the file name in
 * `design/icons/svg` without `_3d.svg`; [icon] is what is drawn; [label] is what screen readers call it.
 */
data class CustomCategoryIcon(val key: String, val icon: AppIcon, @StringRes val label: Int)

/**
 * The icons the New category grid offers, in the order the design draws them (v0.3.3 94-new-category-more-icons: five
 * rows of five, then pet, gift, fuel and school, suggestion 10). Icons that already mean something in the app
 * (friends, Family, splitting, repeating, alerts, editing) are left out, and the last four are offered only here: no
 * built-in category uses them. To offer more icons, add them at the end (after their drawables exist,
 * `design/tools/gen_icons.py`): the grid wraps, and stored keys never change. Each needs a `category_icon_<key>` string
 * for screen readers.
 */
object CustomCategoryIcons {
    /** Every icon offered, in grid order. The first is the one a new category starts with. */
    val all: List<CustomCategoryIcon> = listOf(
        CustomCategoryIcon("sparkle", AppIcon.Sparkle, R.string.category_icon_sparkle),
        CustomCategoryIcon("heart", AppIcon.Heart, R.string.category_icon_heart),
        CustomCategoryIcon("sprout", AppIcon.Sprout, R.string.category_icon_sprout),
        CustomCategoryIcon("box", AppIcon.Box, R.string.category_icon_box),
        CustomCategoryIcon("phone", AppIcon.Phone, R.string.category_icon_phone),
        CustomCategoryIcon("calendar", AppIcon.Calendar, R.string.category_icon_calendar),
        CustomCategoryIcon("target", AppIcon.Target, R.string.category_icon_target),
        CustomCategoryIcon("bank", AppIcon.Bank, R.string.category_icon_bank),
        CustomCategoryIcon("cash", AppIcon.Cash, R.string.category_icon_cash),
        CustomCategoryIcon("receipt", AppIcon.Receipt, R.string.category_icon_receipt),
        CustomCategoryIcon("chart", AppIcon.Chart, R.string.category_icon_chart),
        CustomCategoryIcon("file", AppIcon.File, R.string.category_icon_file),
        CustomCategoryIcon("folder", AppIcon.Folder, R.string.category_icon_folder),
        CustomCategoryIcon("mail", AppIcon.Mail, R.string.category_icon_mail),
        CustomCategoryIcon("message", AppIcon.Message, R.string.category_icon_message),
        CustomCategoryIcon("calculator", AppIcon.Calculator, R.string.category_icon_calculator),
        CustomCategoryIcon("plane", AppIcon.Plane, R.string.category_icon_plane),
        CustomCategoryIcon("car", AppIcon.Car, R.string.category_icon_car),
        CustomCategoryIcon("home", AppIcon.Home, R.string.category_icon_home),
        CustomCategoryIcon("food", AppIcon.Food, R.string.category_icon_food),
        CustomCategoryIcon("cart", AppIcon.Cart, R.string.category_icon_cart),
        CustomCategoryIcon("bag", AppIcon.Bag, R.string.category_icon_bag),
        CustomCategoryIcon("film", AppIcon.Film, R.string.category_icon_film),
        CustomCategoryIcon("card", AppIcon.Card, R.string.category_icon_card),
        CustomCategoryIcon("medical", AppIcon.Medical, R.string.category_icon_medical),
        CustomCategoryIcon("pet", AppIcon.Pet, R.string.category_icon_pet),
        CustomCategoryIcon("gift", AppIcon.Gift, R.string.category_icon_gift),
        CustomCategoryIcon("fuel", AppIcon.Fuel, R.string.category_icon_fuel),
        CustomCategoryIcon("school", AppIcon.School, R.string.category_icon_school),
    )

    /** The key a new category starts with: the first icon of the grid. */
    val defaultKey: String get() = all.first().key

    /** The icon stored as [key], or Other's icon ([Category.OTHER]) for a key that is not offered (any more). */
    fun iconFor(key: String): AppIcon = all.firstOrNull { it.key == key }?.icon ?: Category.OTHER.icon

    /** True when [key] is one of the offered icons. */
    fun isKnown(key: String): Boolean = all.any { it.key == key }
}

/** How names of your own categories are cleaned and compared (v0.3.3 24 and 25). */
object CustomCategoryNames {
    /**
     * The longest name kept, in characters as a string counts them (an emoji counts two): a chip and a row title stay
     * on one line at the usual font size. Names are cut with [cut].
     */
    const val MAX_LENGTH: Int = 24

    /** [typed] as it is stored: trimmed, every run of spaces made one. */
    fun clean(typed: String): String = typed.trim().replace(Whitespace, " ")

    /**
     * [name] cut to [MAX_LENGTH], never inside a character: an emoji, a flag or a letter with its accent that would
     * cross the limit is left out whole, so no broken half is shown or stored.
     */
    fun cut(name: String): String {
        if (name.length <= MAX_LENGTH) return name
        val characters = BreakIterator.getCharacterInstance().apply { setText(name) }
        val end = if (characters.isBoundary(MAX_LENGTH)) MAX_LENGTH else characters.preceding(MAX_LENGTH)
        return name.substring(0, end.coerceAtLeast(0))
    }

    /**
     * The form two names are compared in: case and spaces ignored, so "Card bill", "card  bill" and "CardBill" are
     * one name (flow v0.3.3 lane 05, "Name already used").
     */
    fun key(name: String): String = name.replace(Whitespace, "").lowercase()

    private val Whitespace = Regex("\\s+")
}
