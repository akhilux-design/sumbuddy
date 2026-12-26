package com.expenses.parser

/** One SMS as read from the phone. Nothing here is ever sent off the device. */
data class SmsMessage(
    /** Sender header exactly as the phone shows it, for example "VM-HDFCBK" or "JD-SBIINB-S". */
    val sender: String,
    val body: String,
    val receivedAtMillis: Long,
)

/** The kind of a listed app whose notifications are read (1.0.0). */
enum class AppKind {
    /** Gmail, Outlook: read only when a bank sent the email ([Banks.fromEmailSender]). */
    EMAIL,

    /** Google Pay, PhonePe, Paytm, BHIM, Amazon Pay, CRED: never a bank by itself. */
    PAYMENT_APP,

    /** A bank's own app: its bank is [AppNotification.bankHint]. */
    BANK_APP,
}

/**
 * A payment app whose payment alerts are known word for word ([PlainForms]). Paytm, CRED, Amazon Pay and the banks' apps are
 * not among them: nobody has shown the exact words they post.
 */
enum class KnownApp { GOOGLE_PAY, PHONEPE, BHIM }

/**
 * One notification of a listed app, as read in memory by the app's listener. Nothing here is stored, logged or sent
 * off the device; only what [NotificationParser.parse] gives is kept.
 */
data class AppNotification(
    val kind: AppKind,
    /** The bank of a bank app, one of [Banks]'s names ("ICICI Bank"); null for email and payment apps. */
    val bankHint: String?,
    /** The notification's title: the sender's name for an email, often the payment itself for a payment app. */
    val title: String,
    /** The big text, else the text, then the text lines joined with new lines. Blank lines separate paragraphs. */
    val text: String,
    /** When the app posted it, epoch millis. */
    val postedAtMillis: Long,
    /**
     * The known apps this one is: at most one, by its package. Empty for every other app, whose alerts are never plain
     * ([ParsedPayment.plain]). Only the test app of a debug build is all of them.
     */
    val knownAs: Set<KnownApp> = emptySet(),
    /**
     * What else it shows that neither [title] nor [text] repeats, a line each: the ordinary text when there is a big text too,
     * and the line beside the app's name. It is never read as a payment. With it an alert is not plain, and one that says there that
     * the payment failed or waits is none.
     */
    val alsoShown: String = "",
) {
    /** Leaves the title and text out, so a stray log line or crash report cannot carry them. */
    override fun toString(): String = "AppNotification(kind=$kind, bankHint=$bankHint, postedAtMillis=$postedAtMillis)"
}

enum class Direction { DEBIT, CREDIT }

enum class Channel { UPI, CARD, NET_BANKING, IMPS, NEFT, RTGS, ATM, WALLET, AUTOPAY, CHEQUE, UNKNOWN }

/**
 * What a money in says it is, from its words (1.0.0). A hint only: the app
 * reads it when it stores the payment and never stores it. Only money in gets one; a debit never does, whatever it says
 * ("salary" paid to staff).
 */
enum class MoneyInKind {
    /** "salary", "SLRY", "payroll", only in a message with no word of another kind; not "salary advance" nor a salary account. */
    SALARY,

    /** "Int.Pd", "interest". */
    INTEREST,

    /** "refund", "refunded". */
    REFUND,

    /** "cashback", "cash back". */
    CASHBACK,

    /** "reversal", "reversed". */
    REVERSAL,

    /** A loan paid out: "disbursed", "disbursal", "disbursement", "salary advance", "loan". */
    LOAN,
}

enum class InstrumentType { BANK_ACCOUNT, CREDIT_CARD, DEBIT_CARD, WALLET, UNKNOWN }

/** HIGH: amount, direction and instrument were read cleanly. LOW: something was guessed, so the app asks the user to check. */
enum class Confidence { HIGH, LOW }

/** Why a message is not treated as a payment. */
enum class SkipReason {
    /** One-time passwords and verification codes. Never stored. */
    OTP,
    /** Offers, loans, marketing. */
    PROMOTION,
    /** A payment that failed, was declined or was reversed in the same message. */
    FAILED,
    /** A collect request or mandate request that has not been paid. */
    REQUEST,
    /**
     * Money moved between the user's own places: a UPI Lite top-up, money added to the user's own wallet, or a
     * UPI Lite balance moved back to the bank. Not spending; the spends made from UPI Lite or the wallet are counted.
     */
    SELF_TRANSFER,
    /**
     * A biller, merchant or insurer confirming it received the user's payment (a bill, recharge, premium or order).
     * The bank's own SMS for the same payment is the one counted.
     */
    BILLER_RECEIPT,
    /**
     * Not money: points, coins, miles or a store voucher. Closed rule ([RealMoney]): only money in, from a sender that
     * is not a bank ([SmsParser.isFromBank]), whose amount is labelled as points in the words right after it: "Rs.200
     * loyalty points have been credited", "Rs 100 credited as NeuCoins". Debits and everything a bank sends are read as
     * payments, whatever they say about points. Also a message that prints no money amount and moves only points ("500
     * SuperCoins credited"), which would otherwise be unreadable.
     */
    REWARD_POINTS,
    /** Balance or statement information with no single payment. */
    BALANCE_INFO,
    /** A payment that will happen later (for example "will be debited on"). */
    UPCOMING,
    /** Sender is a person or an unknown header, or the text is not about money. */
    NOT_FINANCIAL,
}

data class ParsedPayment(
    val direction: Direction,
    /** Amount in paise (1 rupee = 100). Always positive. */
    val amountMinor: Long,
    val currency: String = "INR",
    /** Merchant or person, cleaned for display ("Swiggy", "Rahul Sharma"). Null when the message does not say. */
    val counterparty: String?,
    /** UPI address of the other side when present ("swiggy@icici"). */
    val vpa: String?,
    /** Bank or card issuer for display ("HDFC Bank"). Null if it cannot be worked out. */
    val bank: String?,
    val instrumentType: InstrumentType,
    /** Last digits of the account or card as printed (usually 4). */
    val instrumentLast4: String?,
    val channel: Channel,
    /** UPI reference, transaction id or similar. Used to avoid adding the same payment twice. */
    val referenceId: String?,
    /** Balance after the payment, in paise, when the message states it. */
    val balanceMinor: Long?,
    /**
     * Time of the payment if an SMS states a date; otherwise null and the app uses the SMS time. Always set for a
     * notification ([NotificationParser]): the printed date and time, or the post time.
     */
    val occurredAtMillis: Long?,
    val confidence: Confidence,
    /**
     * The last digits of the credit card this debit pays the bill of, when a bank account's debit says so ("towards
     * CC payment of card XX9012", "BBPS bill payment of Credit Card XX5566"). Null for every other payment, card
     * spends included.
     */
    val paysCardLast4: String? = null,
    /** What this money in says it is ([MoneyInKind]); null for every debit and for money in that says none of it. */
    val moneyIn: MoneyInKind? = null,
    /**
     * True when this debit pays a credit card's bill: with the card's digits ([paysCardLast4]), or without them in a
     * notification ("₹12,345 paid towards your HDFC credit card bill").
     */
    val paysCardBill: Boolean = paysCardLast4 != null,
    /**
     * True when it is sure what the message says, so the payment may do something by itself: settle a friend's debt or a
     * started Pay by UPI, be split by "Do this every time", count as income. So for every SMS that is read, as before 1.0.0,
     * and for a payment app's alert that is one of the known forms, word for word ([PlainForms]). Every other notification
     * that reads as a payment is listed, and waits or asks.
     */
    val plain: Boolean = false,
)

/** A credit card bill or statement notice. Shown in the card bill view and used for reminders. */
data class ParsedCardBill(
    val bank: String?,
    val cardLast4: String?,
    val totalDueMinor: Long,
    val minimumDueMinor: Long?,
    /** Due date at local midnight, epoch millis. */
    val dueDateMillis: Long?,
)

sealed interface ParseResult {
    data class Payment(val payment: ParsedPayment) : ParseResult
    data class CardBill(val bill: ParsedCardBill) : ParseResult
    data class Skipped(val reason: SkipReason) : ParseResult
    /** Looks like a payment but could not be read. The app lists it under "Needs review". */
    data class Unreadable(val hint: String?) : ParseResult
}
