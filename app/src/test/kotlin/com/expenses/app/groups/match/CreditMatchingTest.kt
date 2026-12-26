package com.expenses.app.groups.match

import com.expenses.app.groups.data.GroupKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which friend money received may be from (docs/server.md 9.5). Plain data: no database. */
class CreditMatchingTest {
    private fun transfer(group: String, member: String, name: String, amount: Long, key: String, upi: String? = null) =
        OwedTransfer(group, GroupKind.GROUP, "Group $group", "me-$group", member, name, key, upi, amount)

    private val rahul = OwingFriend(
        "rahul",
        "Rahul Mehta",
        listOf(transfer("g1", "r1", "Rahul Mehta", 120_000, "rahul", "rahul@okhdfc"), transfer("g2", "r2", "Rahul Mehta", 80_000, "rahul")),
    )
    private val priya = OwingFriend("priya", "Priya", listOf(transfer("g1", "p1", "Priya", 120_000, "priya")))

    @Test fun theFirstNameIsAWordOfTheSmsName() {
        assertTrue(CreditMatching.nameMatches(rahul, "RAHUL M", null))
        assertTrue(CreditMatching.nameMatches(rahul, "Mr Rahul Mehta", null))
        assertFalse(CreditMatching.nameMatches(rahul, "RAHULKUMAR", null))
        assertFalse(CreditMatching.nameMatches(rahul, "MEHTA ENTERPRISES", null))
        assertFalse(CreditMatching.nameMatches(rahul, null, null))
    }

    @Test fun theFriendsUpiIdOrItsNamePartMatches() {
        assertTrue(CreditMatching.nameMatches(rahul, null, "RAHUL@OKHDFC"))
        assertTrue(CreditMatching.nameMatches(rahul, "UPI CREDIT", "rahul.mehta@okaxis"))
        assertFalse(CreditMatching.nameMatches(rahul, "UPI CREDIT", "9000000001@ybl"))
    }

    @Test fun everythingOwedOrOneGroupsAmountMakesACandidate() {
        val all = CreditMatching.match(200_000, "Rahul Mehta", null, listOf(priya, rahul))
        assertEquals(CreditMatch.Clear(rahul), all)
        val one = CreditMatching.match(80_000, "Rahul", null, listOf(priya, rahul)) as CreditMatch.Clear
        assertEquals(listOf("g2"), one.friend.transfers.map { it.groupId })
        assertEquals(CreditMatch.None, CreditMatching.match(50_000, "Rahul", null, listOf(priya, rahul)))
        assertEquals(CreditMatch.None, CreditMatching.match(0, "Rahul", null, listOf(priya, rahul)))
    }

    /**
     * An alert prints the name the payer has in the app, and a sentence can stand in its place. Only the name the person knows the
     * friend by settles, whole, with a title or an initial of theirs: every other word asks, whatever it is.
     */
    @Test fun anAlertsNameMustBeTheFriendsOwn() {
        fun alert(name: String?, vpa: String? = null, of: OwingFriend = rahul) =
            CreditMatching.match(200_000, name, vpa, listOf(priya, of), wholeName = true)
        val known = rahul.copy(transfers = rahul.transfers.map { it.copy(name = "Rahul Mehta", upiId = "rahul@okaxis") })
        for (name in listOf("Rahul", "RAHUL MEHTA", "Mr Rahul Mehta", "Rahul M", "M. Rahul", "MEHTA RAHUL")) assertEquals(name, CreditMatch.Clear(known), alert(name, of = known))
        val others = listOf(
            "Rahul Unsuccessfully", "Rahul Supposedly", "Rahul Falsely", "Rahul Allegedly", "Rahul Partly", "Rahul Reportedly", "Rahul Possibly", "Rahul Attempted",
            "Rahul Offered", "Rahul Via Priya", "Rahul Apparently", "Rahul Denies", "Rahul Undone", "Rahul Void", "Rahul Incomplete", "Rahul Draft", "Rahul Fraud",
            "Rahul Through Priya", "Last November Rahul", "Sunita Rahul", "Dr Asha Rahul Shah", "RAHULKUMAR", "Rahul Menon", "Mehta", null,
            // An initial is one of their other words, not the first name's own letter and not another's.
            "RAHUL S", "K. Rahul", "Rahul R", "Rahul M S",
        )
        for (name in others) assertTrue("$name", alert(name, of = known) is CreditMatch.Ask)
        // A UPI ID is one person's, and a friend known by a first name alone is not known by another.
        assertEquals(CreditMatch.Clear(known), alert("R K TRADERS", "RAHUL@OKAXIS", of = known))
        val first = rahul.copy(name = "Rahul", transfers = rahul.transfers.map { it.copy(name = "Rahul", upiId = null) })
        assertEquals(CreditMatch.Clear(first), alert("Rahul", of = first))
        assertTrue(alert("Rahul Mehta", of = first) is CreditMatch.Ask)
        // The bank's SMS is matched as before, by the first name among its words.
        for (name in listOf("MEHTA RAHUL", "RAHUL MENON")) assertEquals(name, CreditMatch.Clear(rahul), CreditMatching.match(200_000, name, null, listOf(priya, rahul)))
    }

    @Test fun anInitialOfASavedNameIsReadToo() {
        fun alert(name: String, saved: String): CreditMatch {
            val of = rahul.copy(name = saved, transfers = rahul.transfers.map { it.copy(name = saved, upiId = null) })
            return CreditMatching.match(200_000, name, null, listOf(priya, of), wholeName = true)
        }
        for ((name, saved) in listOf("S KUMAR" to "S Kumar", "KUMAR" to "S Kumar", "A P J KALAM" to "A P J Kalam", "RAMESH K V" to "Ramesh Venkat Krishna")) {
            assertTrue("$name for $saved", alert(name, saved) is CreditMatch.Clear)
        }
        for ((name, saved) in listOf("R KUMAR" to "S Kumar", "RAHUL S" to "Rahul", "RAMESH K K" to "Suresh Kumar", "S" to "S")) {
            assertTrue("$name for $saved", alert(name, saved) is CreditMatch.Ask)
        }
    }

    @Test fun twoCandidatesClearOnlyTheOneNamed() {
        val named = CreditMatching.match(120_000, "PRIYA SHARMA", null, listOf(priya, rahul))
        assertEquals(CreditMatch.Clear(priya), named)
        val unclear = CreditMatching.match(120_000, "IMPS 1234", null, listOf(priya, rahul))
        assertTrue(unclear is CreditMatch.Ask)
    }
}
