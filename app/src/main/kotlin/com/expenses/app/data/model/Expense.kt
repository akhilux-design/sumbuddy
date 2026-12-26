package com.expenses.app.data.model

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.expenses.app.data.category.Category
import com.expenses.app.data.category.CategoryChoice
import com.expenses.app.data.category.CustomCategory
import com.expenses.parser.Channel
import com.expenses.parser.Direction
import java.time.Instant
import java.time.LocalDate

/**
 * One payment: read from a bank SMS or typed in by hand.
 *
 * A debit read from SMS starts as [ExpenseStatus.DETECTED] and waits for the person to tap Add, Split or Ignore.
 * Only [ExpenseStatus.ADDED] debits in the open currency count in the month, by [myShareMinor]; a
 * [ExpenseStatus.LENT], [ExpenseStatus.GAVE_BACK] or [ExpenseStatus.MOVED] one never does.
 *
 * @param id row id, 0 before the row is inserted.
 * @param amountMinor the whole payment in minor units (paise for rupees). Always positive.
 * @param currency ISO 4217 code. Only "INR" counts in month totals.
 * @param direction DEBIT is money out, CREDIT is money in (refunds, cashback, money received). Credits never count
 * as spending.
 * @param counterparty merchant or person for display ("Swiggy"), or null when unknown.
 * @param counterpartyVpa the other side's UPI address when the SMS prints it.
 * @param category the person's category for it; guessed when read, changeable later.
 * @param occurredAt when the payment happened: the date printed in the SMS, else the time the SMS arrived, else the
 * time the person entered.
 * @param source where it came from.
 * @param status whether the person has decided about it yet.
 * @param paidWith how it was paid.
 * @param accountId the [Account] it was paid from, or null (manual expenses, unknown account).
 * @param referenceId UPI reference, RRN or transaction id as printed; used to find second reports of one payment.
 * @param smsId the SMS provider's id of the message it was read from. With [smsReceivedAt] it is unique, so a message
 * gives at most one expense (the provider reuses the id of a deleted newest message).
 * @param smsSender the sender header of that message ("VM-HDFCBK").
 * @param smsReceivedAt when that message arrived; used for the 15 minute duplicate window.
 * @param originalMessage the SMS text, shown as "original message" on Expense detail. Stays on this phone only.
 * @param note the person's note.
 * @param myShareMinor the person's own share, in the same units as [amountMinor]. Equal to the amount unless the
 * payment is split.
 * @param scope whether it counts for the person only or also for their family.
 * @param lowConfidence true when the parser had to guess something, so the screens can ask the person to check it.
 * @param groupExpenseId the group expense this payment is linked to (docs/server.md 9.4): the split of the person's
 * own payment, or, for [ExpenseSource.GROUP], the expense someone else paid that the person has a share of. A group
 * expense is linked to at most one personal row.
 * @param familyExpenseId the family expense this payment is shared as (docs/family.md 7; version 6); only the payer's
 * own row. Set while the row is shared in the family month: FAMILY, ADDED, a rupee debit, not split. A family expense
 * is linked to at most one personal row. Null for everything else.
 * @param paysCardLast4 the last digits of the credit card whose bill this debit pays, as the bank's SMS prints them
 * ("towards CC payment of card XX9012"; version 8, docs/card-bills.md D27). Kept when the row is ignored, as the SMS
 * text is not: a Card bill payment closes its bill whatever the person decided about it.
 * @param billMatchUndone true once the person said this payment did not pay the bill it was matched to ("Undo" on
 * Home's "Bill marked as paid", version 8, D29): it is then matched to no bill.
 * @param customCategoryId the person's own category it is in ([CustomCategory], version 9), or null for a built-in one.
 * [category] is then the fallback [Category.OTHER], which is all that ever leaves the phone. Change both together
 * ([withCategory], [CategoryChoice]).
 * @param notificationApp 1.0.0 (version 11, payment notifications): the package of the listed app whose notification
 * reported this payment, or null for an SMS, a typed payment or a group row. Cleared when a bank SMS of the same
 * payment rewrites the row.
 * @param photoFile 1.0.0 (version 11, photo entry): the file name of the kept photo in `filesDir/expense-photos/`, or
 * null when no photo is kept. The photo never leaves the phone.
 * @param movedTo 1.0.0 (version 11, currencies): the currency code this rupee payment was moved to (a forex card load,
 * buying currency; status [ExpenseStatus.MOVED]), or null.
 * @param statusBeforeMove 1.0.0 (version 11, currencies): the status the payment had before "Moved to …", which "Not
 * moved" puts back; null when it is not moved.
 */
@Entity(
    tableName = "expenses",
    foreignKeys = [
        ForeignKey(
            entity = Account::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["status", "occurredAt"]),
        Index(value = ["occurredAt"]),
        Index(value = ["accountId"]),
        Index(value = ["direction", "amountMinor", "smsReceivedAt"]),
        Index(value = ["referenceId"]),
        Index(value = ["smsId", "smsReceivedAt"], unique = true),
        Index(value = ["smsReceivedAt"]),
        Index(value = ["groupExpenseId"], unique = true),
        Index(value = ["familyExpenseId"], unique = true),
        Index(value = ["customCategoryId"]),
    ],
)
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val amountMinor: Long,
    val currency: String = INR,
    val direction: Direction,
    val counterparty: String?,
    val counterpartyVpa: String? = null,
    val category: Category,
    val occurredAt: Instant,
    val source: ExpenseSource,
    val status: ExpenseStatus,
    val paidWith: PaidWith = PaidWith.OTHER,
    val accountId: Long? = null,
    val referenceId: String? = null,
    val smsId: Long? = null,
    val smsSender: String? = null,
    val smsReceivedAt: Instant? = null,
    val originalMessage: String? = null,
    val note: String? = null,
    val myShareMinor: Long = amountMinor,
    val scope: ExpenseScope = ExpenseScope.ME,
    val lowConfidence: Boolean = false,
    val groupExpenseId: String? = null,
    val familyExpenseId: String? = null,
    val paysCardLast4: String? = null,
    @ColumnInfo(defaultValue = "0") val billMatchUndone: Boolean = false,
    val customCategoryId: Long? = null,
    val notificationApp: String? = null,
    val photoFile: String? = null,
    val movedTo: String? = null,
    val statusBeforeMove: ExpenseStatus? = null,
) {
    /** The category as one value: the built-in one, or the person's own with its fallback. */
    val categoryChoice: CategoryChoice
        get() = if (customCategoryId != null) CategoryChoice.custom(customCategoryId) else CategoryChoice(category)

    /**
     * True when it counts as Family. A Family payment that was then split is a split, not Family (docs/family.md rule 8);
     * [scope] still says Family, so undoing the split makes it Family again. Lists and figures ask this, never [scope].
     */
    val isFamily: Boolean
        get() = scope == ExpenseScope.FAMILY && groupExpenseId == null

    /** This expense in [choice]: its built-in category and its own category (none for a built-in one). */
    fun withChoice(choice: CategoryChoice): Expense = copy(category = choice.category, customCategoryId = choice.customId)

    /**
     * This expense with the built-in [category] that group or family data brings (a sync, a partner's edit). The same
     * category keeps the person's own category on top of it; a different one means someone changed it, so the own
     * category goes and the row shows [category].
     */
    fun withCategory(category: Category): Expense =
        if (category == this.category) this else copy(category = category, customCategoryId = null)

    /** Constants for expenses. */
    companion object {
        /** The currency code of Indian rupees, the only currency counted in month totals. */
        const val INR: String = "INR"
    }
}

/** Where an [Expense] came from. */
enum class ExpenseSource {
    /** Read from a bank SMS on this phone. */
    SMS,

    /** Typed in by the person. */
    MANUAL,

    /**
     * A group expense someone else paid that the person has a share of: a mirror of synced group data, so the month
     * counts their share. Never sent to the server (docs/server.md 9.4).
     */
    GROUP,
}

/** Whether the person has decided about an [Expense]. */
enum class ExpenseStatus {
    /** Read from SMS and waiting for Add, Split or Ignore. Never counted. */
    DETECTED,

    /** In the person's expenses (or, for a credit, in their list). Debits count in the month. */
    ADDED,

    /** The person said it is not an expense. Kept so the same SMS is not offered again. */
    IGNORED,

    /**
     * Marked as lent to a friend (0.4.0, version 10): not spending and never counted, as every total asks for ADDED.
     * Its loan is in `lend_loans` ([com.expenses.app.lend.Loan]), which remembers the status it had before.
     */
    LENT,

    /**
     * Gives back money the person borrowed (1.0.0, version 11; spec-E.md b8): not spending and never
     * counted, as every total asks for ADDED. Its parts are in `lend_repayments` ([com.expenses.app.lend.LoanRepayment]),
     * each remembering the status the payment had before. Listed with [LENT] and [MOVED], never counted.
     */
    GAVE_BACK,

    /**
     * A rupee payment moved to another currency (1.0.0, version 11; spec-G.md b9): a forex card load or cash bought for a
     * trip. Not spending and never counted; [Expense.movedTo] names the currency and [Expense.statusBeforeMove] keeps
     * the status "Not moved" puts back. Listed with [LENT] and [GAVE_BACK], never counted.
     */
    MOVED,
}

/** Who an [Expense] counts for. */
enum class ExpenseScope {
    /** Only the person. */
    ME,

    /** The person and their family's month. Still counts in the person's own month. */
    FAMILY,
}

/** How an [Expense] was paid, as shown on Add expense and Expense detail. */
enum class PaidWith {
    /** Cash. Only for manual expenses. */
    CASH,

    /** UPI, including UPI Lite. */
    UPI,

    /** A credit or debit card. */
    CARD,

    /** Net banking, IMPS, NEFT, RTGS, cheque or autopay from a bank account. */
    BANK_TRANSFER,

    /** A wallet such as Amazon Pay or Paytm. */
    WALLET,

    /** An ATM withdrawal. */
    ATM,

    /** Not known. */
    OTHER,
    ;

    /** Helpers for turning parser values into payment methods. */
    companion object {
        /** How a payment was made, from the channel the parser read. */
        fun from(channel: Channel): PaidWith = when (channel) {
            Channel.UPI -> UPI
            Channel.CARD -> CARD
            Channel.NET_BANKING, Channel.IMPS, Channel.NEFT, Channel.RTGS, Channel.AUTOPAY, Channel.CHEQUE ->
                BANK_TRANSFER
            Channel.WALLET -> WALLET
            Channel.ATM -> ATM
            Channel.UNKNOWN -> OTHER
        }
    }
}

/**
 * An [Expense] with the [Account] it was paid from, for screens that show "HDFC card ••4521", and the person's own
 * category it is in, for screens that show its name and icon.
 *
 * @param expense the expense.
 * @param account its account, or null when it has none.
 * @param customCategory the person's own category ([Expense.customCategoryId]), or null for a built-in one.
 */
data class ExpenseWithAccount(
    @Embedded val expense: Expense,
    @Relation(parentColumn = "accountId", entityColumn = "id") val account: Account?,
    @Relation(parentColumn = "customCategoryId", entityColumn = "id") val customCategory: CustomCategory? = null,
)

/**
 * The expenses of one day of a month, newest first.
 *
 * @param date the day in the phone's time zone.
 * @param expenses every ADDED expense of that day, debits and credits.
 * @param spentMinor what counts as spent that day: the person's share of ADDED rupee debits, in paise.
 */
data class DayExpenses(
    val date: LocalDate,
    val expenses: List<ExpenseWithAccount>,
    val spentMinor: Long,
)

/**
 * What one category adds up to in a month.
 *
 * @param category the category; [Category.OTHER] for one of the person's own.
 * @param count how many counted expenses it has.
 * @param totalMinor the person's share of them, in paise.
 * @param custom the person's own category these are in, or null for the built-in [category]. Each own category is a
 * total of its own, apart from Other.
 */
data class CategoryTotal(
    val category: Category,
    val count: Int,
    val totalMinor: Long,
    @Embedded(prefix = "custom_") val custom: CustomCategory? = null,
)

/**
 * Who was paid, or who paid in, as the app shows it: the name the SMS prints, else the UPI ID it prints. Null when
 * the SMS names neither.
 */
val Expense.payee: String?
    get() = counterparty ?: counterpartyVpa

/**
 * One of the person's own payments as "Change the others too?" on Expense detail reads it (v0.3.3 76 to 78;
 * [com.expenses.app.data.db.ExpenseDao.ownPaymentsBefore]): who was paid and the category it is in. Never the SMS text.
 *
 * @param id the payment.
 * @param counterparty the name the SMS printed or the person typed, or null.
 * @param counterpartyVpa the UPI ID the SMS printed, or null.
 * @param category its built-in category; Other for one of the person's own.
 * @param customCategoryId the person's own category it is in, or null.
 * @param groupExpenseId the group expense it is split as, or null.
 */
data class OwnPayment(
    val id: Long,
    val counterparty: String?,
    val counterpartyVpa: String?,
    val category: Category,
    val customCategoryId: Long?,
    val groupExpenseId: String?,
) {
    /** Who was paid, as the app shows it: the name, else the UPI ID ([Expense.payee]). */
    val payee: String? get() = counterparty ?: counterpartyVpa

    /** The category as one value ([Expense.categoryChoice]). */
    val categoryChoice: CategoryChoice
        get() = if (customCategoryId != null) CategoryChoice.custom(customCategoryId) else CategoryChoice(category)
}

/**
 * A personal row shared as a family expense ([com.expenses.app.data.db.ExpenseDao.observeFamilyLinks]).
 *
 * @param id the personal row.
 * @param familyExpenseId the family expense it is shared as.
 */
data class FamilyLink(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "familyExpenseId") val familyExpenseId: String,
)
