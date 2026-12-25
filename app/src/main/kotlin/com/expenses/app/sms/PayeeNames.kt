package com.expenses.app.sms

/**
 * Tells whether two reports of one payment name the same payee or payer (1.0.0). The bank prints the name of the account
 * ("RAHUL SURESH MENON", "UBER INDIA"), an app the name its user goes by ("Rahul Menon", "R Menon", "Uber").
 */
internal object PayeeNames {
    /** The shortest name another name may hold, and the shortest word that says anything of who it is. */
    private const val MIN_LENGTH = 3
    private val NOT_A_LETTER = Regex("[^\\p{L}\\p{N}]+")

    /**
     * Whether [a] and [b] are one name: equal with case, spaces and marks ignored, one inside the other, or every word of
     * the shorter one in the longer one, where a single letter stands for a word it begins. False when either is missing.
     */
    fun same(a: String?, b: String?): Boolean {
        val first = words(a)
        val second = words(b)
        if (first.isEmpty() || second.isEmpty()) return false
        val (short, long) = listOf(first.joinToString(""), second.joinToString("")).sortedBy { it.length }
        if (short == long || (short.length >= MIN_LENGTH && short in long)) return true
        val (fewer, more) = listOf(first, second).sortedBy { it.size }
        val left = more.toMutableList()
        val held = fewer.sortedByDescending { it.length }.all { word ->
            val match = left.firstOrNull { it == word } ?: left.firstOrNull { isInitial(word, it) || isInitial(it, word) }
            match != null && left.remove(match)
        }
        return held && shareAWord(listOf(a), listOf(b))
    }

    /** Whether a word of 3 letters or more is in one of [a] and one of [b]: names, or UPI IDs, of which the part before "@" counts. */
    fun shareAWord(a: List<String?>, b: List<String?>): Boolean =
        longWords(a).intersect(longWords(b)).isNotEmpty()

    private fun longWords(names: List<String?>): Set<String> =
        names.flatMapTo(HashSet()) { name -> words(name?.substringBefore('@')).filter { it.length >= MIN_LENGTH } }

    private fun isInitial(letter: String, word: String): Boolean = letter.length == 1 && word.startsWith(letter)

    private fun words(name: String?): List<String> = name.orEmpty().lowercase().split(NOT_A_LETTER).filter { it.isNotEmpty() }
}
