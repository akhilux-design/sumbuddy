package com.expenses.app.ui.screens.home

import com.expenses.app.cardbill.BillState
import com.expenses.app.cardbill.BillPaidNotice
import com.expenses.app.cardbill.CardBillSummary
import com.expenses.app.data.category.Category
import com.expenses.app.data.model.PaidWith
import com.expenses.app.groups.data.LoadState
import com.expenses.app.ui.components.SelfAvatarColor
import com.expenses.app.ui.format.PayeeWording
import com.expenses.app.ui.icons.AppIcon
import com.expenses.app.ui.screens.activity.ActivityItem
import com.expenses.app.ui.screens.activity.ActivityItemDetail
import com.expenses.app.ui.screens.activity.ActivityItemId
import com.expenses.app.ui.screens.activity.PaidWithLabel
import com.expenses.app.ui.screens.family.FamilySamples
import java.time.LocalDate
import java.time.YearMonth

/** Sample Home states with the people, merchants, amounts and dates drawn in the design, for previews. */
object HomeSamples {
    private val arjun = HomeUser(firstName = "Arjun", avatarColor = SelfAvatarColor)

    private val uber = ActivityItem(
        id = ActivityItemId.Expense(1),
        title = "Uber",
        icon = AppIcon.Car,
        amountPaise = 18_600,
        detail = ActivityItemDetail.Split(category = Category.TRAVEL, totalPaise = 55_800, groupName = "Goa trip"),
    )

    private val tracking = HomeContent.Tracking(
        detected = DetectedPayment(
            id = 2,
            merchant = "Swiggy",
            amountMinor = 45_000,
            accountLast4 = "4521",
            seenAt = SeenAt.Now,
            lastSplitWith = "Flat 302",
            othersWaiting = 0,
        ),
        splitTotals = SplitTotals(owedToYouMinor = 345_000, youOweMinor = 80_000),
        latest = listOf(uber),
    )

    /** Design "Home": a payment waiting for a decision, split totals and the latest expense. */
    val default: HomeUiState = HomeUiState(
        user = arjun,
        today = LocalDate.of(2026, 11, 16),
        view = HomeView.Me,
        month = YearMonth.of(2026, 11),
        spentMinor = 1_824_000,
        offline = false,
        content = tracking,
    )

    /** Design "Home (start fresh)": nothing spent yet and an empty state. */
    val startFresh: HomeUiState = default.copy(spentMinor = 0, content = HomeContent.StartFresh)

    /** Design "Home (manual mode)": one expense added by hand and the tip that offers automatic tracking. */
    val manualMode: HomeUiState = default.copy(
        spentMinor = 20_000,
        content = HomeContent.Manual(
            showTrackingTip = true,
            latest = listOf(
                ActivityItem(
                    id = ActivityItemId.Expense(3),
                    title = "Dinner at Truffles",
                    icon = AppIcon.Food,
                    amountPaise = 20_000,
                    detail = ActivityItemDetail.Split(
                        category = Category.FOOD,
                        totalPaise = 60_000,
                        groupName = "Flat 302",
                    ),
                ),
            ),
        ),
    )

    /** Design "Home (offline)": the normal Home with the offline banner on top. */
    val offline: HomeUiState = default.copy(offline = true)

    /**
     * Home for someone who splits with nobody (signed out, or in no group): no "Last time you split" line, no split
     * tiles, and the latest expense is their own.
     */
    val noSplits: HomeUiState = default.copy(
        content = tracking.copy(
            detected = tracking.detected?.copy(lastSplitWith = null),
            splitTotals = null,
            latest = listOf(
                uber.copy(
                    amountPaise = 55_800,
                    detail = ActivityItemDetail.Personal(Category.TRAVEL, PaidWithLabel.Method(PaidWith.UPI)),
                ),
            ),
        ),
    )

    /**
     * Design 02-everyday/145 "Home (card bill)": 52 (nothing waiting, no split tiles) with CARD BILLS above Latest:
     * HDFC Millennia's ₹24,300 due in 5 days, of which friends owe ₹8,200, and ICICI Amazon Pay's ₹6,480 due in 12 days.
     */
    val cardBills: HomeUiState = default.copy(
        content = tracking.copy(
            detected = null,
            splitTotals = null,
            latest = listOf(
                ActivityItem(
                    id = ActivityItemId.Expense(21),
                    title = "Swiggy",
                    icon = AppIcon.Food,
                    amountPaise = 45_000,
                    detail = ActivityItemDetail.Personal(Category.FOOD, PaidWithLabel.Account("HDFC", "4521")),
                ),
                ActivityItem(
                    id = ActivityItemId.Expense(22),
                    title = "Blinkit",
                    icon = AppIcon.Cart,
                    amountPaise = 31_200,
                    detail = ActivityItemDetail.Personal(Category.GROCERIES, PaidWithLabel.Method(PaidWith.UPI)),
                ),
            ),
        ),
        cardBills = listOf(
            CardBillSummary(billId = 1, cardName = "HDFC Millennia", totalMinor = 2_430_000, state = BillState.DueIn(5), friendsMinor = 820_000),
            CardBillSummary(billId = 2, cardName = "ICICI Amazon Pay", totalMinor = 648_000, state = BillState.DueIn(12), friendsMinor = 0),
        ),
    )

    /**
     * v0.3.3 17 "Home (card bill paid)" without its "Bill marked as paid" message ([cardBillPaid] has it): the bill's
     * payment from the bank is first in LATEST, "Card bill · HDFC ••4521" and "Not counted" under its amount.
     */
    val cardBillPayment: HomeUiState = cardBills.copy(
        content = tracking.copy(
            detected = null,
            splitTotals = null,
            latest = listOf(
                ActivityItem(
                    id = ActivityItemId.Expense(23),
                    title = "HDFC Millennia",
                    icon = AppIcon.Card,
                    amountPaise = 2_430_000,
                    detail = ActivityItemDetail.CardBill(Category.CARD_BILL, PaidWithLabel.Account("HDFC", "4521")),
                ),
                ActivityItem(
                    id = ActivityItemId.Expense(21),
                    title = "Swiggy",
                    icon = AppIcon.Food,
                    amountPaise = 45_000,
                    detail = ActivityItemDetail.Personal(Category.FOOD, PaidWithLabel.Account("HDFC", "4521")),
                ),
            ),
        ),
        cardBills = listOf(
            CardBillSummary(billId = 2, cardName = "ICICI Amazon Pay", totalMinor = 648_000, state = BillState.DueIn(12), friendsMinor = 0),
        ),
    )

    /** v0.3.3 17 "Home (card bill paid)": the payment closed the HDFC Millennia bill; "Bill marked as paid" with Undo. */
    val cardBillPaid: HomeUiState = cardBillPayment.copy(
        billPaidNotices = listOf(BillPaidNotice(billId = 1, cardName = "HDFC Millennia", paymentIds = listOf(23))),
    )

    /**
     * Not drawn: a card bill payment waits. It is not spending, so the card offers Add and Ignore only (no Split, and no
     * "split with … last time" line), as the Review card leaves out "Split it instead".
     */
    val cardBillWaiting: HomeUiState = default.copy(
        content = tracking.copy(
            detected = tracking.detected?.copy(
                merchant = "HDFC Millennia ••2217",
                payeeWording = PayeeWording.TO,
                amountMinor = 2_430_000,
                lastSplitWith = null,
                splittable = false,
            ),
        ),
    )

    private val blinkitAndUber = listOf(
        ActivityItem(
            id = ActivityItemId.Expense(31),
            title = "Blinkit",
            icon = AppIcon.Cart,
            amountPaise = 31_200,
            detail = ActivityItemDetail.Personal(Category.GROCERIES, PaidWithLabel.Method(PaidWith.UPI)),
        ),
        ActivityItem(
            id = ActivityItemId.Expense(32),
            title = "Uber",
            icon = AppIcon.Car,
            amountPaise = 18_600,
            detail = ActivityItemDetail.Personal(Category.TRAVEL, PaidWithLabel.Method(PaidWith.UPI)),
        ),
    )

    /**
     * v0.3.3 70 "Home (undo after Ignore)": the ₹450 at Swiggy payment was ignored and nothing else waits, so "Payment
     * ignored" with Undo is in the card's place; no split tiles, and Blinkit and Uber in Latest.
     */
    val ignored: HomeUiState = default.copy(
        content = tracking.copy(detected = null, splitTotals = null, latest = blinkitAndUber),
        ignored = IgnoredPayment(paymentId = 2, merchant = "Swiggy", amountMinor = 45_000),
    )

    /**
     * v0.3.3 71 "Home (undo after Ignore, more waiting)": 13 more wait, so the next one, ₹312 at Blinkit, takes the
     * card's place under the bar and offers "Review all 13".
     */
    val ignoredMoreWaiting: HomeUiState = ignored.copy(
        content = tracking.copy(
            detected = DetectedPayment(
                id = 3,
                merchant = "Blinkit",
                amountMinor = 31_200,
                accountLast4 = "4521",
                seenAt = SeenAt.Now,
                lastSplitWith = null,
                othersWaiting = 12,
            ),
            splitTotals = null,
            latest = blinkitAndUber,
        ),
    )

    /**
     * v0.3.3 81 "Home (what's new)": the first open after the update to 0.3.3, so "Updated to 0.3.3" with See sits above
     * the spent card; nothing waits, no split tiles, and Swiggy, Blinkit and Uber in Latest.
     */
    val whatsNew: HomeUiState = default.copy(
        content = tracking.copy(
            detected = null,
            splitTotals = null,
            latest = listOf(
                ActivityItem(
                    id = ActivityItemId.Expense(21),
                    title = "Swiggy",
                    icon = AppIcon.Food,
                    amountPaise = 45_000,
                    detail = ActivityItemDetail.Personal(Category.FOOD, PaidWithLabel.Account("HDFC", "4521")),
                ),
            ) + blinkitAndUber,
        ),
        whatsNew = WhatsNewBar(WhatsNew033),
    )

    /** v0.3.3 82 "Home (what's new, sheet)": See was tapped, so "What's new in 0.3.3" is open over 81. */
    val whatsNewSheet: HomeUiState = whatsNew.copy(whatsNew = WhatsNewBar(WhatsNew033, sheetOpen = true))

    /**
     * v0.3.3 91 "Home (month ring)": 81 without the bar, with the month ring on the spent card: five categories of
     * ₹18,240 at 44, 23, 17, 10 and 6 percent.
     */
    val monthRing: HomeUiState = whatsNew.copy(
        whatsNew = null,
        ringAmounts = listOf(802_600, 419_500, 310_100, 182_400, 109_400),
    )

    /**
     * Home as 0.3.3 shows it with something spent (v0.3.3 36 with the initial, as 38 says): [default]'s Swiggy payment
     * card, split tiles and Uber, with [monthRing]'s ring of the same ₹18,240. The store's first screenshot and the
     * website's Home.
     */
    val detectedWithRing: HomeUiState = default.copy(ringAmounts = monthRing.ringAmounts)

    /** Design "Home (several waiting)": 14 payments wait, so the card offers "Review all 14". */
    val severalWaiting: HomeUiState = default.copy(
        content = tracking.copy(detected = tracking.detected?.copy(othersWaiting = 13)),
    )

    /**
     * Not drawn: payees the bank names only by UPI ID, shown whole and broken only after the "@" when too long
     * ("uberindia.rides@" / "hdfcbank"), and nothing owed either way, so both tiles show ₹0 in the neutral colour.
     */
    val upiPayees: HomeUiState = default.copy(
        content = tracking.copy(
            detected = tracking.detected?.copy(
                merchant = "uberindia.rides@hdfcbank",
                payeeWording = PayeeWording.TO,
                amountMinor = 31_200,
                lastSplitWith = null,
            ),
            splitTotals = SplitTotals(owedToYouMinor = 0, youOweMinor = 0),
            latest = listOf(
                moneyIn(id = 4, from = "rahul.kumar@okaxis", amountPaise = 30_000),
                moneyIn(id = 5, from = "9000000002@ybl", amountPaise = 120_000),
                moneyIn(id = 6, from = "priyanka.example.1990@okhdfcbank", amountPaise = 45_000),
            ),
        ),
    )

    // ---- The Family side (docs/family.md 1.5) ----

    /**
     * 02-everyday/51 "Home (family)": no family on this phone. The person's own Family expenses (₹6,840), the Set up
     * Family card, then the payment card, the split tiles and Latest as on Home.
     */
    val familyNoFamily: HomeUiState = default.copy(
        view = HomeView.Family,
        spentMinor = 684_000,
        content = tracking.copy(
            latest = listOf(
                ActivityItem(
                    id = ActivityItemId.Expense(9),
                    title = "BigBasket",
                    icon = AppIcon.Cart,
                    amountPaise = 234_000,
                    detail = ActivityItemDetail.Pooled(Category.GROCERIES, PaidWithLabel.Account("HDFC", "4521"), groupName = null),
                ),
            ),
        ),
        familyCard = FamilyCard.SetUp,
        familyCaption = FamilyCaption.Local,
    )

    /** 06-family/02 "Home (family month)": Arjun and Meera, 64 expenses, ₹42,300. */
    val familyMonth: HomeUiState = default.copy(
        view = HomeView.Family,
        spentMinor = 4_230_000,
        content = HomeContent.FamilyMonth(
            load = LoadState.READY,
            people = FamilySamples.people,
            topCategories = FamilySamples.topCategories,
            latest = listOf(FamilySamples.bigBasketByMeera, FamilySamples.swiggyByMe),
        ),
        familyCaption = FamilyCaption.Together("Arjun", "Meera", 64),
    )

    /**
     * v0.3.3 93 "Home (Family month, month ring)": 06-family/02 with the family's month ring: Rent ₹24,000, Groceries
     * ₹9,840 and three more, at 57, 23, 11, 6 and 3 percent of ₹42,300.
     */
    val familyMonthRing: HomeUiState = familyMonth.copy(
        ringAmounts = listOf(2_400_000, 984_000, 465_300, 253_800, 126_900),
    )

    /**
     * Not drawn: 93 in September, the longest label ("FAMILY SPENT IN SEPTEMBER"), which still fits on one line beside
     * the ring.
     */
    val familyMonthRingLongLabel: HomeUiState = familyMonthRing.copy(today = LocalDate.of(2026, 9, 16), month = YearMonth.of(2026, 9))

    /** 06-family/03 "waiting for partner": just Arjun, 12 expenses, ₹6,840, and the Invite sent card. */
    val familyWaiting: HomeUiState = familyMonth.copy(
        spentMinor = 684_000,
        content = HomeContent.FamilyMonth(
            load = LoadState.READY,
            people = FamilySamples.peopleAlone,
            topCategories = FamilySamples.topCategoriesAlone,
            latest = listOf(FamilySamples.bigBasketByMe),
        ),
        familyCard = FamilyCard.Waiting,
        familyCaption = FamilyCaption.Alone(12),
    )

    /** 06-family/04 "just you": the partner left; the card offers Invite partner. */
    val familyAlone: HomeUiState = familyWaiting.copy(familyCard = FamilyCard.Invite("Home"))

    /** 06-family/05 "nothing yet": ₹0, both people at ₹0, no Top categories, and the empty card under Latest. */
    val familyNothingYet: HomeUiState = familyMonth.copy(
        spentMinor = 0,
        content = HomeContent.FamilyMonth(
            load = LoadState.READY,
            people = FamilySamples.people.map { it.copy(count = 0, totalMinor = 0) },
            topCategories = emptyList(),
            latest = emptyList(),
        ),
        familyCaption = FamilyCaption.Together("Arjun", "Meera", 0),
    )

    /** 06-family/06 "loading": the first pull after Join Family; placeholder shapes only. */
    val familyLoading: HomeUiState = familyMonth.copy(
        spentMinor = 0,
        content = HomeContent.FamilyMonth(load = LoadState.LOADING, people = emptyList(), topCategories = emptyList(), latest = emptyList()),
        familyCaption = FamilyCaption.Alone(0),
    )

    /** 06-family/07 "offline": 02 with the offline banner, which says the family month syncs when back online. */
    val familyOffline: HomeUiState = familyMonth.copy(offline = true)

    // ---- 1.0.0 part F, step S7 (build/keep/v1.0.0/spec-F.md b1): the floating "+ Add expense", v1.0.0 F 150 to F 157 ----

    /**
     * F 150 "Home (payment waiting)" (and F 157 at the largest text): ₹2,500 to Priya Nair waits, with the month ring;
     * the LATEST label alone over Uber, and the floating "+ Add expense" over it.
     */
    val f150PaymentWaiting: HomeUiState = detectedWithRing.copy(
        content = tracking.copy(
            detected = DetectedPayment(
                id = 40,
                merchant = "Priya Nair",
                payeeWording = PayeeWording.TO,
                amountMinor = 250_000,
                accountLast4 = "4521",
                seenAt = SeenAt.Now,
                lastSplitWith = null,
                othersWaiting = 0,
            ),
        ),
    )

    /** F 151 "Home (manual mode)": 02 with its month ring (Food, all of it), no Add expense at the end of the list. */
    val f151ManualMode: HomeUiState = manualMode.copy(ringAmounts = listOf(20_000))

    /**
     * F 152 "Home (scrolled, two Adds)" and F 153 "Home (end of the list)": ₹450 at Swiggy waits (Flat 302 last time), the
     * month ring, and three rows under LATEST: Uber, Swiggy and Blinkit.
     */
    val f152ThreeLatest: HomeUiState = detectedWithRing.copy(
        content = tracking.copy(latest = listOf(uber) + (cardBills.content as HomeContent.Tracking).latest),
    )

    /**
     * Not drawn: F 153's end room on the longest Home of the Me side: CARD BILLS with two cards, LENT, and the five rows
     * LATEST holds at most.
     */
    val f153LongestHome: HomeUiState = f152ThreeLatest.copy(
        content = tracking.copy(
            latest = listOf(uber) + (cardBills.content as HomeContent.Tracking).latest + blinkitAndUber,
        ),
        cardBills = cardBills.cardBills,
        lent = LentEntry(stillOutMinor = 700_000, people = 2, onlyName = null),
    )

    private fun moneyIn(id: Long, from: String, amountPaise: Long) = ActivityItem(
        id = ActivityItemId.Expense(id),
        title = from,
        icon = AppIcon.Cash,
        amountPaise = amountPaise,
        detail = ActivityItemDetail.MoneyIn(paidWith = PaidWithLabel.Method(PaidWith.UPI)),
    )
}
