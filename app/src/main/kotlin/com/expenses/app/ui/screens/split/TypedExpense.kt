package com.expenses.app.ui.screens.split

import com.expenses.app.data.category.Category
import com.expenses.app.data.model.Expense
import com.expenses.app.data.model.PaidWith
import java.time.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * An expense typed in on Add expense with "Split this" on (design 02-everyday/15), handed to Split it as the
 * `draft` of [com.expenses.app.ui.nav.SplitTyped]. It stays on the phone: only the group expense made from it goes to
 * the server, as every split does.
 *
 * @param amountMinor the whole amount in paise.
 * @param whatFor "What was it for?" as typed; may be blank (the group then reads the category's name).
 * @param category the category.
 * @param epochDay the day it was paid, as [LocalDate.toEpochDay].
 * @param paidByMemberId who paid: a member of [groupId], or null for the person.
 * @param paidWith how the person paid (kept on the person's own row; never sent).
 * @param groupId the group it is for when Add expense knew one (opened from a Group page), else null.
 * @param customCategoryId the person's own category, with [category] Other: kept on the person's own row only (the
 * group gets Other); null for a built-in one.
 * @param currency 1.0.0 part G (S18, spec-G.md (e) part 6, R2): the payment's currency, an ISO 4217 code. Groups are in
 * rupees, so Split it refuses a draft in any other ("Only payments in rupees can be split."); drafts made before 1.0.0
 * have none and are rupees.
 */
@Serializable
data class TypedExpense(
    val amountMinor: Long,
    val whatFor: String,
    val category: Category,
    val epochDay: Long,
    val paidByMemberId: String? = null,
    val paidWith: PaidWith = PaidWith.CASH,
    val groupId: String? = null,
    val customCategoryId: Long? = null,
    val currency: String = Expense.INR,
) {
    /** The day it was paid. */
    val date: LocalDate get() = LocalDate.ofEpochDay(epochDay)

    /** This draft as the text the route carries. */
    fun encode(): String = DraftJson.encodeToString(serializer(), this)

    /** Reading a draft back. */
    companion object {
        private val DraftJson = Json { ignoreUnknownKeys = true }

        /** The draft in [text], or null when it is not one (an old or broken route). */
        fun decode(text: String): TypedExpense? = runCatching { DraftJson.decodeFromString(serializer(), text) }.getOrNull()
    }
}
