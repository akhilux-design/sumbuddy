# SumBuddy: app flow (v3)

Android first  ·  Bank SMS read on the phone  ·  Monthly expenses first, splitting second  ·  Friends don't need the app  ·  Everything here is free

> Text export of the Figma Flow page (frame 3:2). The wording of every card is unchanged.
> Each step is written as: `KIND` **Title** - Description. `NEW`, `V3`, `0.3.3`, `0.4.0` and `1.0` are the
> badges shown on a card (see Legend).
> Numbered steps are joined by arrows in Figma and happen in that order. Bulleted cards sit side by side without arrows.
> A bullet indented under a numbered step sits beside that step's card, after the same arrow: an alternative to it.
> Version 0.3.3 was merged in on 28 Nov 2026 from the frame "SumBuddy: app flow v0.3.3" (node 613:2, kept beside
> this one as the record): lanes 02B, 02C, 09B and 09C are new, and cards with the `0.3.3` badge were added or
> changed in 0.3.3.
> Version 0.4.0 (money lent to friends) was merged in on 5 Dec 2026 from the frame "SumBuddy: app flow v0.4.0
> (lending)" (node 1049:14141 on the page v0.4.0, kept there as the record): lanes 02D, 05B, 05C and 05D are new
> (05D ends with the ideas not built), and cards with the `0.4.0` badge were added or changed in 0.4.0. The v0.4.0
> page's screen numbers (A 06, C 54) are left out.
> Version 1.0.0 was merged in on 25 Dec 2026 from the frame "SumBuddy: app flow v1.0.0" (node 1245:51875 on the page
> v1.0.0, kept there as the record): lanes 01B, 02E to 02L, 05E and 09D are new, lane 05C is now "Lent and borrowed",
> and cards with the `1.0` badge were added or changed in 1.0. The v1.0.0 page's screen numbers (D 70, I 280) are left
> out here too. A card's kind `LATER` marks an idea that is not built; as a badge on a Free card in lane 07 it means
> the feature is not built yet.

## Legend

- Screen the user sees
- App does it automatically
- Decision point
- Outcome
- Paid feature
- Still to decide
- Later version
- `NEW` Added in v2
- `V3` Changed in v3
- `0.3.3` Added or changed in 0.3.3
- `0.4.0` Added or changed in 0.4.0
- `1.0` Added or changed in 1.0

## 01 Onboarding

First launch to a working home screen.

### Main path

1. `SCREEN` **Install and open** - Short intro: expenses track themselves, splitting is free.
2. `SCREEN` `V3` **Your name** - Shown on Home. Kept on this phone: tracking needs no sign-in.
3. `SCREEN` `V3` **Privacy promise** - Shown before the Android prompt: messages are read on the phone, never uploaded, only payments are kept, and the code that reads them is public.
4. `DECISION` **Allow SMS access?** - Android permission prompt.
5. `DECISION` **Allow notifications?** - Android 13 and later ask for this. Needed to show payment detected.
6. `DECISION` `NEW` **How far back?** - User picks: start fresh (no past payments), this month (suggested), last 3 months, or from a date.
7. `AUTOMATIC` **Scan past SMS** - Only messages from the chosen start date. Finds banks, cards and UPI IDs, and adds those payments.
8. `SCREEN` **Confirm accounts** - User ticks which accounts and cards to track, and can rename them.
9. `OUTCOME` `1.0` **Home** - The card first: Spent this month and the Income line (lane 02K). Then new payments to sort, then balances with friends. The plus in the bar adds an expense or income by hand.

### Branch: When they first split or open Groups

1. `SCREEN` `NEW` **Sign in** - Only when first needed: from Groups, Split, or Sign in on You. Continue with Google, or Not now.
2. `SCREEN` `V3` **Your name (after sign-in)** - Name from Google. Phone number (not checked) and UPI ID are optional. Friends in their groups see the UPI ID on pay links.
3. `OUTCOME` `NEW` **Back where they were** - Groups opens, or the split they started carries on.

### Branch: If starting fresh

1. `AUTOMATIC` `NEW` **Start fresh** - No past payments are added. The list begins empty and fills as new payments happen.

### Branch: While the inbox is counted

1. `SCREEN` `NEW` **Looking for messages** - The bar is empty until the messages are counted.

### Branch: If reading stops

1. `SCREEN` `NEW` **Reading stopped** - Nothing was lost. Try again reads the rest.

### Branch: To rename an account

1. `SCREEN` `NEW` **Rename account** - On Confirm accounts, tap an account: a dialog with its name, Save and Cancel.

### Branch: To change it later

1. `SCREEN` `NEW` **Tracking start date** - In Settings. Shows the current start date and lets the user move it.
2. `AUTOMATIC` `NEW` **Add older payments** - Moving it earlier scans only the extra period. Payments already listed are not added twice.
3. `SCREEN` `NEW` **Reading older payments** - A note shows 'Reading your bank messages: 12 of 80', then the result.
4. `OUTCOME` `NEW` **They wait on Home** - Older payments wait on Home to be added. Or 'No older payments were found'.

### Branch: If SMS access is denied

1. `SCREEN` `1.0` **Manual mode** - App still works; expenses and income are typed in by hand, from the plus in the bar.
2. `SCREEN` `V3` **Offer again later** - Prompt to turn on auto-tracking from Home and Settings. Privacy promise shows again before Android's prompt.
3. `SCREEN` `NEW` **Turn on SMS access in Settings** - If Android will not ask again. Open Settings, or type them in. Moves on by itself once access is on.

### Branch: If Android says Restricted setting

1. `DECISION` `1.0` **Locked by Android?** - Android 15 and later, installed from a downloaded file: SMS stays locked until restricted settings are allowed.
2. `SCREEN` `1.0` **SMS permission prompt (denied by Android)** - Android's message over Privacy promise, with Close.
3. `SCREEN` `1.0` **One more step for SMS** - Three steps through App info, then Allow SMS access. Lane 01B.

### Branch: In manual mode

- `SCREEN` `NEW` **You (manual mode)** - SMS auto-tracking is off. Tracking start date reads Not started.
- `SCREEN` `NEW` **Tracking start date (manual mode)** - Nothing can be read yet, so Add older payments is off. A note says to turn on SMS auto-tracking.

### Branch: If no bank messages are found

1. `SCREEN` `1.0` **Nothing found** - Says why, and offers to start from today, add by hand with the plus in the bar, or look further back.
2. `OUTCOME` `1.0` **Home (start fresh)** - Empty Home: Spent ₹0 and Income ₹0. Add one by hand, or tap the plus in the bar. New payments appear as SMS arrive.

### Branch: If they already have an account

1. `SCREEN` `V3` **Sign in** - Continue with Google, with the same Google account as before.
2. `AUTOMATIC` `NEW` **Groups and balances restored** - They come back from the account.
3. `AUTOMATIC` `NEW` **Scan SMS on this phone** - Personal expenses are read again from this phone.

### Branch: To change tracked accounts later

1. `SCREEN` `V3` **Accounts and cards** - From You. Switch accounts on or off, or rename them.
2. `AUTOMATIC` `NEW` **New accounts added** - When their first SMS arrives.

### Branch: To rename an account later

1. `SCREEN` `NEW` **Rename in Accounts and cards** - Tap an account: the row becomes a name field with Save and Cancel.

### Branch: If there are no accounts yet

1. `SCREEN` `NEW` **No accounts yet** - Until the first bank SMS arrives, for example in manual mode.

### Branch: If sign-in does not work

1. `SCREEN` `V3` **Sign in (could not sign in)** - Says so. Try again, or Not now: everything except groups keeps working.

## 01B Restricted settings

Android locks SMS and notification access for an app installed from a downloaded file. Clear steps unlock it.

### Main path

1. `SCREEN` **Privacy promise** - Shown before Android's prompt.
2. `DECISION` `1.0` **Locked by Android?** - Android 15 and later, installed from a downloaded file. Every tap asks Android, so its message shows.
3. `SCREEN` `1.0` **SMS permission prompt (denied by Android)** - Android's message over Privacy promise, with Close.
4. `SCREEN` `1.0` **One more step for SMS** - The App info picture and three steps: open App info, tap the three dots, then Allow restricted settings, come back. Open App info, or Not now, I'll type them in.
5. `SCREEN` `1.0` **App info (Android)** - SumBuddy's App info. The three dots are the last icon at the top right.
6. `SCREEN` `1.0` **App info (Android, More menu)** - One item: Allow restricted settings.
7. `SCREEN` `1.0` **One more step for SMS (back from App info)** - The main button reads Allow SMS access and asks Android again.
8. `OUTCOME` `1.0` **SMS access on** - Onboarding goes on to its next step, as before.

### Branch: If SMS is still off

1. `SCREEN` `1.0` **One more step for SMS (still off)** - "SMS access is still off. In App info, check Allow restricted settings. If Android asked and you chose Don't allow, tap Permissions, then SMS, then Allow." Open App info again.

### Branch: If Not now

1. `OUTCOME` `1.0` **Manual mode** - Not now, I'll type them in: the app works and expenses are typed in by hand (lane 01).

### Branch: Turning SMS on later

1. `SCREEN` **You or the Home tip** - The SMS auto-tracking switch, or the Auto-tracking tip on Home.
2. `SCREEN` `1.0` **One more step for SMS (turned on later)** - Top bar "SMS auto-tracking" with Back. The same picture, words and steps, and Not now.
3. `OUTCOME` `1.0` **Tracking turns on** - Once Android allows SMS access.

### Branch: Notification access

1. `SCREEN` **Notification access (Android)** - From Allow notification access (lane 02E).
2. `SCREEN` `1.0` **Notification access (Android, locked)** - Android 13 and later, downloaded file: the switch is greyed out under "App was denied access", with Close.
3. `SCREEN` `1.0` **One more step for notification access** - Back without access: top bar "Payment notifications", the picture and the three steps. Open App info, or Not now.
4. `SCREEN` `1.0` **App info (Android, More menu)** - Allow restricted settings.
5. `SCREEN` `1.0` **One more step for notification access (back from App info)** - The main button reads Allow notification access and opens Android's page again.
6. `OUTCOME` `1.0` **Payment notifications on** - Access given: the settings screen lists the apps it reads (lane 02E).

### Branch: Installed from a store, or older Android

1. `OUTCOME` `1.0` **No help screens** - Nothing is locked. Android asks as before; SMS access blocked still shows after Don't ask again.

### Branch: Allowed once

1. `AUTOMATIC` `1.0` **Every locked setting opens** - Allow restricted settings unlocks SMS and notification access together.

## 02 Payment detected

A payment is read from SMS and the user decides what it is.

### Main path

1. `SCREEN` **User pays** - UPI, credit card, debit card or net banking, in any app.
2. `AUTOMATIC` **Bank SMS arrives** - Debit alert from the bank or card issuer.
3. `AUTOMATIC` **Read on the phone** - Pick out amount, merchant, account, date and reference number.
4. `DECISION` **Is it a spend?** - Skip OTPs, promotions, money received and transfers between own accounts.
5. `SCREEN` `V3` **Notify: payment detected** - "Payment detected: ₹450 at Swiggy" with three actions: Add, Split, Ignore.
6. `DECISION` `V3` **What does the user tap?**

### Branch: From a payment notification

1. `AUTOMATIC` `1.0` **App notification arrives** - A bank's email in Gmail or Outlook, or a listed payment or bank app. Only with payment notifications on (lane 02E).
2. `AUTOMATIC` `1.0` **Read on the phone** - Amount, payee, account and reference. The text is never stored, logged or sent.
3. `DECISION` `1.0` **Same payment?** - Already in from a bank SMS or another app: counted once. A later bank SMS takes the row over.
4. `SCREEN` `1.0` **Notification: Payment detected** - "Payment detected: ₹180 at Swiggy" / "ICICI Amazon Pay card ••8890 · Gmail", with Add, Split, Ignore.
5. `SCREEN` `1.0` **Home (payment from a notification)** - The payment card says "Gmail · now". Add, Split, Ignore and Lent to a friend, as for an SMS.

### Branch: Where a notification payment shows

- `SCREEN` `1.0` **Review payments (from a notification)** - Tag FROM A NOTIFICATION, and the row Read from "Gmail notification".
- `SCREEN` `1.0` **Add to expenses (from a notification)** - Tag FROM A NOTIFICATION; the app's name after the account.
- `SCREEN` `1.0` **Expense detail (from a notification)** - WHERE IT CAME FROM: "A Gmail notification" / "Read at 9:12. The notification's text was not kept."
- `SCREEN` `1.0` **Expense detail (money in from a notification)** - Money in from Google Pay: "A Google Pay notification".
- `SCREEN` `1.0` **Home, manual mode, a payment waiting** - With SMS off, notification payments still wait on Home.

### Branch: Other notifications

- `SCREEN` `1.0` **Payment detected variants** - 'Read from a bank SMS' when no account is named; 'From a Google Pay notification' for a notification. Another currency reads '$12.50', with Add and Ignore. An automatic split says 'Nothing to tick'.
- `SCREEN` `NEW` **Group notifications** - A friend added an expense, marked a payment as paid (with Confirm), confirmed it, or joined a group.
- `SCREEN` `NEW` **Group notifications (bundled)** - Several show under one header: the app name and a count. Tapping one opens its group and removes only that one. Sound, no pop-up.
- `SCREEN` `1.0` **Paid back notifications** - Balance cleared, directly or in several groups. You paid Rahul. 'Was this Rahul paying you back?' when unsure. Money in counted as income stops counting once it clears a balance (lane 02K).
- `SCREEN` `0.4.0` **Paid back a loan?** - "Was this Rahul paying you back?" when money in matches a loan you marked as lent. Channel "Money you lent". Lane 05B.
- `SCREEN` `NEW` **Reminders and background** - 'Rahul reminded you'. On Android 11 and older, quiet notes while SMS are read or groups sync.
- `SCREEN` `0.3.3` **Card bill reminder** - 3 days before a card bill is due. Remind friends shows when friends owe part of it. Nothing goes to friends by itself. Mark as paid closes the bill from the notification.
- `SCREEN` `0.3.3` **App update** - SumBuddy 1.0.1 is ready; downloading; ready to install. Lane 09C.

### Branch: If Add

1. `SCREEN` `0.4.0` **Add to expenses** - The app opens on this payment. Paid to, category and note are pre-filled. Choose Just me or Family. Split it instead and Lent to a friend sit under the button.
2. `OUTCOME` `V3` **In this month's expenses** - The full amount counts towards the month.

### Branch: If the payment was already sorted

1. `SCREEN` `NEW` **Already sorted** - Add to expenses opened from an old notification. See expense when it was added.

### Branch: If the payment is gone

1. `SCREEN` `NEW` **Payment not here** - From Add to expenses, Expense added or Expense detail. Go back.

### Branch: If Split

1. `DECISION` `NEW` **Signed in?** - If not, Sign in opens first (lane 01). Not now leaves the payment waiting.
2. `AUTOMATIC` `V3` **Go to lane 03** - The app opens on the split details for this payment.

### Branch: If Ignore

1. `OUTCOME` `0.3.3` **Ignored** - Not counted. Listed under Ignored in Activity. Count it again on Expense detail brings it back. Home offers Undo for a few seconds.
2. `SCREEN` `NEW` **Activity: Ignored** - The Ignored filter lists them with 'Ignored'.
3. `SCREEN` `NEW` **Expense detail (ignored)** - Tag Not counted. Count it again brings it back.

### Branch: Undo after Ignore

1. `SCREEN` **Home** - A payment waits on Home with Add and Ignore.
2. `DECISION` **Ignore?** - The person taps Ignore on the card.
3. `SCREEN` `0.3.3` **Payment ignored** - A bar in the card's place: "Payment ignored", "₹450 at Swiggy", with Undo.
4. `OUTCOME` `0.3.3` **Back where it was** - Undo puts the payment back on Home, still waiting.

### Branch: If Undo is not tapped

1. `OUTCOME` `0.3.3` **Stays ignored** - The bar goes after about 6 seconds. With TalkBack on there is no time limit.

### Branch: If more payments wait

1. `SCREEN` `0.3.3` **The next one takes its place** - The bar stays above the next card until it times out.
2. `OUTCOME` `0.3.3` **Undo brings back the last one** - Ignore the next one too and the bar names it. Undo brings back only the last one ignored, as on Review payments.

### Branch: On the Family side

1. `SCREEN` `0.3.3` **In the payment card's place** - The Family side without a family: the bar sits under the Set up Family card, where the payment card was.

### Branch: If nothing else is on Home

1. `SCREEN` `0.3.3` **Above Fresh start** - No Latest and no card bills: the bar sits above the Fresh start card until it goes.

### Branch: If the payee is a UPI ID

1. `SCREEN` `0.3.3` **The second line wraps** - "₹1,250 to" over "rahul.verma88@okaxis", as the card's title wraps. The bar grows to fit.

### Branch: If the notification is not answered

1. `OUTCOME` `0.4.0` **Waits on Home** - Shown as a new payment with Add, Split and Ignore, and Lent to a friend under them, until it is sorted.

### Branch: While something borrowed is open

1. `SCREEN` `1.0` **Home (a payment to someone you borrowed from)** - A hint under the payee: "You borrowed ₹3,000 from Sneha on 2 Nov." The friend button reads "Lent or paid back".
2. `SCREEN` `1.0` **Lent or paid back (a match)** - Paying Sneha back (lane 05E), or Lent to a friend (lane 02D). Also from Review payments and Add to expenses.

### Branch: A payment in another currency

1. `AUTOMATIC` `1.0` **Read in US dollars** - A card payment abroad, "$12.50". With US dollars added it waits there; if not, under rupees, not counted.
2. `SCREEN` `1.0` **Notification (US dollars)** - Add and Ignore; no Split, as splits are in rupees. A tap or Add switches the app to US dollars first.
3. `SCREEN` `1.0` **Home (US dollars, card payments moved)** - The waiting payment offers Add, Ignore and Lent to a friend; no Split. Lane 09D.

### Branch: If nothing is waiting

1. `SCREEN` `NEW` **Home (nothing waiting)** - No payment card. No Owed to you or You owe tiles when signed out or splitting with nobody.

### Branch: If no payment waits and money in asks

1. `SCREEN` `1.0` **Home asks: Is this income?** - "+₹12,000 from Lumen Design Studio LLP" in the payment card's slot, Me side, rupees, with Income and Not income.
2. `AUTOMATIC` `1.0` **Go to lane 02K** - Income counts it from the sheet. Not income keeps it as money in and stops asking about that payer.

### Branch: When nothing is owed

1. `SCREEN` `NEW` **Home (all settled)** - Owed to you and You owe both read ₹0, in the normal text colour, not green or red.

### Branch: If several are waiting

1. `SCREEN` `0.4.0` **Review payments** - From Review all on Home. One payment at a time: swipe right to add, left to ignore, or tap Ignore, Lent or Add. Edit details opens the Edit payment sheet; Count it in and Note rows when set.
2. `OUTCOME` `1.0` **All sorted** - How many were added, ignored, lent and paid back, and the total. Undo brings back the last choice.

### Branch: To add them all at once

1. `SCREEN` `NEW` **Add all** - From Review payments. Shows the total and a breakdown by category before adding.
2. `OUTCOME` `NEW` **All added** - Each gets the category shown. Undo puts them all back to waiting.

### Branch: To edit the details

1. `SCREEN` `0.3.3` **Edit payment sheet** - Over the stack: Paid to, Category (chips and More), Count it in (Just me or Family, only with Family), Note, Do this every time. Amount, date and account are read-only.
2. `DECISION` **Save or Cancel?** - Swiping is paused while the sheet is open.
3. `OUTCOME` `0.3.3` **Card shows the new details** - Save does not add it. Swipe right to add, left to ignore, as before.

### Branch: To change only the category

1. `SCREEN` **Category chip** - Tap the chip on the card: one tap, as today.
2. `SCREEN` **Choose category** - Pick one; back on the same card.

### Branch: More, in the sheet

1. `SCREEN` **Choose category** - The full list, with Medical, Card bill and the person's own.
2. `OUTCOME` **Back in the sheet** - With the new category chosen.

### Branch: If Do this every time is on

1. `AUTOMATIC` **Rule saved on Save** - The switch says what it will do, for example "Swiggy is always Food · Family". Later payments wait with it.

### Branch: If Cancel, or the sheet is swiped down

1. `OUTCOME` **Nothing changes** - The card is as it was.

### Branch: If the keyboard opens

1. `SCREEN` `0.3.3` **Sheet above the keyboard** - The sheet sits on the keyboard and scrolls, so the field being typed in stays in view. Save and Cancel wait below until the keyboard closes.

### Branch: If it was added elsewhere

1. `AUTOMATIC` **Added from its notification** - While the sheet is open.
2. `OUTCOME` `0.3.3` **Sheet closes** - The card leaves the stack; nothing is lost.

### Branch: If it pays a card bill

1. `SCREEN` `0.3.3` **Card bill payment** - Category Card bill. No "Split it instead": "Edit details" is the only button, across the card.
2. `OUTCOME` `0.3.3` **Not counted** - Swipe to add or ignore, as before. All sorted ends with "Not counted: 1 pays a card bill." It can close its bill (lane 06).

### Branch: To edit a card bill payment

1. `SCREEN` `0.3.3` **Edit payment, Card bill** - No Count it in. Chips Card bill, Food and More on one line. Do this every time: "HDFC Millennia ••2217 is always Card bill".
2. `OUTCOME` `0.3.3` **Never in Family** - The card shows no "Count it in · Family" row, even when a rule said Family.

### Branch: When the last card is decided

- `SCREEN` `0.3.3` **All sorted, with a card bill** - "₹450 is in your November expenses. Not counted: 1 pays a card bill." The amount leaves card bills out.
- `SCREEN` `0.3.3` **All sorted, only card bills** - No amount: only "Not counted: 1 pays a card bill."

### Branch: If the message cannot be read confidently

1. `SCREEN` `V3` **Needs review list** - User types the amount to add it, or marks it as not a spend.
2. `SCREEN` `NEW` **Result note** - Says it was added, listed as money in, or already counted.
3. `OUTCOME` `NEW` **All sorted** - Nothing left to review.

### Branch: Privacy check, any time

1. `SCREEN` `NEW` **What was read** - Settings screen listing each message used, and confirming nothing left the phone.
2. `SCREEN` `NEW` **See the code** - Link to the public reading code so the claim can be checked.

### Branch: To change an expense later

1. `SCREEN` `NEW` **Expense detail** - Open any expense from Home or Activity.
2. `SCREEN` `0.4.0` **Edit, split or delete** - Change category or note, turn it into a split, mark it as lent, or delete it. Delete asks first.
3. `OUTCOME` `NEW` **Month total updates** - The change shows on Home straight away.

### Branch: Edit or delete

- `SCREEN` `NEW` **Edit** - Cancel in the top bar. Fields replace the rows. Save changes.
- `SCREEN` `NEW` **Delete this expense?** - Asks first. The bank message stays on the phone.

### Branch: Other kinds of expense

- `SCREEN` `NEW` **Added by hand** - Tag Added by hand, the way paid, no original message.
- `SCREEN` `NEW` **Waiting for a decision** - Not added yet. Add or ignore it opens Add to expenses.
- `SCREEN` `1.0` **Money in** - Tag Money in. Never counted as spending. Cannot be split. Mark as repaid while a loan is open (lane 05B), Borrowed from a friend (lane 02H), or Count as income (lane 02K).
- `SCREEN` `1.0` **Another currency** - $12.50. Counted in US dollars once they are added (lane 09D); until then not counted, with Add US dollars. Cannot be split.

### Branch: If the expense is split

1. `SCREEN` `NEW` **Delete split expense** - The confirm names the group. It is removed for everyone, and your share leaves the month.
2. `OUTCOME` `NEW` **Removed for everyone** - Friends no longer owe for it. The month total updates.

### Branch: To see the month

1. `SCREEN` `1.0` **Month view** - Your month: the month card (Previous, the month and its hint, Next; SPENT, amount, count; the Income line) and the green Statistics button (chart icon and word) in the top bar. INCOME after BY CATEGORY, with "+ Add income" (lane 02K).
2. `SCREEN` `0.3.3` **Change month** - Round Previous and Next in the month card, 48 dp, or a swipe on the card; flat rings at the newest and the first month.
3. `SCREEN` `0.3.3` **Nothing added** - The month card stays; no Statistics button.

### Branch: At the newest month

1. `SCREEN` `0.3.3` **Next is a flat ring** - The current month says "This month". Next becomes a flat ring with a grey chevron, and screen readers hear it as not available.

### Branch: At the first month with data

1. `SCREEN` `0.3.3` **Previous is a flat ring** - The earlier of the first added expense and the tracking start. No endless empty months behind it.

### Branch: If nothing was ever added

1. `SCREEN` `0.3.3` **Nothing added at all** - A new person: this month is the only month, so Previous and Next are both flat rings. ₹0, "Nothing added yet" and the Nothing added card.

### Branch: If it holds only card bills or money in

1. `SCREEN` `0.3.3` **₹0 and 0 expenses** - The card says "0 expenses", not "Nothing added yet". The card bill payment and the money in are listed below it, marked Not counted and Not spending.

### Branch: To see statistics

1. `SCREEN` `0.3.3` **Statistics in the top bar** - One green button at the right of the top bar: a line chart icon and the word "Statistics", one 48 high touch target, read as "Statistics". Not a button under the month card. A month with nothing in it has none.
2. `OUTCOME` `0.3.3` **Statistics** - Opens on this month and this scope (lane 02C).

### Branch: What went away

1. `AUTOMATIC` `0.3.3` **No last month figure** - Neither month screen shows last month's total. The website, README and store text are reworded to match.

### Branch: Swipe between months

1. `SCREEN` `0.3.3` **Swipe the month** - The page under the top bar follows the finger: the month card and its list. To the right for the month before, to the left for the next.
2. `OUTCOME` `0.3.3` **Same as Previous and Next** - The month name and the list move to that month. No swipe past a flat ring: the newest month, or the first month with data.

### Branch: Before the month beside is read

1. `SCREEN` `0.3.3` **Empty page coming in** - Swiped just after opening, before the month beside is read: the page coming in is the empty canvas until its numbers arrive, a moment later.

### Branch: Ideas, not drawn

- `TO DECIDE` **Pin the month card** - It stays under the top bar while the list scrolls.
- `TO DECIDE` **Tap a category row** - On Your month, it lists that category's expenses.

### Branch: If the category needs changing

1. `SCREEN` `0.3.3` **Choose category** - Food, Groceries, Travel, Rent and bills, Shopping, Fun, Medical, Card bill, Other. Then YOUR OWN and New category (lane 02B).

### Branch: If there are no expenses yet

1. `SCREEN` `NEW` **Activity (empty)** - Explains the list and offers Add one by hand.

### Branch: If a filter matches nothing

1. `SCREEN` `NEW` **Nothing here** - No payments match this filter yet.

### Branch: Search in Activity

1. `SCREEN` `1.0` **Activity** - The Spent and From splits tiles, the chips (Income among them, lane 02K) and the list.
2. `SCREEN` `0.3.3` **Search button** - Round, beside + Add, with the line search icon in a 48 target. Read as "Search payments".
3. `SCREEN` `0.3.3` **Search field** - Takes the tiles' place, with the keyboard up. The chips stay and narrow the results.
4. `AUTOMATIC` `1.0` **Matches as you type** - Payee, note, category or amount. Income by its category too: "salary", "pocket money".
5. `OUTCOME` `1.0` **3 expenses match · ₹750 in all** - Only the matches, with the total that counts for you. Income adds to the count, and to "in all" only under the Income chip: "1 income payment matches · +₹85,000 in all".

### Branch: Before anything is typed

1. `SCREEN` `0.3.3` **Search just opened** - The field shows "Payee, note, category or amount" with the keyboard up. Every payment of the chip stays listed, with no count line.

### Branch: By amount

1. `OUTCOME` `0.3.3` **Whole payment or your share** - 450 finds a ₹450 split whose share is ₹150. ₹, commas and paise are ignored.

### Branch: If one matches

1. `OUTCOME` `0.3.3` **1 expense matches · ₹186 in all** - The words follow the count, and the total still says what it counts for you.

### Branch: If the matches count for nothing

1. `OUTCOME` `0.3.3` **2 expenses match** - Card bill payments, money in or the Ignored chip: the line has no total.

### Branch: If nothing matches

1. `SCREEN` `0.3.3` **No payments match** - The line names the chip: Nothing in All matches "Zomato". Clear search shows every payment again.

### Branch: To leave search

1. `OUTCOME` `0.3.3` **Tiles come back** - Back closes search and brings the tiles back.

### Branch: Rows in lists

1. `SCREEN` `NEW` **More row kinds** - Money in, an untitled payment and an amount that could not be read.

### Branch: Payee known only by its UPI ID

1. `SCREEN` `NEW` **UPI ID as the name** - Kept whole and broken only after the @: Home, Review payments, Add to expenses, Expense added, Same split?, Split. Sorted., Money received.

### Branch: When a list scrolls

1. `SCREEN` **Home, Activity, Groups or You** - The person scrolls the list down.
2. `AUTOMATIC` `0.3.3` **Canvas strip on top** - A strip the status bar's height, in the canvas colour, stays above the content. Rows are cut off under it. No fade, no divider.
3. `OUTCOME` `0.3.3` **Clean top edge** - The status bar stays readable in both themes.

### Branch: Screens with a top bar

1. `OUTCOME` **Unchanged** - Pushed screens already start below the status bar; content is cut off under their top bar.

### Branch: After a theme switch

1. `AUTOMATIC` `0.3.3` **Bar icons follow the app** - Status and navigation bar icons switch with the app theme, not the phone's.

### Branch: Taller status bars

1. `AUTOMATIC` **Height from the phone** - The strip uses the real inset (cutouts 24 to 52 dp), never a fixed height.

## 02B Categories

Two new built-in categories, and categories of the person's own. Also: move a payee's older payments too, and four more icons.

### Main path

1. `SCREEN` `0.3.3` **Choose category** - …, Fun, Medical, Card bill, Other. Then YOUR OWN: the person's categories and a last row "New category": "Name it and pick an icon".
2. `SCREEN` `0.3.3` **New category** - Name (hint "Pets, gym, school") and a grid of 3D icons, 5 a row. The chosen one has a ring and a check.
3. `DECISION` **Save category** - Is the name filled in and new?
4. `OUTCOME` `0.3.3` **Chosen for this payment** - Back where they were, with the new category picked. Their own categories list after the built-ins.

### Branch: With none of their own yet

- `SCREEN` `0.3.3` **Choose category** - The YOUR OWN label with only the New category row under it.
- `SCREEN` `0.3.3` **Categories row on You** - "9 built in · none of your own" in the More card.

### Branch: If the name is blank

1. `SCREEN` `0.3.3` **Name needed** - The Name field says so in text. Nothing is saved.

### Branch: If the name is taken

1. `SCREEN` `0.3.3` **Name already used** - Same as a built-in or one of their own, ignoring case and spaces.

### Branch: While the name is typed

1. `SCREEN` `0.3.3` **Save on the keyboard** - With the keyboard up, Save category sits on top of it and the page scrolls under Save.

### Branch: To manage them

1. `SCREEN` `0.3.3` **You** - A "Categories" row in the More card.
2. `SCREEN` `0.3.3` **Categories** - Their own first, each with Edit; then the built-in ones, not editable.
3. `SCREEN` `0.3.3` **Edit category** - The same form, plus "Delete category".

### Branch: One with no expenses

1. `SCREEN` `0.3.3` **No expenses yet** - Categories says so under its name, where the others show a count. Edit still opens it.

### Branch: To delete one

1. `DECISION` `0.3.3` **Delete Pets?** - "12 expenses move to Other. This cannot be undone." "Delete category" or "Keep it".
2. `OUTCOME` `0.3.3` **Moved to Other** - Nothing else is lost. "Do this every time" rules for it end.

### Branch: To delete one with one or none

- `DECISION` `0.3.3` **Delete Pets?** - "1 expense moves to Other." Then "This cannot be undone." on a line of its own.
- `DECISION` `0.3.3` **Delete Gym?** - "No expenses are in it." Then "This cannot be undone."

### Branch: Shared with others

1. `AUTOMATIC` `0.3.3` **Others see Other** - Their own categories never leave the phone. Groups, Family and the friends' page show the built-in fallback, Other.

### Branch: Their own category in use

- `SCREEN` `0.3.3` **First chip** - Add to expenses and the Edit payment sheet put the chosen one first: Gym, Food, Groceries, More.
- `SCREEN` `0.3.3` **Add expense** - Its category chips list their own after the built-in ones: …, Card bill, Other, Pets, Gym.
- `SCREEN` `0.3.3` **Payment rows** - Home, Activity and Your month show its icon and "Pets · UPI".
- `SCREEN` `0.3.3` **Add all** - Review payments' Add all sheet gives it a line of its own after the built-in ones.

### Branch: The new built-ins

1. `AUTOMATIC` `0.3.3` **Medical and Card bill guessed** - Pharmacy, hospital or 1mg: Medical. CRED or credit card: Card bill. Splitwise "Medical expenses" imports as Medical.
2. `OUTCOME` `0.3.3` **Card bill not counted** - In spending; see lane 06.

### Branch: Where Card bill is chosen

- `SCREEN` `0.3.3` **Add to expenses** - No Count it in and no "Split it instead"; the button reads "Add". Chips Card bill, Food and More on one line.
- `SCREEN` `0.3.3` **Expense detail, editing** - No "Count it in" while Card bill is chosen: a card bill payment never counts in Family. Chips Card bill, Food and More on one line.

### Branch: A card bill payment waiting

- `SCREEN` `0.3.3` **Payment detected on Home** - Add and Ignore only: no Split, and no "Last time you split" line.
- `SCREEN` `0.3.3` **Payment notification** - Add and Ignore; no Split action.
- `SCREEN` `0.3.3` **Split it** - Opened for a card bill payment: "Nothing to split here", with Go back. Split what the card bought instead.

### Branch: Choosing for a split

1. `SCREEN` `0.3.3` **No Card bill to choose** - Choose category opened for a split expense leaves Card bill out: a card bill is never split. Under YOUR OWN: "Only you see these. The others in this split see Other."

### Branch: Change the others too

1. `SCREEN` **Expense detail** - The person changes the category of a payment, here Other to Medical.
2. `SCREEN` `0.3.3` **Change the others too?** - "5 older payments to Apollo Pharmacy are still in Other." Only their own payments to this payee count; splits a friend paid are left out.
3. `DECISION` `0.3.3` **Move all 5, or only this one?** - "Move all 5 to Medical" or "Only this one".
4. `OUTCOME` `0.3.3` **5 payments moved** - A bar at the top: "Now in Medical", with Undo that puts each one back in its own old category.

### Branch: Only this one

1. `OUTCOME` `0.3.3` **Nothing else changes** - Only this payment moves. No bar.

### Branch: One older payment

1. `SCREEN` `0.3.3` **Change the other one too?** - The words follow the count: "1 older payment to Apollo Pharmacy is in Shopping." and "Move it to Medical".

### Branch: Older ones in several categories

1. `SCREEN` `0.3.3` **In other categories** - "3 older payments to Apollo Pharmacy are in other categories." Move all 3 to Medical takes them all to the new one.

### Branch: No older payments

1. `OUTCOME` **No question** - Nothing else to move: the change is saved, as in 0.3.2.

### Branch: More category icons

1. `SCREEN` `0.3.3` **New category** - Four more icons end the grid: pet, gift, fuel and school, in Line and 3D like the rest. Pets has the paw.
2. `OUTCOME` `0.3.3` **Shown on this phone** - Categories, Choose category, Your month, Statistics and Activity show the icon. Groups, Family and the friends' page still see Other.

### Branch: Ideas, not drawn

1. `TO DECIDE` **Your top three chips** - The quick chips become the person's most-used categories.

## 02C Statistics

Spending by category, people and time, for any range of dates, for Me, Family, a group or a friend. Also: export as CSV.

### Main path

1. `SCREEN` `0.3.3` **Your month** - The Statistics button at the right of the top bar: a chart icon and the word.
2. `SCREEN` `0.3.3` **Statistics** - Opens on the scope it came from, shown by the picker in the top bar ("Me"). One row of date chips: This month, Last month, Last 3 months, This year, Custom. Tiles Spent and A day.
3. `DECISION` `0.3.3` **Category, People or Time?** - A segmented toggle above the tiles.
4. `SCREEN` `0.3.3` **By category** - Rows biggest first: icon, name, amount, percent and a bar. The percentages add up to 100.
5. `OUTCOME` `0.3.3` **Its expenses** - Tapping a row lists them.

### Branch: One category, on Family or a group

- `SCREEN` `0.3.3` **Family** - "Family · 1 to 27 Nov 2026". Rows as Family month draws them: "Food · Meera paid".
- `SCREEN` `0.3.3` **A group** - "Flat 302 · 1 to 27 Nov 2026". Rows say who paid, "Food · Rahul paid", with the group's name.

### Branch: To change whose

1. `SCREEN` `0.3.3` **Scope picker** - At the right of the top bar: "Me", "Family", or the group's or friend's name cut with "…", and a chevron.
2. `SCREEN` `0.3.3` **Show statistics for** - A bottom sheet: Me, Family when it is set up, then each group and friend. A tick on the chosen one.
3. `OUTCOME` `0.3.3` **Statistics for them** - The picker shows the new name. The dates and the view stay; People follows the choice.

### Branch: People, in Family

1. `SCREEN` `0.3.3` **What each of you paid** - Avatar, name, amount, percent and a bar per person.

### Branch: People, in a group

1. `SCREEN` `0.3.3` **Each member's share** - "Paid ₹X" as the second line. Settlements are never counted.

### Branch: People, for a friend

1. `SCREEN` `0.3.3` **A friend's statistics** - The picker shows the users icon and "Rahul". "Group spent", then each share with "Paid ₹X".

### Branch: People, in Me

1. `SCREEN` `0.3.3` **By group and By account** - Replace People: where the money went and which account paid.

### Branch: Time

1. `SCREEN` `0.3.3` **Over time** - Bars by day up to 31 days, by week up to about 4 months, by month beyond. One bar is chosen and shows its amount and date (the tallest at first); a dashed line for the average. Then "Biggest expenses".

### Branch: Time, another bar chosen

1. `SCREEN` `0.3.3` **A bar chosen** - Tap or drag: that bar shows its amount and date, "₹2,640 · Thu 26 Nov", and the label moves to it.

### Branch: Time, a year or more

- `SCREEN` `0.3.3` **This year** - "Spent each month", one letter a month under the bars, and "Average ₹17,415 a month".
- `SCREEN` `0.3.3` **More than a year** - Only the first, middle and last bars are named: Nov 25, May 26 and Nov 26.

### Branch: Custom range

1. `SCREEN` `0.3.3` **Choose dates** - A sheet with From and To (the phone's date picker) and "Show". If To is before From: "The last day is before the first day."
2. `OUTCOME` `0.3.3` **Range shown** - Not remembered: next time it opens on the month again.

### Branch: If nothing is in the range

1. `SCREEN` `0.3.3` **Nothing in these dates** - An empty state with the chart icon. The toggle, the tiles and Export as CSV are left out.

### Branch: Nothing in the range, for Me or Family

- `SCREEN` `0.3.3` **Me** - "You have no expenses from 1 to 27 Nov 2026. Try other dates."
- `SCREEN` `0.3.3` **Family** - "The family has no expenses from 1 to 27 Nov 2026. Try other dates."

### Branch: If there is nobody to compare

1. `SCREEN` `0.3.3` **Nobody to compare yet** - "Add a group or set up Family to compare people." By account still shows under it. No picker: Me is the only choice.

### Branch: While the figures are read

1. `SCREEN` `0.3.3` **Top bar and chips only** - Until the first read answers, nothing else is drawn under the date chips.

### Branch: Other ways in

- `SCREEN` `0.3.3` **Family month** - The same Statistics button in its top bar opens on Family.
- `SCREEN` `0.3.3` **Group page** - A "Statistics" row opens on that group.
- `SCREEN` `0.3.3` **Friend page** - A "Statistics" row, "Who spent what, and when", opens on that friend.

### Branch: How A day is counted

1. `AUTOMATIC` `0.3.3` **A day** - Spent divided by the days from the later of range start and tracking start to the earlier of range end and today.

### Branch: Export as CSV

1. `SCREEN` `0.3.3` **Export as CSV** - A secondary button at the end of each view: "42 expenses from 1 to 27 Nov 2026, as a file to save or share."
2. `SCREEN` `0.3.3` **Export sheet** - The dates, whose expenses and one row per expense. Bank messages are never in the file.
3. `DECISION` `0.3.3` **Share, or Save to Downloads?** - Share opens Android's share sheet. Saving asks for no permission.
4. `OUTCOME` `0.3.3` **Saved to Downloads** - A bar where they tapped names the file, sumbuddy-2026-11.csv, with Open.

### Branch: On Family or a group

1. `SCREEN` `0.3.3` **Family export sheet** - Whose shows the users icon and the family's or group's name. Each row has the date, payee, category, amount and who paid; a group's adds your share.

### Branch: If no app opens CSV files

1. `OUTCOME` `0.3.3` **Saved, with no Open** - "Saved to Downloads" and sumbuddy-2026-11.csv. Open is left out when no app on the phone opens CSV files.

### Branch: If it cannot save

1. `SCREEN` `0.3.3` **Could not save** - "The phone's storage is full." No half-written file is kept. Try again saves again.

### Branch: If it fails another way

1. `SCREEN` `0.3.3` **Try again in a moment** - "Could not save" for any reason but full storage, with Try again.

### Branch: If it cannot share

1. `SCREEN` `0.3.3` **Could not share** - The file for the share sheet could not be written. The same bar with Try again; nothing is shared.

## 02D Lent: marking a payment

A payment the person made for a friend is marked as lent. It stays out of spending and waits to come back.

### Main path

1. `SCREEN` `0.4.0` **Payment waiting** - Home's payment card, Add to expenses or Expense detail offers "Lent to a friend".
2. `SCREEN` `0.4.0` **Lent to a friend** - A modal rises: the payment, "Who did you lend it to?", Name, PEOPLE, Note (optional). Mark as lent.
3. `DECISION` `1.0` **Can it still be lent?** - Checked in the same write: not split, not already lent, paid back or moved, still on the phone, in rupees or an added currency.
4. `AUTOMATIC` `0.4.0` **Marked as lent** - Status LENT; a loan is stored with the friend, amount, day, note and payment. Its notification goes; Family follows.
5. `SCREEN` `0.4.0` **Lent (result)** - "Lent to Priya", "₹2,500 is left out of your November spending.", what Priya still owes, Done and Undo.
6. `OUTCOME` `0.4.0` **Back where they started** - Done goes back to Home, Activity, or the Review stack, which shows its next card.

### Branch: From Review payments

1. `SCREEN` `0.4.0` **Review card** - Footer Ignore, Lent, Add, equal width. TalkBack has a third action, "Lent to a friend". A card bill payment keeps Ignore and Add.
2. `SCREEN` `0.4.0` **Lent to a friend** - The same modal. The progress line counts the card as done; the top Undo takes it back.
3. `SCREEN` `0.4.0` **All sorted** - A third line: "Lent 1" / "Not counted. Listed under Lent and borrowed."

### Branch: While something borrowed is open

1. `SCREEN` `1.0` **Lent or paid back (no match)** - The friend button opens a choice. Lent to a friend is chosen when nobody matches; Paying a friend back is lane 05E.

### Branch: From the Payment detected notification

1. `SCREEN` **Payment detected** - The notification does not change: Add, Split, Ignore. A tap opens Add to expenses.
2. `SCREEN` `0.4.0` **Add to expenses** - "Split it instead" and "Lent to a friend" under Add to November.

### Branch: Typing a new name

1. `SCREEN` `0.4.0` **Add "Sneha"** - The first row offers the typed name as a new person, chosen. A name already listed picks that person.
2. `AUTOMATIC` `0.4.0` **New person remembered** - Kept while they have a loan, repaid or not.

### Branch: Nobody known yet

1. `SCREEN` `0.4.0` **Type the name** - Signed out, first loan: no PEOPLE list, the line "Type the name of the person you lent it to."

### Branch: Nobody chosen

1. `SCREEN` `0.4.0` **Choose who you lent it to** - Alert icon and words under the list. The button stays enabled.

### Branch: With a note

1. `SCREEN` `0.4.0` **Note typed** - Rahul chosen, "For the trip".

### Branch: If it cannot be lent

1. `SCREEN` `1.0` **Nothing to mark here** - Gone, split, a card bill payment, already lent, paid back or moved, or in a currency not added: one line says which, then Go back.

### Branch: Undo on the result

1. `AUTOMATIC` `0.4.0` **Not lent, without asking** - The loan goes; the payment is waiting, added or ignored again, as it was before.

### Branch: Where a lent payment shows

- `SCREEN` `0.4.0` **Activity** - "Lent to Priya · UPI", ₹2,500, "Not spending". The tiles do not change.
- `SCREEN` `0.4.0` **Home, Latest** - The same row first under LATEST.
- `SCREEN` `0.4.0` **Month view** - NOT COUNTED IN SPENDING: "Lent", 2 payments, ₹7,500.
- `SCREEN` `0.4.0` **Activity search** - "priya" finds it; "1 expense matches".

### Branch: Where it is left out

- `OUTCOME` `1.0` **Not in totals** - Spent, Statistics, Export as CSV and the Family month leave it out; so do the Family, Splits and Ignored filters.
- `OUTCOME` `0.4.0` **Still on the card bill** - A lent payment made with a credit card stays part of that card's bill.

### Branch: From an old notification

- `SCREEN` `0.4.0` **Already sorted** - Add to expenses: "You marked this payment as lent."
- `SCREEN` `0.4.0` **Nothing to split here** - Split it: "This payment is marked as lent, so it is not split."

### Branch: Not lent after all

1. `SCREEN` `0.4.0` **Expense detail (lent)** - No Edit. "Not counted: lent to a friend", the loan row (opens the loan), Not lent.
2. `DECISION` `0.4.0` **Not lent after all?** - Says where the payment goes back to, and how many repayments go too.
3. `AUTOMATIC` `0.4.0` **Loan removed** - With its repayments; their money in is plain money in again.
4. `OUTCOME` `0.4.0` **As it was before** - Waiting on Home, counted in its month (and shared with Family again), or Ignored.

### Branch: Not offered

1. `OUTCOME` `1.0` **No Lent button** - A split payment, a card bill payment and a friend's expense. Money in offers Borrowed from a friend instead (lane 02H).

## 02E Payment notifications

Experimental, and off unless turned on. Payments are read from bank emails and from payment and bank app notifications. The text never leaves the phone.

### Main path

1. `SCREEN` `1.0` **You** - TRACKING: Payment notifications, Off. Also from the note's second row (lane 02G).
2. `SCREEN` `1.0` **Payment notifications (intro)** - EXPERIMENTAL. "Find payments in your notifications": bank emails, payment and bank apps, stays on this phone. Allow notification access, or Not now.
3. `SCREEN` `1.0` **Notification access (Android)** - Android's page for SumBuddy, with the Allow notification access switch.
4. `DECISION` `1.0` **Notification access (Android, allow?)** - "Allow notification access for SumBuddy?" Allow or Deny.
5. `AUTOMATIC` `1.0` **Turned on** - Back in the app with access: reading starts now. Nothing from before is read.
6. `SCREEN` `1.0` **Payment notifications (on)** - "On since 12 Nov". APPS ON THIS PHONE, each with its switch. Its payments join lane 02.
7. `OUTCOME` `1.0` **You (on)** - Payment notifications: On · 5 apps.

### Branch: If Not now, or no access

1. `OUTCOME` `1.0` **Nothing is read** - The intro stays as it was; You says Off.

### Branch: If Android locks it

1. `SCREEN` `1.0` **One more step for notification access** - Android 13 and later, installed from a downloaded file. Lane 01B.

### Branch: Further down the page

- `SCREEN` `1.0` **Payment notifications (on, end of the page)** - SO FAR "5 payments found" / "3 were already in SumBuddy · 2 could not be read"; the Gmail tip; Open Android's notification access.
- `SCREEN` `1.0` **Payment notifications (Outlook tip)** - Outlook found and Gmail not: "Bank emails in Outlook".
- `SCREEN` `1.0` **Payment notifications (intro, end of the page)** - The note on Android's warning, above the pinned buttons.
- `SCREEN` `1.0` **Payment notifications (intro, from 1 Jan)** - The body starts "Since January, some banks no longer send an SMS for small payments."

### Branch: Other states

- `SCREEN` `1.0` **Payment notifications (switched off)** - "Not read while payment notifications are off." The app rows dim.
- `SCREEN` `1.0` **Payment notifications (every app off)** - Every app found is switched off, so nothing is read until one is on. You says "On · all apps off".
- `SCREEN` `1.0` **Payment notifications (no listed apps)** - "None of these apps are on this phone" and the apps it reads. SO FAR "Nothing found yet".
- `SCREEN` `1.0` **Payment notifications (access taken away)** - "Notification access is off in Android, so nothing is read. Turn it on again to go on."
- `SCREEN` `1.0` **You (payment notifications need access)** - "Needs access in Android", after the alert icon.

### Branch: Which notifications are read

1. `DECISION` `1.0` **A listed app?** - Gmail, Outlook, Google Pay, PhonePe, Paytm, BHIM, Amazon Pay, CRED and five bank apps. Nothing of any other app is read.
2. `DECISION` `1.0` **On, and new?** - The feature and the app are on, it was posted after the feature was turned on, and it is not a summary or ongoing.
3. `DECISION` `1.0` **A payment?** - An email must name a bank. One-time codes, offers, failed payments, requests, reminders and balances are skipped.
4. `AUTOMATIC` `1.0` **Stored without the text** - Only the payment and a note that it was read. Then the same steps as an SMS payment (lane 02).

### Branch: The same payment twice

1. `DECISION` `1.0` **Already in?** - The same amount and direction, and the same reference or at most 15 minutes apart.
2. `OUTCOME` `1.0` **Counted once** - The first report is kept. A bank SMS wins and takes the row over: from then on it is an SMS payment.

### Branch: What was read

1. `SCREEN` `1.0` **What we've read (notifications on)** - PAYMENT NOTIFICATIONS: "5 payments found" / "Text never stored".

### Branch: Ideas, not built

- `LATER` **Fill in from the second alert** - When two apps report one payment, take the account, payee or reference the first one lacked.
- `LATER` **Card bills from statement emails** - Read the bill from the bank's statement email.
- `LATER` **More listed apps** - Slice, Jupiter, Fi, MobiKwik, PayZapp and YONO Lite, once their texts are known.
- `LATER` **A debug screen** - For the owner only: what each app's notification gave, never its text, to tune the reading.

## 02F Quick add

Add an expense in two taps without opening SumBuddy first: a Quick Settings tile and a launcher shortcut, both named Add expense.

### Main path

1. `SCREEN` `1.0` **Quick Settings tile (Android)** - Swipe down from the top: the tile "Add expense" / "SumBuddy".
2. `DECISION` `1.0` **Phone locked?** - Android asks to unlock first. Cancelled: nothing opens.
3. `SCREEN` `1.0` **Add expense (keyboard up)** - The Add tab over Home, on Expense, with the switch Expense | Income first (lane 02K), then the photo row (lane 02I). The amount focused and the number keyboard up. What was typed earlier today is still there (lane 02L).
4. `OUTCOME` `1.0` **Expense added** - Add to November stores it. Done goes to Home. Back from the Add tab goes to Home and keeps what was typed.

### Branch: From the app icon

1. `SCREEN` `1.0` **Launcher shortcut (Android)** - The shortcut "Add expense" in the launcher's popup.
2. `SCREEN` `1.0` **Add expense (keyboard up)** - The Add tab over Home, on Expense, with the switch Expense | Income first (lane 02K), then the photo row (lane 02I). The amount focused and the number keyboard up. What was typed earlier today is still there (lane 02L).

### Branch: To add the tile

1. `SCREEN` `1.0` **You (More)** - More: Quick add / "Add an expense from Quick Settings". Also the note's first row (lane 02G).
2. `SCREEN` `1.0` **You (Quick add sheet)** - "Add an expense in two taps, without opening SumBuddy first." Quick Settings tile and From the app icon. Add tile to Quick Settings.
3. `DECISION` `1.0` **Add the tile? (Android)** - Android 13 and later: "SumBuddy wants to add the following tile to Quick Settings". Add tile or Do not add tile.
4. `SCREEN` `1.0` **You (Quick add sheet, tile added)** - Tile added, and Done.
5. `OUTCOME` `1.0` **You (More, tile added)** - "Tile added to Quick Settings".

### Branch: If Android did not add it

1. `SCREEN` `1.0` **You (Quick add sheet, not added)** - "Android did not add the tile. You can add it yourself:" and the three steps. Try again, or Close.

### Branch: Android 12 or older

1. `SCREEN` `1.0` **You (Quick add sheet, Android 12 or older)** - No dialog. TO ADD THE TILE: swipe down twice, tap the pencil, drag Add expense into your tiles.

### Branch: Other cases

- `OUTCOME` `1.0` **Already on Add expense** - A second tap keeps the form as it is; the typed amount stays.
- `OUTCOME` `1.0` **Before onboarding is done** - The app opens at its onboarding step.
- `OUTCOME` `1.0` **Tile removed** - You and the note offer it again.

### Branch: The icons

1. `SCREEN` `1.0` **Shortcut and tile icons** - The plus on the launcher's masks, and as a white tile icon. Both read Add expense.

### Branch: Ideas, not built

- `LATER` **Paid with UPI from quick add** - Start "Paid with" on UPI when the tile or the shortcut opens Add expense.
- `LATER` **A Review payments shortcut** - A second launcher shortcut.
- `LATER` **A home-screen widget** - The month's total and an Add button.

## 02G The small-payments note

From January 2027 some banks stop sending an SMS for payments of ₹500 or less. A slim banner on Home says so once, with two quicker ways to add.

### Main path

1. `SCREEN` `1.0` **Home (note)** - A banner under the greeting: "Fewer SMS for small payments" / "₹500 or less, from January". Me and Family sides, SMS and manual mode.
2. `SCREEN` `1.0` **Home (note, sheet)** - A sheet: HEADS UP, the words, "Add an expense in two taps", "Try payment notifications", and Got it.
3. `DECISION` `1.0` **Got it?** - Back, a tap above the sheet or a swipe down keeps the banner.
4. `OUTCOME` `1.0` **Gone for good** - Got it removes the banner on this install.

### Branch: Add an expense in two taps

1. `DECISION` `1.0` **Add the tile? (Android)** - Android 13 and later. Older phones get the steps (lane 02F).
2. `SCREEN` `1.0` **Home (note, tile added)** - "Quick Settings tile added" / "Swipe down from the top to find Add expense."

### Branch: Try payment notifications

1. `SCREEN` `1.0` **Payment notifications (intro)** - Or the settings screen when they are on (lane 02E).
2. `SCREEN` `1.0` **Home (note, both done)** - "Payment notifications are on" / "Reading 5 apps".

### Branch: After the update

1. `SCREEN` `1.0` **Home (what's new and note)** - The "Updated to 1.0.0" bar first, then the banner (lane 09C).

### Branch: Other states

- `SCREEN` `1.0` **Home (manual mode, note)** - The Auto-tracking tip waits until Got it.
- `SCREEN` `1.0` **Home (manual mode, note, sheet)** - "These make adding small payments quicker:"
- `SCREEN` `1.0` **Home (note, from 1 Jan)** - "₹500 or less, since January"; "Since January, some banks no longer send an SMS for payments of ₹500 or less."
- `SCREEN` `1.0` **Home (family, note)** - The banner above the Family spent card.
- `SCREEN` `1.0` **Home (largest text)** - The banner wraps; nothing is cut.
- `SCREEN` `1.0` **Home (note, largest text)** - The words scroll under a pinned Got it.

### Branch: In another currency

1. `OUTCOME` `1.0` **No note** - Home in another currency does not show it (lane 09D).

### Branch: Ideas, not built

1. `LATER` **Months that look short** - Find months with fewer small payments than before, and say so.

## 02H Money in: borrowed

Money in from a friend can be marked as borrowed. It stays money in, is never spending, and waits to be given back.

### Main path

1. `SCREEN` `1.0` **Expense detail (money in)** - The money in's page: Borrowed from a friend, and Delete expense.
2. `SCREEN` `1.0` **Borrowed from a friend (a known person matches)** - A modal: the money in, PEOPLE and Note. Rahul is chosen: "Matches the name on the money in". Mark as borrowed.
3. `DECISION` `1.0` **Can it be marked?** - Still here, not deleted, not a refund, in rupees or an added currency, not a repayment, not already borrowed, not counted as income.
4. `AUTOMATIC` `1.0` **Marked as borrowed** - A borrowed loan with the friend, amount, day, note and money in. The money in does not change. Its "paying you back?" notification goes.
5. `SCREEN` `1.0` **Borrowed (result)** - Only what is still to give back to them, never netted with what they owe. Done and Undo.
6. `OUTCOME` `1.0` **Back where they started** - Undo deletes the loan without asking.

### Branch: Count as income

1. `SCREEN` `1.0` **Expense detail (plain money in)** - Borrowed from a friend, and the Count as income card after the list card.
2. `AUTOMATIC` `1.0` **Go to lane 02K** - Counted as income, its page offers Not income; Borrowed from a friend shows again only after it.

### Branch: The name on the money in

- `SCREEN` `1.0` **Borrowed from a friend (name from the money in)** - Nobody known matches: "Add "Sneha Rao"" is chosen, from the cleaned name. It can be edited or cleared.
- `SCREEN` `1.0` **Borrowed from a friend (only a UPI ID)** - Name stays empty: "The bank showed only a UPI ID. Type who it was from."
- `SCREEN` `1.0` **Borrowed from a friend (two people match)** - Nobody is chosen: "2 people match. Choose who it was from."

### Branch: Nobody chosen

1. `SCREEN` `1.0` **Borrowed from a friend (nobody chosen)** - The error in words with the alert icon. The button stays enabled.

### Branch: If it cannot be marked

1. `SCREEN` `1.0` **Nothing to mark here (already borrowed)** - Gone, deleted, a refund, a currency not added, a repayment, or already borrowed: one line says which.

### Branch: While a loan to them is open

1. `SCREEN` `1.0` **Expense detail (money in, can be marked)** - Mark as repaid stays first (lane 05B), then Borrowed from a friend.

### Branch: From Money received

1. `SCREEN` `1.0` **Money received (a loan, part)** - A third answer to "Was this Rahul paying you back?". It writes nothing.
2. `SCREEN` `1.0` **Borrowed from a friend (a known person matches)** - In Money received's place, with Rahul chosen.

### Branch: From Add a loan

1. `SCREEN` `1.0` **Add a loan (money in from your bank)** - "Came into your bank?" lists money in that can be marked (lane 05D).
2. `SCREEN` `1.0` **Borrowed from a friend (name from the money in)** - For the money in picked, so the loan is linked to it.

### Branch: Not borrowed

1. `SCREEN` `1.0` **Expense detail (money in, borrowed)** - One row opens the loan: "₹1,000 of ₹3,000 still out". Not borrowed, and Delete expense.
2. `DECISION` `1.0` **Expense detail (not borrowed, asked)** - The loan and its repayments go; payments that gave it back go back as they were.
3. `OUTCOME` `1.0` **Plain money in** - It can be marked again.

### Branch: Never asked

1. `AUTOMATIC` `1.0` **Not a repayment** - Money in marked as borrowed is never asked "paying you back?" and never offers Mark as repaid.

### Branch: Where it shows

- `SCREEN` `1.0` **Activity (income row)** - "Borrowed from Sneha", "Not spending". The tiles do not change.
- `SCREEN` `1.0` **Home (lent and borrowed, GROUPS)** - LATEST starts with the borrowed money in (lane 05C).

## 02I Fill in from a photo

On Add expense, a photo of a bill, an item or a price tag fills in the details. It is read on this phone and never uploaded.

### Main path

1. `SCREEN` `1.0` **Add expense (keyboard up)** - "Fill in from a photo" / "Best with a bill or price tag", under the switch, every way in. On the Expense side only: moving to Income drops the photo (lane 02K).
2. `SCREEN` `1.0` **Add expense (photo sheet)** - Take a photo, or Choose from your photos. "Read on this phone and never uploaded. Kept with this expense unless you turn off Keep this photo." Cancel.
3. `SCREEN` **Camera app** - The phone's own camera app takes the photo (system).
4. `SCREEN` `1.0` **Add expense (getting the photo reader ready)** - The first time only: "Only the first time · 42%". It needs internet once.
5. `SCREEN` `1.0` **Add expense (reading the photo)** - "You can type while it reads".
6. `SCREEN` `1.0` **Add expense (filled from a bill)** - ₹612.40, Apollo Pharmacy, Medical and Yesterday, each marked "From photo". Keep this photo, on.
7. `OUTCOME` `1.0` **Checked, then added** - The person changes what is wrong, then Add to November or Split this. What was typed is never overwritten.

### Branch: Choose from your photos

1. `SCREEN` `1.0` **Photo picker (Android)** - SumBuddy sees only the photo picked (Android's screen).

### Branch: No camera

1. `SCREEN` `1.0` **Add expense (photo sheet, no camera)** - Only Choose from your photos.

### Branch: What a photo can fill

- `SCREEN` `1.0` **Add expense (filled from a bill, scrolled)** - CATEGORY with FROM PHOTO; Date "Yesterday" / "From your photo · tap to change".
- `SCREEN` `1.0` **Add expense (filled from an item)** - A coffee cup: "Coffee" and Food. "No price found. Type the amount."
- `SCREEN` `1.0` **Add expense (filled from a price tag)** - Zudio, ₹1,299: "Printed price (MRP). Change it if you paid less."
- `SCREEN` `1.0` **Add expense (bill in another currency)** - "This bill looks like US dollars. Type the amount in rupees." The amount stays empty (lane 09D).
- `SCREEN` `1.0` **Add expense (bill from another month)** - "From your photo · counts in October", and Add to October.

### Branch: If it does not work

- `SCREEN` `1.0` **Add expense (could not read the photo)** - "Could not read this photo" / "Tap to try another, or type the details in".
- `SCREEN` `1.0` **Add expense (could not set up photo reading)** - "Could not set up photo reading", or "Photo reading needs internet once". A tap tries again.
- `SCREEN` `1.0` **Add expense (photo reading not available)** - "Photo reading needs Google Play services" / "Type the details in." Typing works as always.

### Branch: Change the photo

1. `SCREEN` `1.0` **Add expense (change the photo)** - Tap the filled row: Take another photo, Choose another photo, or Clear what the photo filled ("What you typed stays").
2. `OUTCOME` `1.0` **Back to the form** - A new photo fills what is empty or still the photo's. Clear empties only those fields.

### Branch: Largest text

1. `SCREEN` `1.0` **Add expense (filled from a bill, largest text)** - The photo row's words wrap; a tag moves under its label when the line is full.

### Branch: What leaves the phone

1. `AUTOMATIC` `1.0` **Read on this phone** - Google's ML Kit reads it and sends Google usage details, like the phone model, never the photo. The text read is never stored.

### Branch: Ideas, not built

- `LATER` **Gemini Nano for item photos** - Better words for things without text. Version 1.1, after a test on a Pixel.
- `LATER` **Hindi and other scripts** - ML Kit's Devanagari reader, about 0.5 MB more.
- `LATER` **A camera shortcut** - "Add from a photo" on Home or in quick add.
- `LATER` **Google's document scanner** - Crop and flatten the bill before it is read.
- `LATER` **A cloud read for hard photos** - Opt-in only. Not zero cost, and a privacy change.

## 02J A kept photo

A photo used on Add expense can be kept with the expense, on this phone only. It is never sent to groups, Family or anyone.

### Main path

1. `SCREEN` `1.0` **Add expense (filled from a bill)** - Keep this photo / "Saved on this phone only, with this expense". The switch starts on. Turned off, it stays off for this form.
2. `DECISION` `1.0` **Keep this photo?** - Left on, the photo is kept when the expense is added, without its location or camera details. Turned off, it is not kept.
3. `OUTCOME` `1.0` **Expense added** - Add to November. If the phone is full, it is added without the photo and says so.
4. `SCREEN` `1.0` **Expense detail (with a photo)** - PHOTO under the details: "Kept on this phone only. Never sent to groups or Family."
5. `SCREEN` `1.0` **Photo of an expense** - The whole photo; pinch to zoom. Remove photo.
6. `DECISION` `1.0` **Photo of an expense (remove?)** - "It is deleted from this phone. The expense stays as it is." Remove photo, or Keep it.
7. `OUTCOME` `1.0` **Detail without the photo** - Back on the expense, without the Photo section.

### Branch: With Split this on

1. `SCREEN` `1.0` **Add expense (filled from a photo, split on)** - "Keep this photo" / "Not kept for a split. Turn off Split this to keep it." Next: choose split.

### Branch: Switch off, or the form is emptied

1. `AUTOMATIC` `1.0` **Not kept** - The copy made for reading is deleted when the expense is added or the form is emptied. A form left unfinished is emptied the next time the app opens on a later day.

### Branch: When a kept photo is deleted

- `OUTCOME` `1.0` **With its expense** - Delete expense, or Undo on Expense added. The delete dialog says the photo goes too.
- `OUTCOME` `1.0` **A daily sweep** - Photos that no expense names are deleted.
- `OUTCOME` `1.0` **Delete account and data** - Every kept photo goes, and on uninstall. Never backed up.

### Branch: If the photo's file is gone

1. `SCREEN` `1.0` **Photo of an expense (cannot be shown)** - "This photo cannot be shown." in the middle of the page. Remove photo stays, and asks first.

### Branch: Ideas, not built

- `LATER` **A photo after adding** - Add or keep a photo from Expense detail, or on an SMS payment.
- `LATER` **Keep a split's photo** - On the person's own row.
- `LATER` **Photos in You** - A line with their size, and Delete all photos.
- `LATER` **Share a kept photo** - To another app.
- `LATER` **A photo mark on rows** - In Activity and on Home.

## 02K Income

Money coming in, typed or read, shown beside what you spent. Me only and per currency. Never spending, and never in groups, splits, Family or the friends' link.

### Main path

1. `SCREEN` `1.0` **Home** - The card: SPENT IN NOVEMBER, ₹18,240, and the Income line "Income" / "+₹85,000". The plus in the bar adds (lane 02L).
2. `SCREEN` `1.0` **Add expense (keyboard up)** - The plus opens it on Expense, in the Add tab. "Expense" | "Income" comes first, also with Family chosen; never in a group's form.
3. `DECISION` `1.0` **Expense or Income?** - Moving the switch keeps the amount, the date and the first field. Each side keeps its own category and way.
4. `SCREEN` `1.0` **Add income** - "Where did it come from?", CATEGORY Salary, Pocket money, Gift, Interest, Other income (guessed from it), CAME IN AS Cash, UPI, Bank, and DATE. Then Add income.
5. `SCREEN` `1.0` **Added to November** - "₹2,000 from Mom is in your income." The tile "November income so far", the row, Done and Undo.
6. `OUTCOME` `1.0` **Home, Income updated** - The Income line reads "+₹87,000". LATEST starts with Mom, "Pocket money · UPI", "+₹2,000", "Income".

### Branch: From Your month

1. `SCREEN` `1.0` **Your month** - The Month Card's Income line, and INCOME after BY CATEGORY: one row per income category, then "+ Add income".
2. `SCREEN` `1.0` **Add income, a past month** - Opens on Income. A past month starts on its last day, "31 Oct"; this month starts on today.
3. `OUTCOME` `1.0` **Counted in its month** - The month of its date, India time, as spending.

### Branch: By itself

1. `AUTOMATIC` `1.0` **A bank message says salary** - A bank SMS or a bank app's notification, in rupees or an added currency. Not a card, a wallet, a refund, a reversal, cashback or a loan.
2. `AUTOMATIC` `1.0` **Counted as Salary** - Just me. Not when the same amount was typed within 3 days: its sheet then asks "Count both?".
3. `OUTCOME` `1.0` **Home's Income** - The Income line grows. Its page: "The bank's message says salary. Never counted as spending."

### Branch: Every time

1. `SCREEN` `1.0` **Count as income, Every time on** - "Every time from Bluepeak Software Pvt Ltd": on at the start for Salary and Pocket money, off for Gift, Interest and Other income.
2. `AUTOMATIC` `1.0` **The payer's rule** - Kept under the payer's name and UPI ID, on this phone only.
3. `OUTCOME` `1.0` **Later money counts by itself** - Its page: "You chose every time from Bluepeak Software Pvt Ltd." Not income can stop it.

### Branch: Home asks

1. `AUTOMATIC` `1.0` **A bank transfer from a company** - NEFT, IMPS or RTGS, ₹1,000 or more, read live in the last 30 days. No rule for the payer either way.
2. `SCREEN` `1.0` **Is this income?** - Home's Me side in rupees, in the payment card's slot, only when no payment or bar holds it (lane 02). MONEY IN, Income and Not income; "1 more after this".
3. `DECISION` `1.0` **Income or Not income?** - Income opens the Count as income sheet over Home. Cancel keeps the question.
4. `OUTCOME` `1.0` **Counted as income** - The bar "Counted as income" with Undo; the Income line grows. Undo asks again.
   - `OUTCOME` `1.0` **Kept as money in** - "You won't be asked about Lumen Design Studio LLP again." Undo asks again.

### Branch: Count as income

1. `SCREEN` `1.0` **The money in's page** - Plain money in: the Count as income card after the list card. Not on a refund, a repayment, borrowed money or a currency not added.
2. `SCREEN` `1.0` **Count as income (sheet)** - The five chips, Every time on or off. A line when it was typed already, looks like a refund, or is from your own account.
   - `SCREEN` `1.0` **Count as income (nothing chosen)** - Count as income tapped with no kind chosen: "Choose what kind of income it is." Nothing is counted.
3. `OUTCOME` `1.0` **Counted** - The page as income: "Counted in November's income" and why. The bar "Counted as income" with Undo.

### Branch: Not income

1. `SCREEN` `1.0` **An income's page** - Not income and Delete income. Mark as repaid and Borrowed from a friend show only after Not income.
2. `DECISION` `1.0` **Not income?** - The switch "Don't count money from Bluepeak Software Pvt Ltd by itself", off at the start.
   - `DECISION` `1.0` **Income (not income, asked, no switch)** - Read from an email, or with no payer name and no UPI ID: later money from them never counts by itself.
3. `OUTCOME` `1.0` **Plain money in** - "Not counted as income" / "It no longer counts in November's income.", with Undo.

### Branch: A typed income

1. `SCREEN` `1.0` **Edit, a typed income** - Amount, "Where did it come from?", the five income chips and Note. No Just me or Family, no spending category.
2. `DECISION` `1.0` **Delete this income?** - On any income's page. Only Delete currency removes typed income for good.
3. `OUTCOME` `1.0` **Ignored** - Under Activity's Ignored; Count it again counts it again.
   - `SCREEN` `1.0` **Add income (already in your income)** - "₹85,000 from Bluepeak Software Pvt Ltd on 1 Nov is already in your income." It never blocks.

### Branch: From an email

1. `AUTOMATIC` `1.0` **Read from an email** - Never counted or asked about by itself.
2. `SCREEN` `1.0` **Count as income, from an email** - "Read from an email, so it counts only when you choose." No Every time.

### Branch: Linked later

1. `AUTOMATIC` `1.0` **Borrowed, a repayment or a settle-up** - Linking counted money in takes it out of income (lanes 02H, 05B). A settle-up puts its plain category back for good.
2. `OUTCOME` `1.0` **Counted again** - After Not borrowed or Not a repayment, it counts again.

### Branch: In Activity

1. `SCREEN` `1.0` **Activity** - Chips All, Me, Family, Splits, Income, Ignored. An income row: the payer, "Salary · HDFC Bank ••4521", "+₹85,000", "Income".
2. `SCREEN` `1.0` **Income on** - One tile, INCOME IN NOV; income of every month, newest first. Nothing yet: "No income yet" and Add income.
3. `SCREEN` `1.0` **Search "salary"** - By payer, note, amount or income category: "1 income payment matches · +₹85,000 in all".

### Branch: Home, other states

- `SCREEN` `1.0` **Home (no income yet)** - Nothing counted this month yet: the Income line reads "₹0", never "+₹0".
- `SCREEN` `1.0` **Home (manual mode)** - "added by hand", ₹200 and Income "+₹2,000". No question without a bank app's notification.
- `SCREEN` `1.0` **Home (start fresh)** - ₹0, "nothing yet" and Income ₹0. "Add one by hand" opens the Add tab on Expense.
- `SCREEN` `1.0` **Home (US dollars)** - $412.50 and Income "+$1,200": income is kept per currency, on the Me side.
- `SCREEN` `1.0` **Home (manual mode, is this income?)** - In manual mode a bank app's notification of a company transfer asks too, when no payment waits.

### Branch: The card, how it looks

- `SCREEN` `1.0` **Home (Indonesian rupiah, long amounts)** - "IDR 12,450,000" shrinks to fit; "+IDR 3,500,000" stays on one line.
- `SCREEN` `1.0` **Home (largest text)** - The Income line stays on one line while "Income" and the amount fit; the bar shows icons alone; nothing is cut.
- `SCREEN` `1.0` **Home (month card held)** - The whole card presses as one, Income line and all, and opens Your month.

### Branch: On the Family side

- `SCREEN` `1.0` **Home (family)** - No Income line: income is yours alone. The plus, tapped here, opens Add with Family chosen.
- `SCREEN` `1.0` **Home (family month)** - FAMILY SPENT IN NOVEMBER, with no ring and no Income line.

### Branch: Add income, other states

- `SCREEN` `1.0` **Add income (amount not valid)** - Add income with ₹0: "That does not look right.", the shake and the reject haptic.
- `SCREEN` `1.0` **Add income (US dollars)** - AMOUNT IN US DOLLARS, the INR and USD chips, and CAME IN AS Cash or Bank (no UPI).
- `SCREEN` `1.0` **Add income (largest text)** - "Expense" and "Income" stay on one line each; the chips wrap; the footer stays pinned.

### Branch: Your month, other states

- `SCREEN` `1.0` **Month view (earlier month)** - Income "₹0" and "Nothing counted as income in October.", then "+ Add income".
- `SCREEN` `1.0` **Month view (US dollars, scrolled to Income)** - INCOME: Other income, 1 payment, "+$1,200", then "+ Add income". No card bill or family lines.

### Branch: An income's category

1. `SCREEN` `1.0` **Choose category (income)** - Only the five income categories. "To make it plain money in, tap Not income on its page."

### Branch: Ideas, not built: counting

- `LATER` **Income in Statistics and the CSV** - By category and month, and a column in the export.
- `LATER` **A month that starts on payday** - From one salary to the next.
- `LATER` **Repeating income** - "Add every month" for cash pocket money.
- `LATER` **Refunds that lower spending** - Instead of staying money in.
- `LATER` **What is left over** - Income less what was spent, as words or a figure.

### Branch: Ideas, not built: categories and words

- `LATER` **Your own income categories** - And editing the five.
- `LATER` **Pension and DBT words** - Read as income from the bank's message.
- `LATER` **A neutral Interest icon** - The sprout carries a ₹ coin, odd in other currencies.
- `LATER` **A Freelance category** - Beside the five.

## 02L Add in the bar

A plus in the middle of the bottom bar adds an expense or an income. The form shows in its own tab, above the bar.

### Main path

1. `SCREEN` `1.0` **Any tab** - The bar has five items: Home, Groups, Add, Activity, You. Add is a round plus in the middle.
2. `SCREEN` `1.0` **The plus tapped** - The green pill slides to the plus and reads "Add". The form shows in the tab: "Add expense", with Expense | Income first. The keyboard opens on the amount and covers the bar.
3. `DECISION` `1.0` **Expense or Income?** - The switch (lane 02K).
4. `SCREEN` `1.0` **Add to November** - The form's button, above the keyboard or above the bar.
5. `OUTCOME` `1.0` **Expense added** - Today's page. Done or Undo.
6. `OUTCOME` `1.0` **Back where you were** - Done shows the tab the plus was tapped on. The form is empty next time.

### Branch: Left before adding

1. `SCREEN` `1.0` **Another tab, or Back** - What was typed is kept.
2. `AUTOMATIC` `1.0` **Kept for today** - The plus brings it back until it is added, the day ends or the app is closed.

### Branch: Other ways in

- `SCREEN` `1.0` **Activity's "+ Add", "Add one by hand", quick add** - The same tab.
- `SCREEN` `1.0` **A group's "+ Add", Your month's "+ Add income"** - Their own page, with Back.

### Branch: On Home's Family side

1. `SCREEN` `1.0` **Family chosen** - Count it in starts on Family. Income is yours alone.

### Branch: Split this

1. `SCREEN` `1.0` **Next: choose split** - The split pages open over the tab. Done goes back where you were.

### Branch: Larger text or a narrow phone

1. `SCREEN` `1.0` **Icons alone** - No pill shows a name; screen readers still say it.

### Branch: Ideas, not built

- `LATER` **Clear** - One tap empties the form.
- `LATER` **Activity without "+ Add"** - The bar's plus is enough.

## 03 Split a payment

Only the user's own share counts in their monthly expenses.

### Main path

1. `SCREEN` `V3` **Split details** - Who with and how. Pre-filled from the last time this merchant was split.
2. `SCREEN` **Choose split** - Equally, exact amounts, percentages or shares.
3. `AUTOMATIC` `V3` **Work out shares** - Each person's part, including the user's own.
4. `OUTCOME` **Added to group** - Balances update. Friends are notified.
5. `OUTCOME` `V3` **Share added to the month** - Only the user's part goes into monthly expenses, not the full payment.

### Branch: If no group is chosen yet

1. `SCREEN` `NEW` **Split it (no group yet)** - Only the payment and the With chips. Split stays off until a group is chosen.

### Branch: If a friend paid

1. `AUTOMATIC` `V3` **Share added to your month** - When a friend pays and includes the user, that share counts in the user's month too.

### Branch: If a friend paid and it is typed in

1. `SCREEN` `NEW` **Add expense (paid by a friend)** - Paid by Rahul. Paid with is not asked. Next: choose split.
2. `SCREEN` `NEW` **Split it (someone else paid)** - You owe your share. The others will owe Rahul. No Do this every time.
3. `OUTCOME` `NEW` **You owe Rahul** - Split. Sorted. 'You owe Rahul ₹200 for Dinner at Truffles.'

### Branch: If there was no SMS (cash, missed alert)

1. `SCREEN` `1.0` **Add expense** - From the plus in the bar (Family chosen when tapped on Home's Family side), Activity's "+ Add" or quick add: the Add tab. From a group: its own page. Fill it in from a photo, or type the amount, what for, who paid, category and date. Then Add to November, or Split this.

### Branch: Add expense states

- `SCREEN` `1.0` **Split this off** - The default in the Add tab. Just me or Family, then Add to November.
- `SCREEN` `NEW` **Split this on** - Category and Date stay below Split this. Next: choose split.

### Branch: If it repeats (rent, same merchant)

1. `SCREEN` `V3` **Do this every time** - A switch on the details screen: add or split this merchant the same way without asking.
2. `AUTOMATIC` `V3` **Handled automatically** - The next payment is added or split by itself, and a notification confirms it.
3. `SCREEN` `NEW` **Turn it off** - On Expense detail the split row ends 'splits itself'. Tap it to open Same split? and turn it off.

### Branch: When the payee was split before

1. `SCREEN` `NEW` **Same split?** - 'Last month too' only when that split was in the month before the payment's own month. Otherwise 'You've split Swiggy with Flat 302 before.'

### Branch: If it is not split equally

1. `SCREEN` `NEW` **Amounts, % or shares** - Each person's part is typed in.
2. `AUTOMATIC` `NEW` **Check the total** - Parts must add up to the full amount.

### Branch: % or shares

- `SCREEN` `NEW` **By percentage** - Each row ends with its part, for example 40%. The money is in the line under the name.
- `SCREEN` `NEW` **By shares** - Each row ends with 2 shares or 1 share. The money is in the line under the name.

### Branch: If splitting outside a group

1. `SCREEN` `V3` **Choose people** - Pick groups or single friends. Add someone opens Add friend.
2. `DECISION` `NEW` **Several friends picked?** - A split goes to one group or one friend.
3. `SCREEN` `NEW` **Make a group** - Offered instead, with those friends filled in. New group from a split has no Import from Splitwise.

### Branch: If split with one friend

1. `OUTCOME` `NEW` **Rahul owes you** - Split. Sorted. 'Rahul owes you ₹150 for Swiggy.' The row says owes you.

### Branch: Your share in the month

- `OUTCOME` `NEW` **Split with Rahul** - Nobody owes anybody: no balance row. All of the ₹450 counts in your month.
- `OUTCOME` `NEW` **Paid for Rahul alone** - 'Rahul owes you ₹450 for Swiggy.' None of the ₹450 counts in your month.

### Branch: If the amounts do not add up

1. `SCREEN` `NEW` **Shows what is left** - The Split button stays off until the parts match the total.

### Branch: If the parts are above the total

1. `SCREEN` `NEW` **Parts above the total** - 'The parts add up to ₹500. They must add up to ₹450.' Also 'Give everyone a part above 0.'

### Branch: If the payment cannot be split

1. `SCREEN` `NEW` **Nothing to split here** - Gone, already split, or not in rupees. Go back.

## 03B Family month

A couple or family pools expenses into one monthly total. Nobody owes anybody.

### Main path

1. `SCREEN` `V3` **Set up Family** - Name it, e.g. Home.
2. `SCREEN` `V3` **Invite partner** - By a link they open on their phone. Family members need the app.
3. `AUTOMATIC` `V3` **Partner joins** - Each phone keeps reading only its own bank SMS.
4. `SCREEN` `V3` **Mark an expense as Family** - On the Add to expenses screen: count it in Just me or Family.
5. `AUTOMATIC` `V3` **Share the expense** - Only the expense entry goes to the family, never the SMS.
6. `OUTCOME` `V3` **Family month** - One total for the household, by person and by category.

### Branch: Where to start

- `SCREEN` `NEW` **Home (Family), no family** - The Family side shows Set up Family under the card.
- `SCREEN` `NEW` **You: Family** - Opens Set up Family, or Family settings.

### Branch: Signed out

1. `SCREEN` `NEW` **Sign in first** - From Set up Family or You. Not now goes back.

### Branch: Earlier Family expenses

1. `AUTOMATIC` `NEW` **Shared when you set up or join** - Set up Family and Join Family say how many first.

### Branch: While waiting

1. `SCREEN` `NEW` **Waiting for your partner** - Home's Family side and Family settings say the invite is sent. Send link again.

### Branch: On Home

1. `SCREEN` `V3` **Me or Family switch** - Flips the main card between my month and the family's month.
2. `SCREEN` `1.0` **Home (Family)** - The card shows this phone's Family total. Latest lists only Family expenses. Add is the plus in the bar, with Family chosen.

### Branch: Family month

- `SCREEN` `NEW` **Nothing yet** - A new month, or a new family, starts at ₹0.
- `SCREEN` `0.3.3` **Family month list** - Tap the card on Home's Family side: Family month, the same month card and Statistics button; Previous stops at the first family expense.
- `SCREEN` `NEW` **Nothing in the list yet** - A month with no family expense shows the empty card under By person.
- `SCREEN` `NEW` **One category** - Top categories shows one tile at half width.

### Branch: Privacy

1. `OUTCOME` `V3` **Personal stays private** - Expenses marked Just me are never shown to the family.

### Branch: If it repeats

1. `SCREEN` `V3` **Do this every time** - Rent, groceries and bills can go to Family by default.
2. `AUTOMATIC` `NEW` **Family chosen for you** - The next payment to that merchant waits with Family selected; Add still needs a tap.

### Branch: Counting

1. `OUTCOME` `V3` **Counts in both** - A Family expense shows in the payer's own month and in the family month.

### Branch: On the partner's phone

1. `SCREEN` `NEW` **Join Family** - Explains the pooled month before they accept.
2. `SCREEN` `NEW` **Loading the family month** - First time only.
3. `OUTCOME` `NEW` **Family month** - Both now see the same total.
   - `SCREEN` `NEW` **Already in a family** - One family at a time.

### Branch: Without the app

1. `SCREEN` `NEW` **Link without the app** - The web page says who invited them and to get the app first.

### Branch: Family settings

1. `SCREEN` `NEW` **Family settings** - From You. Rename, the partner, leave.
2. `SCREEN` `NEW` **Invite sent** - Tap Your partner: Send link again, or Cancel invite to turn the link off.

### Branch: If they leave or are removed

1. `SCREEN` `NEW` **Leave Family** - Their Family expenses leave the family month and stay on their phone.
2. `OUTCOME` `NEW` **Just you** - Their Family expenses leave the family month. Invite partner again.

## 04 Groups and friends

Where shared expenses live. Friends do not need the app.

### Main path

1. `SCREEN` `NEW` **Groups (not signed in)** - Before sign-in, Groups explains splitting and offers Continue with Google.
2. `SCREEN` **Create group** - Trip, flat, office lunch. Name and optional photo.
3. `SCREEN` `NEW` **Add friends** - From contacts or by phone number. No install needed on their side.
4. `OUTCOME` **Group page** - Expenses, who paid, who owes whom.
5. `OUTCOME` **Balances** - Debts simplified to the fewest payments needed.

### Branch: If a friend does not have the app

1. `SCREEN` `NEW` **Share on WhatsApp** - Sent from the user's own WhatsApp: what they owe, what for, and a pay link.
2. `SCREEN` `NEW` **Friend opens web page** - Shows the breakdown and a Pay by UPI button. No install or sign-up.
3. `AUTOMATIC` `NEW` **Repayment detected** - The money-received SMS on the user's phone clears the balance (lane 05).
4. `OUTCOME` `NEW` **Invite to install** - Friend can join later and keep their history.

### Branch: If the link is copied

1. `SCREEN` `NEW` **Link copied** - Copy link on Remind on WhatsApp. Android 12 and older show a Link copied banner; newer Android shows its own.

### Branch: To remind a friend who has the app

1. `AUTOMATIC` `NEW` **Push reminder** - Remind on the Group page sends 'Rahul reminded you: ₹1,150 for Flat 302'. No WhatsApp.
2. `SCREEN` `NEW` **Reminder sent** - A banner on the Group page: 'Sent to Rahul and Priya.'

### Branch: If they were reminded recently

1. `SCREEN` `NEW` **No reminder sent** - The same banner with a clock: 'They were reminded recently. Try again later.'

### Branch: Friend's web page states

- `SCREEN` `NEW` **You are owed** - Who owes you, and Nothing to pay.
- `SCREEN` `NEW` **This link no longer works** - Ask the person who sent it for a new link.
- `SCREEN` `NEW` **Could not load this page** - Check your connection. Try again.

### Branch: If moving from Splitwise

1. `SCREEN` `NEW` **Import from Splitwise** - From New group (Import from Splitwise instead) and You (More). Upload the group's Splitwise export file. One file is one group. 'Reading the file' shows while the file is read on the phone.
2. `SCREEN` `NEW` **Which one is you?** - Pick your own name. The group name comes from the file name and can be changed. Nothing is chosen when no name matches yours. Import stays off until you choose.
3. `AUTOMATIC` `NEW` **Recreate the group** - Members (names only), past expenses, payments and balances are copied from the file. Rupees only.
4. `SCREEN` `NEW` **Bringing it across** - Progress. You can leave; it finishes by itself.
5. `OUTCOME` `NEW` **Invite the group** - One message with a link for each person brings the rest of the group across. Links need the internet; offline, a banner says so.

### Branch: To add someone new

1. `SCREEN` `NEW` **Add friend** - Name and phone number, or pick from contacts.

### Branch: When Add friend opens

1. `SCREEN` `NEW` **Add friend (empty)** - Before a name is typed the note says 'Your friend'.

### Branch: To manage a group

1. `SCREEN` `V3` **Group settings** - From the Group settings row on the Group page. Rename, add or remove people. Shows who the owner is.
2. `OUTCOME` `V3` **Leave or delete** - Only once balances are settled, except that the owner can delete a group nobody else has joined yet. Only the owner can delete the group. Both ask first.

### Branch: If nobody else has joined

1. `SCREEN` `NEW` **Delete before anyone joins** - While nobody else is on the app, the owner can delete the group without settling first.

### Branch: Leave or delete asks first

- `SCREEN` `NEW` **Leave Flat 302?** - You can come back only if someone adds you again. Leave group or Stay.
- `SCREEN` `NEW` **Delete Flat 302 for everyone?** - Everyone loses its expenses and balances. Delete group or Keep it.

### Branch: If it is a split with one friend

1. `SCREEN` `NEW` **Group page (one friend)** - Titled with the friend's name: 'Rahul owes you'. One balance row.
2. `SCREEN` `NEW` **Group settings (one friend)** - Only People and Leave group.

### Branch: When everyone is settled

- `SCREEN` `NEW` **Group page (all settled)** - Neutral card, all rows settled, no Settle up.
- `SCREEN` `NEW` **Groups (all settled)** - Overall all settled, ₹0.

### Branch: To see a friend's expense

1. `SCREEN` `NEW` **Expense detail (friend's expense)** - Tap a This month row on the Group page. 'From Flat 302', who paid, your share.

### Branch: To turn off a friend's link

1. `SCREEN` `NEW` **Friend's link** - Tap the friend in Group settings. Turn off link stops it working.
2. `OUTCOME` `NEW` **Link off** - Remind makes a new link when needed.

### Branch: If a friend has no link from this phone

1. `SCREEN` `NEW` **No link from this phone** - Tap a friend without the app in Group settings. Turn off link still stops a link sent from another phone.
2. `SCREEN` `NEW` **Remind on WhatsApp** - Remind Priya makes the link and sends it with what they owe. Off, and the note says why, while they owe nothing.

### Branch: If invited by link and has the app

1. `SCREEN` `NEW` **Join group** - Shows the group and what they owe before joining.
2. `OUTCOME` `NEW` **Group page** - They see expenses and balances.

### Branch: If the group cannot be loaded

1. `SCREEN` `NEW` **Join group (loading)** - Grey placeholders, and Not now.
2. `SCREEN` `NEW` **Could not load this group** - Try again, or Not now.

### Branch: If the place is owed money

1. `SCREEN` `NEW` **Join group (owed)** - 'Flat 302 owes you ₹420 so far'.

### Branch: If the link is for a split with one friend

1. `SCREEN` `NEW` **Join group (one friend)** - 'Rahul added you to a split'. The card is titled with the friend's name.

### Branch: If nothing is owed yet

1. `SCREEN` `NEW` **Join group (nothing owed)** - 'You owe nothing so far'. Nothing is split with them yet.

### Branch: If the group has more people

1. `SCREEN` `NEW` **Join group (four others)** - Up to four others are all named, the sender first. Five or more: three names, then 'you and 2 more'.

### Branch: If invited by link and not signed in

1. `SCREEN` `NEW` **Sign in first** - Sign in to join a group. Your SMS stay on this phone.
2. `OUTCOME` `NEW` **Back to Join group** - Join group opens again after sign-in.

### Branch: If the link no longer works

1. `SCREEN` `NEW` **Link no longer works** - Turned off, used already, or too old. Ask for a new link.

### Branch: When someone joins by link

1. `SCREEN` `NEW` **Joined banner** - For 7 days the owner sees "Priya joined · Not Priya? Undo" on the group.
2. `DECISION` `NEW` **Right person?** - If not, the owner taps Undo.
3. `OUTCOME` `NEW` **Join undone** - Priya is back as not on the app, and that link is off.

### Branch: If you owe the group

1. `SCREEN` `NEW` **You owe the group** - Header reads "You owe Goa trip". Someone who only settles with others shows ₹0 and "settles with others".
2. `SCREEN` `NEW` **Overall you owe** - Groups shows "Overall you owe" when your total is below zero.

### Branch: When the Groups tab loads

1. `SCREEN` `NEW` **Groups (loading)** - After sign-in, grey placeholders until the server has answered.
2. `DECISION` `NEW` **Did the groups load?** - Yes: the groups, or No groups yet. No, with nothing to list: Could not load.
3. `SCREEN` `NEW` **Groups (could not load)** - Also when a split with one friend has not come in yet. Try again, opening the tab or coming back online loads again.

### Branch: If there are no groups yet

1. `SCREEN` `V3` **Groups (empty)** - Offers New group. Only after the server answered with no groups, or when every split with one friend here is settled.

### Branch: If there are only splits with friends

1. `SCREEN` `NEW` **Groups (friends only)** - No group yet, only splits with one friend. The card counts friends: 'across 2 friends'.

### Branch: If the file is not a Splitwise export

1. `SCREEN` `NEW` **Wrong file** - Says so and asks for another file.

### Branch: If some expenses are not in rupees

1. `SCREEN` `NEW` **Other currencies stay out** - The file's rupee expenses come across. A note says how many stay out.

### Branch: If the file cannot come across

1. `SCREEN` `NEW` **Cannot import** - It does not add up (changed after export), it is too big, it has nothing in rupees, or only one person. Choose another file.

### Branch: If the file came across before

1. `SCREEN` `NEW` **Already here** - Open the group, or choose a different file.

### Branch: If offline while importing

1. `SCREEN` `NEW` **Importing (offline)** - The group is already on this phone. It finishes sending when you are back online.

### Branch: If it could not be saved

1. `OUTCOME` `NEW` **Did not come across** - The group is removed everywhere. Export again and try once more.

## 05 Settle up

Clearing what people owe each other, without marking anything paid.

### Main path

1. `SCREEN` **Open a balance** - "You owe Rahul ₹1,200"
2. `DECISION` **How to pay?**
3. `SCREEN` **Pay by UPI** - Opens the user's own UPI app with payee and amount filled in.
4. `AUTOMATIC` **Payment SMS detected** - Matched to the settlement automatically.
5. `OUTCOME` **Balance cleared** - Both people are notified.

### Branch: If there is no UPI app

1. `SCREEN` `NEW` **No UPI app on this phone** - Paid another way is chosen. Pay another way, then mark it as paid.
2. `SCREEN` `NEW` **Mark as paid** - For cash or other methods.

### Branch: If paid outside UPI

1. `SCREEN` **Mark as paid** - For cash or other methods. The other person can confirm.

### Branch: If the friend is not on the app

- `SCREEN` `NEW` **Settle up (friend not on the app)** - Paid another way says only 'Mark it as paid.'
- `SCREEN` `NEW` **Mark as paid (friend not on the app)** - No can confirm row.

### Branch: If they have no UPI ID

1. `SCREEN` `NEW` **No UPI ID** - Pay by UPI is not offered. Ask them how to pay, then Mark as paid.
2. `SCREEN` `NEW` **Ask how to pay** - The friend's page shows 'Ask Arjun how to pay' instead of a Pay button.

### Branch: When a friend pays you

1. `AUTOMATIC` `NEW` **Money-received SMS** - Credit alert from the bank.
2. `AUTOMATIC` `NEW` **Match to a balance** - Amount and sender compared with what each friend owes.
3. `DECISION` `0.4.0` **Sure of the match?** - Clear automatically if exact. If unsure, a notification asks 'Was this Rahul paying you back?'. If a loan matches too, it asks first: the loan or the group (lane 05B).
4. `OUTCOME` `NEW` **Balance cleared** - No one had to mark it paid.

### Branch: If it no longer matches

1. `SCREEN` `NEW` **Nothing to clear** - The balance was settled meanwhile or the payment is gone. Go back.

### Branch: If a friend pays you in cash

1. `SCREEN` `NEW` **Mark as paid** - Pick cash or bank transfer. The friend can confirm.
2. `OUTCOME` `NEW` **Balance cleared** - Same end as a matched SMS.

## 05B Money in: repaid

Money that comes in can be marked as a friend paying back. The app asks; it never marks by itself.

### Main path

1. `AUTOMATIC` `1.0` **Money in arrives** - From an SMS or a notification, in rupees or an added currency, on an account that is on, at most a day old, while a lent loan is open. Groups are checked first.
2. `DECISION` `0.4.0` **Who could it be?** - Same name (UPI ID, payee or first name), else the same amount (UPI or bank only), else several, else none.
3. `SCREEN` `0.4.0` **Notification** - "Was this Rahul paying you back?" / "₹2,000 arrived. Rahul still owes you ₹6,500." Channel "Money you lent".
4. `SCREEN` `0.4.0` **Money received** - "Was this Rahul paying you back?", the loan, why it matched, what the loan becomes.
5. `DECISION` `1.0` **Yes, mark as repaid?** - Or "No, something else", "Another loan or person", or "Rahul lent me this".
6. `AUTOMATIC` `1.0` **Repayment stored** - The chosen loan first, the rest to the friend's other open loans, oldest first. The money in stays as it is; if it counted as income, it stops counting.
7. `SCREEN` `0.4.0` **Paid back (result)** - "Priya paid you back" or "₹2,000 back from Rahul", what is still out, Done and Undo.
8. `OUTCOME` `0.4.0` **Back where they came from** - The notification is cancelled.

### Branch: Several match, none, or Another loan or person

1. `SCREEN` `0.4.0` **Who paid you back?** - One card per open loan, "12 Nov · Bike repair · ₹5,000 still out". Notification: "Was this a friend paying you back?"
2. `SCREEN` `0.4.0` **Choose a loan** - Nothing chosen after the tap: alert icon and words.

### Branch: A loan and a group both match

1. `SCREEN` `1.0` **What was this ₹1,200?** - "Paying back a loan" or "Settling up in Flat 302", or "Rahul lent me this". The group matcher steps aside.
2. `DECISION` `0.4.0` **Loan or group?** - Continue with the loan marks it and shows the result.
3. `OUTCOME` **Group: Money received** - The existing group screen opens to clear the balance.

### Branch: More than the loan

1. `SCREEN` `0.4.0` **Goes to two loans** - "₹5,000 repays the loan of 12 Nov. ₹1,000 goes to the loan of 14 Nov."
2. `SCREEN` `0.4.0` **Result, two loans** - "₹6,000 back from Rahul", Rahul still owes +₹500.

### Branch: More than everything

1. `SCREEN` `0.4.0` **Money left over** - "Rahul owed ₹6,500. The other ₹500 stays as money in."
2. `SCREEN` `0.4.0` **Result, left over** - Settled, ₹0, and the line about the other ₹500.

### Branch: No, something else

1. `OUTCOME` `0.4.0` **Nothing changes** - The screen closes and the notification is cancelled.

### Branch: Rahul lent me this

1. `SCREEN` `1.0` **Money received (a loan, part)** - Under the two buttons; "A friend lent me this" when no one friend is named. Not on Who paid you back?
2. `OUTCOME` `1.0` **Borrowed from a friend** - Nothing is written and the notification goes. Rahul is chosen (lane 02H).

### Branch: Borrowed money in, or a friend with a loan

- `AUTOMATIC` `1.0` **Never asked** - Money in marked as borrowed is never asked "paying you back?" and never offers Mark as repaid.
- `AUTOMATIC` `1.0` **Asks, never clears** - Money in that would clear a group balance asks instead when that friend has a loan either way.

### Branch: No loan open, or marked already

1. `SCREEN` `0.4.0` **Nothing to mark** - "No loan is open any more, or this money is already marked." Go back.

### Branch: No match, or no notification

1. `SCREEN` `0.4.0` **Expense detail (money in)** - "Mark as repaid" while a loan is open. Also for older money in and with notifications off.
2. `SCREEN` `0.4.0` **Money received** - The same route as the notification.

### Branch: Undo on the result

1. `AUTOMATIC` `0.4.0` **Every part removed** - All repayments made from that money in go; the loans are as before.

### Branch: Not a repayment

1. `SCREEN` `0.4.0` **Expense detail (a repayment)** - "Rahul paid you back" row (opens the loan, or Rahul's page for 2 loans), Not a repayment.
2. `DECISION` `0.4.0` **Not a repayment?** - "The money in stays in Activity."
3. `AUTOMATIC` `0.4.0` **Repayment removed** - Every part of that money in; the loan's status follows. It can be marked again.

### Branch: Delete expense on a repayment

1. `OUTCOME` **Repayment stays** - The money in is ignored; the loan keeps its repayment.

## 05C Lent and borrowed

Everything lent and borrowed: who still owes you, and whom you still owe. Push screens: Lent and borrowed, then a person, then a loan.

### Main path

1. `SCREEN` `1.0` **Home (lent and borrowed, GROUPS)** - LENT AND BORROWED: "₹7,000 still to come back" / "From 2 people" and "₹4,000 still to give back" / "To 2 people", each while above 0. GROUPS above the group tiles.
2. `SCREEN` `1.0` **Lent** - A Lent | Borrowed toggle under the top bar. The Lent side is 0.4.0's: STILL TO COME BACK, LENT IN ALL, GOT BACK; chips Open, Repaid, All; PEOPLE.
3. `SCREEN` `0.4.0` **Person** - "RAHUL STILL OWES YOU ₹4,500", LOANS newest first, Remind Rahul.
4. `SCREEN` `0.4.0` **Loan** - Lent to, amount, Loan Status "Not repaid", still out, date, note, the payment; PAID BACK; Mark as repaid.

### Branch: From You

1. `SCREEN` `1.0` **You (More)** - "Lent and borrowed" / "₹7,000 to come back · ₹4,000 to give back", always there.
2. `SCREEN` `1.0` **Lent and borrowed** - On the Lent side, or on the Borrowed side when only borrowed money is out.

### Branch: Signed out

1. `SCREEN` `1.0` **Home (only borrowed, not signed in)** - LENT AND BORROWED between the spent card and LATEST; no tiles and no GROUPS label. Lending and borrowing work without sign-in.

### Branch: Nothing still out

1. `AUTOMATIC` `1.0` **No card on Home** - Nothing out either way. You > More says "Nothing still out".

### Branch: The Borrowed side

1. `SCREEN` `1.0` **Lent and borrowed (Borrowed side)** - STILL TO GIVE BACK, BORROWED, GAVE BACK; one row per lender, most first. Add opens Add a loan on Borrowed (lane 05D).
2. `SCREEN` `1.0` **Person (borrowed only)** - What is still to give back to Sneha. No Remind.
3. `SCREEN` `1.0` **Loan (borrowed, not repaid)** - From the money in of 2 Nov. Mark as repaid, or Add a repayment (lane 05D).

### Branch: Borrowed side states

- `SCREEN` `1.0` **Borrowed (All)** - Still to give back first, then given back.
- `SCREEN` `1.0` **Borrowed (nothing still to give back)** - Everything given back. Repaid with nobody: "Nothing given back yet".
- `SCREEN` `1.0` **Borrowed (nothing borrowed yet)** - The empty state, and Add a loan.

### Branch: Both ways with one friend

1. `SCREEN` `1.0` **Person (lent and borrowed)** - Two tiles and one overall line, display only; nothing is netted. Remind counts the lent loans only.

### Branch: Chips on Lent

- `SCREEN` `0.4.0` **Repaid** - People with nothing out, latest repaid first.
- `SCREEN` `0.4.0` **All** - STILL OWE YOU · 2, then PAID YOU BACK · 1.

### Branch: Empty and loading

- `SCREEN` `0.4.0` **Nothing still out** - ₹0, "everyone has paid you back". Repaid with nobody: "Nobody has repaid yet".
- `SCREEN` `0.4.0` **Nothing lent yet** - Empty state and "Add a loan": lane 05D.
- `SCREEN` `0.4.0` **Loading** - Placeholder card, tiles and rows.
- `SCREEN` `0.4.0` **Long names, large amounts** - Two lines at most; +₹1,25,000 never wraps.

### Branch: Everyone in a person has repaid

1. `SCREEN` `0.4.0` **Person (all repaid)** - "KIRAN HAS PAID YOU BACK", rows say "Repaid", no footer.

### Branch: Loan states

- `SCREEN` `0.4.0` **Part repaid** - "₹3,000 still to come back", one repayment with Remove.
- `SCREEN` `0.4.0` **Repaid** - "Paid back in full", no footer.
- `SCREEN` `0.4.0` **By hand** - "Added by hand" / "No payment behind it".
- `SCREEN` `0.4.0` **Payment gone** - "Payment no longer on this phone" / "The loan stays as it is".

### Branch: Borrowed person and loan states

- `SCREEN` `1.0` **Person (all given back)** - No footer.
- `SCREEN` `1.0` **Loan (borrowed, part repaid by a payment)** - The repayment row names the payment (lane 05E).
- `SCREEN` `1.0` **Loan (borrowed by hand, given back)** - Given back in full by a payment marked as paying back.
- `SCREEN` `1.0` **Loan (lent: the extra of a paying-back payment)** - Its fourth row opens the payment it came from.

### Branch: The payment row of a loan

1. `SCREEN` `0.4.0` **Expense detail (lent)** - The payment behind the loan; Not lent is lane 02D.

### Branch: After updating to 0.4.0

1. `AUTOMATIC` `0.4.0` **Database 9 to 10** - Three new tables; nothing existing changes.

### Branch: Uninstall or a new phone

1. `OUTCOME` `0.4.0` **Loans are lost** - Android backup is off and the server has none. Reading the SMS again brings payments back as waiting, not as loans.

## 05D Lent: by hand

Loans with no payment behind them (cash, or before tracking), and every change made by hand on a loan.

### Main path

1. `SCREEN` `1.0` **Lent and borrowed or Person** - "Add" in the top bar, or "Add a loan" when nothing is lent or borrowed yet. From a person, that person is chosen.
2. `SCREEN` `1.0` **Add a loan** - A Lent | Borrowed toggle, set from where it was opened. AMOUNT ₹0, "Who did you lend it to?" or "Who did you borrow it from?", PEOPLE, Date, Note.
3. `DECISION` `0.4.0` **Amount and person given?** - Above ₹0, someone chosen, no day after today.
4. `AUTOMATIC` `0.4.0` **Loan stored** - With no payment. A typed name becomes a person.
5. `SCREEN` `0.4.0` **Loan** - The new loan's page, "Added by hand".

### Branch: Not valid

1. `SCREEN` `0.4.0` **Add a loan (not valid)** - "Type an amount above ₹0." and "Choose who you lent it to." with the alert icon.

### Branch: Borrowed, from the bank

1. `SCREEN` `1.0` **Add a loan (Borrowed)** - "Came into your bank?" while money in of the last 30 days can be marked.
2. `SCREEN` `1.0` **Add a loan (money in from your bank)** - That money in, newest first.
3. `OUTCOME` `1.0` **Borrowed from a friend** - Opens for the money in picked, so the loan is linked (lane 02H).

### Branch: Mark as repaid

1. `DECISION` `0.4.0` **Mark as repaid?** - "Rahul gave back the ₹3,000 still out." Mark as repaid or Not yet.
2. `AUTOMATIC` `0.4.0` **Repayment of what is out** - Today, with no payment.
3. `SCREEN` `0.4.0` **Loan (repaid)** - "Paid back in full".

### Branch: Add a repayment

1. `SCREEN` `0.4.0` **Add a repayment** - Sheet: Amount (what is out), Date "Tap to change the date".
2. `DECISION` `0.4.0` **Up to what is out?** - Above ₹0 and not more than what is still out.
3. `AUTOMATIC` `0.4.0` **Repayment stored** - The loan's status follows: Part repaid or Repaid.

### Branch: Too much, blank or 0

1. `SCREEN` `0.4.0` **Not valid** - "That is more than the ₹3,000 still to come back." or "Type an amount above ₹0."

### Branch: By hand on a borrowed loan

1. `DECISION` `1.0` **Loan (borrowed, mark as repaid, asked)** - "Gave it back by UPI or from your bank? Mark that payment with Lent or paid back instead, so it is not counted as spending."
2. `SCREEN` `1.0` **Loan (borrowed, add a repayment)** - The same warning as a caption. "That is more than the ₹3,000 still to give back."

### Branch: Remove a repayment

1. `DECISION` `0.4.0` **Remove this repayment?** - "₹2,000 goes back to still to come back."
2. `AUTOMATIC` `0.4.0` **Repayment removed** - Only this part; money in stays in Activity.

### Branch: Remind

1. `SCREEN` `0.4.0` **Remind Rahul** - Sheet with the message for the loan or, from the person page, for everything out.
2. `AUTOMATIC` `0.4.0` **Android share sheet** - Share reminder opens it with the text. No link; nothing goes through SumBuddy.
3. `OUTCOME` `0.4.0` **Sent from their own app** - The person picks the app. No automatic reminders.

### Branch: Edit a loan

1. `SCREEN` `1.0` **Edit loan** - From a payment or money in: friend and note only. By hand: every field and the side; not below what is back.
2. `AUTOMATIC` `0.4.0` **Saved** - A new friend takes the loan and its repayments; a person with no loan left is removed.
3. `OUTCOME` `0.4.0` **Back to the loan** - Save changes returns to the loan page.

### Branch: Edit a borrowed loan

- `SCREEN` `1.0` **Edit loan (by hand, either side)** - With a repayment from a payment the toggle is locked: "This loan has a repayment from a payment. Remove it first to change the side."
- `SCREEN` `1.0` **Edit loan (borrowed, from money in)** - No toggle: the amount and date come from the money in. Delete loan asks as Not borrowed does.

### Branch: Delete a loan

1. `DECISION` `0.4.0` **Delete this loan?** - By hand. From a payment it is "Not lent after all?" (lane 02D).
2. `AUTOMATIC` `0.4.0` **Loan deleted** - With its repayments. Nothing is kept for undo.
3. `OUTCOME` `0.4.0` **Person page or Lent and borrowed** - Lent and borrowed when that person has no loan left.

### Branch: Ideas, not built: money and loans

- `LATER` **Interest** - On a loan.
- `LATER` **Lend part of a payment** - The rest counts as spending.
- `LATER` **Mark everything as repaid** - On a person.
- `LATER` **Borrowing part of a money in** - The rest stays money in.
- `LATER` **Bank loans and EMIs** - A bank's personal loan; EMIs stay spending.
- `LATER` **They said keep it** - Close a borrowed loan without paying it back.
- `LATER` **Settle both** - Close a friend's two sides with one action.

### Branch: Ideas, not built: reminders and sharing

- `LATER` **Due dates** - And automatic reminders.
- `LATER` **The friend's page** - The friend sees the loan on a web page, or pays by a UPI link.
- `LATER` **Export as CSV** - The Lent and borrowed list.
- `LATER` **A pay back by date** - With one reminder to yourself.
- `LATER` **Pay back by UPI** - From a borrowed loan, with the lender's UPI ID from the money in.

### Branch: Ideas, not built: matching

- `LATER` **Always loans** - "Payments to Rahul Menon are always loans", like Do this every time.
- `LATER` **Message on Home** - When money in looks like a repayment, or money in from a person arrives, for people with notifications off.
- `LATER` **Pick from contacts** - Choose the friend from the phone's contacts.
- `LATER` **Match a group friend** - By their UPI ID or phone number.
- `LATER` **Rahul lent me this, in groups** - On the group's Money received too.

### Branch: Ideas, not built: people and look

- `LATER` **Rename and merge** - Rename a person; merge two people.
- `LATER` **A Lent chip in Activity** - Show only lent payments.
- `LATER` **Icons for lent and borrowed** - Their own, 3D and line.
- `LATER` **Loans on another phone** - A backup file, or keeping them with the account.

## 05E Paying back what you borrowed

A payment that gives borrowed money back is marked as paying back. It is not spending.

### Main path

1. `SCREEN` `1.0` **Home (a payment to someone you borrowed from)** - The payment waits, with "You borrowed ₹3,000 from Sneha on 2 Nov." The friend button reads "Lent or paid back".
2. `SCREEN` `1.0` **Lent or paid back (a match)** - A modal: "Paying Sneha back" is chosen, with why and what will happen. Or Lent to a friend, or Paying a friend back.
3. `DECISION` `1.0` **Can it pay back?** - Not split, a card bill, lent, moved or already paying back; something borrowed is open in its currency.
4. `AUTOMATIC` `1.0` **Repayment stored** - To the chosen loan first, then the lender's other open loans, oldest first. The payment is marked as paying back.
5. `SCREEN` `1.0` **You paid back (result, in full)** - The loan is given back, and the payment is left out of November's spending. Done and Undo.
6. `OUTCOME` `1.0` **Back where they started** - The payment's notification goes. Undo puts everything back without asking.

### Branch: From Review payments or Add to expenses

- `SCREEN` `1.0` **Review payments (something borrowed open)** - The hint under the payee. Lent opens the same choice; TalkBack reads it "Lent or paid back".
- `SCREEN` `1.0` **Add to expenses (something borrowed open)** - The hint under the account; the second button reads "Lent or paid back".

### Branch: Nobody matches

1. `SCREEN` `1.0` **Lent or paid back (no match)** - Lent to a friend is chosen (lane 02D). Paying a friend back says what is still to give back.
2. `SCREEN` `1.0` **Who did you pay back?** - One card per open borrowed loan in the payment's currency, the suggested one first.
   - `SCREEN` `1.0` **Who did you pay back? (the chosen loan was closed)** - Given back or deleted meanwhile: "That loan is not open any more. Choose a loan." Nothing is written.

### Branch: Part of a loan

1. `SCREEN` `1.0` **You paid back (result, part)** - ₹1,000 still to give back.

### Branch: More than you owed

1. `SCREEN` `1.0` **More than you owed** - ₹4,000 to Sneha Rao, who is owed ₹3,000: what was the other ₹1,000? Nothing is chosen until they pick.
2. `AUTOMATIC` `1.0` **The rest** - Lent to Sneha: a lent loan made from the payment. Or left out of every total.

### Branch: Not a repayment

1. `SCREEN` `1.0` **Expense detail (paid back)** - Why it is not counted and which loan it gave back. No Edit. Not a repayment.
2. `DECISION` `1.0` **Expense detail (paid back, not a repayment, asked)** - The words follow where it goes back to: waiting, added or ignored.
3. `OUTCOME` `1.0` **As it was before** - Every part goes; a loan made from the rest goes too.

### Branch: Remove on the loan

1. `DECISION` `1.0` **Loan (borrowed, remove a repayment from a payment, asked)** - It takes back the whole mark of that payment: every part, on every loan.

### Branch: In Review payments

1. `SCREEN` `1.0` **Review payments (all sorted, one paid back)** - A new line, "Paid back 1". Undo brings back the last choice.

### Branch: Where it shows

- `SCREEN` `1.0` **Activity (income row)** - "Paid Sneha back", "Not spending". The tiles do not change.
- `SCREEN` `1.0` **Month view (paid back, not counted)** - NOT COUNTED IN SPENDING: one more line, "Paid back".
- `SCREEN` `1.0` **Add to expenses (already sorted, paid back)** - Opened from an old notification.
- `SCREEN` `1.0` **Split it (paid back)** - Nothing to split here.

### Branch: If it cannot pay back

1. `OUTCOME` `1.0` **Lent to a friend** - The button reads Lent to a friend, as in 0.4.0 (lane 02D).

## 06 Card bill view

For people who pay for the group on their credit card.

### Main path

1. `AUTOMATIC` `NEW` **Card spend detected** - Credit card alert, tagged to that card.
2. `SCREEN` `NEW` **Split as usual** - Through lane 03.
3. `AUTOMATIC` `NEW` **Bill SMS detected** - Statement amount and due date read from the card issuer's message.
4. `OUTCOME` `NEW` **Card page** - "Bill of ₹24,300 due in 5 days. Friends owe you ₹8,200 of it."
5. `SCREEN` `NEW` **Remind everyone** - One tap reminds each friend who owes part: a push on the app, or WhatsApp with their pay link.
6. `OUTCOME` `NEW` **Paid back before the due date**

### Branch: If reminders are switched on

1. `AUTOMATIC` `NEW` **Automatic reminders** - A notification to you 3 days before the due date. You choose whether to remind friends.

### Branch: Where it shows

1. `SCREEN` `NEW` **Home row** - Each card's latest bill until it is paid. Tap for the card page.

### Branch: Other states

- `SCREEN` `NEW` **Nobody owes part**
- `SCREEN` `NEW` **Signed out**
- `SCREEN` `NEW` **Past due**
- `SCREEN` `0.3.3` **Paid** - Closed by the card's SMS, a Card bill payment or Mark as paid; the card says which.
- `SCREEN` `NEW` **Reminder sent**
- `SCREEN` `NEW` **No reminder sent**
- `SCREEN` `NEW` **Offline**

### Branch: To mark it paid

1. `SCREEN` `0.3.3` **Card bill view** - Unpaid. "Mark as paid", a secondary button under "Remind everyone" (alone when nobody owes).
2. `DECISION` `0.3.3` **Mark this bill as paid?** - A dialog: "Mark as paid" or "Not yet".
3. `OUTCOME` `0.3.3` **Paid** - The card says "Bill paid on 18 Nov". A row "Marked as paid by you". "Not paid yet" under "Remind everyone". The bill leaves Home.

### Branch: Paid from the bank

1. `AUTOMATIC` `0.3.3` **Card bill payment** - A bank debit in the Card bill category (guessed from CRED or "credit card", or chosen). Waiting, added or ignored all count.
2. `AUTOMATIC` `0.3.3` **Match to a bill** - Card digits in the SMS, else the only unpaid bill whose dates hold the payment, else an exact amount.
3. `SCREEN` `0.3.3` **Bill marked as paid** - A message on Home under the greeting: "Bill marked as paid", "HDFC Millennia", with "Undo".
4. `OUTCOME` `0.3.3` **Paid from a bank payment** - Card bill view says "Paid from HDFC Bank ••4521": a row with a chevron that opens the payment.

### Branch: From the payment

1. `SCREEN` `0.3.3` **Pays the HDFC Millennia bill** - Expense detail of a Card bill payment: under "Not counted: pays a card bill", a row with a chevron.
2. `OUTCOME` **Card bill view** - Opens that bill, paid by this payment.

### Branch: If no bill matches

1. `OUTCOME` `0.3.3` **Not matched to a card bill** - The expense says so in text. Mark as paid is the fallback.

### Branch: If it is a part payment

1. `OUTCOME` **Bill stays open** - Payments must add up to the total. The minimum due never closes it.

### Branch: If several payments paid it

1. `SCREEN` `0.3.3` **One row per payment** - Part payments that add up to the total: a "Paid from" row for each, with its amount and date. Each opens its payment.

### Branch: If the payment has no account

1. `SCREEN` `0.3.3` **Paid by a Card bill payment** - A payment typed in by hand names no bank account. The row still opens it.

### Branch: Paid from the card's SMS

1. `AUTOMATIC` **Issuer payment SMS** - As today.
2. `OUTCOME` **Paid** - "Paid on 18 Nov".

### Branch: On an older bill

1. `SCREEN` `0.3.3` **No Mark as paid** - Only the card's newest unpaid bill offers it. An older one says "Bill was due 21 Oct" and keeps Remind everyone.

### Branch: If it was a mistake

1. `SCREEN` `0.3.3` **Undo or Not paid yet** - "Undo" on Home's message after a payment closed the bill, or "Not paid yet" on the paid bill later.
2. `OUTCOME` **Bill open again** - Back on Home with its reminders.

### Branch: In the month

1. `SCREEN` `0.3.3` **Card bill expense** - Listed with "Not counted: pays a card bill". Left out of month and category totals, Family and splitting.

### Branch: Mark as paid on the reminder

1. `SCREEN` `0.3.3` **Card bill reminder** - The notification "HDFC Millennia bill due in 3 days" gets a second action: Remind friends and Mark as paid.
2. `OUTCOME` `0.3.3` **Marked as paid in place** - No app opens. It now says "HDFC Millennia bill marked as paid", with Undo and Remind friends. The bill's other reminders are cancelled.

### Branch: Then, on that notification

- `OUTCOME` `0.3.3` **Undo** - The bill is open again and the reminder comes back.
- `SCREEN` **Tap it** - Opens Card bill view: paid, marked by you.

### Branch: If nobody owes part of it

1. `SCREEN` `0.3.3` **Mark as paid alone** - Nobody owes part of the bill, or nobody is signed in: "Pay ₹24,300 by 19 Nov." with Mark as paid and nothing else.
2. `OUTCOME` `0.3.3` **No more reminders** - "HDFC Millennia bill marked as paid" and "No more reminders for this ₹24,300 bill.", with Undo alone.

### Branch: Undo after the due date

1. `SCREEN` `0.3.3` **Was due 19 Nov** - The reminder comes back as "HDFC Millennia bill was due 19 Nov", with Remind friends and Mark as paid. Only Undo shows it: none is posted late.

### Branch: Ideas, not drawn

1. `TO DECIDE` **Paid bill stays a while** - "HDFC Millennia bill · paid 18 Nov" on Home for a few days.

## 07 Free and Plus

Everything designed so far is free. Plus will be a set of niche extras, still to be chosen. Plus is not in version 1; it ships as a later update.

### Free, always

- `FREE` `NEW` **Automatic capture** - Unlimited expenses from SMS.
- `FREE` `NEW` **Splitting and groups** - Unlimited groups, friends and split types. One-tap suggestions.
- `FREE` `NEW` **Settling up** - UPI hand-off, repayment detection, friends without the app.
- `FREE` `NEW` **Splitwise import** - So a whole group can switch.
- `FREE` `NEW` **Card bill view** - Bill amount, due date and what friends owe of it.
- `FREE` `NEW` **Automatic reminders** - Before a card due date.
- `FREE` `0.3.3` **Statistics** - Spending by category, people and time for any dates. Export as CSV.
- `FREE` `0.4.0` **Lent and borrowed** - Mark payments as lent and money in as borrowed or repaid. See who owes you and whom you owe. Kept on this phone.
- `FREE` `1.0` **Other currencies** - Spending in other currencies, each kept apart. No conversion.

### (blank label)

This row has a blank label in Figma (layer name "Branch:  "). It is the row directly below "Free, always".

- `FREE` `LATER` **Split a bill item by item** - From a photo of the bill.
- `FREE` `NEW` **Insights and budgets** - Category trends, monthly budgets, yearly summary.
- `FREE` `NEW` **Export** - Excel and PDF reports for a group, a trip or a year.
- `FREE` `NEW` **Bank linking (later)** - Account Aggregator, lane 08. Each statement fetch costs money to provide.
- `FREE` `V3` **Family month** - A shared monthly total for a couple or family.

### Plus (paid)

- `TO DECIDE` `NEW` **Plus features** - Niche extras to be chosen. Nothing above moves behind the paywall.

### Branch: Where the paywall shows

1. `SCREEN` `NEW` **Tap a Plus feature** - Marked with a small Plus label wherever it appears.
2. `SCREEN` `NEW` **Plus screen** - What it adds, the price, and a free trial.
3. `DECISION` `NEW` **Subscribe?** - Paid through Google Play.
4. `OUTCOME` `NEW` **Unlocked** - On every phone signed in to the account.

### Question

- `TO DECIDE` `NEW` **Price and trial length** - Depends on which Plus features are chosen.

## 08 Later: bank linking

Account Aggregator, for iPhone and full statement history.

### Main path

1. `LATER` **Link a bank** - User picks their bank inside the app.
2. `LATER` **Give consent** - OTP approval through a licensed Account Aggregator.
3. `LATER` **Fetch statements** - Pulled on a schedule, not instantly.
4. `LATER` **Same path as lane 02** - Joins at "Is it a spend?" and continues unchanged.

## 09 Account and data

Name, picture, sign out, and deleting everything.

### Main path

1. `SCREEN` `0.3.3` **Account** - Name, optional phone number (not checked) and optional UPI ID. Signed in with Google. Opened from You. Your Google picture, on this phone only.
2. `DECISION` **Sign out or delete?** - Two separate choices.
3. `OUTCOME` `NEW` **Signed out** - Groups stay. Expenses on this phone are kept.

### Branch: If delete

1. `SCREEN` `V3` **Confirm delete** - Says what happens to groups, and that it cannot be undone.
2. `AUTOMATIC` `V3` **Remove account and data** - Account and this phone's data. Groups only they use are deleted. In shared groups they become "Former member".
3. `OUTCOME` `NEW` **Back to Welcome** - The app is as new.

### Branch: If changes are not sent yet

1. `SCREEN` `NEW` **Sign out anyway?** - Says how many changes are not sent. Signing out now loses them.

### Branch: If the UPI ID is not valid

1. `SCREEN` `NEW` **UPI ID not valid** - Says so under the field. Nothing is saved until it is fixed.

### Branch: Your Google picture

1. `SCREEN` **Sign in with Google** - From Groups, Split or You.
2. `AUTOMATIC` `0.3.3` **Picture fetched** - The picture address comes with the sign-in. The photo is downloaded once and kept in a file cache.
3. `OUTCOME` `0.3.3` **Their avatar is the photo** - You (56), Home greeting (40), Account, and the "You" rows in Family month and Split. A thin ring around it.

### Branch: In Split it and Statistics

- `SCREEN` `0.3.3` **Split it** - Their own "You" row shows the picture, also with Amounts, % or Shares. Rahul and Priya keep their initials.
- `SCREEN` `0.3.3` **Statistics, People** - In Family, "Arjun (you)" shows the picture at 44, its ring grown to 1.65.

### Branch: If the account has no picture

1. `OUTCOME` **Initial, as today** - The first letter of their name.

### Branch: If the picture cannot load

1. `OUTCOME` `0.3.3` **Initial shows** - The same as no picture; nothing else changes.

### Branch: If it arrives while a screen is open

1. `AUTOMATIC` `0.3.3` **Picture fades in** - The initial fades out and the picture fades in, in 150 ms.

### Branch: Signed in before 0.3.3

1. `AUTOMATIC` `1.0` **Asked once, by itself** - A moment after a tab shows, the phone asks Google for the account that signed in here before. Not over a form or a screen opened from outside the app. Nothing goes to the server.
2. `OUTCOME` `1.0` **Their avatar is the photo** - It fades in on the open screen, as after a sign-in.

### Branch: If several accounts signed in here

1. `SCREEN` `1.0` **Google asks which account** - Google's own sheet, with the accounts that signed in to the app on this phone. Closing it is an answer: not asked again.

### Branch: If Google gives no answer

1. `AUTOMATIC` `1.0` **Asked again at the next start** - On up to three starts of the app. Nothing shows, and the initial stays.

### Branch: On sign-out

1. `OUTCOME` `0.3.3` **Picture removed** - At once. Home shows the initial again.

### Branch: For other people

1. `OUTCOME` **They see the initial** - No picture address is stored on the server.

## 09B Theme

One round button on You opens the Theme sheet: Light, Dark or Match the phone. Match the phone is chosen after the update.

### Main path

1. `SCREEN` `0.3.3` **You** - A round theme button at the end of the profile row, outside the part that opens Account: the sun while Dark is on, the moon while Light is on.
2. `SCREEN` `0.3.3` **Theme sheet** - A tap on the round button opens it over You, behind a scrim: Light, Dark and Match the phone, each with its 3D icon, and a tick on the chosen one.
3. `DECISION` `0.3.3` **Light, Dark or Match the phone?** - A tap on a choice applies it at once, is remembered and closes the sheet.
4. `OUTCOME` `0.3.3` **Choice applied** - Screens, dialogs and the bar icons switch at once. The button shows the sun while Dark is on, the moon while Light is on. The next launch keeps the choice.

### Branch: While the button is held

1. `SCREEN` `0.3.3` **Pressed** - A flat overlay in the text colour at 10% covers the circle while the finger is down.

### Branch: On the next launch

1. `AUTOMATIC` `0.3.3` **Launch screen in the chosen theme** - On Android 12 and later the launch screen follows the app's choice, not the phone's.

### Branch: After the update

1. `AUTOMATIC` `0.3.3` **Follows the phone** - After the update Match the phone is chosen, so nobody's look changes.

### Branch: Match the phone

1. `SCREEN` `0.3.3` **Match the phone ticked** - The Theme sheet after the update: the tick is on Match the phone, the third choice, with the 3D phone icon.
2. `DECISION` `0.3.3` **Tap Match the phone** - After Light or Dark was chosen, a tap on it follows the phone again at once and closes the sheet.
3. `OUTCOME` `0.3.3` **Matches the phone** - Phone in light: the app is light and the button shows the moon. A change on the phone now changes the app.

### Branch: After Light or Dark is chosen

1. `SCREEN` `0.3.3` **Light chosen** - The sheet opened again: the tick is on Light and You behind it is light, so the button shows the moon. Light holds when the phone changes.

### Branch: Signed out

1. `SCREEN` `0.3.3` **Dark chosen, signed out** - The tick is on Dark and You behind it is dark, so the button shows the sun. The sheet is the same with or without an account.

### Branch: While a choice is held

1. `SCREEN` `0.3.3` **Dark held** - A flat overlay in the text colour at 10% covers the Dark line while the finger is down; the tick stays on Match the phone. Lifting applies Dark.

### Branch: No switch row

1. `SCREEN` `0.3.3` **No THEME row on You** - You has no THEME section and no Match the phone switch row: Match the phone is a choice in the Theme sheet.

### Branch: Signed out, or a long name

1. `SCREEN` `0.3.3` **Button shown too** - Same place on You. A long name wraps to two lines; the button keeps its size.

### Branch: A name longer than two lines

1. `SCREEN` `0.3.3` **Name cut with …** - After two lines the name ends in "…". The button keeps its size and place.

### Branch: With a screen reader

1. `SCREEN` `0.3.3` **Read as Theme** - The button is read as "Theme" with the chosen choice: "Theme, Match the phone". In the sheet each choice is read, with "selected" on the ticked one.

### Branch: In the middle of a task

1. `OUTCOME` **Nothing is lost** - An open sheet, a form being filled in or a Review run survive the switch.

## 09C App update

A new version is announced and installed from inside the app. Also: what's new, after it.

### Main path

1. `AUTOMATIC` `0.3.3` **Daily check** - Once a day the app reads latest.json from the newest GitHub release. Nothing about the person is sent.
2. `DECISION` `0.3.3` **Newer version?** - Compared by version code.
3. `SCREEN` `0.3.3` **Notification** - "SumBuddy 1.0.1 is ready" / "Tap to see what's new and update." Once per version.
4. `SCREEN` `0.3.3` **App update** - What's new in three lines, the size, and "Download and install".
5. `AUTOMATIC` `0.3.3` **Downloading** - A bar with the percent in text, and Cancel. Only after the tap.
6. `AUTOMATIC` `0.3.3` **File checked** - Against SHA256SUMS before it is installed.
7. `DECISION` **Android's install dialog** - A system screen: Install or Cancel.
8. `OUTCOME` `0.3.3` **Updated** - The app restarts on 1.0.1.

### Branch: Long notes, or no size

1. `SCREEN` `0.3.3` **No size, long notes** - Without a size the line reads "You have 1.0.0" alone. Notes run to 8 lines, each wrapping under its dot.

### Branch: From You

- `SCREEN` `0.3.3` **Update banner** - At the top of You: "Update available", "SumBuddy 1.0.1" and an "Update" button.
- `SCREEN` `0.3.3` **App version row** - "1.0.0 · 1.0.1 is ready" or "1.0.0 · Up to date". Opens App update.

### Branch: Before any check has answered

- `SCREEN` `0.3.3` **Not checked yet** - App update: "SumBuddy 1.0.0", "Not checked yet" and the download icon. The switch's line says "On".
- `SCREEN` `0.3.3` **App version row** - "1.0.0 · Not checked yet".

### Branch: The first time

1. `SCREEN` `0.3.3` **Allow updates** - "Allow SumBuddy to install updates" explains Android's setting. "Open settings".
2. `SCREEN` **Install unknown apps** - Android's settings page (system).
3. `OUTCOME` `0.3.3` **Back to install** - The update carries on.

### Branch: If the app is in the background

1. `SCREEN` `0.3.3` **Ready to install** - While it downloads, a notification shows the bar, the percent and "Cancel". Then "SumBuddy 1.0.1 is ready to install": tapping it shows Android's dialog.

### Branch: If the download fails

- `SCREEN` `0.3.3` **Could not download** - "Try again".
- `SCREEN` `0.3.3` **You're offline** - "Connect to the internet, then try again." With "Try again".

### Branch: If the file does not match

1. `SCREEN` `0.3.3` **The download did not match** - It is deleted and nothing is installed. "Try again".

### Branch: If Android refuses the install

1. `SCREEN` `0.3.3` **Could not install** - A banner over the Ready card: "Nothing on your phone was changed." Try again installs again; or Not now.

### Branch: If it is the newest

1. `SCREEN` `0.3.3` **Up to date** - "1.0.0 · Up to date".

### Branch: To check now

1. `SCREEN` `0.3.3` **Check now** - A secondary button at the foot of App update, under the switch's notes.
2. `SCREEN` `0.3.3` **Checking…** - The button reads "Checking…" and cannot be tapped until GitHub answers.
3. `OUTCOME` `0.3.3` **Answer shown** - "Up to date" with "Checked today, 9:12 am", or the newer version to download.

### Branch: If the check gets no answer

- `SCREEN` `0.3.3` **You're offline** - A banner above the up-to-date card: "Connect to the internet, then try again." Check now stays.
- `SCREEN` `0.3.3` **Could not check** - "GitHub did not answer. Try again later." Check now stays.

### Branch: To turn it off

1. `SCREEN` `0.3.3` **Check for updates** - A switch, on by default. Off by default when another store installed the app; Obtainium and Orion users get updates there.
2. `OUTCOME` `0.3.3` **Not checking** - The App version row on You says "1.0.0 · Not checking for updates".

### Branch: Debug builds

1. `OUTCOME` `0.3.3` **Never offered** - No check and no download.

### Branch: What's new

1. `AUTOMATIC` `0.3.3` **First open after an update** - Not after a fresh install. The notes ship inside the app, so no network is needed.
2. `SCREEN` `1.0` **Updated to 1.0.0** - A bar on Home above the Spent card and the note's banner (lane 02G): "See what's new", with See.
3. `SCREEN` `1.0` **Home (what's new, sheet)** - A sheet with seven notes: Income, Money you borrowed, Other currencies, Fill in from a photo, Quick add, Payment notifications, Help when Android blocks access. Got it stays pinned.
4. `OUTCOME` `0.3.3` **Gone for this version** - Got it, Back or a swipe down closes it. The bar does not come back.

### Branch: If See is not tapped

1. `OUTCOME` `0.3.3` **Shown once** - Until See is tapped or Home is opened again. There is no error state.

### Branch: The end of the list

1. `SCREEN` `1.0` **Home (what's new, sheet, largest text)** - At Android's largest text the heading and the seven notes scroll above the pinned Got it, under a hairline.

### Branch: After updating to 1.0.0

1. `AUTOMATIC` `1.0` **Database 10 to 11** - One automatic migration. 0.4.0's loans read Lent, in rupees; nothing existing changes.
2. `AUTOMATIC` `1.0` **Past salaries count once** - Money in read before the update whose kept message says salary counts as Salary, once (lane 02K). Nothing is asked.
3. `AUTOMATIC` `1.0` **New things start quiet** - Payment notifications are off. The launcher shortcut appears after the first start.
4. `SCREEN` `1.0` **Home (what's new and note)** - The "Updated to 1.0.0" bar first, then the note's banner (lane 02G). The card's Income line shows November's salary.

## 09D Currency

Spending in another currency is kept apart from rupees. Nothing is converted. Groups, splits, Family and card bills stay in rupees.

### Main path

1. `SCREEN` `1.0` **You** - CURRENCY above TRACKING: Currency, "Indian rupee (₹)".
2. `SCREEN` `1.0` **Currency sheet (rupees only)** - Each added currency with its month's total, then Add a currency.
3. `SCREEN` `1.0` **Add a currency** - Search, SUGGESTED, then ALL CURRENCIES from A to Z.
4. `DECISION` `1.0` **Add a currency (keep apart?)** - "Keep US dollars apart?" They stay separate from your rupees; nothing is converted. Add US dollars, or Cancel.
5. `AUTOMATIC` `1.0` **US dollars added** - It becomes the open currency. Payments already read in dollars move there.
6. `OUTCOME` `1.0` **Home (US dollars, just added)** - $0, "nothing yet in US dollars", Income $0: income is kept per currency too. No Me or Family toggle: nothing on Home changes the currency.

### Branch: Searching

- `SCREEN` `1.0` **Add a currency (searching)** - "dir" finds UAE dirham; a country or a city finds it too. One already added says ADDED.
- `SCREEN` `1.0` **Add a currency (nothing found)** - The field keeps the text.

### Branch: Payments already read

1. `SCREEN` `1.0` **Add a currency (keep apart?, card payments move)** - "3 card payments in US dollars from your bank messages move here."
2. `OUTCOME` `1.0` **Home (US dollars, card payments moved)** - With their own dates. The waiting one offers Add, Ignore and Lent to a friend; no Split.

### Branch: Back to rupees

1. `SCREEN` `1.0` **You (US dollars open)** - The Currency row says "US dollar ($)".
2. `SCREEN` `1.0` **Currency sheet (US dollars open)** - A tap on Indian rupee switches, closes the sheet and stays on You.
3. `OUTCOME` `1.0` **Rupees open** - Home in rupees, on the Me side.

### Branch: Home in another currency

- `SCREEN` `1.0` **Home (US dollars)** - "your spending in US dollars", and the Income line "+$1,200". No GROUPS, card bills, note or Auto-tracking tip.
- `SCREEN` `1.0` **Home (US dollars, with loans)** - LENT AND BORROWED in dollars; no group tiles.
- `SCREEN` `1.0` **Home (US dollars, manual mode)** - "added by hand in US dollars".
- `SCREEN` `1.0` **Home (Indonesian rupiah, long amounts)** - Big amounts step down in size; the mark is the code.
- `SCREEN` `1.0` **Home (US dollars, largest text)** - Nothing beside the greeting; nothing is cut.

### Branch: From a notification

1. `SCREEN` **Notification** - A rupee payment, a group or a card bill, tapped while US dollars is open.
2. `AUTOMATIC` `1.0` **Opens in its currency** - A payment in its own currency; groups, card bills and Family in rupees. Quick add keeps the open one.
3. `SCREEN` `1.0` **Home (switched by a notification)** - "Showing rupees" / "You opened a payment in rupees. For US dollars, go to You and switch back." No button.

### Branch: Waiting in another currency

- `SCREEN` `1.0` **Home (US dollars, rupees waiting)** - "2 payments in rupees are waiting" / "To add or ignore them, go to You and switch to rupees." Words only.
- `SCREEN` `1.0` **Home (a payment in another currency waiting)** - "1 payment in US dollars is waiting" / "To add or ignore it, go to You and switch to US dollars."
- `SCREEN` `1.0` **Home (US dollars, other currencies waiting)** - Two or more that are not open: "3 payments in other currencies are waiting" / "Choose a currency in You to see them." Words only.
- `SCREEN` `1.0` **Review payments (US dollars)** - Only this currency's waiting payments: Add, Ignore and Lent; no Split.
- `SCREEN` `1.0` **Review payments (Add all, one in another currency)** - With rupees open. The Total counts rupees only: "Not counted: 1 is in another currency."

### Branch: Activity in another currency

- `SCREEN` `1.0` **Activity (US dollars)** - The USD tag, one tile, and the chips All, Me, Income and Ignored.
- `SCREEN` `1.0` **Activity (US dollars, empty)** - Says where payments in this currency show.
- `SCREEN` `1.0` **Activity (search in US dollars, nothing found)** - Search looks only in the open currency, and says so.

### Branch: Month, statistics and loans

- `SCREEN` `1.0` **Month view (US dollars)** - No card bills and no family part.
- `SCREEN` `1.0` **Statistics (US dollars)** - Me only; Category and Time.
- `SCREEN` `1.0` **Statistics (export saved, US dollars)** - sumbuddy-USD-2026-11.csv, with a Currency column.
- `SCREEN` `1.0` **Lent and borrowed (US dollars)** - Only loans in US dollars.
- `SCREEN` `1.0` **Lent and borrowed (US dollars, nothing yet)** - "Nothing lent in US dollars yet".

### Branch: Groups in rupees for now

1. `SCREEN` `1.0` **Groups (US dollars)** - "Groups are in rupees for now", with Switch to ₹; no New group. The groups are kept.

### Branch: One payment in another currency

1. `SCREEN` `1.0` **Add expense (US dollars)** - "AMOUNT IN US DOLLARS", $, and a chip row with INR and USD. Paid with Cash or Card; no Paid by, Split this or Count it in.
2. `SCREEN` `1.0` **Add expense (rupees chosen)** - The INR chip changes this payment only; US dollars stays open.
   - `SCREEN` `1.0` **Add expense (decimals cut)** - 12.50 becomes JP¥12 on the JPY chip, never JP¥1,250: "Japanese yen have no decimals".
3. `OUTCOME` `1.0` **Expense added (saved in rupees)** - The words and the tile give the saved row's currency. Done goes back to the tab you came from, still in US dollars.

### Branch: A bill in another currency

1. `SCREEN` `1.0` **Add expense (bill in a currency you added)** - "This bill looks like US dollars." with Use US dollars. Not added: "Add US dollars in You to keep it apart." (lane 02I)

### Branch: Payments in another currency

- `SCREEN` `1.0` **Expense detail (US dollars)** - The amount in dollars; no Split and no Counted in.
- `SCREEN` `1.0` **Expense detail (other currency)** - "$12.50", why it is not counted, and Add US dollars.
- `SCREEN` `1.0` **Expense detail (a refund, US dollars not added)** - Into a card or a wallet: "Add US dollars to list it there." It can never be marked as borrowed.
- `SCREEN` `1.0` **Activity (a row in a currency not added)** - "$15.49", "Not counted".
- `SCREEN` `1.0` **Needs review (US dollars)** - "This message is in US dollars." Not added: Add US dollars in Save's place.

### Branch: Removing a currency

1. `SCREEN` `1.0` **Currency sheet (two, rupees open)** - Remove on US dollars; never on rupees or the open one.
2. `DECISION` `1.0` **Holds data?** - Payments, typed income or loans in it.
3. `SCREEN` `1.0` **Currency removed (Undo)** - Nothing in it: gone at once, "UAE dirham removed", with Undo.

### Branch: Deleting a currency

1. `SCREEN` `1.0` **Delete a currency that holds data** - "6 payments, 1 income and 1 loan in US dollars are deleted. 3 card payments from your bank messages go back under rupees, where they are not counted. This cannot be undone."
2. `OUTCOME` `1.0` **US dollars deleted** - A line in its place, no Undo.

### Branch: Moved to another currency

1. `SCREEN` `1.0` **Expense detail (a forex card load)** - ₹40,000 to BookMyForex: "Moved to US dollars", a forex load or cash for a trip.
2. `SCREEN` `1.0` **Expense detail (moved)** - Tag MOVED. Not moved undoes it.
3. `OUTCOME` `1.0` **Month view (moved money)** - NOT COUNTED IN SPENDING: "Moved to other currencies". Nothing is added in dollars.

### Branch: Three or more currencies

- `SCREEN` `1.0` **Expense detail (moved to which currency?)** - "Moved to another currency" opens the added currencies.
- `SCREEN` `1.0` **Currency sheet (four)** - The list scrolls; the title stays.
- `SCREEN` `1.0` **You (largest text)** - The CURRENCY section wraps; nothing is cut.

### Branch: Ideas, not built

- `LATER` **Groups in other currencies** - Groups, direct splits and the friends' link. Needs a server change.
- `LATER` **Family in other currencies** - The household's month in another currency.
- `LATER` **A rough total** - Across currencies, at a rate the person types. Never fetched.
- `LATER` **Dollars from a forex load** - Pick up what a forex load bought as money in, in US dollars.
- `LATER` **A time zone per currency** - For where the month starts and ends.
- `LATER` **Trip mode** - A currency with an end date that switches back to rupees by itself.
- `LATER` **Gemini Nano reads the currency** - From a photo, more surely (version 1.1).

## 10 When things go wrong

No connection, slow loading and failed loading.

### Main path

1. `SCREEN` `NEW` **Offline banner** - Own expenses still work. Splits wait and sync when back online.
2. `SCREEN` `NEW` **Loading** - Grey placeholders while groups and balances load.
3. `SCREEN` `NEW` **Could not load** - Says nothing is lost and offers Try again.

### Branch: Online-only actions

1. `SCREEN` `NEW` **You're offline (actions)** - Join, leave, delete, undo, remind and save profile say You're offline at the top. Group page, Group settings, Join group, Set up Family, Join Family, Family settings, Your name, Account, Remind (no link line).

### Branch: Loading a group

1. `SCREEN` `NEW` **Group page (loading)** - The group name, then grey placeholders.

### Branch: If the server refuses a change

1. `SCREEN` `NEW` **Change not saved** - The row says Not saved and why. Try again, or Dismiss to put it back as it was.

### Branch: Other refused changes

- `SCREEN` `NEW` **Edit not saved** - Your edit was not saved. Try again or Dismiss.
- `SCREEN` `V3` **Delete not saved** - Not deleted. Try again or Dismiss.
- `SCREEN` `NEW` **Dismiss only** - An add, an edit or a delete that would be refused again. The note says why: someone in it has left, or it cannot be tried again.
- `SCREEN` `NEW` **Could not do that now** - A banner when the server refuses an action for a reason the screen does not name. Same screens as offline.

### Branch: If a field is not right

1. `SCREEN` `0.4.0` **Field errors** - 'That does not look right.' under the field: Add friend, Group settings (blank name), Import from Splitwise (blank group name), Set up Family (blank name), Your name, Account, Needs review, Expense detail edit, New category and Edit category (blank or taken name), Statistics Choose dates (wrong order), Add a loan (an amount too large). Add expense shows it under the amount.

## 11 Website (sumbuddy.akhilux.design)

Not part of the app. The public site, designed on the Figma page "Website" (`screens/07-website/`), in the app's design
system; it follows the phone or computer's light or dark setting.

- **Home** (`/`): nav (Privacy, Source code, Download), hero, How it works, What SumBuddy does, A look inside (the eight
  store screens), Private by default, Get SumBuddy (APK, Obtainium, Orion Store, Installing an APK safely), footer.
- **Privacy policy** (`/PRIVACY.html`): `PRIVACY.md` with the same nav and footer, the "In short:" box and an "On this
  page" list of the sections.
- Every "Download" goes to `github.com/akhilux-design/sumbuddy/releases/latest/download/sumbuddy.apk`; "Privacy" and
  "Read the privacy policy" go to `/PRIVACY.html`, which Google's approved Branding uses.
- Keyboard: "Skip to content" appears on the first Tab (`04-skip-link-focus`).
