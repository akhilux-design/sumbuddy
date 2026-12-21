package com.expenses.app.photo

import com.expenses.app.data.category.Category

/**
 * A category from the words printed on a photographed bill, tag or pack (`spec-F.md` b8, step 3 of the category;
 * `photo-read-ai.md` 7.5 item 3). Whole words and phrases, case ignored. The category with the most different words
 * found wins; a tie goes by [CategoryGuesser][com.expenses.app.data.category.CategoryGuesser]'s order (Groceries before
 * Food, Medical before Shopping). Never Card bill. Pure Kotlin, tested with made-up text only.
 *
 * A few words count only with company, so ordinary text does not tip the category: "ml" with another medical word,
 * "MS" (motor spirit) with litres, "ticket" with a train or bus word, the stores "More" and "Max" only by their full
 * names or as a line of their own.
 */
object PhotoWords {
    /** The guesser's order without Card bill: the first of a tie wins. */
    private val ORDER: List<Category> = listOf(
        Category.GROCERIES, Category.FUN, Category.FOOD, Category.TRAVEL, Category.RENT_AND_BILLS, Category.MEDICAL,
        Category.SHOPPING,
    )

    private val WORDS: Map<Category, List<String>> = mapOf(
        Category.MEDICAL to listOf(
            "tablet", "tablets", "tab", "capsule", "capsules", "cap", "syrup", "mg", "rx", "schedule h", "batch no",
            "mfg lic", "d l no", "ip", "bp", "usp", "pharmacy", "chemist", "chemists", "medical", "medicals", "clinic",
            "diagnostic", "diagnostics", "lab", "hospital", "doctor", "dr",
        ),
        Category.FOOD to listOf(
            "restaurant", "cafe", "café", "kot", "table", "covers", "dine in", "take away", "takeaway", "service charge",
            "food", "beverage", "beverages", "bakery", "sweets", "dhaba", "chai", "coffee", "biryani", "thali", "pizza",
            "burger",
        ),
        Category.GROCERIES to listOf(
            "kg", "gm", "net wt", "net qty", "atta", "rice", "dal", "milk", "curd", "oil", "sugar", "vegetables",
            "fruits", "supermarket", "mart", "kirana", "reliance smart", "reliance fresh", "more retail",
            "more supermarket", "more megastore", "spencer s", "spencers", "star bazaar", "ratnadeep", "nilgiris",
            "big bazaar",
        ),
        Category.TRAVEL to listOf(
            "petrol", "diesel", "hsd", "litre", "litres", "liter", "ltr", "ltrs", "nozzle", "fuel", "cng", "toll",
            "fastag", "parking", "pnr", "metro", "auto", "cab",
        ),
        Category.FUN to listOf(
            "pvr", "inox", "cinema", "cinemas", "screen", "seat", "show", "movie", "game zone", "bowling", "concert",
            "event",
        ),
        Category.SHOPPING to listOf(
            "size", "apparel", "garment", "garments", "fashion", "footwear", "lifestyle", "westside", "zudio",
            "max fashion", "pantaloons", "trends", "decathlon", "croma", "electronics", "warranty", "imei", "serial no",
        ),
        Category.RENT_AND_BILLS to listOf(
            "electricity", "consumer no", "units consumed", "recharge", "broadband", "bill period", "due date",
            "gas cylinder", "lpg", "water", "maintenance", "society",
        ),
    )

    private val PATTERNS: Map<Category, List<Pair<String, Regex>>> = WORDS.mapValues { (_, words) ->
        words.map { it to wordRegex(it) }
    }

    private val ML = wordRegex("ml")
    private val MS = wordRegex("ms")
    private val LITRES = Regex("\\b(?:litre|litres|liter|ltr|ltrs)\\b")
    private val TICKET = wordRegex("ticket")
    private val TRAIN_OR_BUS = Regex("\\b(?:train|bus|railway|railways|coach|berth|irctc)\\b")
    private val NOT_WORD = Regex("[^\\p{L}\\p{N}]+")

    /** Store names that are also ordinary words: they count only as a line of their own. */
    private val ALONE: Map<String, Category> = mapOf("more" to Category.GROCERIES, "max" to Category.SHOPPING)

    private fun wordRegex(word: String): Regex = Regex("(?<![\\p{L}\\p{N}])" + Regex.escape(word) + "(?![\\p{L}\\p{N}])")

    /** [text] lower case, with every run of characters other than letters and digits one space. */
    internal fun normalised(text: String): String = text.lowercase().replace(NOT_WORD, " ").trim()

    /**
     * How many different words of each category [lines] hold; categories with none are left out. [lines] are the photo's
     * lines of text, top to bottom.
     */
    fun counts(lines: List<String>): Map<Category, Int> {
        val normalisedLines = lines.map(::normalised)
        val text = " " + normalisedLines.joinToString("  ") + " "
        val counts = mutableMapOf<Category, Int>()
        for ((category, patterns) in PATTERNS) {
            val found = patterns.count { (_, regex) -> regex.containsMatchIn(text) }
            if (found > 0) counts[category] = found
        }
        // "ml" only beside another medical word (a 500 ml bottle of juice is not medicine).
        counts[Category.MEDICAL]?.let { if (ML.containsMatchIn(text)) counts[Category.MEDICAL] = it + 1 }
        // "MS" (petrol, motor spirit) only on a slip that measures litres.
        if (MS.containsMatchIn(text) && LITRES.containsMatchIn(text)) counts.merge(Category.TRAVEL, 1, Int::plus)
        // "Ticket" is travel only with a train or bus word (a movie ticket is fun by its own words).
        if (TICKET.containsMatchIn(text) && TRAIN_OR_BUS.containsMatchIn(text)) counts.merge(Category.TRAVEL, 1, Int::plus)
        for (line in normalisedLines) ALONE[line]?.let { counts.merge(it, 1, Int::plus) }
        return counts
    }

    /** The category [lines] point to, or null when no word of the table is in them. Never Card bill. */
    fun categoryOf(lines: List<String>): Category? {
        val counts = counts(lines)
        val most = counts.values.maxOrNull() ?: return null
        return ORDER.first { counts[it] == most }
    }
}
