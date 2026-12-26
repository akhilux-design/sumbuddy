# SMS parser

Pure Kotlin. Turns one bank or UPI SMS into a `ParseResult` (see `Model.kt`), and since 1.0.0 one notification of a
listed app too (`NotificationParser`, below). No Android classes, no I/O, no network, and it never logs message or
notification text.

## Rules (the contract)

**Who is read.** Only messages from business sender headers are considered: 3 to 9 letters or digits, with an
optional two-letter operator prefix and hyphen (`VM-HDFCBK`) and an optional suffix `-S`, `-T`, `-P` or `-G`
(`VM-HDFCBK-S`). A sender that is a phone number (`+9198...`, 10 digits) is always
`Skipped(NOT_FINANCIAL)`, whatever the text says.

**What each message becomes.**

| Message | Result |
|---|---|
| Money left or entered an account, card or wallet | `Payment` (`DEBIT` or `CREDIT`) |
| A refund, reversal or cashback that arrived as its own message | `Payment` with `CREDIT` |
| Credit card statement, bill notice or payment-due reminder with the amount due | `CardBill` (never spending; used only for the card bill view and due dates) |
| One-time password or verification code, even if it mentions an amount | `Skipped(OTP)` |
| Offer, loan or other marketing, even if it mentions an amount | `Skipped(PROMOTION)` |
| Payment failed, declined, not processed, or reversed in the same message | `Skipped(FAILED)` |
| Collect request, payment request, mandate or autopay being set up | `Skipped(REQUEST)` |
| "Will be debited", "is due", "scheduled", bill reminders from billers | `Skipped(UPCOMING)` |
| UPI Lite top-up (including auto top-up), UPI Lite balance moved back to the bank, money loaded into the user's own wallet | `Skipped(SELF_TRANSFER)` |
| A biller, merchant or insurer (sender is not a bank) confirming it received the user's payment | `Skipped(BILLER_RECEIPT)` |
| Money in from a sender that is not a bank whose amount is labelled as points, coins, miles or a store voucher right after it ("Rs.200 loyalty points have been credited", "Rs 100 credited as NeuCoins"); a message that prints no money amount and moves only points ("500 SuperCoins credited") | `Skipped(REWARD_POINTS)` |
| Balance enquiry, low balance alert, statement with no total due | `Skipped(BALANCE_INFO)` |
| Nothing about money | `Skipped(NOT_FINANCIAL)` |
| Clearly a payment (debited, credited, spent, paid, sent, received, withdrawn) but the amount or direction cannot be read | `Unreadable` |

**Fields.**

- `amountMinor` is in paise and always positive: `Rs 450` is `45000`, `Rs.1,23,456.78` is `12345678`.
  When a message has several amounts, the payment amount is the one tied to the action word, never the balance.
- Card spends in a foreign currency use that currency's code and minor units, unless the message also prints the
  rupee amount, in which case the rupee amount is used.
- **Money signs and codes (1.0.0)** are one table, `MoneySigns` (public `MoneySigns.currencyOf(token)`, which the app
  also uses for a photographed bill): `Rs`, `INR`, `Rupees` and `₹` are rupees; `$` is US dollars unless glued to a
  prefix (`US$` USD, `S$` SGD, `A$` and `AU$` AUD, `C$` and `CA$` CAD, `HK$` HKD, `NZ$` NZD; any other prefix, such as
  `R$`, is not read); `€` euros; `£` pounds; `¥` is not read (yen or yuan), the codes `JPY` and `CNY` are; 66 foreign
  codes in capitals before the amount (`USD 12.50`) or after it (`12.50 USD`). `Rs` and `INR` after an amount are not
  read. A decimal comma is read only in another currency: one comma with one or two digits after it at the end, and
  no dot (`€45,00` is 45.00 euros); every other comma groups digits, and rupees read as before (`Rs 12,50` is 1,250
  rupees). A number before a code is not an amount when it continues a date or time (`16-11-26 USD`, `10:15 USD`) or
  when the code starts the next amount (`2026 USD 12.50` is USD 12.50). The number a bank writes without a sign
  after "debited" or "credited" and "by", "with" or "for" (SBI UPI's "debited by 320.0" and "debited by 850 on date
  16Nov26 trf to") is the payment in rupees, whatever else the message prints: a shop's name ("trf to THE $1 STORE",
  "trf to THE 100 NOK CAFE") or an offer ("Earn 1 reward point per Rs 100 spent") never takes its place. A whole number counts
  only before "on", "to", "from", "trf" and the like, or at the end of what is said. It is none when a payment stands
  before it, or when it is a time, a rate or points ("Rs 5,000.00 debited ... Beneficiary is credited by 17.30 hrs", "credited
  with 250 points"). Where a message prints no other amount, any such number is read, as in 0.4.0. A balance beside rupees is
  read in rupees only.
- **Debit words of banks abroad (1.0.0):** "charged" and "transaction of" are debit words only with an amount in another currency
  ("was charged $45.00", "USD 18.00 charged", "A transaction of EUR 45,00"), only when that amount is the one read, and only when no
  word that 0.4.0 knew gives a direction: "Transaction of USD 100.00 credited", "USD 50.00 charged ... has been refunded" and
  "Card XX4521 was charged USD 45.00. This has now been refunded" are money in, as before 1.0.0. They say what a payment is, not
  that it happened. So the message is `Skipped`, as before 1.0.0, when it says anywhere that the money did not leave or asks for
  something ("was not permitted", "did not go through", "has been cancelled", "is on hold", "needs your approval", "Status: Not
  permitted"), or holds a one-time code in any words ("482913 is the code for your transaction of USD 20.00"). The code on a
  finished payment's receipt ("approved. Auth code 482913", "Approval Code: 048291") is not one, and what to do next ("if not
  authorised by you, call", "to block the card") says nothing of the payment. With rupees these words read as before ("Rs 412.00
  charged to your Simpl account" is not a payment). The sender gate does not change: a foreign bank's letters-only sender is read, a
  phone number is not.
- **A rate is not a payment (1.0.0):** an amount to spend for a reward ("on every $1 spent", "per Rs 150 spent", "points when $50
  spent", "On $500 spent you save"), always with "spent" after it, is no finished payment. A message that prints only such amounts
  and what they give ("Get $10 off on every $100 spent") is `Skipped(PROMOTION)`. With any other amount it reads as in 0.4.0: "INR 450
  spent ... Earn 2 points per Rs.100 spent" and "Rs 450 spent at EACH & EVERY" are payments. A rate in another currency after a request or
  an offer ("has requested ₹84.00 ... Earn 10 points per $1 spent") makes it no payment. The rupees of an offer beside "USD 45.00
  spent" ("Get a voucher worth Rs 500") are not the payment's; "This is worth Rs 3,800" says what it came to, so they are.
- **Paid under a mandate (1.0.0):** SBI Card's "Trxn. of Rs.649.00 at NETFLIX against E-mandate ... has been debited to your SBI Credit
  Card" is a payment, always money out, to the shop printed there, whatever its name ("REFUND HOUSE", "21 GEL ST").
- **One-time codes** are the words of 0.4.0. "One Time PIN" and "SafeKey code" (1.0.0) count only with the code itself
  beside them, and only before the message's first amount: "SafeKey code 482913 was used" or "If you did not use a One Time PIN, call
  us" under a card payment says nothing of it.
- `counterparty` is cleaned for display: no "VPA", no reference numbers, no trailing punctuation.
  Text in ALL CAPS becomes Title Case (`SWIGGY` becomes `Swiggy`). Null when the message does not say. For money in,
  HDFC's narration `NEFT Cr-<IFSC>-<payer>-<your name>-<reference>` (or with no name, and `RTGS Cr-` in the same
  shape) gives the payer, the part after the bank code (1.0.0): "Acme Technologies Pvt Ltd". It is read from the
  right, so a payer with a hyphen is whole ("Greenfield Co-Operative Housing Society", "Ab-Cd Traders"); when a hyphen
  may end the payer or be part of it and no name follows, no payer is read rather than half of one.
- `vpa` is the other side's UPI address when printed.
- `bank` uses the display names in `Banks.kt`. Null when the sender and text do not identify one.
- `instrumentLast4` is the last digits as printed (`XX4521`, `**4521`, `ending 4521` all give `4521`).
- `instrumentType` follows the words closest before the digits. A card not called credit or debit there is a
  `DEBIT_CARD` when the message names a debit card anywhere or prints a debit block line (`SMS BLOCK DC 1234`), and a
  `CREDIT_CARD` when it names a credit card, prints a credit block line (HDFC `SMS BLOCK CC 4521`, Yes Bank
  `BLKCC 2207`), says `CC XX4521` or `Cardmember`, prints a limit (`Avl Lmt`, `available limit`), or comes from an
  issuer that only gives credit cards (SBI Card, American Express, OneCard). Otherwise it is `UNKNOWN`: a plain
  "Card XX5566" is not guessed. Samples, negatives included: `samples/card-types.json`.
- `paysCardLast4` is the last digits of the credit card a debit pays the bill of, only when the money leaves a bank
  account (or an account of unknown kind), the message names a card's bill (`credit card`, `CC`, `card bill`,
  `card dues`, `SBI Card`) and the digits are a card's ("towards CC payment of card XX9012", "BBPS bill payment of
  Credit Card XX5566", "payment to SBI Card ending 7788"). Null for everything else: card spends, debit card spends,
  the issuer's "payment received" credit, and a payment to CRED's UPI ID, which prints no card. Samples:
  `samples/card-bill-payments.json`.
- `referenceId` is the UPI reference, RRN or transaction id as printed.
- `balanceMinor` is the balance after the payment when stated.
- `occurredAtMillis` is set only when the message prints a date; time defaults to 00:00 when only a date is given.
- `confidence` is `HIGH` when amount and direction are certain and the message identifies the account or card
  (last digits) or the bank. Otherwise `LOW`.
- `moneyIn` is what a money in says it is (1.0.0, `MoneyInKind`; "Money in: what it says it is" below). Null for every
  debit and for money in that says none of it.

**Decisions where the table leaves room.** Each one picks the reading where a wrong expense is less likely.

- A sender with no letter (a numeric short code, or a 12-digit `91...` number) is a person, so `Skipped(NOT_FINANCIAL)`.
  An unknown business header is still read; its payments get `bank` null and `LOW` confidence.
- A credit card's available or total limit is not a balance: `balanceMinor` stays null when only a limit is printed.
- Minor units follow ISO 4217, so a zero-decimal currency such as JPY uses whole units (`JPY 4,500.00` is `4500`).
- A rupee amount printed for the spend itself wins over the foreign amount; an INR limit or balance does not count.
- **Points: a closed rule** (`RealMoney`, lead decision 2026-11-20). Every rule that guessed from words near the
  amount lost real money, so a message is skipped as `REWARD_POINTS` only when ALL of these hold, and is otherwise read
  exactly as before:
  1. It reads as money in. Debits read as before, whatever they say about points ("Rs.120 loyalty points have been
     debited" is a debit).
  2. No bank sent it (`SmsParser.isFromBank` is false): its header is not in `Banks.kt`, its header code does not read
     as a bank's (ends in `BK`, `BNK`, `SFB` or `PB`, or contains `BANK`), and it does not sign off with a bank's name
     (`-Equitas SFB`). Everything a bank sends reads as before.
  3. The amount is labelled as points in the words right after it: the amount, at most two label words, a unit and a
     credit phrase ("Rs.200 loyalty points have been credited", "Rs 150 PAYBACK points credited", "Rs 100 Flipkart gift
     card credited", "Rs 50 TimesPoints credited"); or the amount, a credit phrase, "as" or "in", at most two label
     words and a unit that ends the phrase: the end, a punctuation mark, a code, or to, for, on, at, in, from,
     against, with, valid or and ("Rs 100 credited as NeuCoins", "Rs 799 has been credited as credit note CN4412").
     - Units, a closed list: points, point, pts, coins, miles, reward points, SuperCoins, NeuCoins, Fi-Coins,
       CashPoints, TimesPoints, InterMiles, BluChips, GoCash, SuperCash, CRED coins, gift card, e-gift card, gift
       voucher, e-gift voucher, voucher, store credit, credit note.
     - Label words: loyalty, reward, rewards, bonus, welcome, cashback, club, member, membership, or one capitalised
       brand word ("PAYBACK", "Flipkart", "Tata"). Nothing else: gold, silver, platinum, Solana, meal and Four are not
       labels.
     - Credit phrase: optionally has been, have been, is, was, are or were, then credited, added, awarded, earned or
       issued. The unit must touch it.
  - Read as before, so money in or a payment: "Rs 18,500 gold coin credited", "Rs 1,500 meal voucher reimbursement
    credited", "Rs 2,000 Bitcoin sale proceeds credited", "Rs 300 Four Points refund credited", "Rs 2,000 on your gift
    card has been credited to your bank", "Rs 200 Tata Neu points credited" (two brand words), "Rs 50 cashback
    credited as SuperCoins" (a word before the credit phrase), "Rs 2,000 credited as gift card refund to your bank" and
    "Rs 1,500 has been credited as voucher reimbursement" (the unit does not end the phrase), "Rs 625 Reward Points
    redemption cashback credited to your HDFC Bank Credit Card", and any of the skipped shapes sent by a bank.
  - A message that prints no money amount and in which every debit or credit word belongs to a count of points ("500
    SuperCoins credited", "1,250 Reward Points have been credited to your Credit Card") is skipped too, from any sender.
    Without a money amount it was never a payment, so this only replaces a Needs review item. A points count beside
    another debit or credit word ("for your stay paid with HDFC Bank Credit Card") stays `Unreadable`, and so does a
    message that prints money without Rs or INR, a number with paise left once the points are taken out ("Salary
    52,000.00 and 100 bonus points credited").
  - **Accepted limits.** A store credit, a store wallet or points "worth" rupees from a store whose amount is not
    labelled that way reads as money in, which is never counted as spending: "Rs.150 has been credited to your Croma
    loyalty wallet", "Rs.300 refund has been credited to your Lifestyle account as store credit", "400 PAYBACK points
    worth Rs 100 have been credited", "Your Westside gift card has been loaded with Rs 2,000", "Rs 40 in BharatPe Coins
    credited". So does a bank's points message with an amount ("Rs 500 bonus reward points credited" from HDFC Bank).
    A store's points or voucher debit is a waiting debit the person can ignore. A points count after "credited with"
    with no currency is read as rupees, as before ("credited with 500 bonus reward points").
- Precedence: OTP, then promotion, then failed, then request, then card bill, then upcoming, then the payment as read,
  then points, which can only turn that reading into `Skipped(REWARD_POINTS)`. A card statement that says "is due" or "due by" is still a `CardBill`, and so is a
  payment-due reminder with a due date that also reads as an offer ("Pay on time to earn bonus reward points"), unless
  it mentions a loan or EMI. A count of points credited ("250 reward points credited this cycle") does not make a
  reminder a payment already made when no money moved in the message. "Reversal of" a failed payment arriving as its
  own credit is a `Payment`.
- A message with a debit or credit word is never `BALANCE_INFO`; `BALANCE_INFO` is only for messages with no such word.
- A bank's offer to turn a purchase into EMIs ("Convert your Rs.12,000 spent at CROMA ... into EMIs", "Rs 12,000 spent at
  CROMA? Convert it to EMI", "Your recent purchase of ... is eligible for SmartEMI") is a `PROMOTION`: the purchase had
  its own message. It makes an offer only when the message tells of no purchase of its own: not when another sentence says that
  money moved, when an instalment was taken, or when it prints the purchase's day or says that it was successful or approved (but
  "has been converted to EMI" always is one). An alert that ends with
  "Convert to EMI: <link>" or "is eligible for EMI, SMS EMI to ..." is a payment, as in 0.4.0.
- An amount that is a rate, a threshold or a tariff is not a payment, in rupees or another currency: "$10 off on every
  $100 spent", "USD 50 or more ... will attract 3.5% markup", "USD 99 charged only if spends are under USD 1000".
- `occurredAtMillis` needs a printed date with a year; a time alone or a day and month alone leaves it null.

## Test samples

`src/test/resources/samples/*.json`. Each file is a JSON array of cases:

```json
{
  "id": "hdfc-upi-debit-01",
  "sender": "VM-HDFCBK",
  "body": "Rs.450.00 debited from A/c XX4521 ...",
  "receivedAt": "2026-11-16T10:15:00+05:30",
  "expect": { "type": "payment", "direction": "DEBIT", "amountMinor": 45000, "counterparty": "Swiggy" }
}
```

`expect.type` is `payment`, `cardBill`, `skipped` or `unreadable`. Only the keys present in `expect` are checked:

- payment: `direction`, `amountMinor`, `currency`, `counterparty`, `vpa`, `bank`, `instrumentType`,
  `instrumentLast4`, `channel`, `referenceId`, `balanceMinor`, `occurredAt` (ISO date-time with offset), `confidence`,
  `paysCardLast4`
- cardBill: `bank`, `cardLast4`, `totalDueMinor`, `minimumDueMinor`, `dueDate` (`yyyy-MM-dd`)
- skipped: `reason`

A key set to `null` means the parser must return null for it. `counterparty` and `bank` are compared ignoring
case, spaces and punctuation. Every case `id` is unique across all files.

The samples are written from knowledge of common formats, not copied from real inboxes. Real messages found
during testing on a phone should be added here (with names and numbers changed) whenever the parser gets one wrong.

### SMS that 0.4.0 read

`src/test/resources/sms-0.4.0.json` holds 561 made-up SMS in the styles of the banks, cards, wallets and billers, each with
what 0.4.0's own classes gave for it (`in040`). `SmsAsIn040Test` reads them all again: every field must be the same, but
for the messages the test names, each with today's reading and the reason (an offer 0.4.0 took for a payment, a payer
income needs, another currency, SBI Card's autopay, the amount of an offer read as the payment's). Never change `in040`; to allow a new
difference, name it in the test.

## Product decisions (2026-11-17)

- **UPI Lite:** a top-up only moves the user's own money, so it is `Skipped(SELF_TRANSFER)`. Each spend paid from
  UPI Lite ("Paid Rs 20 to X via UPI Lite", "Rs 60 spent from your UPI Lite") is a `DEBIT` payment, even when the
  message also suggests topping up. Loading the user's own wallet (Paytm, Amazon Pay) is treated the same way;
  cashback and refunds into a wallet stay `CREDIT`.
- **Card payment-due reminders** are read only for the amount and due date (`CardBill`) and never count as spending.
- **Biller receipts** (recharge successful, premium received, bill payment received) from senders that are not banks
  are `Skipped(BILLER_RECEIPT)`; the bank's SMS for the same payment is the one counted.
- **Points (2026-11-18, owner; closed rule 2026-11-20, lead):** a store's loyalty SMS ("Rs.200 loyalty points have
  been credited") became Money in. It is skipped now, by the closed rule above. Five rounds of rules that guessed from
  words near the amount (a store balance somewhere in the sentence, a word ending in coin or point, points "worth", a
  store wallet) kept losing real money, so they were removed: store credits, store wallets and points "worth" rupees
  from a store show as money in, which is never counted as spending. `SmsParser.isFromBank` and
  `SmsParser.readIgnoringSkips` (the amount, direction and payee a message gives with every skip rule left out) serve
  the app's one-time clean-up of money in rows stored by older versions.
- **Duplicates:** `Duplicates.keepBankCopies` drops a second report of the same payment: same direction, exactly the
  same amount and currency, within 15 minutes or with the same reference number. The bank's SMS always wins. Two bank
  SMS with the same amount but different references are two real payments and both are kept.
- **Duplicates with notifications (1.0.0):** each report has a `Reporter` (`BankSms`, `OtherSms`, `App(packageName)`)
  and `Duplicates.compare(earlier, later)` gives `Keep.BOTH`, `FIRST` or `SECOND`; `keepBankCopies` uses it, so SMS
  against SMS gives exactly the answers above. Two notifications of the same app are one payment only with the same
  reference (two ₹20 teas stay two); a notification and an SMS that is not a bank's, or two different apps, keep the
  first; a bank SMS wins in either order. The app asks more of a pair with a notification in it (`docs/architecture.md`):
  `Duplicates.areTwoUpiPayments` tells two payments from one by their UPI references, and by nothing else that is printed
  as an id.

## Money in: what it says it is (1.0.0)

`ParsedPayment.moneyIn` (`MoneyInKind`) is a hint the app reads when it stores a money in, to tell income from money
that is never income by itself (`docs/product.md` "Income"). The app never stores it; it reads a kept SMS
again in memory (`readIgnoringSkips` gives the same kind) when a page needs it. Words are matched whole, in any case:

| Kind | Words |
|---|---|
| `REVERSAL` | reversal, reversed |
| `REFUND` | refund, refunds, refunded |
| `CASHBACK` | cashback, cash back |
| `LOAN` | disbursed, disbursal, disbursement, salary advance (also "SALARY ADV", "Salary Adv.", "Advance Salary", "SAL ADV"), loan |
| `INTEREST` | Int.Pd, interest |
| `SALARY` | salary, SLRY, payroll, only where they say what the money is, and when no word of a kind above is in the message |

- The first row that matches wins. A salary word next to any other kind's word is never `SALARY` ("salary advance ...
  disbursed" is `LOAN`, a refund of tax cut from a salary is `REFUND`), so `SALARY`, the one kind the app counts as
  income by itself, is said only when nothing else is.
- `SALARY` is counted as income without asking, so the word alone is not enough. It counts only where it says what the money is:
  the salary came ("Your salary has been credited", "Salary for Nov of Rs 48,000 credited", also in the sentence before the
  amount), the money is for one ("towards your salary", "a credit by Salary of Rs 45,000"), the narration has a field of its own for it
  ("Info: SALARY OCT 2026-SBI", "NEFT-UTIBN26334-SLRY NOV26", "INFO: BATCHID:0001 SALARY NOV"), or the payer is named so ("by NEFT
  from ACME PAYROLL"). An account's name ("Salary A/c", "Salary Family A/c", "Salary Package Account", "A/c XX4521 (Salary)"), an offer after the
  payment ("Salary offers: flat 10% off", "Move your salary to ...") and a friend's note ("MAID SALARY", "Remarks: salary of cook") say
  nothing. A salary in any other words is plain money in, and Home asks about it.
- Money in by UPI, IMPS or cheque, or into a card or wallet, is never `SALARY`: friends pay so, and the bank prints the note they type as it prints an
  employer's. Nor does the word count in a note ("Remarks: ...", "/P2A/..."), but by NEFT and RTGS, where the employer types it.
- It must be the person's own: a salary "credited to the beneficiary account", "to payee account" or to an account named after
  someone ("to RAMESH K A/c XX8812") is one they paid, and an advert ("Get your salary credited to ... and win Rs 5,000 credited", or
  a salary word with an offer or "T&C" and no account digits) is none. Both still read as money in with no kind. The amount must be the
  salary's too: "Your salary is credited! Make it grow: open an FD of Rs 10,000" and "Salary credited to your account?
  Pay Rs 999 for ..." are none, by the words before the amount or the question mark.
- A debit never gets a kind, whatever it says ("Info: SALARY NOV" paid to staff).
- A notification's kind comes from its alert (the title and the paragraphs up to the amount), so an email footer's
  loan offer or interest rates do not change it.
- The channel of bank transfers in reads as before: NEFT, IMPS or RTGS when the message says so.

## Payment notifications (1.0.0)

`NotificationParser.parse(AppNotification(kind, bankHint, title, text, postedAtMillis))`, for the apps on the app's
list (`PaymentApps`; `docs/product.md` "Small payments after the bank SMS cut"): `AppKind.EMAIL` (Gmail, Outlook),
`PAYMENT_APP` (Google Pay, PhonePe, Paytm, BHIM, Amazon Pay, CRED) and `BANK_APP` (a bank's own app, with its bank as
`bankHint`). It reads with the SMS readers, with these differences (the KDoc of `NotificationParser` is the full
list).

**Plain alerts.** An alert may do something by itself in the app (settle a balance, settle a started Pay by UPI, be split
by "Do this every time", count as income) only when it is plain: the whole notification, title and text, is one of the
known forms of its own app, word for word (`PlainForms`; the app says which app it is with `AppNotification.knownAs`). The
names, the amount, the digits and the UPI ID are the only free parts. One line more, a note included, and the alert is not
plain: no source shows such a line, and it may say that the payment failed. That holds for a line shown only beside the text too
(`AppNotification.alsoShown`: the text its opened form replaces, the small lines). Nor is it plain when the name holds a word of a
sentence or of money ("Remind Rahul paid you ₹200.00", "Rahul Hasn't paid you ₹200.00", "UPI Lite"), or, for money in, starts with a
digit, holds "&" or a comma, or is somebody's something ("Rahul's friend"). No list of such words is ever whole ("Rahul Supposedly paid
you ₹200.00" is plain), so the app does by itself only what the person said of that very name: a balance is settled when every word of the
name is the friend's own, a rule acts when it was made for that payer or payee. Otherwise
`ParsedPayment.plain` is true. It is also true for every SMS, which acts as in 0.4.0, and never for an email. The forms:

| App | Title | Text |
|---|---|---|
| Google Pay | `Rahul Menon paid you ₹200.00` | `Tap to view.`, `Payment from PhonePe` or `Sent using Paytm UPI` |
| Google Pay | `Payment successful` | `Payment for Autopay of ₹149.00 to NETFLIX was successful. Tap to view.` |
| PhonePe | `Money received` | `RAHUL MENON has sent ₹300 to your bank account HDFC Bank-4521` |
| BHIM | `Bharat Interface for Money` | `Received INR 300 in your HDFC Bank account(XX4521) from RAHUL MENON (rahul@okaxis). For further details, please check the transaction history on your BHIM app.` |

The forms are the ones other open-source projects report as read off a real phone. None was checked on a phone for this app
yet; if an app changes its words, its alert is listed and asks. No form is known of a payment sent to a person, nor of a
bank's own app. To add one, get the exact title and text from a phone; never write a form from memory, and never loosen one
so that a text nobody has reported fits it ("Sent using PhonePe UPI" is not plain).

Every other alert that reads as a payment is still listed (`plain` false): it waits or is asked about, as an email does.
So the rules below only decide whether an alert is listed:

- No sender gate. An email is read only when a bank sent it: its title (the sender's name, or the domain of an address
  shown instead) names one (`Banks.fromEmailSender`). What the text names says nothing, since receipts name banks too;
  any other email is `Skipped(NOT_FINANCIAL)`. A payment app is not a bank here either, so a shop's receipt ("paid
  using Paytm UPI") or a friend's email naming PhonePe is skipped. No biller rule: "Payment successful" is the payment.
- A sentence that asks ("Has Rahul paid you ₹1,200 yet?", "Salary credited?", "₹12,000 spent at CROMA?") says nothing
  moved, and is left out before the alert is read; "Not you?" and "Thank them?" after a payment are not such a question.
- "Failed", "pending" and "requested" count anywhere in the alert, also in a line of their own under a payment that reads as
  done ("₹1,200 paid to Rahul", then "Status: Pending"). They do not count in a sentence that clearly speaks of something
  else: cashback or a reward, an earlier attempt, another payment with an amount and a name of its own, a friend's request,
  what happens if a payment fails, failed payments in general ("Failed payments are refunded in 3 days"), or a friend's note ("for the
  pending electricity bill", "Note: rent balance, rest pending"; "Note: the payment is pending" is the app's).
  "Payment is processing", "On hold", "In progress", "your bank is yet to confirm", "Awaiting confirmation" and "Refund initiated" count
  as pending, "Transaction reversed", "Money was returned", "did not accept this payment" and "could not reach" under a payment as failed.
  A line that opens with its end does too: "Reversed", "Cancelled by you", and "Refunded" or "Returned" under a payment made (under
  money in it may be the refund itself). So does such a word in a line shown only beside the text (`alsoShown`), which is
  read for nothing else.
- "Rs." and "Re." before a number end no sentence.
- Money that reached someone else is money out, to them: "₹1,200 received by Rahul", "Rahul Menon has received ₹500 from
  you", "Refunded ₹450 to Rahul Menon". "₹20,000 credited to Suresh Kumar's bank account" tells of a payment that had its own alert: `NOT_FINANCIAL`.
- "Transferred to X" is money out; "transferred to your account" and "transferred from X" are money in, from X; between the person's own accounts it is a
  `SELF_TRANSFER`, and so is an autopay to UPI Lite. "Paying ₹1,200 to ..." is under way, not paid.
- A note a friend writes ("₹450 received from Rahul Menon", then "Note: food order") does not make it a biller's receipt.
- Reminders and recaps are none: "Time to pay rent" above "You paid ₹12,000 to ... last month", "₹1,240 due 28 Dec",
  "Your 2026 rewind", "₹14,200 spent on card 9012 since 1 Nov", "total amount debited" over a month, and "₹500 paid by Rahul Menon" (a group's
  news) or "Your mother paid ₹900 to Big Bazaar" (UPI Circle; the bank's SMS tells what left the person's account).
- A bank's email that says "Thank you for using your card" or "was used to make a payment" and prints the amount in a table under it is
  that payment. "You just got paid" above "₹1,200 from Rahul landed in your ... account" is money in.
- The payee is read from the amount's own sentence first, then from the alert, then from the rest, without the words of an
  email around it ("This is to inform you that", "To check your limit", "Tap to convert to EMI").
- The title and the paragraphs (blank-line separated) up to the first that prints an amount decide the skips, the
  direction and the amount, so an email footer with offers, T&C or "failed transactions" does not.
- "Rahul Menon paid you", "sent you ₹50" or "sent you money" (not "sent you a reminder" nor "a message"), "received"
  (tied to the person or the amount) and "credited to your" are money in; "paid", "sent", "debited", "spent",
  "payment (or recharge, or autopay of ...) ... successful", "payment of ... has been made to" and "transaction of ... has been
  processed" are money out, besides every SMS word. The name before "paid you" is read on the
  same line only: under a chat's sender, "Paid you ₹1,200" names nobody.
- A payment that did not happen is `Skipped(FAILED)` in an app's words too: "wasn't successful", "couldn't be completed",
  "not completed", "didn't go through", "haven't paid", "no money was debited". "If you haven't made this payment" and
  "Didn't make this payment?" say nothing of it, nor do "not done by you" and a tip ("Never pay anyone to receive money").
  "Complete your payment", "complete it before" and "get it done" are not a finished payment.
- A payment still under way is no payment yet: "is processing", "is being processed", "almost done", "scheduled successfully", "We'll tell you
  when it's done" and "stopped before it completed" are taken out before the alert is read, or never make it one, so
  "Paid ₹500 to Swiggy. Your cashback is being processed." is still read.
- Only the person's own payment: "Rahul Menon paid ₹900 for Dinner", "Rahul marked ₹450 as paid" (a payment app's group news), what is
  left of a daily limit and "You spent ₹24,310
  across 42 payments", "₹24,310 spent this month" or "You paid ₹24,310 in November" are `Skipped(NOT_FINANCIAL)`; "Get
  ₹5,00,000 credited", "Pay ₹500 and get ₹50" and "₹5,00,000 credited to your account in 10 minutes" are
  `Skipped(PROMOTION)` when they print no other amount. A summary or a total beside a payment that says where the money
  went ("Paid ₹180 to Zepto", then "Check your December summary") says nothing of it. A line that starts with what was
  paid or a known biller ("Toll paid ₹85", "Netflix paid ₹199"), or says it left the person's own account, is theirs.
- Skipped as SMS are (OTP, offers, failed, requests and "pending", upcoming, self transfers, balances, points), plus
  cashback or a reward won ("You won ₹25 cashback") and points given for spending ("500 points on ₹25,000 spent") as `REWARD_POINTS`. A card statement or due reminder is
  `Skipped(BALANCE_INFO)`: card bills are not read from notifications.
- No amount: `Unreadable`, and so is "Sensitive notification content hidden". An amount in another currency is read.
- Bank: the one the text names, else the bank app's `bankHint`; a payment app named in the text (Amazon Pay, Paytm,
  PhonePe, CRED) is never the bank. A payment towards a credit card's bill whose only card is the one paid ("Payment
  of ₹12,345 towards your HDFC Bank Credit Card XX4521") sets `paysCardLast4`, not the card paid with. `paysCardBill` is
  true for it, and also when no digits are printed ("₹12,345 paid towards your HDFC credit card bill").
- Channel UPI for a payment app's notification that prints no other way. Confidence HIGH with a payee (name, UPI
  address or the card paid) or a bank with last digits. `occurredAtMillis` is always set: the printed date and time,
  else the post time (a printed date alone on the day it was posted gives the post time).
- Only the first 300 characters of the title and 3,000 of the text are read, cut at a space, so a long email stays
  quick to read. `AppNotification.toString()` leaves the title and text out.

Samples, all with made-up names and numbers, never a real notification: `src/test/resources/alerts-known.json` (the wordings
other open-source projects report from phones and from the banks' emails), `alerts-other.json` and `notifications.json` (wordings made up in the apps'
styles, payments and what is none). They have the `expect` keys of the SMS samples and `moneyIn` and `plain`; each case has
`kind`, `bankHint`, `app` (which known app posted it), `title`, `text` and `postedAt`. A case that does not say `plain`
expects an alert that is not.
