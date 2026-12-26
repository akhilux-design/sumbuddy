package com.expenses.app.groups.match

import androidx.room.ColumnInfo
import androidx.room.Embedded
import com.expenses.app.data.model.Expense
import com.expenses.app.groups.data.GroupDetail
import com.expenses.app.groups.data.GroupKind
import com.expenses.app.groups.data.GroupsRepository
import com.expenses.app.groups.data.LoadState
import com.expenses.app.groups.data.MemberEntity
import com.expenses.app.groups.data.personKeyOf
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

/**
 * What one friend owes the person in one group: the transfer between them there (docs/server.md 6.4).
 *
 * @param groupId the group.
 * @param groupKind a named group or a direct split.
 * @param groupName the group's name; for a direct split, the friend's name.
 * @param myMemberId the person's member in that group (who receives).
 * @param memberId the friend's member in that group (who pays).
 * @param name the friend's name in that group.
 * @param personKey the friend across groups (`personKeyOf`, the same key as `FriendBalance.key`).
 * @param upiId the friend's UPI ID, or null.
 * @param amountMinor what they owe there, in paise; always above 0.
 * @param phone the friend's phone number in that group, or null.
 */
data class OwedTransfer(
    val groupId: String,
    val groupKind: GroupKind,
    val groupName: String,
    val myMemberId: String,
    val memberId: String,
    val name: String,
    val personKey: String,
    val upiId: String?,
    val amountMinor: Long,
    val phone: String? = null,
)

/**
 * A friend who owes the person, with what they owe in each group.
 *
 * @param key the friend across groups (see [OwedTransfer.personKey]).
 * @param name the friend's name.
 * @param transfers what they owe, one per group, largest first.
 */
data class OwingFriend(val key: String, val name: String, val transfers: List<OwedTransfer>) {
    /** Everything they owe the person, over every group listed. */
    val totalMinor: Long get() = transfers.sumOf { it.amountMinor }

    /**
     * Every key this friend may be known by elsewhere: [key], and the phone number, which was the key until they joined
     * (`personKeyOf`).
     */
    val keys: Set<String> get() = setOf(key) + transfers.mapNotNull { it.phone }

    /** The friend's name in each group. */
    val names: Set<String> get() = setOf(name) + transfers.map { it.name }

    /** The group with the largest transfer: the one an "All square" link names. */
    val largest: OwedTransfer get() = transfers.first()
}

/**
 * A settle-up paid to the person that is recorded on this phone, by either of the two (1.0.0 part I, W10 review,
 * BW10-10).
 *
 * @param member who paid it, as they are in its group.
 * @param amountMinor its amount in paise.
 * @param day the day it is dated.
 */
data class SettledUp(
    @Embedded val member: MemberEntity,
    @ColumnInfo(name = "settledMinor") val amountMinor: Long,
    @ColumnInfo(name = "settledOn") val day: LocalDate,
)

/** What a money-received SMS is to the person's balances (docs/server.md 9.5; design 03-getting-paid-back/02, 03). */
sealed interface CreditMatch {
    /** No friend owes exactly that amount. */
    data object None : CreditMatch

    /** One friend owes exactly that amount and the SMS names them: the balance clears at once ("All square"). */
    data class Clear(val friend: OwingFriend) : CreditMatch

    /** A friend owes exactly that amount but the name on the SMS was unclear: "Was this Rahul paying you back?". */
    data class Ask(val friend: OwingFriend) : CreditMatch
}

/**
 * Matching money received to what friends owe, on this phone only. Nothing here reads or keeps SMS text: only the
 * amount, the counterparty name and UPI ID the parser already took from it.
 */
object CreditMatching {
    private val WORD_SPLIT = Regex("[^\\p{L}\\p{N}]+")
    private const val MIN_WORD = 2

    /** Between the words of a whole name ([isTheirName]); the vowel signs of a script that has them belong to the word. */
    private val NAME_SPLIT = Regex("[^\\p{L}\\p{M}\\p{N}]+")

    /** One letter that stands for a name ("Rahul M", "K Rahul"). A one-letter word of a script without capitals says something. */
    private val INITIAL = Regex("\\p{Ll}")

    /** What may stand before a name. */
    private val TITLES = setOf("mr", "mrs", "ms", "miss", "dr", "md", "shri", "sri", "smt", "kumari", "prof")

    /**
     * The friends who owe the person, from [groups]: every member other than the person whose transfer to the
     * person is above 0, put together across groups by [OwedTransfer.personKey]. Groups whose data is still loading
     * are left out, as their balances are not known yet, and so is a family (nobody owes anybody there,
     * docs/family.md 8.2). Sorted by name, then key, so the result is the same each time.
     */
    fun owingFriends(groups: List<GroupDetail>): List<OwingFriend> {
        val transfers = groups.filter { it.load != LoadState.LOADING && it.group.kind != GroupKind.FAMILY }.flatMap { detail ->
            detail.members.filter { !it.isMe && it.pairMinor > 0 }.map { balance ->
                val member = balance.member
                OwedTransfer(
                    groupId = detail.group.id,
                    groupKind = detail.group.kind,
                    groupName = detail.name,
                    myMemberId = detail.group.myMemberId,
                    memberId = member.id,
                    name = member.name,
                    personKey = personKeyOf(member),
                    upiId = member.upiId,
                    amountMinor = balance.pairMinor,
                    phone = member.phone,
                )
            }
        }
        return transfers.groupBy { it.personKey }
            .map { (key, list) ->
                val sorted = list.sortedWith(compareByDescending<OwedTransfer> { it.amountMinor }.thenBy { it.groupId })
                OwingFriend(key, sorted.first().name, sorted)
            }
            .sortedWith(compareBy<OwingFriend> { it.name.lowercase() }.thenBy { it.key })
    }

    /**
     * Whether money in of [amountMinor] from [counterparty] (the name the SMS prints) or [counterpartyVpa] (the UPI ID
     * it prints) is one of [friends] paying back.
     *
     * A friend is a candidate when [amountMinor] is exactly everything they owe the person, or exactly what they owe
     * in one group (and in no other group the same amount); in the second case only that group clears. One candidate
     * whose name matches the SMS clears at once ([CreditMatch.Clear]); otherwise the first candidate, preferring one
     * whose name matches, is asked about ([CreditMatch.Ask]).
     *
     * @param wholeName whether the name must be the friend's own, whole, to clear ([isTheirName]): it stands in an app's alert, where
     * a sentence can stand in its place ("Rahul Supposedly paid you", "Last November Rahul paid you").
     */
    fun match(
        amountMinor: Long,
        counterparty: String?,
        counterpartyVpa: String?,
        friends: List<OwingFriend>,
        wholeName: Boolean = false,
    ): CreditMatch {
        if (amountMinor <= 0) return CreditMatch.None
        val candidates = friends.mapNotNull { friend ->
            val single = friend.transfers.filter { it.amountMinor == amountMinor }
            when {
                friend.totalMinor == amountMinor -> friend
                single.size == 1 -> friend.copy(transfers = single)
                else -> null
            }
        }
        if (candidates.isEmpty()) return CreditMatch.None
        val named = candidates.filter { nameMatches(it, counterparty, counterpartyVpa) }
        val clear = named.singleOrNull()?.takeIf { !wholeName || isTheirName(it, counterparty, counterpartyVpa) }
        return if (clear != null) CreditMatch.Clear(clear) else CreditMatch.Ask(named.ifEmpty { candidates }.first())
    }

    /**
     * Whether [counterparty] is the name of [friend] as the person knows them: their first name and no word that is not theirs, titles
     * aside ("Mr. RAHUL MENON" for "Rahul Menon", not for "Rahul Sharma"), where an initial stands for one of their other words
     * ("Rahul M" for "Rahul Menon", not "Rahul S"). Or [counterpartyVpa] is the friend's own UPI ID. No list of words can tell every sentence from a name, so a word the friend is not known by asks:
     * "Rahul Menon" for a friend saved as "Rahul" costs a tap.
     */
    private fun isTheirName(friend: OwingFriend, counterparty: String?, counterpartyVpa: String?): Boolean {
        val vpa = counterpartyVpa?.trim()?.lowercase()
        if (!vpa.isNullOrEmpty() && friend.transfers.any { it.upiId?.trim()?.lowercase() == vpa }) return true
        val (initials, said) = nameWords(counterparty).partition { INITIAL.matches(it) }
        return friend.names.any { name ->
            val theirs = nameWords(name)
            val firstName = theirs.firstOrNull { !INITIAL.matches(it) }
            val notSaid = theirs - said.toSet()
            firstName in said && theirs.containsAll(said) && initials.all { initial -> notSaid.any { it.startsWith(initial) } }
        }
    }

    private fun nameWords(name: String?): Set<String> =
        name.orEmpty().lowercase().split(NAME_SPLIT).filterNot { it.isEmpty() || it in TITLES }.toSet()

    /**
     * Whether the SMS names [friend]: the UPI ID it prints is the friend's, or the friend's first name is one of the
     * words of the name it prints (or of the part of its UPI ID before the `@`), ignoring case. Only the first name
     * counts, so "Suresh Kumar" paying does not clear what "Rahul Kumar" owes.
     */
    fun nameMatches(friend: OwingFriend, counterparty: String?, counterpartyVpa: String?): Boolean =
        nameMatches(friend.transfers.map { it.name }, friend.transfers.map { it.upiId }, counterparty, counterpartyVpa)

    /** [nameMatches] for a friend known by [names] and [upiIds], one of each per group. */
    fun nameMatches(names: List<String>, upiIds: List<String?>, counterparty: String?, counterpartyVpa: String?): Boolean {
        val vpa = counterpartyVpa?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        if (vpa != null && upiIds.any { it?.trim()?.lowercase() == vpa }) return true
        val smsWords = words(counterparty) + words(vpa?.substringBefore('@'))
        if (smsWords.isEmpty()) return false
        return names.distinct().any { name -> words(name).firstOrNull()?.let { it in smsWords } == true }
    }

    /**
     * Whether money in of [amountMinor] from [counterparty] or [counterpartyVpa] is a friend paying back what is
     * recorded as paid already (W10 review, BW10-10): the friend's phone matched its own SMS, or one of the two marked
     * it paid, before the bank's SMS was read here, so nobody owes that amount any more and [match] finds nothing.
     *
     * One friend whose name or UPI ID it is ([nameMatches]) must have settled exactly [amountMinor]: in one settle-up, or
     * in all those of one day together (one payment that cleared several groups). Each of [earlier], other money in of
     * that amount from the same friend, already explains one of them, so a second transfer of the same amount is new
     * money.
     *
     * @param settled the settle-ups to the person dated within a day of the money in.
     * @param earlier the other money in of exactly [amountMinor] within those days that is not income.
     */
    fun isSettledAlready(
        amountMinor: Long,
        counterparty: String?,
        counterpartyVpa: String?,
        settled: List<SettledUp>,
        earlier: List<Expense>,
    ): Boolean = settled.groupBy { personKeyOf(it.member) }.values.any { ofFriend ->
        val names = ofFriend.map { it.member.name }
        val upiIds = ofFriend.map { it.member.upiId }
        if (!nameMatches(names, upiIds, counterparty, counterpartyVpa)) return@any false
        val paid = ofFriend.count { it.amountMinor == amountMinor } +
            ofFriend.groupBy { it.day }.values.count { day -> day.size > 1 && day.sumOf { it.amountMinor } == amountMinor }
        paid > earlier.count { nameMatches(names, upiIds, it.counterparty, it.counterpartyVpa) }
    }

    /**
     * Whether money in of [amountMinor] from [counterparty] or [counterpartyVpa] may be what one of [settled] was matched
     * from: a settle-up of exactly that amount by whoever paid it (the person may have said that it was this friend, whatever name
     * it has), several of one friend and day that add up to it, or one of no more than it by the friend it names. What
     * another friend settled the same day says nothing of it.
     *
     * @param settled the settle-ups to the person matched from a message and dated within a day of the money in.
     */
    fun mayHaveSettled(amountMinor: Long, counterparty: String?, counterpartyVpa: String?, settled: List<SettledUp>): Boolean =
        settled.groupBy { personKeyOf(it.member) }.values.any { ofFriend ->
            ofFriend.any { it.amountMinor == amountMinor } ||
                ofFriend.groupBy { it.day }.values.any { day -> day.sumOf { it.amountMinor } == amountMinor } ||
                (ofFriend.any { it.amountMinor <= amountMinor } &&
                    nameMatches(ofFriend.map { it.member.name }, ofFriend.map { it.member.upiId }, counterparty, counterpartyVpa))
        }

    private fun words(text: String?): Set<String> =
        text.orEmpty().lowercase().split(WORD_SPLIT).filter { it.length >= MIN_WORD }.toSet()
}

/**
 * Every group and direct split on this phone with its balances, emitted again on every change: named groups, plus
 * the direct splits that have expenses or a balance with someone. For matching money received and for All square.
 */
@OptIn(ExperimentalCoroutinesApi::class)
fun GroupsRepository.observeGroupDetails(): Flow<List<GroupDetail>> =
    combine(observeGroups(), observeSplitLabels(), observeFriends()) { named, labels, friends ->
        (named.map { it.id } + labels.values.map { it.groupId } + friends.mapNotNull { it.directGroupId }).distinct().sorted()
    }
        .distinctUntilChanged()
        .flatMapLatest { ids ->
            if (ids.isEmpty()) flowOf(emptyList()) else combine(ids.map(::observeGroup)) { details -> details.filterNotNull() }
        }
