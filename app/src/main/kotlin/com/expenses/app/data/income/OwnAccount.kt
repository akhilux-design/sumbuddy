package com.expenses.app.data.income

import com.expenses.app.ui.format.PayeeKinds

/**
 * Money the person moved from an account of their own (1.0.0 part I, build/keep/v1.0.0/spec-I.md b2, edge 12): it is
 * never income by itself, whatever its message says. All the app can tell it by is the payer's name. Read by the SMS
 * reader and the update pass ([MoneyInRead.ownAccount]) and by the Count as income sheet's line "This looks like money
 * from your own account."
 */
object OwnAccount {
    /** The first name in [userName], the name the person gave on Your name, or null when it holds none. */
    fun firstNameOf(userName: String?): String? = userName?.trim()?.substringBefore(' ')?.takeIf { it.isNotBlank() }

    /**
     * Whether [payer] (with the UPI ID [vpa]) looks like the person's own account: the name holds their first name
     * ([firstName]) as a whole word, whatever the case ("ARJUN SHARMA" for Arjun; never "Arjunan Stores"). Never a
     * shop's or company's name ([PayeeKinds.nameIsShopOrCompany]): "Arjun Infotech Pvt Ltd" pays Arjun a salary. False
     * without a payer or a first name of at least two letters.
     */
    fun looksLike(payer: String?, vpa: String?, firstName: String?): Boolean {
        val first = firstName?.trim()?.lowercase()?.takeIf { it.length >= 2 } ?: return false
        val name = payer?.takeIf { it.isNotBlank() } ?: return false
        return first in name.lowercase().split(NOT_A_LETTER) && !PayeeKinds.nameIsShopOrCompany(name, vpa)
    }

    private val NOT_A_LETTER = Regex("[^\\p{L}]+")
}
