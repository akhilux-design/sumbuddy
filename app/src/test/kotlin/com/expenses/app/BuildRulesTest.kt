package com.expenses.app

import com.expenses.app.preview.PreviewRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Rules that keep work done in parallel mergeable (docs/groups-build-plan.md section 1). Two areas that add the same
 * string name each build on their own, and the merged build then fails with "Duplicate resources"; two previews with
 * one name hide one of them.
 */
class BuildRulesTest {
    /** Every string, plural and array in `strings_<x>.xml` (or debug `strings_debug_<x>.xml`) starts with `<x>_`. */
    @Test fun everyStringNameStartsWithItsFilesPrefix() {
        val files = listOf(File("src/main/res/values"), File("src/debug/res/values"), File("src/release/res/values"))
            .flatMap { it.listFiles()?.toList().orEmpty() }
            .filter { it.name.startsWith("strings_") && it.name.endsWith(".xml") }
        assertTrue("no string files found from ${File(".").absolutePath}", files.size > 10)
        val name = Regex("""<(?:string|plurals|string-array)\s+name="([^"]+)"""")
        val wrong = files.flatMap { file ->
            val prefix = file.name.removePrefix("strings_").removePrefix("debug_").removeSuffix(".xml") + "_"
            name.findAll(file.readText()).map { it.groupValues[1] }.filterNot { it.startsWith(prefix) }.map { "${file.name}: $it" }
        }
        assertEquals(emptyList<String>(), wrong)
    }

    /** No two debug previews share a name. */
    @Test fun previewNamesAreUnique() {
        val names = PreviewRegistry.entries.map { it.name }
        assertEquals(emptyList<String>(), names.groupBy { it }.filterValues { it.size > 1 }.keys.toList())
    }

    /** The repository's address is written once, as `source_code_url` in strings.xml (docs/card-bills.md D25). */
    @Test fun theSourceCodeAddressIsWrittenOnce() {
        val url = "github.com/akhilux-design/sumbuddy"
        val roots = listOf(File("src/main"), File("src/debug"), File("src/release"))
        val found = roots.flatMap { root -> root.walkTopDown().filter { it.isFile && (it.extension in setOf("kt", "xml", "json")) }.toList() }
            .filter { url in it.readText() }
            .map { it.path.replace(File.separatorChar, '/') }
        assertEquals(listOf("src/main/res/values/strings.xml"), found)
    }

    /**
     * 1.0.0 part G (build/keep/v1.0.0/spec-G.md (e)): an amount is written with `formatMoney` and its currency;
     * `formatRupees` stays only where money is in rupees by nature: groups, splits, settling up, Family, card bills,
     * Import from Splitwise, Needs review, Welcome, and Money.kt itself. `sms/PaymentNotifications.kt` writes every
     * amount in its own currency since the ingest step (S6).
     */
    @Test fun formatRupeesOnlyWhereMoneyIsRupees() {
        val rupeeOnly = listOf(
            "com/expenses/app/groups/", "com/expenses/app/cardbill/",
            "com/expenses/app/ui/screens/groups/", "com/expenses/app/ui/screens/grouppage/", "com/expenses/app/ui/screens/join/",
            "com/expenses/app/ui/screens/split/", "com/expenses/app/ui/screens/settle/", "com/expenses/app/ui/screens/family/",
            "com/expenses/app/ui/screens/cardbill/", "com/expenses/app/ui/screens/splitwise/",
            "com/expenses/app/ui/screens/payment/NeedsReviewScreen.kt", "com/expenses/app/ui/screens/onboarding/WelcomeScreen.kt",
            "com/expenses/app/ui/format/Money.kt",
        )
        val used = Regex("""\bformatRupees\(""")
        val wrong = kotlinSources().filter { (path, code) -> used.containsMatchIn(code) && rupeeOnly.none { it in path } }.map { it.first }
        assertEquals(emptyList<String>(), wrong)
    }

    /**
     * The rupee sign is written in code only where marks are made (Money.kt, CurrencyInfo.kt); text has it in resources.
     * PrintedMoney.kt only reads it: the sign printed on a bill, never shown.
     */
    @Test fun theRupeeSignIsWrittenOnlyWhereMarksAreMade() {
        val allowed = setOf(
            "com/expenses/app/ui/format/Money.kt", "com/expenses/app/ui/format/CurrencyInfo.kt",
            "com/expenses/app/photo/PrintedMoney.kt",
        )
        val wrong = kotlinSources().filter { (path, code) -> '\u20B9' in code && allowed.none { path.endsWith(it) } }.map { it.first }
        assertEquals(emptyList<String>(), wrong)
    }

    /**
     * 1.0.0 part A (build/keep/v1.0.0/spec.md (e), (f)): nothing is logged, so no SMS, notification or photo text can
     * reach a log. No `android.util.Log`, `println` or `printStackTrace` in the app's or the parser's sources.
     */
    @Test fun nothingIsLogged() {
        val logging = Regex("""\bandroid\.util\.Log\b|(?<![\w.])Log\.(?:v|d|i|w|e|wtf)\(|\bprintln\(|\bprint\(|\.printStackTrace\(""")
        val roots = listOf(File("src/main/kotlin"), File("../parser/src/main/kotlin"))
        val files = roots.flatMap { root -> root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
        assertTrue("no sources found from ${File(".").absolutePath}", files.size > 100)
        val comments = Regex("""/\*[\s\S]*?\*/|//[^\n]*""")
        val wrong = files.filter { logging.containsMatchIn(it.readText().replace(comments, "")) }
            .map { it.path.replace(File.separatorChar, '/') }
        assertEquals(emptyList<String>(), wrong)
    }

    /** The app's Kotlin sources, by path, each without its comments (KDoc examples may write "₹450"). */
    private fun kotlinSources(): List<Pair<String, String>> {
        val root = File("src/main/kotlin")
        val files = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("no sources found from ${File(".").absolutePath}", files.size > 100)
        val comments = Regex("""/\*[\s\S]*?\*/|//[^\n]*""")
        return files.map { it.relativeTo(root).path.replace(File.separatorChar, '/') to it.readText().replace(comments, "") }
    }
}
