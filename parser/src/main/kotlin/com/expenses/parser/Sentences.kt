package com.expenses.parser

/** The sentences and lines of a notification's words ([NotificationParser]). */
internal object Sentences {
    /**
     * Where a sentence or line ends: "!", "?", a line break, or a full stop before a space or the end ("₹1.50" goes on). Not
     * the "?" of a web address, nor the stop of "no. XX7788", "Mr. Rao", "DR. MARTENS", "PVT. LTD" or an initial ("S. Kumar"), nor
     * that of "Rs. 450", "Re. 1" and "INR. 450".
     */
    private val END = Regex(
        "[!\\n]|\\?(?![\\p{L}\\p{N}=&%/_-])|(?<!\\b(?:\\p{L}|no|mr|mrs|ms|dr|st|smt|shri|jr|sr|pvt))\\.(?!\\S)(?!(?<=\\b(?:rs|re|inr)\\.)\\s\\d)",
        RegexOption.IGNORE_CASE,
    )

    /** What [text] says before [at] in the same sentence or line. */
    fun before(text: String, at: Int): String {
        val before = text.substring(0, at)
        return before.substring(END.findAll(before).lastOrNull()?.let { it.range.last + 1 } ?: 0)
    }

    /** The end of the sentence or line that goes on at [from] ("?", a line break and so on), or null at the end of [text]. */
    fun end(text: String, from: Int): MatchResult? = if (from > text.length) null else END.find(text, from)

    /** The sentence or line of [text] that holds [at], without what ends it. */
    fun around(text: String, at: Int): IntRange =
        at - before(text, at).length until (end(text, at)?.range?.first ?: text.length)

    /** [text] without each sentence that [leaveOut] says so of, by its words and what ends it. */
    fun without(text: String, leaveOut: (words: String, end: String?) -> Boolean): String {
        val kept = StringBuilder(text.length)
        var from = 0
        while (from < text.length) {
            val end = END.find(text, from)
            val words = text.substring(from, end?.range?.first ?: text.length)
            val next = end?.range?.last?.plus(1) ?: text.length
            if (!leaveOut(words, end?.value)) kept.append(text, from, next) else if (end?.value == "\n") kept.append('\n')
            from = next
        }
        return kept.toString()
    }
}
