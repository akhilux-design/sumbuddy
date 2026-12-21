package com.expenses.app.photo

import androidx.annotation.StringRes
import com.expenses.app.R
import com.expenses.app.data.category.Category

/**
 * What the labels of a photo with little or no text may fill (`spec-F.md` b8; `photo-read-ai.md` 7.4 and 7.5 item 4).
 * Labels are ML Kit's image labelling names, compared without case; labels under [MIN_CONFIDENCE] are never used.
 *
 * - **What was it for?** only from the allow-list (Reviewer 1), in the app's own plain words ("Shoes" for "Sneakers",
 *   "Auto ride" for "Rickshaw"). Any other label leaves the field empty.
 * - **Category** from the label table. Labels such as Person, Smile, Hand, Room or Sky are in neither and say nothing;
 *   Receipt, Paper and Newspaper say only that the text is what counts.
 */
object PhotoLabels {
    /** Labels below this confidence are dropped (b6). */
    const val MIN_CONFIDENCE: Float = 0.6f

    /** The allow-list: label, lower case, to the word "What was it for?" gets. */
    private val WORDS: Map<String, Int> = buildMap {
        fun word(@StringRes word: Int, vararg labels: String) = labels.forEach { put(it.lowercase(), word) }
        word(R.string.photo_word_coffee, "Coffee")
        word(R.string.photo_word_tea, "Tea")
        word(R.string.photo_word_juice, "Juice")
        word(R.string.photo_word_cake, "Cake")
        word(R.string.photo_word_cookies, "Cookie", "Cookies")
        word(R.string.photo_word_bread, "Bread")
        word(R.string.photo_word_pizza, "Pizza")
        word(R.string.photo_word_burger, "Burger", "Cheeseburger")
        word(R.string.photo_word_ice_cream, "Ice cream", "Gelato")
        word(R.string.photo_word_vegetables, "Vegetable", "Vegetables")
        word(R.string.photo_word_fruit, "Fruit")
        word(R.string.photo_word_shoes, "Shoes", "Shoe", "Sneakers")
        word(R.string.photo_word_jeans, "Jeans")
        word(R.string.photo_word_dress, "Dress")
        word(R.string.photo_word_sari, "Sari")
        word(R.string.photo_word_jacket, "Jacket")
        word(R.string.photo_word_bag, "Bag", "Handbag")
        word(R.string.photo_word_sunglasses, "Sunglasses")
        word(R.string.photo_word_toy, "Toy")
        word(R.string.photo_word_phone, "Phone", "Mobile phone")
        word(R.string.photo_word_tv, "TV", "Television")
        word(R.string.photo_word_helmet, "Helmet")
        word(R.string.photo_word_plant_pot, "Plant pot", "Flowerpot")
        word(R.string.photo_word_auto_ride, "Auto ride", "Rickshaw")
    }

    /** The label table: label, lower case, to its category. */
    private val CATEGORIES: Map<String, Category> = buildMap {
        fun category(category: Category, vararg labels: String) = labels.forEach { put(it.lowercase(), category) }
        category(
            Category.FOOD,
            "Food", "Cuisine", "Fast food", "Meal", "Lunch", "Supper", "Dish", "Pizza", "Hot dog", "Cheeseburger", "Burger",
            "Sushi", "Pho", "Bento", "Couscous", "Pasteles", "Coffee", "Cappuccino", "Tea", "Cup", "Juice", "Cola", "Cake",
            "Cookie", "Pie", "Bread", "Gelato", "Ice cream", "Icing", "Tableware", "Cutlery", "Menu",
        )
        category(Category.GROCERIES, "Vegetable", "Vegetables", "Fruit")
        category(
            Category.SHOPPING,
            "Shoe", "Shoes", "Sneakers", "Jeans", "Denim", "Dress", "Gown", "Sari", "Jacket", "Blazer", "Outerwear",
            "Jersey", "Polo", "Shorts", "Leggings", "Tights", "Scarf", "Cap", "Hat", "Beanie", "Tie", "Handbag", "Bag",
            "Glasses", "Sunglasses", "Goggles", "Jewellery", "Jewelry", "Necklace", "Bracelet", "Bangle", "Ring",
            "Lipstick", "Mobile phone", "Phone", "Computer", "Television", "Toy", "Stuffed toy", "Lego", "Plush",
            "Cushion", "Pillow", "Chair", "Couch", "Cookware and bakeware", "Flowerpot", "Textile",
        )
        category(
            Category.TRAVEL,
            "Car", "Bus", "Train", "Airplane", "Airliner", "Aircraft", "Rickshaw", "Motorcycle", "Bicycle", "Van",
            "Vehicle", "Tire", "Odometer", "Helmet",
        )
        category(Category.FUN, "Concert", "Stadium", "Circus", "Carnival", "Musical instrument", "Poster")
    }

    /** [labels] that may be used: at least [MIN_CONFIDENCE], most likely first. */
    private fun usable(labels: List<PhotoLabel>): List<PhotoLabel> =
        labels.filter { it.confidence >= MIN_CONFIDENCE }.sortedByDescending { it.confidence }

    /** The word "What was it for?" gets from the most likely allow-listed label, or null. */
    @StringRes
    fun wordOf(labels: List<PhotoLabel>): Int? = usable(labels).firstNotNullOfOrNull { WORDS[it.name.trim().lowercase()] }

    /** The category of the most likely label in the table, or null. */
    fun categoryOf(labels: List<PhotoLabel>): Category? =
        usable(labels).firstNotNullOfOrNull { CATEGORIES[it.name.trim().lowercase()] }
}
