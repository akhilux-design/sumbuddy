package com.expenses.app.ui.screens.stats

import androidx.compose.runtime.Immutable
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CustomCategory
import com.expenses.app.data.model.Expense
import com.expenses.app.ui.format.CurrencyInfo
import com.expenses.app.ui.screens.onboarding.AccountItem
import java.time.LocalDate
import java.time.YearMonth

// Export as CSV from Statistics (suggestion 8; v0.3.3 87 to 90; flow lane 08, "Suggestion 8: export as CSV").

/**
 * One line of the file Export as CSV writes: an expense Statistics counts, with the fields its screens show. Never the
 * SMS text or sender.
 *
 * @param date its day.
 * @param payee who was paid or what it was for; null when nothing names it (the cell stays empty).
 * @param category its built-in category; Other for one of the person's own.
 * @param custom the person's own category, by its own name (Me only: Family and groups see Other), or null.
 * @param amountMinor the whole amount.
 * @param shareMinor the person's share: what Me counts, or their stored share of a group's expense; null for Family,
 * which has no shares.
 * @param account the account that paid (Me only), or null.
 * @param whose where it counts (Me: Just you, Family or the group's name) or who paid (Family, a group), in the words
 * of "Biggest expenses".
 * @param note the person's own note (Me only), or null.
 * @param currency 1.0.0 part G (S18, spec-G.md b12): the currency of [amountMinor] and [shareMinor], an ISO 4217 code:
 * the open one for Me, rupees for Family and groups. Written in the last column.
 */
@Immutable
data class StatsExportRow(
    val date: LocalDate,
    val payee: String?,
    val category: Category,
    val custom: CustomCategory?,
    val amountMinor: Long,
    val shareMinor: Long?,
    val account: AccountItem?,
    val whose: BiggestMeta,
    val note: String?,
    val currency: String = Expense.INR,
)

/** The words of the file, in the phone's language: the header and the names of what the rows hold. */
interface StatsCsvWords {
    /** The header's cells: Date, Payee, Category, Amount, Your share, Account, Whose, Note, Currency (1.0.0, b12). */
    val header: List<String>

    /** A built-in category's name ("Food"). */
    fun category(category: Category): String

    /** An account as Statistics names it, with its last digits ("HDFC Bank ••4521"). */
    fun account(account: AccountItem): String

    /** "Just you", "Family", the group's name, "You paid" or "Meera paid". */
    fun whose(whose: BiggestMeta): String
}

/**
 * Writes the CSV file of Export as CSV (RFC 4180): UTF-8 with a byte order mark (so spreadsheet apps read ₹ and names in
 * any script), a header line, then one line per expense, oldest first, each ended by CRLF. Dates are `2026-11-27` and
 * amounts plain numbers in the row's currency with its decimals (`1240.50`, `4500` yen, `1.250` dinar), so a spreadsheet
 * reads them as dates and numbers; 1.0.0 part G (S18, spec-G.md b12): the last cell is the currency's code (`INR`). A text cell that a
 * spreadsheet would take for a formula (it starts with `=`, `+`, `-`, `@`, a tab or a carriage return: a payee's name
 * comes from a bank SMS) gets a leading `'`.
 */
internal object StatsCsv {
    /** The file's type. */
    const val MIME_TYPE: String = "text/csv"

    /** The byte order mark that starts the text. */
    const val BOM: Char = '\uFEFF'

    private const val LINE_END = "\r\n"
    private const val SEPARATOR = ','
    private const val QUOTE = '"'
    private val formulaStarts = setOf('=', '+', '-', '@', '\t', '\r')

    /** The whole file as text: the mark, the header and [rows] in their order. */
    fun text(rows: List<StatsExportRow>, words: StatsCsvWords): String = buildString {
        append(BOM)
        append(words.header.joinToString(SEPARATOR.toString()) { cell(it) })
        append(LINE_END)
        rows.forEach { row ->
            val cells = listOf(
                row.date.toString(),
                cell(row.payee),
                cell(row.custom?.name ?: words.category(row.category)),
                amount(row.amountMinor, row.currency),
                row.shareMinor?.let { amount(it, row.currency) }.orEmpty(),
                cell(row.account?.let(words::account)),
                cell(words.whose(row.whose)),
                cell(row.note),
                cell(row.currency),
            )
            append(cells.joinToString(SEPARATOR.toString()))
            append(LINE_END)
        }
    }

    /** [text] in UTF-8, as it is written to the file. */
    fun bytes(rows: List<StatsExportRow>, words: StatsCsvWords): ByteArray = text(rows, words).toByteArray(Charsets.UTF_8)

    /**
     * The file's name: `sumbuddy-2026-11.csv` for a whole calendar month (This month, Last month, an older month opened
     * from Month view), `sumbuddy-2026-11-24.csv` for one day, else `sumbuddy-2026-09-01-to-2026-11-27.csv`, ending at
     * today for a range that goes on after it. The app's name comes from [prefix]. 1.0.0 part G (S18, spec-G.md b12,
     * G 212): another [currency]'s code follows it, `sumbuddy-USD-2026-11.csv`; rupees' names are unchanged.
     */
    fun fileName(prefix: String, range: StatsRange, today: LocalDate, currency: String = Expense.INR): String {
        val month = YearMonth.from(range.from)
        val to = minOf(range.to, today)
        val dates = when {
            range.from == month.atDay(1) && range.to == month.atEndOfMonth() -> month.toString()
            range.from >= to -> range.from.toString()
            else -> "${range.from}-to-$to"
        }
        val code = if (currency == Expense.INR) "" else "-$currency"
        return "$prefix$code-$dates.csv"
    }

    /** The start of a file's name from the app's name: "SumBuddy" is "sumbuddy" (letters and digits only). */
    fun prefixOf(appName: String): String = appName.lowercase().filter { it in 'a'..'z' || it in '0'..'9' }.ifEmpty { "export" }

    /**
     * Minor units as a plain number in [currency] with its decimals and no grouping: 124050 paise is "1240.50", 4500 yen
     * "4500", 1250 fils of a Kuwaiti dinar "1.250" (1.0.0 part G, S18, spec-G.md b12).
     */
    fun amount(minor: Long, currency: String = Expense.INR): String {
        val info = CurrencyInfo.of(currency)
        val sign = if (minor < 0) "-" else ""
        val whole = Math.abs(minor / info.minorPerMajor)
        if (info.scale == 0) return "$sign$whole"
        val part = Math.abs(minor % info.minorPerMajor)
        return "$sign$whole.${part.toString().padStart(info.scale, '0')}"
    }

    /** A text cell: empty for null, a `'` before a formula's first character, quoted when it holds `,`, `"` or a line break. */
    fun cell(value: String?): String {
        if (value.isNullOrEmpty()) return ""
        val safe = if (value.first() in formulaStarts) "'$value" else value
        val quoted = safe.any { it == SEPARATOR || it == QUOTE || it == '\n' || it == '\r' }
        return if (quoted) QUOTE + safe.replace("\"", "\"\"") + QUOTE else safe
    }
}

/** What the person asked Export as CSV to do. */
enum class StatsExportAction {
    /** Share: Android's share sheet. */
    SHARE,

    /** Save to Downloads. */
    SAVE,
}

/** The bar that shows above "Export as CSV" after Share or Save to Downloads, until the person scrolls or leaves. */
@Immutable
sealed interface StatsExportMessage {
    /**
     * "Saved to Downloads" / "sumbuddy-2026-11.csv" with Open (v0.3.3 89).
     *
     * @param fileName the file's name as it was saved (Android adds " (1)" when the name is taken).
     * @param uri where the file is, for Open.
     * @param inDownloads true when it went straight into Downloads; false when the person chose the place in Android's
     * "Save to" screen (Android 8 and 9): "File saved".
     * @param canOpen true when an app on the phone opens CSV files: Open shows.
     */
    data class Saved(val fileName: String, val uri: String, val inDownloads: Boolean, val canOpen: Boolean) : StatsExportMessage

    /**
     * "Could not save" / "The phone's storage is full." with Try again (v0.3.3 90). Nothing half written is kept.
     *
     * @param action what failed: Try again does it again (the sheet is not opened a second time).
     * @param storageFull true when the phone ran out of space; else "Try again in a moment.".
     */
    data class Failed(val action: StatsExportAction, val storageFull: Boolean) : StatsExportMessage
}

/** How writing the file went. */
sealed interface StatsExportResult {
    /**
     * The file is written.
     *
     * @param uri where it is: in Downloads, the place the person chose, or the app's own for sharing.
     * @param name its name.
     * @param canOpen true when an app on the phone opens it.
     */
    data class Written(val uri: String, val name: String, val canOpen: Boolean) : StatsExportResult

    /**
     * Nothing was kept.
     *
     * @param storageFull true when the phone ran out of space.
     */
    data class Failed(val storageFull: Boolean) : StatsExportResult
}

/** What Export as CSV needs from the phone: the words of the file and the places it is written to. */
interface StatsExportFiles {
    /** The start of a file's name, from the app's name ("sumbuddy"). */
    val filePrefix: String

    /**
     * True when Save to Downloads writes straight into Downloads with no permission (Android 10 and later). Else the
     * person picks the place in Android's "Save to" screen first, which also needs no permission (Android 8 and 9).
     */
    val savesStraightToDownloads: Boolean

    /** The words of the file in the phone's language. */
    fun words(): StatsCsvWords

    /** Writes [bytes] as [name] into Downloads. */
    suspend fun saveToDownloads(name: String, bytes: ByteArray): StatsExportResult

    /** Writes [bytes] into the document [uri] the person made in Android's "Save to" screen. */
    suspend fun saveTo(uri: String, bytes: ByteArray): StatsExportResult

    /** Removes the document [uri] the person made in Android's "Save to" screen, when nothing is written into it. */
    suspend fun discard(uri: String)

    /** Writes [bytes] as [name] in the app's own storage, for Android's share sheet to hand on. */
    suspend fun forSharing(name: String, bytes: ByteArray): StatsExportResult
}
