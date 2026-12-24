package com.expenses.app.ui.screens.lend

import com.expenses.app.data.model.Expense
import com.expenses.app.lend.LendMath
import com.expenses.app.lend.LendPerson
import com.expenses.app.lend.LoanDirection
import com.expenses.app.lend.PersonChoice
import com.expenses.app.lend.PickerPerson
import com.expenses.app.lend.PickerSource
import com.expenses.app.lend.lendAvatarColors
import com.expenses.app.lend.newLendAvatarColor
import com.expenses.app.ui.components.AvatarColors

/**
 * The rules of the person picker (spec b9), shared by Lent to a friend, Add a loan and Edit loan: which row is chosen,
 * what typing does and who the choice is. Rows are told apart by a key ([pickerKeyOf]); the typed new person is
 * [NEW_PERSON_KEY]. Pure: the ViewModels keep the query and the chosen key, and read the people once.
 */
internal object PickerChoices {
    /** The key of the new person typed in the Name field. */
    const val NEW_PERSON_KEY = "new"

    /** The key of a picker row: the person lent to before, or the group friend. */
    fun pickerKeyOf(person: PickerPerson): String = when (val choice = person.choice) {
        is PersonChoice.Existing -> keyOfPerson(choice.personId)
        is PersonChoice.Known -> "k:${choice.key}"
        is PersonChoice.Typed -> "t:${choice.name.lowercase()}"
    }

    /** The key of someone lent to before ([LendPerson.id]). */
    fun keyOfPerson(personId: Long): String = "p:$personId"

    /**
     * Who is chosen after the Name field changed to [text]: a name equal (trimmed, ignoring case) to a listed person's
     * chooses them; any other name is the new person; a blank field keeps a listed person chosen, and nobody when the
     * new person was.
     */
    fun chosenAfterTyping(listed: List<PickerPerson>, text: String, chosenKey: String?): String? {
        val name = text.trim()
        val same = listed.firstOrNull { it.name.trim().equals(name, ignoreCase = true) || it.shortName.equals(name, ignoreCase = true) }
        return when {
            name.isEmpty() -> chosenKey.takeUnless { it == NEW_PERSON_KEY }
            same != null -> pickerKeyOf(same)
            else -> NEW_PERSON_KEY
        }
    }

    /** Who [chosenKey] is, as the repository takes it (the new person is the typed [query]); null for nobody. */
    fun choiceOf(listed: List<PickerPerson>, query: String, chosenKey: String?): PersonChoice? = when (chosenKey) {
        null -> null
        NEW_PERSON_KEY -> LendMath.cleanName(query)?.let { PersonChoice.Typed(it) }
        else -> listed.firstOrNull { pickerKeyOf(it) == chosenKey }?.choice
    }

    /**
     * The picker as it shows: the people of [listed] whose name holds the typed [query] (all with nothing typed), each
     * with its avatar and line; "Add “Sneha”" for a typed name nobody listed has; the line to type a name when nobody
     * is listed at all.
     *
     * @param lentTo everyone lent to, in the order first lent to (their avatar colours follow it).
     * @param colors the avatar colours of the person's groups.
     * @param currency 1.0.0: the currency [listed] was read in, for "₹6,500 still to come back".
     * @param direction 1.0.0 (spec-E.md b5): the side the picker is for, which words each row's line ([lineOf]).
     * @param nameOnMoneyIn 1.0.0: the name cleaned from the money in (E 103): a typed new name equal to it says "Name on
     * the money in".
     */
    fun stateOf(
        listed: List<PickerPerson>,
        query: String,
        chosenKey: String?,
        lentTo: List<LendPerson>,
        colors: AvatarColors,
        currency: String = Expense.INR,
        direction: LoanDirection = LoanDirection.LENT,
        nameOnMoneyIn: String? = null,
    ): PersonPickerState {
        val avatars = lendAvatarColors(lentTo, colors)
        val name = query.trim()
        val shown = if (name.isEmpty()) listed else listed.filter { it.name.contains(name, ignoreCase = true) }
        val same = listed.any { it.name.trim().equals(name, ignoreCase = true) || it.shortName.equals(name, ignoreCase = true) }
        return PersonPickerState(
            query = query,
            rows = shown.map { person ->
                val choice = person.choice
                PickerRow(
                    key = pickerKeyOf(person),
                    name = person.shortName,
                    initial = initialOf(person.name),
                    avatarColor = when (choice) {
                        is PersonChoice.Existing -> avatars[choice.personId] ?: newLendAvatarColor(null, lentTo, colors)
                        is PersonChoice.Known -> newLendAvatarColor(choice.key, lentTo, colors)
                        is PersonChoice.Typed -> newLendAvatarColor(null, lentTo, colors)
                    },
                    line = lineOf(person, direction, currency),
                    chosen = pickerKeyOf(person) == chosenKey,
                )
            },
            newName = name.takeIf { it.isNotEmpty() && !same },
            newChosen = chosenKey == NEW_PERSON_KEY && name.isNotEmpty() && !same,
            nobodyYet = listed.isEmpty() && name.isEmpty(),
            newFromMoneyIn = nameOnMoneyIn != null && name.equals(nameOnMoneyIn.trim(), ignoreCase = true),
        )
    }

    /**
     * The line under [person] on the [direction] side (spec-E.md b5, b11): the match first, then a group friend; on the
     * Lent side what is still to come back from people lent to and "Borrowed from before" for people only borrowed from
     * (never their borrowed figure); on the Borrowed side what is still to give back and "Lent to before".
     *
     * "Paid back everything" and "Gave back everything" mean in every currency: with nothing out in [currency] but
     * something in another one, the line is "Lent to before" or "Borrowed from before" (W14 review, BW14a-12).
     */
    fun lineOf(person: PickerPerson, direction: LoanDirection, currency: String): PickerLine {
        val lent = direction == LoanDirection.LENT
        return when {
            person.matchesPayment -> if (lent) PickerLine.MatchesPayment else PickerLine.MatchesMoneyIn
            person.source == PickerSource.GROUP -> PickerLine.FromGroups
            lent && person.source == PickerSource.BORROWED_BEFORE -> PickerLine.BorrowedBefore
            !lent && person.source == PickerSource.LENT_BEFORE -> PickerLine.LentBefore
            lent && person.outMinor > 0 -> PickerLine.StillOut(person.outMinor, currency)
            lent -> if (person.outInAnotherCurrency) PickerLine.LentBefore else PickerLine.PaidBack
            person.outMinor > 0 -> PickerLine.StillToGiveBack(person.outMinor, currency)
            else -> if (person.outInAnotherCurrency) PickerLine.BorrowedBefore else PickerLine.GaveBack
        }
    }
}
