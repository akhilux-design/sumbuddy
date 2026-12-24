# Changelog

## 1.0.0: income, borrowed money, other currencies and photos

**Income**

- Add salary, pocket money, a gift, interest or other income. Home shows it beside what you spent, and Your month
  lists it in its own part, with "Add income".
- Money that came in can be counted as income from its own page, once or every time from that person or company. Money
  your bank's message calls salary counts by itself, also when the message came before this update. "Not income" takes
  it back.
- Home asks "Is this income?" when a company sends you ₹1,000 or more by bank transfer. Refunds, cashback, money a
  friend gives back and borrowed money are never counted by themselves.
- Activity has an Income filter. Statistics, the CSV export, Family and groups still show spending only.
- Home's spent card shows spending and income in place of the ring. Statistics opens from Your month.

**Add in the bar**

- The bar has five items: Home, Groups, Add, Activity and You. The plus in the middle opens Add from every tab, for an
  expense or income, and takes the place of "Add" beside Home's Latest.
- Leave it half way and what you typed is still there, until you add it, the day ends or the app is closed.

**Fill in from a photo**

- Take a photo of a bill or price tag, or choose one, and the amount, what it was for, the category and the date are
  filled in for you to check.
- The photo is read on the phone with Google's ML Kit, which sends Google usage details, never the photo. Reading
  needs Google Play services, and internet once to set up.
- The photo is kept with the expense, on this phone only, unless you turn off "Keep this photo". With "Split this" on,
  the photo is not kept.

**Money you borrowed**

- Mark money that came in as "Borrowed from a friend", or add it by hand. It is never counted as income or spending.
- When you pay it back, choose "Lent or paid back" on that payment: it is not counted as spending. When a payment
  matches what you still have to give back, the app points it out and you decide.
- The Lent list is now "Lent and borrowed": what is still to come back on one side, what is still to give back on the
  other, and how you and each friend stand overall.
- Like loans you gave, this stays on the phone and the friend is never told.

**Other currencies**

- Add a currency in You > Currency. Each one has its own month, Statistics and loans, kept apart from your rupees.
  Nothing is converted.
- With two or more currencies, Add expense lets you choose one. The CSV export has a Currency column.
- Groups, splitting, Family, card bills and the friends' link stay in rupees.

**Quick add**

- Add an expense from a Quick Settings tile, or touch and hold the app icon.

**Payment notifications (experimental)**

- Off unless you turn it on in You. SumBuddy can look for payments in notifications from Gmail and Outlook (bank alert
  emails), payment apps and bank apps. It may catch only some.
- Everything is read on the phone, and a notification's text is never stored. A payment read from an email always asks
  you first.

**Small payments**

- From January 2027 some banks stop sending an SMS for payments of ₹500 or less. A note on Home says so and shows what
  can help.

**When Android blocks access**

- Android can lock SMS and notification access for an app installed from a downloaded file. SumBuddy now shows the
  steps to unlock it.

**Also**

- If you signed in before 0.3.3, your Google picture can now show without signing in again. Google may ask which
  account.
- Card payments abroad show the sign of their own currency.
- The first screen shows SumBuddy's own icon.
- A payment you mark as lent or paid back is no longer listed twice for a moment.
- Group changes made while a sync is ending are now sent right away.

## 0.4.0: money lent to friends

**Lent to a friend**

- Paid for a friend? "Lent to a friend" sits on Home's payment card, in Review payments (Ignore, Lent, Add), on Add
  to expenses and on a payment you added or ignored earlier. Pick the friend or type a name, add a note if you like,
  and Mark as lent; Undo takes it back.
- A lent payment is not spending: it leaves the month's total, Statistics, the CSV export and Family. It stays listed
  in Home's Latest, Activity and Month view as "Lent to Priya" with "Not spending", and Month view's "Not counted in
  spending" has a Lent line. "Not lent" on the payment puts it back as it was.
- A split payment, a Card bill payment and money in cannot be lent, and a lent payment cannot be split.

**Paid back**

- When money comes in that looks like a friend paying back (their name, or exactly what they still owe), a
  notification asks "Was this Rahul paying you back?". The app never marks anything by itself: you say yes, choose another loan or person,
  or say it was something else. Money in that could also settle a group balance asks which it was.
- While a loan is open, money in can also be marked as a repayment from its own page, and "Not a repayment" takes
  that back. Money that is more than the loan goes to the same friend's other loans, oldest first, and the rest stays
  plain money in.

**Lent**

- A Lent list, from Home (while something is still to come back) and from You > More: still to come back, lent in all
  and got back, with Open, Repaid and All. Each person shows what they still owe and every loan, newest first, each
  marked Not repaid, Part repaid or Repaid.
- A loan's page has Mark as repaid, Add a repayment (in part, on any day up to today) and Remind, which writes a short
  message for you to send from the app you pick. Remove takes a repayment back.
- Add a loan by hand, for cash or anything else the app did not see. Edit a loan's friend and note (and, for one
  added by hand, its amount and date), or delete it.

**Private**

- Loans, the names you type and repayments stay on this phone only. They are never sent to the SumBuddy server,
  signed in or not, and the friend is never told. Signing out keeps them; uninstalling the app or "Delete account and
  data" deletes them, and they are not backed up.

**A new logo**

- Pocket Pal, a smiling green pocket with a gold coin, is SumBuddy's new logo: the app icon (with a one-colour version
  for Android's themed icons), the notification icon, the website and the friends' payment link page.

## 0.3.3: statistics, light or dark, and card bills marked as paid

**Statistics**

- A Statistics screen for any dates: This month, Last month, Last 3 months, This year or dates you choose. It shows
  spending by category, by people (what each person paid in Family, each member's share in a group) and over time as a
  bar chart, with the biggest expenses.
- Choose whose statistics from the top bar: yours, your family's, or a group's or friend's.
- Open it from the Statistics button (a chart and the word) at the top of Your month and Family month, from a group's
  page, or from the ring on Home's spent card, which now shows the month by category.
- Export as CSV: share the file or save it to Downloads. One row per expense, never the SMS text.

**Light or dark**

- A round button on You opens Theme: Light, Dark or Match the phone. Your choice applies at once and the app remembers
  it. After the update the app matches the phone, so nothing changes until you choose.

**Card bills**

- A bill now counts as paid when a payment in the new Card bill category pays it (the card's digits in the bank's SMS,
  else the only open bill, else the bill of exactly that amount), or when you tap Mark as paid on the bill. When a
  payment closes a bill, Home says "Bill marked as paid" with Undo; Not paid yet on the bill takes your own mark back.
- The bill reminder notification has Mark as paid too, with Undo in its place.
- A Card bill payment names the bill it paid, and rows that open the bill or the payment end in a chevron.

**Categories**

- Make your own categories, each with a name and an icon (29 to choose from, including a paw, a gift, a fuel pump and
  a graduation cap). They stay on this phone: groups, Family and friends see Other.
- Two new built-in categories, Medical and Card bill. Card bill payments are not spending: they are listed as "Not
  counted", left out of the month's totals and never split.
- After you change a payment's category, "Change the others too?" offers to move the same payee's older payments,
  with Undo.

**Month view**

- A month card with round Previous and Next buttons: Previous stops at your first month, Next at this month. Or swipe
  sideways between months.
- Last month's total is no longer shown next to this month's: Previous shows that month.
- The titles are "Your month" and "Family month".

**Review payments, Home and Activity**

- Edit details on a payment waiting for review changes more than the category: who it was paid to, Count it in, a
  note and "Do this every time".
- Undo after Ignore on Home's payment card.
- The first time the app opens after an update, Home offers what's new in that version.
- Search in Activity by payee, note, category or amount.

**Your Google picture**

- Signed in with Google, your own avatar shows your Google profile picture. It stays on this phone; everyone else sees
  your initial.

**Updates from inside the app**

- Once a day, while "Check for updates" is on, the app asks GitHub for the newest version, tells you when one is out
  and installs it after you tap Download and install. The file is checked against the release before Android asks
  you. The check starts off when another app store (such as Obtainium or Orion) installed the app.
- 0.3.2 has no check, so the first version offered this way is 0.4.0.

**Sharing links**

- Links you share now start with sumbuddy.pages.dev. Links sent earlier still work and still open the app. A friend
  still on 0.3.2 who gets a new link sees the web page, so they should update to join from the app.

**Fixes**

- Rows scrolled up no longer show behind the status bar.

## 0.3.2: notifications with the app's ₹, and smoother motion

**Notifications**

- Every notification now shows the app's ₹ as its small icon, tinted in the app's green, instead of a different line
  icon for each kind. On Android 12 and later Android draws it in a circle and picks the exact shade of green.
- On Android 11 and older, the quiet "Reading SMS" notification now shows once when an SMS arrives, not again each
  time the app tries again to find that SMS in the inbox.

**Motion**

- A back swipe now settles with a spring from your finger's speed after you let go, instead of gliding at a fixed
  speed and stopping dead. Touching the screen while it settles ends the settle at once, so a tab tapped then never
  brings back the screen you swiped away.
- Review payments, a group page and joining a group no longer show a near-blank screen for a moment when their data
  comes quickly: the content shows at once.
- With Remove animations on, loading placeholders no longer flash for a moment: they still wait 200 ms before they
  show, and then stay still.

**Fixes**

- With only friends and no named group, the Groups tab's overall card says "across 2 friends", not "across 0 groups".
- An SMS the app was still trying to find when it updated gets only the tries it had left, not five more.

## 0.3.1: an SMS right after another is read within seconds

**Fixes**

- An SMS that arrived seconds after another one (often a bank SMS and a UPI SMS for one payment) could be missed
  until the next SMS came or the app next started: no "Payment detected", and Home and card bills did not show it.
  It is now read, usually within seconds of arriving.
- A bank SMS whose sender comes without the hyphen (VMHDFCBK rather than VM-HDFCBK) is now known by its bank, so a
  UPI payment whose text names no bank goes on the right account. Such payments read before this update stay on the
  account with no bank name.
- Two payments of the same amount from such a sender within 15 minutes are no longer counted as one.

## 0.3.0: card bills and See the code

**Card bills**

- A card bill screen for each credit card: the bill, when it is due, how much of it friends owe you for payments
  you split with that card, and who owes what. Your own part is what is left.
- Home lists each card's latest bill under CARD BILLS until it is paid.
- Remind everyone: friends on the app get a reminder; WhatsApp opens for the friend without the app who owes the most.
- Automatic reminders now work: a notification 3 days before a card bill is due, at 9 in the morning. It goes to you
  only; "Remind friends" on it opens the card bill and reminds them. Switch it off in You.
- A bill counts as paid once the card's payment SMS add up to it.

**See the code**

- You and What we've read link to the app's public code; the privacy promise says the code that reads SMS is public.

## 0.2.0: first public release

SumBuddy (formerly the working name "Xpense") is now open source under the GPL-3.0-or-later and published on GitHub
Releases.

**Track your month from SMS**

- Reads bank, card, wallet and UPI SMS on the phone and finds payments; SMS never leave the phone.
- Each payment found asks to Add, Split or Ignore; nothing is added silently. Review payments goes through several
  at once, one card at a time, with Add all and Undo.
- Choose how far back to read when you start: start fresh, this month, the last 3 months or from a date. Or use the
  app without SMS access and add payments by hand.
- Home shows the month's spending, what friends owe you and what you owe; Month shows spending by category against
  last month; Activity lists everything.
- Card statement SMS are read for each card's due date and amount, never as spending (a card bill screen comes later).
- Skips OTPs, offers, and reward or loyalty points that are not money.
- "Do this every time" rules for merchants you always categorise or split the same way.

**Split with friends** (optional sign-in with Google)

- Groups and one-to-one splits: equally, by amounts, by percentages or by shares.
- Settle up by UPI, cash or bank transfer; the other person confirms.
- Remind on WhatsApp with a link: friends without the app see what they owe and can pay by UPI.
- Works offline: splits wait and sync when there is a network.

**Family month**

- Share one monthly total with your partner, with no owing between you; only the payments you mark as Family are
  shared.

**Import from Splitwise**

- Bring a group across from a Splitwise export file, read on the phone.

**Also**

- Light and dark themes, motion that follows the system's Remove animations setting, TalkBack actions on review
  cards.
- Fonts are bundled in the app, so text looks right at once and on phones without Google Play services.

## 0.1.0

Private test build, not published.
