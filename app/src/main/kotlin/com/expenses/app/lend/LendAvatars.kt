package com.expenses.app.lend

import com.expenses.app.ui.components.AvatarColor
import com.expenses.app.ui.components.AvatarColors
import com.expenses.app.ui.components.personAvatarColor

/**
 * The avatar colour of everyone lent to (spec b9), by [LendPerson.id]: the colour the person has in Groups when a group
 * on this phone knows their key ([groupColors]); otherwise green, pink, blue, orange, yellow, then green again, in the
 * order the people outside groups were first lent to ([people] must be in that order,
 * [LendRepository.observePeopleByFirstLent]).
 */
fun lendAvatarColors(people: List<LendPerson>, groupColors: AvatarColors): Map<Long, AvatarColor> {
    var next = 0
    return people.associate { person ->
        person.id to if (groupColors.knows(person.personKey)) groupColors.ofPerson(person.personKey) else personAvatarColor(next++)
    }
}

/**
 * The colour a person not lent to yet would get: a group friend's colour in Groups, else the next colour after the
 * [people] already lent to who are outside groups.
 */
fun newLendAvatarColor(personKey: String?, people: List<LendPerson>, groupColors: AvatarColors): AvatarColor =
    if (personKey != null && groupColors.knows(personKey)) {
        groupColors.ofPerson(personKey)
    } else {
        personAvatarColor(people.count { !groupColors.knows(it.personKey) })
    }
