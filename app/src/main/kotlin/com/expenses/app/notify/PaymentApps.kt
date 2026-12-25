package com.expenses.app.notify

import android.content.pm.PackageManager
import androidx.annotation.StringRes
import com.expenses.app.R
import com.expenses.app.data.model.Expense
import com.expenses.parser.AppKind
import com.expenses.parser.Banks
import com.expenses.parser.KnownApp

/**
 * One app whose notifications SumBuddy may read for payments (1.0.0). The name is
 * SumBuddy's own, never read from the other app.
 *
 * @param packageName the app's package, the only thing of a notification read before it is known to be listed.
 * @param kind what the app is: an email app, a payment app or a bank's app. The parser reads each kind its own way.
 * @param bankHint the bank of a bank app, one of [Banks]'s names ("ICICI Bank"); null for email and payment apps.
 * @param name the app's name as shown ("Google Pay").
 * @param from the words for one of its notifications after "From" and in "Read from": "a Google Pay notification".
 * @param knownAs which app's word for word known alerts it may post ([com.expenses.parser.ParsedPayment.plain]); empty
 * for an app of which none is known, so nothing it says is acted on without the person.
 */
class PaymentApp(
    val packageName: String,
    val kind: AppKind,
    val bankHint: String?,
    @StringRes val name: Int,
    @StringRes val from: Int,
    val knownAs: Set<KnownApp> = emptySet(),
) {
    override fun toString(): String = "PaymentApp($packageName)"
}

/**
 * The listed apps, in the order they are shown (the order of the settings screen and of its "Also reads" line).
 *
 * The package names were believed right when written and must be checked on a real phone (`adb shell pm list
 * packages`); a wrong one simply never matches. The manifest's `<queries>` lists the same packages, so the app can
 * tell which are installed on Android 11 and later.
 */
object PaymentApps {
    /** Gmail: bank alert emails. */
    const val GMAIL = "com.google.android.gm"

    /** Outlook: bank alert emails. */
    const val OUTLOOK = "com.microsoft.office.outlook"

    /** Every listed app, in the order they are shown. */
    val ALL: List<PaymentApp> = listOf(
        PaymentApp(GMAIL, AppKind.EMAIL, null, R.string.paynotif_app_gmail, R.string.paynotif_from_gmail),
        PaymentApp(OUTLOOK, AppKind.EMAIL, null, R.string.paynotif_app_outlook, R.string.paynotif_from_outlook),
        PaymentApp(
            "com.google.android.apps.nbu.paisa.user", AppKind.PAYMENT_APP, null,
            R.string.paynotif_app_google_pay, R.string.paynotif_from_google_pay, setOf(KnownApp.GOOGLE_PAY),
        ),
        PaymentApp(
            "com.phonepe.app", AppKind.PAYMENT_APP, null,
            R.string.paynotif_app_phonepe, R.string.paynotif_from_phonepe, setOf(KnownApp.PHONEPE),
        ),
        PaymentApp("net.one97.paytm", AppKind.PAYMENT_APP, null, R.string.paynotif_app_paytm, R.string.paynotif_from_paytm),
        PaymentApp(
            "in.org.npci.upiapp", AppKind.PAYMENT_APP, null,
            R.string.paynotif_app_bhim, R.string.paynotif_from_bhim, setOf(KnownApp.BHIM),
        ),
        PaymentApp(
            "in.amazon.mShop.android.shopping", AppKind.PAYMENT_APP, null,
            R.string.paynotif_app_amazon, R.string.paynotif_from_amazon,
        ),
        PaymentApp("com.dreamplug.androidapp", AppKind.PAYMENT_APP, null, R.string.paynotif_app_cred, R.string.paynotif_from_cred),
        PaymentApp(
            "com.csam.icici.bank.imobile", AppKind.BANK_APP, Banks.ICICI,
            R.string.paynotif_app_icici, R.string.paynotif_from_icici,
        ),
        PaymentApp("com.snapwork.hdfc", AppKind.BANK_APP, Banks.HDFC, R.string.paynotif_app_hdfc, R.string.paynotif_from_hdfc),
        PaymentApp("com.sbi.lotusintouch", AppKind.BANK_APP, Banks.SBI, R.string.paynotif_app_sbi, R.string.paynotif_from_sbi),
        PaymentApp("com.msf.kbank.mobile", AppKind.BANK_APP, Banks.KOTAK, R.string.paynotif_app_kotak, R.string.paynotif_from_kotak),
        PaymentApp("com.axis.mobile", AppKind.BANK_APP, Banks.AXIS, R.string.paynotif_app_axis, R.string.paynotif_from_axis),
    )

    /**
     * Every app read in this build: [ALL], and in debug builds only the shell's test notifications ("Test (debug
     * build)", `adb shell cmd notification post`). Release builds read [ALL] alone
     * (`src/release`'s [debugPaymentApps] is empty).
     */
    val LISTED: List<PaymentApp> = ALL + debugPaymentApps

    private val byPackage: Map<String, PaymentApp> = LISTED.associateBy { it.packageName }

    /**
     * The listed app with [packageName], or null for every other app (SumBuddy's own notifications included). In debug
     * builds the shell's test app too ([LISTED]).
     */
    fun of(packageName: String?): PaymentApp? = packageName?.let(byPackage::get)

    /**
     * True when [expense] was read from an email app's notification (Gmail, Outlook). Anyone can send an email whose
     * name and text say "HDFC Bank", so the screens never offer "Every time" for its payer. What may act by itself is
     * asked of [com.expenses.app.ingest.IngestResult.actsAlone], never of this: no email does, and no alert but a plain one.
     */
    fun readFromEmail(expense: Expense): Boolean = of(expense.notificationApp)?.kind == AppKind.EMAIL

    /**
     * The listed apps on this phone, in the order shown (in debug builds the shell's test app last): installed and enabled.
     * Read each time it is asked (cheap), so an app installed later shows at once. Nothing of the apps is read but
     * whether they are there.
     */
    fun found(packages: PackageManager): List<PaymentApp> = LISTED.filter { isFound(packages, it.packageName) }

    /** True when [packageName] is installed and enabled on this phone. */
    fun isFound(packages: PackageManager, packageName: String): Boolean = try {
        @Suppress("DEPRECATION") // The flags overload needs API 33; this one reads the same.
        packages.getApplicationInfo(packageName, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
