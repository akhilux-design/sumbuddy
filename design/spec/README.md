# Design spec

Everything needed to build the SumBuddy Android app without opening Figma. Exported read-only from the Figma file
(pages Flow, Design System, Screens) with `design/tools/dump.js`. Sizes are Figma px on a 360 x 800 frame (1 px = 1 dp).

## Layout

| Path | Contents |
|---|---|
| `tokens.json` | Figma variables and effect styles: `primitives`, `color`, `size`, `effects` (below). |
| `typography.json` | The 14 local text styles, in Figma order. |
| `components/` | One `<Name>.json` (structure), `<Name>.png` (Dark) and `<Name>.md` (what to copy) per component on the Design System page: 52. |
| `screens/<group>/` | One folder per group (`01-onboarding` to `06-family`). Per screen: `NN-name.json`, `NN-name.dark.png`, `NN-name.light.png`. |
| `screens/07-website/` | The public website (Figma page "Website"): Home and Privacy at 1440 and 360 wide, and the skip link's focus state. Both PNGs per frame (desktop at half size); the JSON is a compact outline (ids, sections, sizes), because the built site (`index.html`, `assets/site/site.css`) is the detailed reference. |
| `flow.md` | How the screens connect (from the Flow page, frame `3:2`). |
| `motion.md` | Motion and haptics: spring, duration-target, distance and haptic tokens, rules and the 18 patterns (from `Section/Motion` on the Design System page). |
| `../icons/` | Icon assets exported from the Design System page (the `Icon/*` components). |

A screen `.json` holds `name`, `group`, `index`, `darkId` and `lightId` (Figma node ids of the two themes) and `tree`,
the dump of the screen frame. Both themes share one tree: colours are token names, resolved per theme in `tokens.json`.

There are 774 screens per theme (489 before 1.0.0 was merged, 392 before 0.4.0, 244 before 0.3.3). File numbers never
change and are never used again: a screen added later gets the next number in its folder, so the numbers do not follow
the order on the Figma board.

Spacing linked, 2026-11-29: 284 gaps (107 screens, 30 components) now name their `space/*` token in `gapVar`; nothing moved.

## 1.0.0 merged, 2026-12-25

1.0.0 was drawn on the Figma page `v1.0.0` (`1172:24`) and merged into the main design on 25 Dec: the Screens boards
(Dark `23:3`, Light `80:1257`), the Design System page and the Flow frame `3:2`. It brings payment notifications beside
bank SMS, Fill in from a photo, money you borrowed, income, other currencies, Quick add, an Add tab in the bottom bar,
and help when Android blocks SMS access. The page `v1.0.0` stays in the file as the record, with its options not chosen
(`Group/Z`), its Notes above the frames and the frame "SumBuddy: app flow v1.0.0" (`1245:51875`). Build from this folder.

Numbers below are short for a file: `02/303` is `screens/02-everyday/303-...`.

| Folder | Before | New (numbers) | Retired | Now | Replaced | Changed in place |
|---|---|---|---|---|---|---|
| `01-onboarding` | 19 | 8 (19 to 26) | 0 | 27 | 2 | 0 |
| `02-everyday` | 278 | 187 (278 to 464) | 3 | 462 | 10 | 76 |
| `03-getting-paid-back` | 96 | 51 (96 to 146) | 0 | 147 | 1 | 26 |
| `04-you` | 62 | 41 (62 to 102) | 0 | 103 | 3 | 29 |
| `05-plus` | 2 | 0 | 0 | 2 | 0 | 0 |
| `06-family` | 32 | 1 (32) | 0 | 33 | 1 | 7 |
| All | 489 | 288 | 3 | 774 | 17 | 138 |

- **New sections (11), 60 per board.** In 01 "If Android blocks SMS · 7"; in 02 "Home: another currency · 9",
  "Borrowed from a friend · 9", "Fill in from a photo · 24", "Add income · 9", "Count as income · 8" and "Income's page ·
  13"; in 03 "Lent or paid back · 10"; in 04 "Currency · 13", "Quick add · 7" and "Payment notifications · 15". The
  sections "Lent", "Lent: person", "Lent: loan" and "Lent: add and edit a loan" are now "Lent and borrowed" and so on.
  The other new screens are in the sections of the screens they vary. File numbers were given in board order.
- **Replaced (17).** The page's screen took the main screen's place; the file keeps its number and name, with a new
  tree, new ids and both PNGs: `01/00` Welcome, `01/10` Nothing found; `02/00`, `01`, `02`, `149` Home, `02/51` Home
  (family), `02/65` Expense detail (other currency), `02/77` Add expense (split off), `02/82` and `197` Month view
  (nothing added; earlier month), `02/162` What's new in 1.0.0; `03/33` Lent; `04/00`, `06`, `24` You; `06/02` Home
  (family month).
- **Changed in place (138: same Dark ids, new Light ids).**
  - The bar with five items (67): every Home, Groups, Activity, You and Family month screen that shows it, and the Add tab
    (`02/109`).
  - Home, the Me side: the Income line in the spent card (195 high, 145 before) and no month ring (27 with the Family
    side, which loses the ring only); GROUPS above the group tiles; LATEST without "+ Add"; "Lent and borrowed" in place
    of the Lent card (`02/244`, `245`, `248` to `250`).
  - Month view: the Income line in the Month card and an INCOME part before NOT COUNTED IN SPENDING (`02/18`, `198` to
    `204`, `275`, `276`).
  - Activity: the chip "Income" after "Splits" (`02/16`, `79` to `81`, `196`, `205` to `210`, `274`, `277`).
  - Add expense: the photo row (`02/15`, `76`, `78`, `188`, a group's form, which stays a page with Back) and the Add tab
    (`02/109`).
  - Lent and borrowed: the title and the Lent | Borrowed toggle (`03/34` to `41`), the toggle on Add and Edit loan
    (`03/65` to `70`, `74` to `76`), "Rahul lent me this" on Money received (`03/77`, `78`, `80` to `86`).
  - You: CURRENCY above TRACKING, "Payment notifications", "Lent and borrowed" and "Quick add" (`04/09`, `17` to `23`,
    `25` to `31`).
  - Money in that can be counted as income (`02/64`, `269`); the plus icon for Other in place of the box (`02/08`, `34`,
    `62`, `263` to `268`); "$12.50" and no Split on a dollar notification (`02/53`); "Listed under Lent and borrowed"
    (`02/252`).
  - Version numbers only (17): 0.4.0 became 1.0.0 and 0.4.1 became 1.0.1 (`02/168` to `170`; `04/47` to `49`, `51` to
    `61`). The You screens and `02/161` changed the same way.
- **Retired (3).** `02/150`, `151` and `152`, the month ring held, with more than five categories and with one. 1.0.0
  has no month ring: a tap on the whole card opens Your month. The numbers are not used again. The parts below that name
  the ring are history.
- **Same picture, new tree (130).** Four components got properties, all off: `Show helper` on Input (91 screens),
  `Show income`, `Income` and `Income line` on Balance Card (29) and Month Card (2), `Show hint` and `Hint` on Swipe Card
  (12). Four screens have two of them. Only the JSON changed.
- **components/ (52).** New, each `.json`, `.png` and `.md`: `Bottom-Nav-Add`, `Top-Bar-title-only`,
  `Top-Bar-with-Tag`, `Segmented-Toggle-full-width`, `Photo-Row`, `Currency-Tile`, `Currency-Chip`, `Currency-Sign`,
  `Notice-Card`, `Notice-Banner`, `Warning-Line`, `App-Info-Picture`, and four that stand in for things the app does not
  draw itself: `Sample-Photo`, `Android-Dialog-Text`, `Android-QS-Tile`, `Shortcut-Icon-Add-expense`. Written again:
  `Bottom-Nav` (five items, `Names`), `Bottom-Nav-Pill` (`Tab=Add`, `Name`), `Balance-Card`, `Month-Card`, `Swipe-Card`
  and `Input` (the properties above). Six more only moved in their Figma block. The bar of up to 0.4.0 is kept on the
  Figma page `v0.4.0`.
- **Icons.** `Icon/camera` and `Icon/coins` are in the Icons block: 60 icons. The signs of the dirham, the riyal and the
  Omani rial are the component `Currency Sign` (`../icons/README.md`).
- **Light frames.** Each dumps the same as its Dark frame apart from the root's x and y, with the meant difference: the
  Theme Button shows `Showing=Light` (and its moon) on the 34 You screens that show it. `04/20` is in Light and `04/31`
  in Dark on both boards, so they dump the same.
- **flow.md** follows `3:2`: 30 lanes. New are 01B, 02E to 02L, 05E and 09D; cards with the `1.0` badge were added or
  changed in 1.0. **motion.md**: the Tab change pattern has five tabs and the plus.
- **Unchanged:** `tokens.json` (110 variables) and `typography.json` (14 text styles) equal a fresh read of the file. 1.0.0
  added no variable, text style or motion token.
- **Checked (25 Dec):** a fresh dump of all 774 Dark frames equals the files, and every Light frame equals its Dark
  frame apart from the differences above (FNV-1a over the tree with sorted keys, without the lists of hidden layers); all
  1,548 PNGs are 360 x 800. In the 130, nothing but the new properties differs from the old tree. All 52 components equal
  a fresh dump. `flow.md` matches `3:2` card by card (30 lanes, 447 rows, 1,013 cards).
- **Times.** `02/410`, `411`, `412`, `434` and `435` show a time as "11:20 am", older screens as "9:12". Both are right: the
  app writes a time in the phone's own form, 12 or 24 hours.
- **After the merge (25 Dec).** Needs review says "Skip" where it said "Not a spend": the button on `02/19`, `107`, `446`
  to `448` and `464`, the line above it there and on `02/83` ("or skip it"), and the line in the card of `02/447`. Groups in
  US dollars (`02/460`) has the 52 high header of `02/39` and `113`, so the card starts at the same height. The page `v1.0.0`
  keeps the old words and height. `02/19`, `83` and `107` come on top of the 138 changed in place.
- **After the merge (27 Dec).** Allow notifications (`01/07`) said that bill reminders come "Only if you switch them on.",
  but they are on from the start. The line is now "Before a card bill is due. You can switch them off." (Dark `95:3297`, Light
  `98:4729`). It takes two lines, so the row is 64 high and "Nothing else" stands 20 lower. JSON and both PNGs exported.

### What no picture shows

**The bar and the Add tab**

- The plus is a tab. A tap opens the form with the amount focused and the number keyboard up (`02/349`); the Quick
  Settings tile and the app icon's shortcut open it the same way. Back closes the keyboard first, then goes to the tab
  the person came from.
- What was typed is kept as a draft while the app is open: an amount, a word in the first field or a photo. A form with
  none of these is new each time. A draft ends when it is added, on a later day, when its currency is removed, or when
  the app is closed. When a draft comes back nothing takes the focus and the keyboard stays down (`02/351`).
- After "Add to November" or "Add income", Done goes to the tab the person came from and the next form is empty. Undo on
  that page works only once the page has shown for 0.8 seconds, so a tap meant for the bar does not take the row back.
- Tapped on Home's Family side, the plus opens the form with "Count it in: Family" chosen (`02/350`).
- A group's form stays a page: Back, no bar, no Expense | Income switch, and rupees only (`02/15`, `02/371`).
- The bar has one look at a time: names on every tab, or icons alone on every tab (`components/Bottom-Nav.md`).

**Home**

- In the slot under the spent card a waiting payment comes first; then a bar such as "Counted as income"; then the
  question "Is this income?". The question shows on the Me side in rupees only.
- The spent card's amount shrinks to fit one line, from 52 down to 24. The Income line stacks only when "Income" and the
  amount do not fit on one line with 12 between them. ₹0 never has a plus.
- The tag of a waiting payment and its source stand on one line while both fit with 8 between them. If not, the source goes
  under the tag, at every text size (`02/461`).
- Family never shows income, lent or borrowed money.

**Income**

- Money counts as income by itself in two cases: the bank's message says it is a salary, or the person chose "Every time"
  for that payer. Money read from an email never does (`02/395`).
- Home asks only about a bank transfer of ₹1,000 or more from a name that looks like a company, with no earlier choice
  for that payer. One question at a time, newest first, for at most 30 days. "Not income" stops the question for that payer.
- The bars "Counted as income" and "Kept as money in" stay until the person leaves Home or 6 seconds pass; with a screen
  reader there is no time limit. If a payment arrives meanwhile, its card comes in under the bar.
- On the Count as income sheet "Every time" starts on for Salary and Pocket money and off for the rest, and follows the
  chip until the person touches it. The warnings (a refund, your own account, the same amount added by hand) inform and
  never block.
- On Add income the category is guessed from who it came from until a chip is tapped. The date cannot be in the future;
  opened from an earlier month it starts on that month's last day (`02/385`).
- "Delete income" moves the row to Ignored in Activity, where it can be counted again. A read income's amount cannot be
  edited; a typed one's can.
- An income with no name reads "No name" on its page and is titled with its category in lists.
- The Income filter lists every month, counted rows only. Its tile is this month's. Income never changes SPENT.

**Fill in from a photo**

- The photo is read on the phone. The reader is set up once, on first use, and needs the internet for that; the form can
  be used meanwhile (`02/358`, `359`). Reading goes on when the person leaves the tab.
- Filled fields say "From photo" until they are changed. What the person typed is never replaced. "Clear what the photo
  filled" also removes the photo.
- "Keep this photo" starts on. A split never keeps the photo; turning the split off brings the switch back as it was.
- A photo that cannot be saved does not stop the expense: a line on Expense added says so (`02/336`).
- A kept photo zooms up to 4 times; a double tap goes to 2 times and back. Deleting the expense deletes it.
- A phone without Google Play services says so in the row, which is then not a button (`02/375`).

**Other currencies**

- Each currency is kept apart; nothing is converted. One is open at a time, chosen in You. Groups, splits, card bills,
  Family, the note about small payments and the auto-tracking tip are in rupees only and are hidden in another currency.
- A tap on a currency switches and closes the sheet. An empty currency is removed at once, with Undo; one that holds
  payments, income or loans asks first and says what goes, and there is no Undo (`04/72` to `74`).
- A payment in a currency that is not added stays in the rupee list as "Not counted" (`02/453`). Adding the currency moves
  such payments there with their own dates.
- Opening a payment, a bill or a group in rupees switches the app to rupees, and a bar on Home says so (`02/310`).
- A currency with fewer decimals than were typed drops them and says why; 12.50 never becomes 1,250 (`02/353`).
- Search finds a currency by any word of its name, its code, or a country or city.

**Lent and borrowed**

- Lent and borrowed money are never netted. The line "Overall" on a person's page only informs (`03/110`).
- A payment to someone you borrowed from is offered as "Lent or paid back": a name that matches picks the friend; an
  amount alone picks one only if a single friend is owed exactly that (`03/134` to `139`). Nothing is written before
  "Mark as repaid".
- Paid back money goes to the chosen loan first, then to that friend's other open loans, the oldest first. For the rest
  the person chooses: lent, or not counted.
- "Not a repayment" and "Remove" take back the whole mark of that payment, on every loan. Removing "Not borrowed" money in
  removes its loan and the repayments typed by hand.
- A refund, a card bill payment and a split cannot be marked. Money read from an email always asks and never clears a
  balance by itself (`03/98`).
- Day lists in Your month show the rows of "Activity (income row)" (`02/439`), as on `02/442`. A payment moved to another
  currency (`02/454`) says "Not spending", as the paid back row there.

**Payment notifications and Quick add**

- The row on You opens the intro (`04/88`) while Android's access is not given, else the settings. Coming back from
  Android with access turns the feature on. Turning it off stops reading at once and keeps Android's access.
- The text of a notification is never stored; the payment names the app it came from. A tip about email shows one at a
  time, Gmail before Outlook.
- The Quick Settings tile can be offered by Android 13 and later; older phones get the steps by hand (`04/82`). If the
  tile is removed later, the row on You offers it again.
- The yellow note on Home shows to everyone after onboarding until "Got it", on both sides. Its words change on 1 Jan 2027
  by the phone's date in India. In manual mode the auto-tracking tip waits until then.

**If Android blocks access**

- "One more step" shows only after Android has refused, because Android lists "Allow restricted settings" only then. On
  coming back from App info the page moves on by itself (`01/21`, `04/102`). "Not now" leaves tracking off.
- The screens of Android itself (`01/19`, `25`, `26`; `02/357`; `04/84` to `86`, `91`, `92`, `100`) are drawn for the flow
  from Android 16. Phones may show them in another way.

**Larger text and screen readers**

- At any text size words wrap between words only. Where a word in a row of money would break, the amount stays beside the
  name and the small lines go under both (`02/462`, `463`). Two buttons that do not fit side by side stack.
- In a dialog taller than the screen the words scroll and the choices stay in view, with a hairline above them.
- Errors, warnings and the bars on Home are announced once, politely. A currency is read in words: "412 US dollars 50
  cents". The bar's plus is "Add, tab"; the card's button is "Add, button".

### Sample data of 1.0.0

Today is Monday 16 Nov 2026; the person is Arjun; the month's spending stays ₹18,240. Every name, message and amount is
made up. Income in November: ₹85,000 from Bluepeak Software Pvt Ltd on the 1st, and ₹2,000 from Mom, typed on the 16th,
on the screens after it. Home asks about ₹12,000 from Lumen Design Studio LLP. Borrowed: ₹3,000 from Sneha Rao on 2 Nov.
Payment notifications: ₹180 at Swiggy from Gmail at 9:12; ₹200 from Rahul Menon by Google Pay. The photo is a pharmacy
bill of ₹612.40. US dollars: $412.50 spent, $1,200 in from Harbor Labs, $50 lent to Sam Carter, $40 borrowed from Neha
Kapoor. Money moved: ₹40,000 to BookMyForex on 10 Nov.

### Design numbers of 1.0.0

The app's code, tests and debug previews name 1.0.0's states by the numbers of the page `v1.0.0`: A payment
notifications, B Quick add, C blocked access, D the note about small payments, E money you borrowed, F photos, G
currencies, H the parts together, I income, J the Add tab. A letter after a number (E 107b) is a state the build added.
Each of the 331 maps to one file here. The parts on 0.4.0 and 0.3.3 below use letters of their own.

26 of them were not brought in. Their line names the screen that stands for them, with *: it shows the same state,
sometimes with other sample data. B 40 is not a screen but the tile's and the shortcut's icon.

| v1.0.0 | File in `screens/` |
|---|---|
| A 00 | `04-you/00-you` |
| A 01 | `04-you/62-you-payment-notifications-on` |
| A 02 | `04-you/88-payment-notifications-intro` |
| A 03 | `04-you/91-notification-access-android` |
| A 04 | `04-you/92-notification-access-android-allow` |
| A 05 | `04-you/93-payment-notifications-on` |
| A 05b | `04-you/95-payment-notifications-every-app-off` |
| A 06 | `04-you/94-payment-notifications-on-end-of-the-page` |
| A 07 | `04-you/96-payment-notifications-switched-off` |
| A 08 | `04-you/97-payment-notifications-no-listed-apps` |
| A 09 | `04-you/99-payment-notifications-access-taken-away` |
| A 10 | `04-you/98-payment-notifications-outlook-tip` |
| A 11 | `02-everyday/278-home-payment-from-a-notification` |
| A 11b | `02-everyday/461-home-payment-with-a-long-source` |
| A 12 | `02-everyday/323-review-payments-from-a-notification` |
| A 12b | `02-everyday/324-review-payments-from-a-notification-no-account` |
| A 13 | `02-everyday/321-notification-payment-from-a-notification` |
| A 14 | `02-everyday/409-expense-detail-from-a-notification` |
| A 15 | `02-everyday/426-expense-detail-money-in-from-a-notification` |
| A 15b | `03-getting-paid-back/97-payment-match-from-a-notification` |
| A 15c | `03-getting-paid-back/98-payment-match-from-an-email-name-clear` |
| A 15d | `03-getting-paid-back/96-balance-cleared-from-a-notification` |
| A 16 | `02-everyday/331-add-to-expenses-from-a-notification` |
| A 16b | `02-everyday/338-lent-to-a-friend-from-a-notification` |
| A 17 | `02-everyday/287-home-manual-mode-payment-waiting` |
| A 18 | `04-you/87-what-we-ve-read-payment-notifications-on` |
| A 19 | `04-you/63-you-payment-notifications-need-access` |
| A 20 | `04-you/89-payment-notifications-intro-end-of-the-page` |
| A 21 | `04-you/90-payment-notifications-intro-from-1-jan` |
| B 30 | `04-you/85-launcher-shortcut-android` |
| B 31 | `04-you/86-quick-settings-tile-android` |
| B 32 | `04-you/84-add-the-tile-android` |
| B 33 | * `02-everyday/349-add-expense-keyboard-up` |
| B 34 | `04-you/24-you-more` |
| B 35 | `04-you/80-you-quick-add-sheet` |
| B 36 | `04-you/81-you-quick-add-sheet-tile-added` |
| B 37 | `04-you/82-you-quick-add-sheet-android-12-or-older` |
| B 38 | `04-you/83-you-quick-add-sheet-not-added` |
| B 39 | `04-you/66-you-more-tile-added` |
| B 40 | * `components/Shortcut-Icon-Add-expense`, `Android-QS-Tile` |
| C 50 | `01-onboarding/20-one-more-step-for-sms` |
| C 51 | `01-onboarding/21-one-more-step-for-sms-back-from-app-info` |
| C 52 | `01-onboarding/22-one-more-step-for-sms-still-off` |
| C 52b | `01-onboarding/24-one-more-step-for-sms-turned-on-later-still-off` |
| C 53 | `01-onboarding/23-one-more-step-for-sms-turned-on-later` |
| C 54 | `01-onboarding/19-sms-permission-prompt-denied-by-android` |
| C 55 | `04-you/101-one-more-step-for-notification-access` |
| C 56 | `04-you/102-one-more-step-for-notification-access-back-from-app-info` |
| C 57 | `04-you/100-notification-access-android-locked` |
| C 58 | `01-onboarding/26-app-info-android-more-menu` |
| C 59 | `01-onboarding/25-app-info-android` |
| D 70 | `02-everyday/312-home-note` |
| D 71 | * `02-everyday/309-home-what-s-new-and-note` |
| D 72 | `02-everyday/314-home-note-tile-added` |
| D 73 | `02-everyday/315-home-note-both-done` |
| D 74 | `02-everyday/318-home-manual-mode-note` |
| D 75 | `02-everyday/316-home-note-from-1-jan` |
| D 76 | `02-everyday/162-home-what-s-new-sheet` |
| D 77 | * `02-everyday/283-home-largest-text` |
| D 78 | `02-everyday/313-home-note-sheet` |
| D 79 | `02-everyday/319-home-manual-mode-note-sheet` |
| D 80 | `02-everyday/317-home-note-largest-text` |
| D 81 | `02-everyday/320-home-family-note` |
| E 100 | * `02-everyday/64-expense-detail-money-in` |
| E 101 | * `02-everyday/269-expense-detail-money-in-can-be-marked` |
| E 102 | `02-everyday/339-borrowed-from-a-friend-a-known-person-matches` |
| E 103 | `02-everyday/340-borrowed-from-a-friend-name-from-the-money-in` |
| E 104 | `02-everyday/341-borrowed-from-a-friend-only-a-upi-id` |
| E 105 | `02-everyday/342-borrowed-from-a-friend-two-people-match` |
| E 106 | `02-everyday/343-borrowed-from-a-friend-nobody-chosen` |
| E 106b | `02-everyday/344-borrowed-from-a-friend-nobody-known-yet` |
| E 107 | `02-everyday/345-nothing-to-mark-here-already-borrowed` |
| E 107b | `02-everyday/346-nothing-to-mark-here-a-payment` |
| E 108 | `02-everyday/347-borrowed-result` |
| E 109 | `02-everyday/430-expense-detail-money-in-borrowed` |
| E 109b | `02-everyday/431-expense-detail-borrowed-part-given-back-deleted` |
| E 110 | `02-everyday/432-expense-detail-not-borrowed-asked` |
| E 110b | `02-everyday/433-expense-detail-not-borrowed-asked-with-repayments` |
| E 111 | * `03-getting-paid-back/77-money-received-a-loan-part` |
| E 111b | `03-getting-paid-back/132-money-received-a-refund-no-third-answer` |
| E 111c | `03-getting-paid-back/133-money-received-a-loan-from-a-notification` |
| E 112 | `02-everyday/280-home-a-payment-to-someone-you-borrowed-from` |
| E 112b | `02-everyday/281-home-several-open-loans-with-the-same-friend` |
| E 113 | `02-everyday/325-review-payments-something-borrowed-open` |
| E 114 | `02-everyday/332-add-to-expenses-something-borrowed-open` |
| E 115 | `03-getting-paid-back/134-lent-or-paid-back-a-match` |
| E 115b | `03-getting-paid-back/135-lent-or-paid-back-same-amount-from-a-notification` |
| E 115c | `03-getting-paid-back/136-lent-or-paid-back-over-two-loans` |
| E 115d | `03-getting-paid-back/137-lent-or-paid-back-lent-to-sneha-chosen` |
| E 116 | `03-getting-paid-back/138-lent-or-paid-back-no-match` |
| E 116b | `03-getting-paid-back/139-lent-or-paid-back-several-lenders-match` |
| E 117 | `03-getting-paid-back/140-who-did-you-pay-back` |
| E 117b | `03-getting-paid-back/141-who-did-you-pay-back-the-chosen-loan-was-closed` |
| E 118 | `03-getting-paid-back/142-more-than-you-owed` |
| E 118b | `03-getting-paid-back/143-more-than-you-owed-nothing-chosen` |
| E 119 | `03-getting-paid-back/144-you-paid-back-result-in-full` |
| E 119b | `03-getting-paid-back/145-you-paid-back-result-two-loans-the-rest-lent` |
| E 120 | `03-getting-paid-back/146-you-paid-back-result-part` |
| E 121 | `02-everyday/420-expense-detail-paid-back` |
| E 121b | `02-everyday/421-expense-detail-paid-back-two-loans-the-rest-lent` |
| E 121c | `02-everyday/422-expense-detail-paid-back-the-rest-not-counted` |
| E 122 | `02-everyday/423-expense-detail-paid-back-not-a-repayment-asked` |
| E 122b | `02-everyday/424-expense-detail-paid-back-not-a-repayment-asked-the-rest-lent` |
| E 123 | `02-everyday/329-review-payments-all-sorted-one-paid-back` |
| E 123b | `02-everyday/330-review-payments-all-sorted-notifications` |
| E 124 | `02-everyday/337-add-to-expenses-already-sorted-paid-back` |
| E 125 | `02-everyday/348-split-it-paid-back` |
| E 126 | * `02-everyday/439-activity-income-row` |
| E 127 | `02-everyday/442-month-view-paid-back-not-counted` |
| E 127b | `02-everyday/463-month-view-not-counted-largest-text` |
| E 128 | `03-getting-paid-back/33-lent` |
| E 129 | `03-getting-paid-back/99-lent-and-borrowed-borrowed-side` |
| E 129b | `03-getting-paid-back/100-lent-and-borrowed-borrowed-side-loading` |
| E 130 | `03-getting-paid-back/101-borrowed-all` |
| E 131 | `03-getting-paid-back/102-borrowed-nothing-still-to-give-back` |
| E 131b | `03-getting-paid-back/103-borrowed-nothing-given-back-yet` |
| E 132 | `03-getting-paid-back/104-borrowed-nothing-borrowed-yet` |
| E 133 | `03-getting-paid-back/108-person-borrowed-only` |
| E 133b | `03-getting-paid-back/109-person-borrowed-only-part-given-back` |
| E 134 | `03-getting-paid-back/110-person-lent-and-borrowed` |
| E 134b | `03-getting-paid-back/111-person-lent-and-borrowed-more-to-give-back` |
| E 134c | `03-getting-paid-back/112-person-lent-and-borrowed-the-lent-side-all-back` |
| E 135 | `03-getting-paid-back/113-person-all-given-back` |
| E 136 | `03-getting-paid-back/115-loan-borrowed-not-repaid` |
| E 136b | `03-getting-paid-back/116-loan-borrowed-the-money-in-no-longer-on-this-phone` |
| E 137 | `03-getting-paid-back/117-loan-borrowed-part-repaid-by-a-payment` |
| E 138 | `03-getting-paid-back/118-loan-borrowed-by-hand-given-back` |
| E 139 | `03-getting-paid-back/119-loan-borrowed-mark-as-repaid-asked` |
| E 140 | `03-getting-paid-back/120-loan-borrowed-add-a-repayment` |
| E 140b | `03-getting-paid-back/121-loan-borrowed-add-a-repayment-more-than-is-still-to-give-back` |
| E 141 | `03-getting-paid-back/122-loan-borrowed-remove-a-repayment-from-a-payment-asked` |
| E 141b | `03-getting-paid-back/123-loan-borrowed-remove-a-repayment-two-loans-and-the-rest-lent` |
| E 142 | `03-getting-paid-back/124-add-a-loan-borrowed` |
| E 142b | `03-getting-paid-back/125-add-a-loan-borrowed-not-valid-no-money-in` |
| E 143 | `03-getting-paid-back/126-add-a-loan-money-in-from-your-bank` |
| E 144 | `03-getting-paid-back/127-edit-loan-by-hand-either-side` |
| E 144b | `03-getting-paid-back/128-edit-loan-by-hand-delete-asked` |
| E 145 | `03-getting-paid-back/129-edit-loan-borrowed-from-money-in` |
| E 145b | `03-getting-paid-back/130-edit-loan-the-rest-lent-while-paying-back` |
| E 145c | `03-getting-paid-back/131-edit-loan-the-rest-lent-delete-asked` |
| E 146 | `02-everyday/292-home-lent-and-borrowed-groups` |
| E 147 | `02-everyday/293-home-only-borrowed-not-signed-in` |
| E 148 | * `04-you/24-you-more` |
| E 149 | `03-getting-paid-back/114-loan-lent-the-extra-of-a-paying-back-payment` |
| F 150 | `02-everyday/00-home` |
| F 151 | `02-everyday/02-home-manual-mode` |
| F 152 | `02-everyday/149-home-scrolled` |
| F 153 | * `02-everyday/286-home-what-s-new-and-note-end-of-the-list` |
| F 154 | `02-everyday/01-home-start-fresh` |
| F 155 | `06-family/02-home-family-month` |
| F 155b | `06-family/32-home-family-month-note` |
| F 156 | `02-everyday/51-home-family` |
| F 157 | * `02-everyday/283-home-largest-text` |
| F 157b | `02-everyday/279-home-payment-waiting-largest-text` |
| F 158 | `02-everyday/349-add-expense-keyboard-up` |
| F 159 | `02-everyday/350-add-expense-from-the-family-side` |
| F 160 | `02-everyday/355-add-expense-photo-sheet` |
| F 161 | `02-everyday/356-add-expense-photo-sheet-no-camera` |
| F 162 | `02-everyday/357-photo-picker-android` |
| F 163 | `02-everyday/358-add-expense-getting-the-photo-reader-ready` |
| F 163b | `02-everyday/359-add-expense-getting-the-photo-reader-ready-no-percent` |
| F 164 | `02-everyday/360-add-expense-reading-the-photo` |
| F 165 | `02-everyday/361-add-expense-filled-from-a-bill` |
| F 165b | `02-everyday/363-add-expense-filled-from-a-bill-photo-not-kept` |
| F 166 | `02-everyday/362-add-expense-filled-from-a-bill-scrolled` |
| F 167 | `02-everyday/366-add-expense-filled-from-an-item` |
| F 168 | `02-everyday/367-add-expense-filled-from-a-price-tag` |
| F 169 | `02-everyday/376-add-expense-change-the-photo` |
| F 169b | `02-everyday/377-add-expense-change-the-photo-no-camera` |
| F 170 | `02-everyday/372-add-expense-could-not-read-the-photo` |
| F 171 | `02-everyday/373-add-expense-could-not-set-up-photo-reading` |
| F 171b | `02-everyday/374-add-expense-photo-reading-needs-internet` |
| F 172 | `02-everyday/375-add-expense-photo-reading-not-available` |
| F 173 | `02-everyday/369-add-expense-bill-in-another-currency` |
| F 173b | `02-everyday/371-add-expense-from-a-group-bill-in-another-currency` |
| F 174 | `02-everyday/368-add-expense-bill-from-another-month` |
| F 175 | `02-everyday/365-add-expense-filled-from-a-photo-split-on` |
| F 176 | `02-everyday/414-expense-detail-with-a-photo` |
| F 176b | `02-everyday/413-expense-detail-delete-with-a-photo` |
| F 176c | `02-everyday/419-expense-detail-lent-with-a-photo` |
| F 177 | `02-everyday/415-photo-of-an-expense` |
| F 177b | `02-everyday/416-photo-of-an-expense-cannot-be-shown` |
| F 178 | `02-everyday/417-photo-of-an-expense-remove` |
| F 179 | `02-everyday/378-add-expense-filled-from-a-bill-largest-text` |
| G 180 | * `04-you/00-you` |
| G 181 | `04-you/64-you-us-dollars-open` |
| G 182 | `04-you/67-currency-sheet-rupees-only` |
| G 183 | `04-you/68-currency-sheet-two-rupees-open` |
| G 183b | `04-you/69-currency-sheet-income-nothing-spent` |
| G 184 | `04-you/70-currency-sheet-us-dollars-open` |
| G 185 | `04-you/71-currency-sheet-four` |
| G 186 | `04-you/72-currency-removed-undo` |
| G 186b | `04-you/73-currency-deleted-no-undo` |
| G 187 | `04-you/74-delete-a-currency-that-holds-data` |
| G 188 | `04-you/75-add-a-currency` |
| G 189 | `04-you/76-add-a-currency-searching` |
| G 190 | `04-you/77-add-a-currency-nothing-found` |
| G 191 | `04-you/78-add-a-currency-keep-apart` |
| G 192 | `04-you/79-add-a-currency-keep-apart-card-payments-move` |
| G 193 | `04-you/65-you-largest-text` |
| G 194 | `02-everyday/294-home-us-dollars-just-added` |
| G 195 | `02-everyday/295-home-us-dollars-card-payments-moved` |
| G 196 | `02-everyday/296-home-us-dollars` |
| G 197 | `02-everyday/297-home-us-dollars-rupees-waiting` |
| G 197b | `02-everyday/298-home-us-dollars-other-currencies-waiting` |
| G 198 | `02-everyday/282-home-a-payment-in-another-currency-waiting` |
| G 199 | `02-everyday/310-home-switched-by-a-notification` |
| G 200 | `02-everyday/299-home-us-dollars-with-loans` |
| G 201 | `02-everyday/300-home-us-dollars-manual-mode` |
| G 202 | * `02-everyday/301-home-indonesian-rupiah-long-amounts` |
| G 203 | `02-everyday/302-home-us-dollars-largest-text` |
| G 206 | `02-everyday/438-activity-us-dollars` |
| G 207 | `02-everyday/449-activity-us-dollars-empty` |
| G 208 | `02-everyday/457-activity-search-in-us-dollars-nothing-found` |
| G 209 | `02-everyday/460-groups-us-dollars` |
| G 210 | `02-everyday/441-month-view-us-dollars` |
| G 211 | `02-everyday/458-statistics-us-dollars` |
| G 212 | `02-everyday/459-statistics-export-saved-us-dollars` |
| G 213 | `03-getting-paid-back/105-lent-and-borrowed-us-dollars` |
| G 214 | `03-getting-paid-back/106-lent-and-borrowed-us-dollars-nothing-yet` |
| G 215 | `02-everyday/326-review-payments-us-dollars` |
| G 215b | `02-everyday/328-review-payments-add-all-one-in-another-currency` |
| G 216 | `02-everyday/352-add-expense-us-dollars` |
| G 216b | `02-everyday/353-add-expense-decimals-cut` |
| G 217 | `02-everyday/354-add-expense-rupees-chosen` |
| G 218 | `02-everyday/335-expense-added-saved-in-rupees` |
| G 218b | `02-everyday/336-expense-added-the-photo-could-not-be-kept` |
| G 219 | `02-everyday/370-add-expense-bill-in-a-currency-you-added` |
| G 220 | `02-everyday/434-expense-detail-us-dollars` |
| G 220b | `02-everyday/435-expense-detail-edit-us-dollars` |
| G 221 | `02-everyday/65-expense-detail-other-currency` |
| G 221b | `02-everyday/436-expense-detail-money-in-us-dollars-not-added` |
| G 221c | `02-everyday/437-expense-detail-a-refund-us-dollars-not-added` |
| G 222 | `02-everyday/453-activity-a-row-in-a-currency-not-added` |
| G 222b | `02-everyday/454-activity-moved-to-us-dollars` |
| G 223 | `02-everyday/322-notification-us-dollars` |
| G 223b | `02-everyday/333-add-to-expenses-us-dollars` |
| G 224 | `02-everyday/410-expense-detail-a-forex-card-load` |
| G 225 | `02-everyday/411-expense-detail-moved` |
| G 226 | `02-everyday/443-month-view-moved-money` |
| G 227 | `02-everyday/412-expense-detail-moved-to-which-currency` |
| G 228 | `02-everyday/446-needs-review-us-dollars` |
| G 228b | `02-everyday/447-needs-review-us-dollars-not-added` |
| G 228c | `02-everyday/448-needs-review-another-currency` |
| G 228d | `02-everyday/464-needs-review-money-that-came-in` |
| G 229 | `02-everyday/311-home-what-s-new-sheet-largest-text` |
| H 230 | `02-everyday/309-home-what-s-new-and-note` |
| H 231 | * `02-everyday/285-home-scrolled-income-in-latest` |
| H 232 | `02-everyday/286-home-what-s-new-and-note-end-of-the-list` |
| H 233 | `02-everyday/288-home-manual-mode-note-payment-waiting` |
| H 234 | `02-everyday/289-home-family-note-scrolled` |
| H 235 | * `02-everyday/283-home-largest-text` |
| H 236 | `02-everyday/284-home-largest-text-scrolled` |
| H 236b | `02-everyday/462-home-latest-largest-text` |
| H 239 | `01-onboarding/00-welcome` |
| H 240 | * `04-you/62-you-payment-notifications-on` |
| H 241 | * `04-you/24-you-more` |
| H 242 | `04-you/06-you-not-signed-in` |
| H 245 | `02-everyday/418-expense-detail-everything-on-one-payment` |
| H 246 | `02-everyday/427-expense-detail-money-in-from-a-notification-can-be-marked` |
| H 247 | `02-everyday/425-expense-detail-paid-back-from-a-notification` |
| H 248 | `03-getting-paid-back/107-lent-and-borrowed-borrowed-side-us-dollars` |
| H 249 | `02-everyday/327-review-payments-us-dollars-from-a-notification` |
| I 250 | * `02-everyday/309-home-what-s-new-and-note` |
| I 251 | `02-everyday/285-home-scrolled-income-in-latest` |
| I 252 | `02-everyday/290-home-no-income-yet` |
| I 253 | * `02-everyday/02-home-manual-mode` |
| I 254 | * `02-everyday/01-home-start-fresh` |
| I 255 | * `02-everyday/51-home-family` |
| I 256 | * `06-family/02-home-family-month` |
| I 257 | * `02-everyday/296-home-us-dollars` |
| I 258 | `02-everyday/301-home-indonesian-rupiah-long-amounts` |
| I 259 | `02-everyday/283-home-largest-text` |
| I 260 | `02-everyday/291-home-month-card-held` |
| I 261 | `02-everyday/303-home-is-this-income` |
| I 262 | `02-everyday/304-home-counted-as-income` |
| I 263 | `02-everyday/305-home-kept-as-money-in` |
| I 264 | `02-everyday/306-home-is-this-income-one-more-waiting` |
| I 264b | `02-everyday/307-home-is-this-income-largest-text` |
| I 265 | `02-everyday/308-home-manual-mode-is-this-income` |
| I 266 | * `02-everyday/349-add-expense-keyboard-up` |
| I 267 | `02-everyday/379-add-income` |
| I 268 | `02-everyday/380-add-income-filled` |
| I 269 | `02-everyday/381-add-income-amount-not-valid` |
| I 270 | `02-everyday/382-add-income-already-in-your-income` |
| I 271 | `02-everyday/383-add-income-us-dollars` |
| I 272 | `02-everyday/384-add-income-largest-text` |
| I 273 | `02-everyday/385-add-income-from-a-past-month` |
| I 274 | `02-everyday/386-income-added` |
| I 274b | `02-everyday/387-income-added-us-dollars` |
| I 275 | `02-everyday/439-activity-income-row` |
| I 276 | `02-everyday/452-activity-income` |
| I 277 | `02-everyday/451-activity-income-nothing-yet-in-us-dollars` |
| I 277b | `02-everyday/450-activity-income-nothing-yet` |
| I 278 | `02-everyday/456-activity-search-income` |
| I 279 | * `02-everyday/18-month-view` |
| I 279b | `02-everyday/455-month-view-income-nothing-spent` |
| I 280 | `02-everyday/444-month-view-scrolled-to-income` |
| I 281 | `02-everyday/197-month-view-earlier-month` |
| I 281b | `02-everyday/82-month-view-nothing-added` |
| I 282 | `02-everyday/445-month-view-us-dollars-scrolled-to-income` |
| I 283 | `02-everyday/428-expense-detail-money-in-can-be-income` |
| I 283b | `02-everyday/429-expense-detail-money-in-no-longer-income` |
| I 284 | `02-everyday/388-count-as-income` |
| I 284b | `02-everyday/389-count-as-income-no-payer` |
| I 285 | `02-everyday/390-count-as-income-a-person` |
| I 285b | `02-everyday/391-count-as-income-nothing-chosen` |
| I 286 | `02-everyday/392-count-as-income-typed-already` |
| I 287 | `02-everyday/393-count-as-income-looks-like-a-refund` |
| I 287b | `02-everyday/394-count-as-income-your-own-account` |
| I 288 | `02-everyday/396-income-just-counted` |
| I 288b | `02-everyday/397-income-just-counted-only-this-once` |
| I 289 | `02-everyday/398-income-counted-by-itself` |
| I 290 | `02-everyday/399-income-from-a-notification-your-rule` |
| I 291 | `02-everyday/400-income-added-by-hand` |
| I 291b | `02-everyday/401-income-deleted` |
| I 291c | `02-everyday/402-income-no-name` |
| I 292 | `02-everyday/403-income-not-income-asked` |
| I 292b | `02-everyday/404-income-not-income-asked-no-switch` |
| I 293 | `02-everyday/405-income-edit-added-by-hand` |
| I 293b | `02-everyday/406-income-edit-from-a-message` |
| I 294 | `02-everyday/407-income-delete-asked` |
| I 294b | `02-everyday/408-income-delete-asked-from-a-message` |
| I 295 | `02-everyday/395-count-as-income-from-an-email` |
| I 296 | `02-everyday/334-choose-category-income` |
| J 300 | `02-everyday/77-add-expense-split-off` |
| J 301 | * `02-everyday/379-add-income` |
| J 302 | `02-everyday/351-add-expense-kept-draft` |
| J 303 | `02-everyday/440-activity-larger-text` |
| J 304 | `02-everyday/364-add-expense-filled-from-a-photo-split-on-photo-not-kept` |
| J 305 | `01-onboarding/10-nothing-found` |

## Website for 1.0.0, 2026-12-25

The Figma page "Website", on both boards, in the same eight frames as for 0.4.0 (below). Numbers are Dark / Light.

- **Pictures of the app.** Home, Month and Family month are the new captures of 1.0.0, the same files as
  `assets/site/screens/`: Home with income in the spent card and the plus in the bar, Your month with its Income line,
  Family month without the ring. Only the image fill of the `Picture/...` layers changed, not their frame, crop or
  radius:
  - Home, in the hero: Desktop `908:5471` / `908:5490`, Phone `908:5480` / `908:5499`
  - "A look inside", Desktop: Home `908:5472` / `908:5491`, Month `908:5476` / `908:5495`, Family month `908:5478` /
    `908:5497`
  - "A look inside", Phone: Home `908:5481` / `908:5500`, Month `908:5485` / `908:5504`, Family month `908:5487` /
    `908:5506`. The row runs past the screen's edge, so the last two do not show in the PNGs.
  - Review payments, Statistics, A card bill, Group and Import from Splitwise look the same in 1.0.0 and stay.
- **What SumBuddy does** has nine cards, three rows of three on Desktop (384 wide): Spending by category, Spent and
  income, You decide each payment; Card bills, Split with friends, Lent and borrowed; Fill in from a photo, Family
  month, Import from Splitwise. New are Spent and income (`Icon/sprout` 3D; Desktop `1485:1441` / `1485:1718`, Phone
  `1485:1569` / `1485:1846`) and Fill in from a photo (`Icon/camera` 3D; Desktop `1485:1478` / `1485:1755`, Phone
  `1485:1612` / `1485:1889`). "Lent and borrowed" was "Money lent to friends".
- **Private by default**, "Stays on your phone", has five Info Rows. New are Payment notifications (`Icon/bell`; Desktop
  `1485:1509` / `1485:1786`, Phone `1485:1643` / `1485:1920`) and Photos of bills (`Icon/camera`; Desktop `1485:1531` /
  `1485:1808`, Phone `1485:1665` / `1485:1942`).
- **Privacy** follows `PRIVACY.md`. New items: Payment notifications, Income, Currencies, Photos and Google ML Kit. The
  whole edge under "In short" shows.
- **The hero's heading** breaks as on the site: "Expenses and splits, / added for you" on Desktop, "Expenses and /
  splits, added / for you" on Phone. Figma draws the font a little narrower than the browser, so the text has a max
  width (520 and 312) in place of a line break in the words. The site needs neither.
- **Phone edges.** The phones in the hero, and on Desktop in "A look inside", are 1 or 2 px larger than the frames
  around them, which cut their outline. Clip content is off on those frames (`Hero row`, `Shot/...`, `Row` and `Wrap`),
  so the outline is whole, as on the site.
- **Sizes.** Home 1440 x 5650 and 360 x 8695, Privacy 1440 x 7227 and 360 x 14633. The Light board stays 200 below the
  taller Dark board. Privacy Desktop's height is odd, so its half-size PNG is 3,613 high.
- Exported: the JSON outline and both PNGs of `07-website/00` to `03`. `04-skip-link-focus` did not change.
- **Checked:** every text of the eight frames equals `index.html`, `_includes/` and `PRIVACY.md` word for word (the
  policy with Jekyll's curly quotes). Light has the same layers, sizes and texts as Dark. Against the page just before
  the new pictures, only the pictures, the heading and the phones' edges differ in the Home frames.
- **The policy's date** is the one for 1.0.0, since 27 December: "Last updated: 27 December 2026" in `PRIVACY.md` and in
  the four Privacy frames (Desktop `523:5081` / `532:5987`, Phone `523:5278` / `532:6184`). The four PNGs of `02` and
  `03` are exported again, and only the date in them differs. No height changed, so the JSON outlines stay.
- **Five corrections to the policy**, 27 December, in the four frames and `PRIVACY.md`: when the photo of a split is deleted
  (section 1), "a notification from a payment app" and "UPI, cash, or bank transfer or other" (section 3), a fourth line in
  "How long data is kept" (Dark `1818:1644`, `1818:1652`; Light `1818:1648`, `1818:1656`), and "if you are signed in" in
  "Deleting your data". Desktop is 7,287 high (7,227 before) and Phone 14,789 (14,633). PNGs and outlines exported again.
- **Orion Store is out**, 27 December: it no longer lists SumBuddy. In the four Home frames the card is gone (it was Dark
  `504:405`, `504:912`; Light `532:5515`, `532:5948`) and the first row of "Installing an APK safely" reads "Download only
  from GitHub or Obtainium". On Desktop the two cards left are 588 wide with a gap of 24, and the frame is 5,630 high; on
  Phone they stay stacked, 8,418 high. The policy says "another app store (such as Obtainium)". In the app, App update says
  "Installed with Obtainium? Updates still come there too." on 13 screens (`04/47` to `49`, `51` to `54`, `56` to `61`),
  and the Flow page follows. PNGs and outlines exported again.

Waits for the release day:

- The version line under the buttons already says 1.0.0 in Figma. The live site says 0.4.0 until the APK is out.

## Website for 0.4.0, 2026-12-05

The Figma page "Website", on both boards, in Home Desktop and Phone (Dark `504:6`, `504:530`; Light `532:5104`,
`532:5553`) and Privacy Desktop and Phone (Dark `523:5081`, `523:5278`; Light `532:5987`, `532:6184`):

- **What SumBuddy does** has a seventh card, "Money lent to friends" (`Icon/cash` 3D, the Lent screens' icon): "Mark a
  payment as lent and see who still owes you. Kept on your phone only." It sits after "Split with friends". On
  Desktop the cards run three then four (384 and 282 wide, the second Row), so no card stands alone; on Phone it is one
  more row. The site does the same with a 12-column grid from 900 px wide; between 640 and 899 px (not drawn) the
  first card runs across both columns, then pairs. Nodes: Dark `1129:1280` (Desktop), `1129:1347` (Phone row); Light
  `1129:1415`, `1129:1482`.
- **Private by default**, "Stays on your phone", has a third Info Row, "Money you lent": "Loans, friends' names and
  repayments. Never sent to the server, signed in or not." (`Icon/cash`). Nodes: Dark `1129:1312`, `1129:1380`;
  Light `1129:1447`, `1129:1515`.
- The hero and "A look inside" show the new Home and Review payments pictures (the `Picture/home-*` and
  `Picture/review-payments-*` image fills; the same files as `assets/site/screens/`). The version line reads 0.4.0.
- The Privacy pages follow `PRIVACY.md` of 5 December: Last updated, the new "Money you lent" item after "What the app
  keeps" (Dark `1134:1420`, `1134:1424`; Light `1134:1428`, `1134:1432`), and the lines on notifications and on
  groups. The Light board moved down to stay 200 below the taller Dark board.
- Exported: the JSON outline and both PNGs of `07-website/00` to `03` (Home 1440 x 5242 and 360 x 7795, Privacy
  1440 x 5271 and 360 x 10061). The outlines were checked against a fresh read of both boards (Light = Dark). In the
  Home PNGs only the hero and the sections below Features moved; How it works, Download and the footer are
  pixel-identical to the old export. Privacy Desktop's height is odd, so its half-size PNG is 2,635 high.
- The site's "A look inside" grid now leaves 40 between its two rows on desktop, as the Figma rows always did (it was
  24).

## 0.4.0 merged, 2026-12-05

0.4.0 (money lent to friends) was drawn on the Figma page `v0.4.0` (`1035:2`) and merged into the main design on
5 Dec: the Screens boards (Dark `23:3`, Light `80:1257`), the Design System page and the Flow frame `3:2`. The page
`v0.4.0` stays in the file as the record, with its options not chosen (`Group/Z`, with C 51) and the frame "SumBuddy:
app flow v0.4.0 (lending)" (`1049:14141`). Its export, which was `design/spec/v0.4.0`, is not in git any more: build
from this folder.

- **New screens (97), 489 per theme.** Numbered after the last file of each folder: `02-everyday/244` to `277` (34)
  and `03-getting-paid-back/33` to `95` (63). New sections on both boards, titled "Name · count": in 02 Everyday
  "Lent to a friend · 8" (after Add a payment); in 03 Getting paid back "Lent · 9", "Lent: person · 5", "Lent: loan ·
  18", "Lent: add and edit a loan · 12", "Money received: a loan · 14" and "Paid back · 5". The other new screens are in
  the sections of the screen they vary: Home (`244` to `250`), Notifications (`251`), Review payments (`252`), Add a
  payment (`253`), Split a payment (`262`), Expense detail (`263` to `273`), Activity and month (`274` to `276`) and
  Search in Activity (`277`).
- **Replaced (8).** The v0.4.0 screen took the main screen's place; the file keeps its number and name, with a new
  tree, new ids and both PNGs: `02-everyday/00` Home, `33` Home (several waiting), `34` Review payments, `05` Add to
  expenses, `08` Expense detail, `62` Expense detail (ignored), `162` Home (what's new, sheet; "What's new in 0.4.0");
  `04-you/24` You (More).
- **Changed in place (46, same Dark ids, new Light ids).** The Ghost "Lent to a friend" under Add, Split and Ignore
  on Home's payment card (`02-everyday/03`, `51`, `125`, `126`, `148`, `149`, `154`, `156`; not on a card bill
  payment); Ignore, Lent, Add in the Review payments footer (`35` to `37`, `127`, `171` to `174`, `177`, `178`; not
  on card bill cards); "Split it instead | Lent to a friend" on Add to expenses (`129`, `182`, `06-family/25`); "Lent
  to a friend | Delete expense" on Expense detail (`02-everyday/60`, `61`, `191` to `194`, `06-family/26`); the "Lent
  to friends" row first in the More card on You (`04-you/00`, `06`, `09`, `17` to `23`, `25` to `31`); "Updated to
  0.4.0" on Home (what's new) (`02-everyday/161`).
- **Version numbers only (17).** 0.3.3 became 0.4.0 and 0.3.4 became 0.4.1, so App update agrees with What's new in
  0.4.0: `02-everyday/168` to `170` (update notifications) and `04-you/47` to `49`, `51` to `61` (App update). The You
  screens above changed the same way.
- **components/.** New `Loan-Status` (`1036:35`), `Loan-Row` (`1036:206`, with `Loan-Row-large-text.png`),
  `Repayment-Row` (`1036:207`) and `Person-Choice` (`1037:137458`), each `.json`, `.png` and `.md`, on the Design
  System page (`Block/Loan Status`, `Block/Loan Row`, `Block/Repayment Row`, `Block/Person Choice`). The 32 older
  components match their files and did not change.
- **Icons.** `Icon/half` (`1036:17`, Line and 3D, in the Icons block): `../icons/svg/half_line.svg` and
  `half_3d.svg`. A fresh export differs only in gradient ids, attribute order and rounding, so they were kept.
- **Light frames.** Each dumps the same as its Dark frame apart from the root's x and y, with the meant difference
  of 0.3.3: the Theme Button shows `Showing=Light` (and its moon) on the Light board of the You screens; `04-you/20`
  and `31` are explicit Light and Dark frames, so they dump the same (since 1.0.0 `31` is explicit on the Light board only).
- **flow.md** follows `3:2`: lanes 02D Lent: marking a payment, 05B Money in: repaid, 05C The Lent section and 05D
  Lent: by hand (ending with the ideas not built) are new; cards with the `0.4.0` badge (#C11574) were added or
  changed in 0.4.0. v0.4.0's screen numbers are left out of the cards.
- **Not checked again:** `tokens.json`, `typography.json` and `motion.md`; 0.4.0 added no variable, style or motion
  token, so they were kept as they are.
- **Checked (5 Dec):** all 168 written screens (97 new, 71 rewritten) equal a fresh `dump.js` dump of their Dark frame
  (FNV-1a over the compact JSON, `name` to `tree`), every Light frame dumps the same apart from the differences
  above, and all 336 PNGs are 360 x 800. The 321 screens 0.4.0 did not touch still match their frames. `flow.md`
  matches `3:2` card by card (19 lanes, 322 rows, 643 cards, numbering from the arrows), with its header and legend.

**Sample data.** Today is Monday 16 Nov 2026; the person is Arjun. Part A shows the moment before Priya's loan exists:
₹2,500 paid by UPI to "Priya Nair" from HDFC Bank ••4521 at 9:12; Rahul owes ₹6,500, Kiran has paid back everything.
Part B shows Rahul's ₹2,000 arriving on 16 Nov. Part C: Rahul (Green) owes ₹4,500 of ₹6,500 (₹5,000 Bike repair from
a payment, ₹2,000 back on 16 Nov; ₹1,500 Concert tickets by hand); Priya (Pink) ₹2,500 not repaid; Kiran (Blue)
₹3,000 by hand, repaid on 1 Nov. Still to come back ₹7,000, lent in all ₹12,000, got back ₹5,000. The month's
spending stays ₹18,240.

**Design numbers.** The app's code, tests and previews name 0.4.0's states by their v0.4.0 numbers (A for marking a
payment as lent, B for money in marked as repaid, C for the Lent section and loans by hand). Each maps to one file
here. A 11 was never used; C 51 (Home with a Lent tile, the entry not chosen) was not merged.

| v0.4.0 | File in `screens/` |
|---|---|
| A 00 | `02-everyday/00-home` |
| A 01 | `02-everyday/33-home-several-waiting` |
| A 02 | `02-everyday/34-review-payments` |
| A 03 | `02-everyday/05-add-to-expenses` |
| A 04 | `02-everyday/08-expense-detail` |
| A 05 | `02-everyday/62-expense-detail-ignored` |
| A 06 | `02-everyday/254-lent-to-a-friend` |
| A 07 | `02-everyday/256-lent-to-a-friend-typing-a-new-name` |
| A 08 | `02-everyday/257-lent-to-a-friend-nobody-known-yet` |
| A 09 | `02-everyday/258-lent-to-a-friend-nobody-chosen` |
| A 10 | `02-everyday/259-lent-to-a-friend-note-typed` |
| A 12 | `02-everyday/260-nothing-to-mark-here` |
| A 13 | `02-everyday/261-lent-result` |
| A 14 | `02-everyday/263-expense-detail-lent` |
| A 15 | `02-everyday/266-expense-detail-not-lent-asked` |
| A 16 | `02-everyday/274-activity-lent-and-paid-back-rows` |
| A 17 | `02-everyday/246-home-latest-with-a-lent-row` |
| A 18 | `02-everyday/275-month-view-lent-not-counted` |
| A 19 | `02-everyday/252-review-payments-all-sorted-one-lent` |
| A 20 | `02-everyday/253-add-to-expenses-already-sorted-lent` |
| A 21 | `02-everyday/277-activity-search-a-lent-payment-found` |
| A 22 | `02-everyday/262-split-it-lent-payment` |
| A 23 | `02-everyday/264-expense-detail-lent-part-repaid` |
| A 24 | `02-everyday/265-expense-detail-lent-repaid` |
| A 25 | `02-everyday/267-expense-detail-not-lent-asked-added` |
| A 26 | `02-everyday/268-expense-detail-not-lent-asked-ignored` |
| A 27 | `02-everyday/247-home-lent-row-loan-not-read-yet` |
| A 28 | `02-everyday/276-month-view-only-lent-not-counted` |
| A 29 | `02-everyday/255-lent-to-a-friend-being-saved` |
| B 30 | `02-everyday/251-notification-paid-back-a-loan` |
| B 31 | `03-getting-paid-back/77-money-received-a-loan-part` |
| B 32 | `03-getting-paid-back/81-money-received-a-loan-in-full` |
| B 33 | `03-getting-paid-back/82-money-received-more-than-the-loan` |
| B 34 | `03-getting-paid-back/83-money-received-more-than-everything` |
| B 35 | `03-getting-paid-back/84-money-received-a-loan-or-a-group` |
| B 36 | `03-getting-paid-back/87-money-received-who-paid-you-back` |
| B 37 | `03-getting-paid-back/90-money-received-nothing-to-mark` |
| B 38 | `03-getting-paid-back/89-money-received-who-paid-you-back-none-chosen` |
| B 39 | `03-getting-paid-back/91-paid-back-result-in-full` |
| B 40 | `03-getting-paid-back/92-paid-back-result-part` |
| B 41 | `02-everyday/269-expense-detail-money-in-can-be-marked` |
| B 42 | `02-everyday/270-expense-detail-money-in-a-repayment` |
| B 43 | `02-everyday/272-expense-detail-not-a-repayment-asked` |
| B 44 | `03-getting-paid-back/94-paid-back-result-two-loans` |
| B 45 | `03-getting-paid-back/95-paid-back-result-money-left-over` |
| B 46 | `02-everyday/271-expense-detail-money-in-repays-two-loans` |
| B 47 | `03-getting-paid-back/85-money-received-a-loan-or-a-group-two-friends` |
| B 48 | `03-getting-paid-back/86-money-received-a-loan-or-a-direct-split` |
| B 49 | `03-getting-paid-back/88-money-received-who-paid-you-back-nothing-chosen-yet` |
| B 100 | `03-getting-paid-back/78-money-received-older-money-in` |
| B 101 | `03-getting-paid-back/79-money-received-loading` |
| B 102 | `03-getting-paid-back/80-money-received-being-marked` |
| B 103 | `03-getting-paid-back/93-paid-back-result-one-loan-in-full-more-out` |
| B 104 | `02-everyday/273-expense-detail-deleted-money-in-a-repayment` |
| C 50 | `02-everyday/248-home-lent-card` |
| C 52 | `02-everyday/250-home-lent-not-signed-in` |
| C 53 | `04-you/24-you-more` |
| C 54 | `03-getting-paid-back/33-lent` |
| C 55 | `03-getting-paid-back/35-lent-repaid` |
| C 56 | `03-getting-paid-back/36-lent-all` |
| C 57 | `03-getting-paid-back/37-lent-nothing-still-out` |
| C 58 | `03-getting-paid-back/39-lent-nothing-lent-yet` |
| C 59 | `03-getting-paid-back/40-lent-loading` |
| C 60 | `03-getting-paid-back/42-person` |
| C 61 | `03-getting-paid-back/45-person-all-repaid` |
| C 62 | `03-getting-paid-back/47-loan-not-repaid-from-a-payment` |
| C 63 | `03-getting-paid-back/48-loan-part-repaid` |
| C 64 | `03-getting-paid-back/50-loan-repaid` |
| C 65 | `03-getting-paid-back/51-loan-by-hand-not-repaid` |
| C 66 | `03-getting-paid-back/52-loan-payment-no-longer-on-this-phone` |
| C 67 | `03-getting-paid-back/54-loan-mark-as-repaid-asked` |
| C 68 | `03-getting-paid-back/55-loan-add-a-repayment` |
| C 69 | `03-getting-paid-back/58-loan-add-a-repayment-not-valid` |
| C 70 | `03-getting-paid-back/61-loan-remove-a-repayment-asked` |
| C 71 | `03-getting-paid-back/62-remind-one-loan` |
| C 72 | `03-getting-paid-back/63-remind-a-person-several-loans` |
| C 73 | `03-getting-paid-back/65-add-a-loan` |
| C 74 | `03-getting-paid-back/66-add-a-loan-filled` |
| C 75 | `03-getting-paid-back/68-add-a-loan-not-valid` |
| C 76 | `03-getting-paid-back/71-edit-loan-from-a-payment` |
| C 77 | `03-getting-paid-back/74-edit-loan-by-hand` |
| C 78 | `03-getting-paid-back/76-edit-loan-delete-asked` |
| C 79 | `02-everyday/162-home-what-s-new-sheet` |
| C 80 | `03-getting-paid-back/41-lent-long-names-large-amounts` |
| C 81 | `03-getting-paid-back/38-lent-repaid-nobody-repaid-yet` |
| C 82 | `03-getting-paid-back/34-lent-one-person` |
| C 83 | `02-everyday/249-home-lent-card-one-person` |
| C 84 | `03-getting-paid-back/43-person-nothing-back-yet` |
| C 85 | `03-getting-paid-back/46-person-loading` |
| C 86 | `03-getting-paid-back/53-loan-loading` |
| C 87 | `03-getting-paid-back/44-person-no-account-payment-gone` |
| C 88 | `03-getting-paid-back/49-loan-payment-with-no-payee-or-account` |
| C 89 | `02-everyday/245-home-manual-mode-lent-card` |
| C 90 | `02-everyday/244-home-start-fresh-lent-card` |
| C 91 | `03-getting-paid-back/59-loan-add-a-repayment-blank` |
| C 92 | `03-getting-paid-back/69-add-a-loan-amount-not-right` |
| C 93 | `03-getting-paid-back/70-edit-loan-by-hand-less-than-paid-back` |
| C 94 | `03-getting-paid-back/72-edit-loan-from-a-payment-not-lent-asked` |
| C 95 | `03-getting-paid-back/73-edit-loan-payment-no-longer-on-this-phone` |
| C 96 | `03-getting-paid-back/64-remind-a-person-one-open-loan` |
| C 97 | `03-getting-paid-back/67-add-a-loan-being-saved` |
| C 98 | `03-getting-paid-back/75-edit-loan-being-saved` |
| C 99 | `03-getting-paid-back/56-loan-add-a-repayment-being-saved` |
| C 105 | `03-getting-paid-back/57-loan-add-a-repayment-another-day` |
| C 106 | `03-getting-paid-back/60-loan-add-a-repayment-less-still-out-now` |

## Logo, 2026-12-05

The owner picked the logo Pocket Pal (page "Logo exploration", frame "Shortlist 1 · Pocket Pal", `1037:160064`). The
Design System page has a new `Section/Logo` (`1059:708`, after the Header) with the components `Logo/Mark` (Colour,
One colour, Detail), `Logo/Lockup` (Horizontal, Stacked, One colour) and `Logo/App icon` (Clay 3D, Flat), their use
rules and small sizes; the "App icon (stand-in)" block (the rupee sign, `279:221`) is gone. The logo's files and where
each is used: `design/brand/README.md`. The app's launcher icon is the Clay 3D app icon.

- `07-website`: the nav and footer `Brand` frames of Home and Privacy, desktop and phone (8 per board, 16 in all),
  hold the Horizontal lockup, at 0.42 in the desktop nav, 0.38 in the phone nav and 32 high in the footer. The PNGs of `00` to `03` are new (only the nav
  and footer rows changed); the JSON outlines did not change. `04` (skip link) shows no logo.
- Notifications: the 20 x 20 `App badge` (a loose frame, not a component: `color/brand/primary` circle) now holds the
  small icon as the app draws it, an instance of `Logo/Mark` Style=One colour named "Small icon", in
  `color/text/on-brand` (the colour the "₹" had), 11.1 x 10.7 and centred. That is Android's size: the small icon's
  24 dp drawing (`design/brand/notification.svg`, mark 20 dp wide) shown at 16 dp in a 24 dp circle, scaled to the
  20 px badge. 72 badges changed, 36 per board, in 16 screens: `02-everyday/04`, `53` to `56`, `132`, `146`, `163`
  to `170` and `251`. Their JSON changed only in the badge's child (the dump records the instance, not its colour
  override) and their PNGs only inside the badges, apart from the four corners of `04`, `53` to `56` and `132`, which
  were exported opaque before and are now transparent like the rest. Checked: each JSON equals a fresh dump of its
  Dark frame (FNV-1a over the compact JSON), each Light frame dumps the same apart from the root's x and y, and a
  pixel diff against the old PNGs finds no other change. The record page `v0.4.0` keeps its 6 "₹" badges.
- The file's cover (page "Cover", `582:61398`, a 4096 x 2847 picture of tilted phones) shows the Clay 3D app icon:
  an instance of `Logo/App icon` (`1126:2`) over the old rupee icon, at its centre, size and tilt (821.2 square,
  rotated 15°, corner radius 24% as the cover's tile). Nothing else in the picture changed.

## 0.3.3 merged, 2026-11-28

The Figma page `v0.3.3` (`607:36085`) was merged into the main design on 28 Nov (the owner: "Start the release
steps", "Yes, start"): the Screens boards (Dark `23:3`, Light `80:1257`), the Design System page, the Flow frame `3:2`
and the Website page. The page `v0.3.3` stays in the file as the record, with its decision frames, group 11 (options
not chosen) and the frame "SumBuddy: app flow v0.3.3" (`613:2`, beside `3:2`). Its export, which was
`design/spec/v0.3.3`, is not in git any more: build from this folder.

- **New screens (148), 392 per theme.** Numbered after the last file of each folder: `02-everyday/148` to `243` (96),
  `03-getting-paid-back/27` to `32` (6), `04-you/17` to `61` (45) and `06-family/31` (1). New sections on both
  boards, titled "Name · count": in 02 Everyday "Home messages" (after Home) and "Search in Activity", "Statistics",
  "Statistics: dates and empty states", "Export as CSV" (after Activity and month); in 04 You "Categories", "New
  category" and "App update" (after Your data). New screens sit right after the screen they vary.
- **Replaced (15).** The v0.3.3 screen took the main screen's place; the file keeps its number and name, with a new
  tree, new ids and both PNGs: `02-everyday/06` Choose category, `16` Activity, `18` Month view, `34` Review payments,
  `52` Home (nothing waiting), `82` Month view (nothing added), `88` Group page (direct split), `146` Notification
  (card bill); `03-getting-paid-back/04` Card bill view, `20` Card bill view (nothing owed); `04-you/00` You, `06` You
  (not signed in); `06-family/02` Home (family month), `27` Month view (Family), `29` Month view (Family, nothing yet).
- **Changed in place (47, same Dark ids).** The month ring on Home (`02-everyday/00`, `02`, `03`, `33`, `125`, `126`,
  `145`; `06-family/03`, `04`, `07`, `30`); Medical and Card bill among the category chips of Add expense
  (`02-everyday/15`, `76` to `78`, `109`); the round search button beside + Add (`79` to `81`); Edit details on the
  Swipe Card (`35` to `37`, `127`); the Statistics row on the Group page (`24`, `40` to `43`, `86`, `87`, `90`, `91`,
  `99`, `102`, `110`, `114` to `118`); Mark as paid on the card bill views (`03-getting-paid-back/21`, `22`, `24` to
  `26`); the Amount gap of Mark as paid (friend not on the app) bound to `space/8` (`03-getting-paid-back/10`); the
  Theme Button and the More card on You (manual mode) (`04-you/09`). Every You screen's More card shows Categories,
  Import from Splitwise and App version; the "SumBuddy Plus" row the app never shows is gone.
- **Folded components, tree only.** `Avatar` gained `Type=Initial|Photo`, so every avatar's `variant` now ends in
  `Type=Initial`; `Top Bar Action` gained `Show icon` and `Icon`, so every Top Bar's nested Action lists them in
  `props` (`Show icon: false` except on Your month and Family month). 130 files changed only this way; their pictures
  did not change and were not rewritten. 43 of the changed files also have a new `lightId`: the Light frame was made
  again from the merged Dark frame.
- **Not merged:** v0.3.3 `38`, `84` and `92` (duplicates of `04-you/00` and `02-everyday/01`), the "Before, 0.3.2"
  crop, the helper "You (Light chosen)", group 11 and `Segmented Toggle (icons)`.
- **Light frames.** Each dumps the same as its Dark frame apart from the root's x and y, with two meant differences:
  the Theme Button shows `Showing=Light` (moon) on the Light board on `04-you/00`, `06`, `09`, `17` to `19` and `21`
  to `30`; `04-you/20` (Light chosen in the Theme sheet) is a Light frame and `04-you/31` (Dark chosen) a Dark frame on
  both boards, so each has one tree and two PNGs of the same picture.
- **components/.** New `Month-Card`, `Bar-Chart`, `Share-Row`, `Segmented-Toggle-three`, `Scope-Picker`,
  `Theme-Button`, `Icon-Tile` (`.json`, `.png`, `.md`). Rewritten: `Avatar` (Type=Photo; JSON, PNG, `.md`),
  `Swipe-Card` (the 0.3.3 card: Count it in and Note rows, Edit details, Show split; JSON, PNG, `.md`),
  `Top-Bar-Action` (Show icon, Icon; JSON, `.md`), `Top-Bar` (its nested Action; JSON, `.md`), `Balance-Row` (its
  nested Avatar; JSON). The PNGs of Top Bar Action and Top Bar did not change. On the Design System page the Theme
  Button's description now says a tap opens the Theme sheet (it still described the old switch).
- **07-website.** Both PNGs of all four pages: the screens on Home are the site's pictures of the app (Statistics
  replaces Card bills among the screenshots), and the Privacy pages follow `PRIVACY.md` at 0.3.3. Privacy · Desktop is
  now 1440 x 4971 and Privacy · Phone 360 x 9401 (sections re-measured in their JSON). `04` did not change.
- **Unchanged:** `tokens.json`, `typography.json` (checked against the file: 51 primitives, 41 colours, 18 sizes, 14
  text styles, 6 effect styles), `motion.md`, and the icon SVGs (`../icons/svg`): the 16 files of `medical`, `sun`,
  `moon`, `download`, `pet`, `gift`, `fuel` and `school` match a fresh export of the Design System sets (same shapes
  and gradient ids; the plugin writes attributes in another order), so they were kept.
- **flow.md** follows `3:2` (lanes 02B, 02C, 09B and 09C new; the badge `0.3.3`); checked lane by lane against the
  frame (FNV-1a over each lane's text) and the header and legend.
- **Checked:** after the files were written, all 392 screen JSON files equal a fresh `dump.js` dump of their Dark
  frame (FNV-1a over the tree text), and every Light frame dumps the same apart from the differences above. New and
  replaced screens have both PNGs (the plugin's PNG export at scale 1, 360 x 800, transparent corners). Of the
  existing pictures, 57 (29 files) differed from a fresh export by 100 pixels or more outside the rounded corners and
  were rewritten; this includes `02-everyday/01` Light, whose old picture was drawn 4 px higher than its frame. The
  rest differ by anti-aliasing only (at most 52 pixels, each at most 30 of 255 off) or by the filled corners of an
  older export, and were kept.

## Link address: sumbuddy.pages.dev, 2026-11-27

The owner asked for the sharing link to carry the app's name. The link host changed from `xpense-pay.pages.dev` to
`sumbuddy.pages.dev` (`app.linkHost`; the old host still sends links on, `docs/server-setup.md` 3.4).

- Changed on both boards, 8 text layers each: the address bar of the six friend's web pages now reads
  `sumbuddy.pages.dev/pay/k3x9` (still centred, one line; the text is 207 wide at x 61, was 216 at x 56), and the
  link in the two Remind on WhatsApp message previews reads `sumbuddy.pages.dev/pay/q7Lm2XvR9tKp4WcZ8bNf3hYd` (still
  two lines; the first line now ends after `/pay/`). Nothing else moved.
- Exported: the JSON and both PNGs of `03-getting-paid-back/05`, `06`, `12`, `13`, `14`, `15`, `19` and
  `06-family/28`. Each JSON was checked by hash against a fresh `dump.js` dump of its frame, and the Dark and Light
  dumps are equal. `flow.md` did not change: no screen, state or path was added.
- In the app the previews come from `BuildConfig.LINK_HOST`, so they follow `app.linkHost`.

## Screens page reorganised, 2026-11-25

The owner asked for the Screens page (now "Android App Screens - Design") to be organised: each group was one long row
(02 Everyday was 148 screens, about 60,000 px wide). Each group frame keeps its name and title, and its single `Row`
is now a set of sub-sections that follow the flow. Each is a `Section/<name>` frame with a "Name · count" title
(Heading/M) and a `Row/<name>` that wraps at 12 screens (gap 48, bound to `space/48`). The main screen comes first,
then its states. Both boards have the same sections in the same order; the Light board now sits to the right of the
Dark board.

- 01 Onboarding: Welcome and sign in, Your name, Privacy and permissions, Reading your SMS, Confirm accounts.
- 02 Everyday: Home, Notifications, Review payments, Add a payment, Split a payment, Add expense by hand, Expense
  detail, Activity and month, Groups, Group page, Group settings, New group and friends, Join a group, Import from
  Splitwise.
- 03 Getting paid back: Settle up, Payment match, Remind on WhatsApp, Friend web page, Card bills.
- 04 You: You, Account, Accounts and cards, Your data. 05 Plus: Plus. 06 Family: Set up Family, Join Family, Family
  month, Family settings, Family expenses.
- Screens were moved, not copied: every `darkId` and `lightId` in these files still resolves (checked for all 244),
  names are unchanged, and file numbers stay as they are. No screen changed, so nothing was re-exported.

## Orion Store listed, 2026-11-25 (taken out again on 2026-12-27, "Website for 1.0.0")

Orion Store approved SumBuddy on 2026-11-25. On the Website page, in the Home Desktop and Home Phone frames of both
boards, the Orion Store card (`Option/Orion Store`) now reads "Listed under Productivity. Orion installs the same
signed APK from GitHub." Its "Waiting for review" Tag is replaced by a Secondary Medium Button, "Get Orion Store",
copied from the Obtainium card, with a link annotation to Orion Store's latest release. On Desktop the card's text
fills the height, so the button lines up with the other two at the bottom, as `margin-top: auto` does in `site.css`.
In "Installing an APK safely" the first row now reads "Download only from GitHub, Obtainium or Orion Store".

- Nodes: Dark `504:405` (Desktop) and `504:912` (Phone); Light `532:5515` and `532:5948`.
- The Phone frame is 25 taller (7,471): Download is 1,621 high and Footer starts at 7,038. Desktop keeps its size.
- Exported: both PNGs of `07-website/00` and `01`, and the sizes in `01-home-phone.json`. Built in `index.html`.

## Hint contrast, 2026-11-25

A contrast check of every visible text layer on both boards (4,357 per theme, Plus left out) found three under 4.5:1,
all in Light: the hint in an empty `Input` drawn in `color/text/tertiary` on the field's `color/bg/surface-raised`
(#68736C on #E8ECE9, 4.14:1). The app already draws hints in `color/text/secondary` (`AppInput`), so the design now
matches it: the `Value` text of those inputs is `color/text/secondary` (#5C675F, 4.94:1 in Light; in Dark the same
hints go from 4.55:1 to 7.51:1). Checked again after the change: no text under 4.5:1 in either theme. The lowest is
4.58:1 in Light (the ₹0 amount hint on Add expense, Amount/XL) and 5.12:1 in Dark; no text is under 14 px.

- `02-everyday/77` Add expense (split off) and `02-everyday/109` Add expense (amount not valid): "Dinner, auto,
  chemist". Nodes: Dark `I215:15607;20:76`, `I217:17981;20:76`; Light `I218:20371;20:76`, `I218:21049;20:76`.
- `04-you/10` Accounts and cards (rename): "HDFC Bank". Nodes: Dark `I218:18849;20:80`; Light `I218:21284;20:80`.
- `components/Input.md` now names the hint colour. No component or token changed, and the app needs no change.
- Exported: the JSON and both PNGs of the three frames. Each JSON was checked by hash against a fresh `dump.js` dump of
  its Dark frame, and the Dark and Light dumps are identical.

## 0.3.2 design follow-ups, 2026-11-22

Fixes from the device check of release 0.3.2, on both boards where a frame has both.

- `01-onboarding/05` Privacy promise: the two footer Buttons now hug their height, as the Button component and the app
  do. "Allow SMS access" (Primary Large) was fixed at 52 and is now 57 (52 face plus 5 edge). "Not now, I'll type them
  in" (Ghost Medium) was fixed at 44 and is now 49. So the Footer is 142 high (16 + 57 + 12 + 49 + 8) and runs 634 to
  776. The Body is 588 (it was 598) and runs 46 to 634. Its content is 581, so nothing is clipped. Allow's face runs
  650 to 702 with its edge to 707; the Ghost face runs 719 to 763. Before, the frame drew Allow 10 lower and the Ghost
  button 5 lower than the app. Same fix as the card bill footers of 2026-11-21. Nodes: Dark `23:90`, `23:92`; Light
  `80:1344`, `80:1345`.
- Not changed yet: 23 other frames still fix a footer or dialog Button at 52 (Primary Large) or 44 (Ghost Medium):
  `01-onboarding/00`, `06`, `08`, `11`, `12`, `13`, `15` (Footer and Rename dialog); `02-everyday/09`, `10`, `11`,
  `42` (Actions), `68` to `72`; `03-getting-paid-back/00`, `07`, `08`, `09`; and the friend web page `06`, `12`, `13`.
  The app likely draws each fixed button 5 higher. Each waits for a check against its app screen on the device.
- `02-everyday/04`, `53`, `54`, `146` Notification: every `App badge` (20 x 20) is now a circle. Its corners are bound
  to `radius/full` (they were `radius/sm`, 8), so the trees read `r: 999`. Android 12 and later draws the small icon
  inside a circle. 24 badges in all, 12 per board.
- Same frames, system colours (no visual change): Android draws two things the app cannot set.
  - Action labels (Add, Split, Ignore, Confirm, Remind friends) take the system accent colour (Material You; #B0C6FF on
    the test phone). `setColor` does not reach them, and Android 16 strips colour spans from them. The frames keep
    `color/text/brand` as a stand-in. The owner decides whether to keep it.
  - In light mode Android darkens the badge green until it has 4.5:1 contrast with the shade (#007A0C on the test
    phone, not `color/brand/primary` #16C253), and draws the ₹ in the shade's background colour. Dark mode matches
    (#34D36C). The Light board keeps `color/brand/primary`: no token gives #34D36C in dark and #007A0C in light, and a
    different fill on Light would split the shared tree.
  - Each is a Figma annotation (Development) on the first `App badge` and on each `Actions` row of the eight frames.
    Annotations are not in the dumps or the PNGs.
- Motion (Design System page, `Section/Motion`; it exists once, not per board): with Remove animations on the app
  still waits 200 ms before loading placeholders show (commit 17ad11e). The Placeholder pulse card (`422:667`, text
  `422:679`) adds "and still wait 200 ms before they show". The Remove animations rule (`382:447`) adds the 200 ms wait
  to What stays. The `motion/delay/placeholder` row (`382:320`) now reads "Not motion: ... counted on the frame clock.
  Kept when Remove animations is on.", like `motion/hold/press`. `motion.md` follows.
- Predictive back: no change. `motion.md` already says it settles with spring/screen from the release velocity.
- Exported: the JSON and both PNGs of `01-onboarding/05` and `02-everyday/04`, `53`, `54`, `146`, and `motion.md`.
  Each JSON was checked by hash against a fresh `dump.js` dump of its Dark frame, and the Dark and Light dumps are
  equal. These fixes did not change `flow.md`: no screen, state or path changed.
- New `02-everyday/147` Groups (friends only): Dark `482:35979`, Light `482:36049` (wrappers `482:35977`, `482:36047`).
  Release 0.3.2 fixed the Groups tab's overall card when there is no named group, only friends with direct splits: it
  read "across 0 groups" and now reads "across 2 friends" (plural `groups_overall_caption_friends`). No frame drew
  that state. `147` is `20` Groups without the Groups list: the Balance Card (Positive) "OVERALL YOU ARE OWED",
  ₹3,000, "across 2 friends", then the FRIENDS label and `20`'s two friend Balance Rows, Rahul +₹1,800 and Priya
  +₹1,200 (they add up to the card). Every instance, token and text style is `20`'s, and the spacing is its
  auto-layout (Body gap `space/12`, Friends gap `space/8`). On the frame the card runs 115 to 260, FRIENDS 272 to 288,
  the rows 300 to 366 and 374 to 440. On each board it sits right after `44` Groups (you owe overall).
- Checked against the 0.3.2 app on the emulator: every part matches within 2 dp. The app draws the header, card,
  label and rows 2 dp higher because the emulator's status bar is 44 dp (the design's Status Bar is 46); the dock and
  gesture bar match within 1 dp. Text only: "₹3,000" (Amount/XL) ends 8 dp further right in the app, and "Groups"
  (Display/L) 2 dp, since Bricolage Grotesque renders wider on Android.
- Flow page and `flow.md`: lane 04 has a new branch after "If there are no groups yet", "If there are only splits with
  friends" (`484:2`), with the card Groups (friends only) (`484:12`).
- Exported: the JSON and both PNGs of `147`. The JSON was checked by hash against a fresh `dump.js` dump of its Dark
  frame, and the Dark and Light dumps are equal.
- 244 screens per theme.

## Notification actions as text, 2026-11-22

The owner approved drawing every notification action as Android draws it, on both boards. The app adds them with
`NotificationCompat.addAction` and no custom view, so every phone shows them as plain text actions of equal weight
under the body: no fill, no 3D edge, no primary or secondary.

- `02-everyday/04` Notification and `53` Notification (payment variants): Add, Split, Ignore on each Payment detected
  card (one card on `04`, two on `53`) were a Primary, a Secondary and a Ghost Button Medium, 93.3 x 49 each. Each is
  now an `Action` frame like `146`'s: row, HUG width, FIXED 48 high, no fill, label centred in its height, holding a
  TEXT `Label` in the `Button` text style and `color/text/brand`. Same words, same order.
- `54` Notification (groups): Confirm on "Priya marked ₹1,200 as paid" was a Primary Button Medium (95 x 49). It is
  now one `Action`, 63 wide.
- The `Actions` row keeps its layout (row, MIN, FILL width, HUG height, clips) and is 48 high (it was 49). In `04`
  and `53` its gap is `space/24` (it was `space/8`), so the three short labels and their touch targets read as
  separate. `54` keeps `space/8`, like `146`, since it holds one action.
- Positions on the frame: the first action starts at x 32, left aligned with the body text. Add is at x 32 (32 wide),
  Split at 88 (36), Ignore at 148 (50). The row runs y 330 to 378 on the first card of `04` and `53`, 510 to 558 on
  the second card of `53`, and 406 to 454 on `54`.
- What moved: each card with actions is 1 shorter (168; `54`'s is 146). In `04` the second and third cards sit 1
  higher (y 360 and 480 in the Body). In `53` the second card sits 1 higher (360) and the third 2 higher (540). In
  `54` the third and fourth sit 1 higher (436 and 534). Nothing else moved.
- Touch targets: as drawn, Add (32) and Split (36) are narrower than 48. On the phone Android, not the app, sizes the
  touch area of each action; the design draws only the label frame, as on `146`.
- Not a component: the notification cards are plain frames on each board. The Design System page has no Notification
  component and the Button component did not change. No other frame drew a notification action as a Button.
- Wording: the Flow page card Notify: payment detected and `flow.md` lane 02 now say "with three actions" (it was
  "three buttons"). `components/Button.md` no longer lists a notification among the raised containers that hold a
  Button.
- Exported: the JSON and both PNGs of `04`, `53` and `54`. Each JSON was checked by hash against a fresh `dump.js`
  dump of its Dark frame, and the Dark and Light dumps are equal.
- 243 screens per theme.

## Card bill footers and the notification action, 2026-11-21

Two tidy-ups from the device check of release 0.3.0, on both boards.

- Card bill view footers (`03-getting-paid-back/04`, `22` to `26`): the footer Button (Primary Large, "Remind
  everyone") now hugs its height: 52 face plus 5 edge is 57. So the Footer is 81 high, like `02-everyday/99` and
  `04-you/04`, with the same padding (16, 16, 8, 16) and layout. Before, the Button was fixed at 52, the Footer was 76
  and the button's edge spilled out of it. Now the Footer runs 695 to 776, the button face 711 to 763 and its edge to
  768, which is what the app draws. The Body is 5 shorter (585). In `24` to `26` the Body clips 5 earlier. In `04` the
  last Balance Row ends at 698, so its bottom 3 sit under the Footer. Nothing else moved. `20` and `21` have no
  footer and did not change.
- `02-everyday/146` Notification (card bill): Android draws a notification action as plain text under the body, with
  no fill and no 3D edge. So the first notification's "Remind friends" is no longer a Primary Medium Button. It is a
  text-only action: a frame `Action` (row, 48 high, no fill, label centred in its height) with the label in the
  `Button` text style and `color/text/brand`, like the Ghost button's "Ignore" on Payment detected. It is left aligned
  with the body text (x 32 on the frame). The `Actions` row is 48 high (it was 49), so the first card is 168 high and
  the second card sits 1 higher (y 360 in the Body). Nothing else changed.
- Left as they were: `02-everyday/04`, `53` and `54` still draw their notification actions as Buttons.
- Exported: the JSON and both PNGs of the seven screens. Each JSON was checked by hash against a fresh `dump.js` dump
  of its Dark frame, and the Dark and Light dumps are equal. `flow.md` did not change.
- 243 screens per theme.

## Card bills and See the code 2026-11-21

The design additions of `docs/card-bills.md` 2.12 (Card bill view states, the Home entry, the reminder notification)
and 3 (See the code), on both boards, the Flow page and `flow.md`.

- New: `02-everyday/145` and `146`, `03-getting-paid-back/20` to `26`. Changed in place: `01-onboarding/05`.
- `145` Home (card bill) is `52` with Label "Card bills" (Label, upper, `color/text/secondary`) and a `List card`
  (You's: `color/bg/surface`, radius 16, padding 12, gap 12) under the Balance Card, above Latest. Two Info Rows with
  Icon/card 3D: "HDFC Millennia bill" / "₹24,300 due in 5 days · friends owe ₹8,200" (wraps to two lines, row 64
  high) and "ICICI Amazon Pay bill" / "₹6,480 due in 12 days". 52's third Latest row (Uber) is left out so nothing
  shows cut. This is a new look: show it to the owner before it is built.
- `146` Notification (card bill) is `54` with two notifications in place of its four, each `04`'s card bill
  notification: "SumBuddy · now", "HDFC Millennia bill due in 3 days" / "Friends owe you ₹8,200 of the ₹24,300." and
  an `Actions` row (54's) with Button Primary Medium "Remind friends"; then "SumBuddy · 2h", "ICICI Amazon Pay bill due
  tomorrow" / "Pay ₹6,480 by 17 Nov." with no action. The clock stays Monday, 16 November, as on 54. `04` is unchanged
  (its sample still reads "due in 5 days" with no action).
- Card bill view states, each `04` with:
  - `20` nothing owed: the brand card, then a `List card` with one Info Row (Icon/users 3D) "Nobody owes you for this
    bill" / "Split a payment made with this card and what friends owe of it shows here." No Insight, no Who owes what,
    no footer.
  - `21` signed out: the brand card, then You's `Sign in card` (`04-you/06`: Icon/user 3D, "Sign in with Google" /
    "To split with friends. Your SMS stay on this phone."). No footer.
  - `22` overdue: the card label reads "Bill was due 14 Nov" and the Insight caption "Your own part of it is
    ₹16,100." (one line, so the Insight is 135 high and the rows sit 18 higher). `23` paid: "Bill paid on 19 Nov" and
    "Your own part of it was ₹16,100.". Both keep Remind everyone.
  - `24` reminder sent, `25` no reminder sent, `26` offline: the Group page's banner frame (`02-everyday/87`, `110`,
    `99`) at the top of the body. The body clips, so the last Balance Row runs under the footer, as on the Group
    page.
- Copy-only variants (`docs/card-bills.md` D24), not drawn: no due date (label "Latest bill", caption "Get it back
  before it is due and you only pay your own ₹16,100."), due today and tomorrow ("Bill due today", "Bill due
  tomorrow"), one friend (heading "Rahul owes you ₹4,100 of this"), several groups (row detail "2 groups · 4
  expenses"), and the Problem banner ("Could not do that now" / "Try again in a moment.") in place of `26`'s. Home row
  subtitles: "₹24,300 due today", "due tomorrow", "was due 14 Nov", "₹24,300 to pay" without a date, each followed by
  " · friends owe ₹8,200" when friends owe part. Notification: "due in 2 days", "due tomorrow", "due today"; one
  friend "Rahul owes you ₹4,100 of the ₹24,300."; nobody owes part or signed out "Pay ₹24,300 by 21 Nov." with no
  action.
- `01-onboarding/05` Privacy promise: a fourth Info Row, 16 under "What we keep stays here": Icon/receipt 3D, "Check
  it yourself" / "The code that reads SMS is public." It is not a link. The Note sits 60 lower and nothing reaches the
  footer.
- See the code on You (`04-you/00`, `06`, `09`) and What we've read (`04`) was already drawn; no change.
- Left as it was: `04`'s progress layer is still named "Collected", though its fill is the friends' share of the bill.
- On the board: `20` to `26` sit right after `04` Card bill view, `145` after `52`, `146` after `54`.
- Flow page and `flow.md`: lane 01 Privacy promise mentions the public code; lane 02 Other notifications gains Card bill
  reminder; lane 06 Remind everyone and Automatic reminders have new text, and two new branches, Where it shows (Home
  row) and Other states (seven cards side by side); lane 07 Automatic reminders reads "Before a card due date."
- Exported: the JSON and both PNGs of the ten screens. Each JSON was checked by hash against a fresh `dump.js` dump of
  its Dark frame, and the Dark and Light dumps are equal.
- 243 screens per theme.

## Name: SumBuddy 2026-11-20

The app's final name is SumBuddy (Xpense was the working name). Every visible "Xpense" in the Figma file now reads
SumBuddy, on both boards.

- Screens: 72 text layers per board on 36 screens. Notification headers ("SumBuddy · now", "· 1h", "· 2h", "· 20m",
  "· 1 Nov", "· yesterday"), the person rows' "On SumBuddy", "Not on SumBuddy", "Not on SumBuddy · link sent" and
  "Not on SumBuddy · gets a WhatsApp link", the welcome intro, the Android SMS permission dialog ("Allow SumBuddy to
  send and view SMS messages?"), Allow notifications, Home (manual mode)'s tip "Let SumBuddy spot your payments", the
  You rows and the Plus paywall title ("SumBuddy Plus"), and the friend's web pages ("Get SumBuddy (optional)", "Get
  SumBuddy", "Install SumBuddy on your phone, …", "Home is a family month on SumBuddy: …").
- Link host: the web pages' address bar read the placeholder `xpense.app/pay/k3x9`; it now shows the real host,
  `xpense-pay.pages.dev/pay/k3x9` (still centred in the bar, one line). The WhatsApp message previews already showed
  `xpense-pay.pages.dev` and are unchanged.
- No text gained a line and nothing clips or overlaps: the wrapping texts (Body and Caption) keep their line count, with
  the break in a new place; the buttons stay on one line; the notification headers hug their text. Text is 14 or more.
- Flow page: the header is "SumBuddy: app flow (v3)" (frame "SumBuddy: app flow v3"); `flow.md` follows. Design
  System page: the title is "SumBuddy design system".
- Exported: the JSON and both PNGs of `01-onboarding/00`, `06`, `07`; `02-everyday/02`, `04`, `12`, `25`, `26`, `45`,
  `46`, `48`, `53`, `54`, `55`, `56`, `89`, `92`, `93`, `100`, `103`, `106`, `130`, `131`, `132`, `142`, `143`;
  `03-getting-paid-back/06`, `12`, `13`, `14`, `15`; `04-you/00`, `06`, `09`; `05-plus/00`; `06-family/28`. Each JSON
  was checked by hash against a fresh `dump.js` dump of both frames. `04-you/00` and `06` show the Plus row below the
  fold, so their PNGs did not change.
- Known difference left as it was: on the Light board, `02-everyday/02` Home (manual mode) has Body padding 8 top and
  bottom where the Dark board and the JSON have 12 (the other Home screens use 8). Its Light PNG shows the 8.
- Sample phone number: `02-everyday/27` reads "+91 98765 43210" and `105` "+91 98765 432", the design's own obvious
  placeholder, on both boards (the Input's Value property), in place of a number that looked real. The JSON
  (hash-checked against a fresh dump) and both PNGs of each were re-exported.
- 234 screens per theme.

## Family fixes from the app 2026-11-20

The Family screens are built and live. Where the app and the design differed, the app was right (lead decision
2026-11-20), so the design changed to match it, on both boards.

- `06-family/00`, `09`, `11` and `12`: the "Family name" Input is `State=Default` with "Home" filled in, not focused.
  The screen opens with no field focused; the focused look appears only once it is tapped. The Default field is 59
  high (Focused 60), so everything under it sits 1 higher.
- `02` and `07`: the first Top categories tile reads "Rent and bills" (drawn RENT AND BILLS), the category's own name,
  as `27` already says. It fits on one line in the 158 wide tile, as in the app; the tile's layout is unchanged.
- `08` Sign in (family): the Display/L headline breaks as the app draws it on Android, "Share a family" / "month"
  (Display/L renders about 2% wider there). The text holds a soft line break (U+2028) in place of the space after
  "family", the same device as `02-everyday/140`; the app string has a plain space. The headline is 72 high, so the
  Reason and both Info Rows sit 36 lower.
- New `29` Month view (Family, nothing yet): `27` for a month with no family expense, as `FamilyMonthScreen` draws it:
  Family spent ₹0 and Last month ₹0, the month buttons, By person with both people at ₹0 / "0 expenses", no By
  category and no day list, then `05`'s `Empty state` card (Icon/users 3D, "Nothing in the family month yet", "When
  you add an expense, choose Family under Count it in.", no button) 12 under the People rows. Last month is ₹0 for a
  new family; a later empty month shows the month before's total there.
- New `30` Home (family month, one category): `02` with a single top category. Its Stat Tile keeps the half width (158,
  `size` FIXED) at the start of the row and the space beside it stays empty, as `StatTilePair` lays out one tile. The
  numbers add up: the card reads ₹9,840 and "Arjun and Meera · 14 expenses", Arjun (you) 6 expenses ₹4,320, Meera
  8 expenses ₹5,520, the tile Groceries ₹9,840, and Latest is BigBasket and Blinkit / "Groceries · You paid" / ₹450
  (Icon/cart 3D).
- On the board: `29` and `30` sit right after `27` (Month view (Family)), before Family settings, on both boards.
- Flow page and `flow.md`: Branch Family month (03B) gains two cards beside Nothing yet and Family month list:
  "Nothing in the list yet" and "One category".
- Exported: the JSON and both PNGs of `00`, `02`, `07`, `08`, `09`, `11`, `12`, `29` and `30`. Each JSON was checked
  by hash against a fresh `dump.js` dump of its frame; the Dark and Light dumps are equal. `00` and `02` stay
  pretty-printed, the others compact.
- 234 screens per theme.

## Pressed states for bars, Google and dialogs 2026-11-20

The pressed looks the first pressed-state pass could not draw (`docs/motion.md` 2.1, 2.2, 2.3 and 4). Every screen
still shows the Default look: no screen PNG changed.

- New component sets on the Design System page, each with `State` Default and Pressed (see each `.md`):
  - `Top Bar Back` (`430:569`) and `Top Bar Action` (`430:576`, text property `Label`), in Block/Top Bar. Top Bar
    (`21:66`) now holds one exposed instance of each, named `Back` and `Action`, in place of its frame and its text.
    Its `Action` text property was removed; every Top Bar on the screens kept its action text as the nested `Label`
    (empty where the bar shows no action). Pressed: the flat overlay in the 40 circle, and for the action a full pill
    over its touch area (text plus 12 each side, 48 high).
  - `Bottom Nav Pill` (`431:679`) and `Bottom Nav Icon` (`431:680`), both with `Tab` (Home, Groups, Activity, You), in
    Block/Bottom Nav. Each Bottom Nav variant now holds one Pill and three Icon instances, exposed, with the old layer
    names `Tab/Home` to `Tab/You`. Pressed: the pill gets the 3D press of Button (padding 4 top and 1 bottom, edge
    `DROP_SHADOW(0,1,0,color/brand/edge)`); an icon gets the flat overlay in a 48 circle.
  - `Google Button` (`432:661`, new Block/Google Button). The 10 `Google button` frames (5 screens, both boards) are now
    instances of it with the same name and sizing. Pressed: the flat overlay over the whole pill; logo, label, fill and
    stroke unchanged (Google's branding), checked in both themes.
  - `Dialog Choice` (`432:670`, text property `Label`, new Block/Dialog Choice). The 36 `Choice` frames of the app's
    confirm dialogs (9 screens, both boards) are now instances with the same name, sizing and text. The Android
    permission dialog on `01-onboarding/06` is the system's dialog and keeps its frames. Pressed: the flat overlay on
    the pill, not on the 48 touch box.
  - The flat overlay is the one of the first pass: layer `Pressed overlay`, the element's shape, `color/text/primary`
    at 10% layer opacity (`state/pressed`), radius bound to `radius/full`.
- Swipe Card: no variant. `docs/motion.md` 2.6 gives the commit line only a pop (1 to 1.08 to 1) and a tick; the armed
  stamp then looks like `Stamp=Add` or `Stamp=Ignore`. See `components/Swipe-Card.md`.
- Exported: the JSON and PNG of Top Bar and Bottom Nav (both PNGs are pixel-identical to the old ones) and of the six
  new sets, each with a `.md`. 176 screen JSON files changed, every one holding a Top Bar, Bottom Nav, Google button or
  dialog choice; each was checked by hash against a fresh `dump.js` dump of its frame.
- `02-everyday/05` had not been exported since the chip size change of 2026-11-17: its JSON now has the 36 high chips
  and the rows below them 3 and 6 higher, as the board and its PNGs already showed.
- Still 232 screens per theme.

## Pressed states and fixes 2026-11-20

- Components: a `State` variant property (Default, Pressed) on Button, Balance Card, Expense Row, Balance Row, Stat
  Tile, Chip, Option Card, Segmented Toggle, Setting Row and Info Row. Setting Row (`417:514`) and Info Row (`417:522`)
  became component sets; their Default variants are the old components (`21:56`, `22:32`), so no instance changed.
  - Button Primary and Secondary, Balance Card: the 3D press. Wrapper padding 4 top and 1 bottom, so the Face sits 4
    lower, and its edge is `DROP_SHADOW(0,1,0,<edge colour>)`: a 1 dp lip (`docs/motion.md` 1.4 `motion/distance/press`).
  - Button Ghost: the Face fills with `color/brand/soft` (the plan's `state/pressed-ghost`).
  - The others: a `Pressed overlay` layer on top, the element's own shape, `color/text/primary` at 10% layer opacity
    (the plan's `state/pressed`). Option Card draws it on `Face`, Segmented Toggle on the unselected `Segment`, Info
    Row on its bounds with no radius.
  - `state/pressed` and `state/pressed-ghost` are not Figma variables; the layers use the variables the plan defines
    them as. Every screen instance stays `State=Default`. See each component's `.md`.
  - The owner approved the two new looks, the Ghost pill and the 10% flat overlay, from before and after pictures in
    both themes (2026-11-20).
  - The component JSON and PNG of all ten were exported again. `Chip.json` also picks up the label position (16, 8)
    that changed on 2026-11-17 and had not been exported.
- Every screen JSON that holds one of these components now reads `State=Default` in its `variant` (Setting Row and Info
  Row instances gain `"variant": "State=Default"`), as a fresh dump does. 225 files changed only in that string,
  `components/Swipe-Card.json` among them. No PNG changed.
- `06-family/25`: drawn scrolled the way `09` and `02-everyday/76` are: the From SMS tag is left out and the body aligns
  to the top again, so nothing shows cut. `06-family/10`: Invite partner disabled (opacity 0.4, `Button (disabled)`),
  as 133, 142 and 144 do while the name is blank. Both boards, JSON and both PNGs.
- Flow page and `flow.md`: "Already in a family" moved into the 03B branch "On the partner's phone" (end of the row, no
  arrow: an alternative to joining), as `docs/family.md` says; the separate branch is gone.
- Motion section (`382:220`) and `motion.md`: the Review swipe fling card stays inside its panel; `motion/duration/press`
  is 60 ms, the same as spring/press; the Tab change tokens line no longer breaks `haptic/selection`; the 3D press card
  uses the real `State=Pressed` variant; six new pattern cards (Ghost pressed, Flat pressed overlay, Option radio pop,
  Result arrival, Reveal, Placeholder pulse). 18 patterns in all.
- Still 232 screens per theme.

## Family sharing added 2026-11-20 (part B)

The rest of the design additions of `docs/family.md` (Family settings, Add to expenses, Expense detail, Month view and
the friends' web page), on both boards, the Flow page and `flow.md`.

- New: `06-family/17` to `28`. No frame was changed in place.
- Family settings: `17` is 25's layout with Top Bar "Family", Input "Family name" / "Home", People (Setting Rows with
  Icon/user: Arjun Mehta / You, with the Owner Tag hidden, and Meera Iyer / Partner) and Leaving (one Info Row,
  Icon/logout, "Leave Family"). There is no Add someone row and no Delete row. `18` invite sent: the partner row is
  Icon/user-plus "Your partner" / "Invite sent · not joined yet". `19` no partner: the partner row is Icon/plus "Invite
  partner" / "They join with a link and need the app.". The subtitle wraps to two lines, so that row is 84 high.
- `20` invite sheet: 46's sheet over 18, with "Your partner", one Info Row (Icon/link, "Link is on"), the note and three
  buttons: Send link again, Cancel invite and Close. Cancel invite is a Secondary Large whose Face is on
  `color/bg/on-raised`. The sheet is 455 high and sits on the bottom edge.
- `21` leave and `22` remove partner use 92's dialog, with Icon/logout and Icon/user. Each dialog keeps its bottom at
  772, so 21's dialog is 306 high. `23` offline and `24` could not do that add 100's and 103's banner frames at the top
  of the body.
- `25` Add to expenses (Family every time) is 05 with Family selected under Count it in, the Switch on and "Swiggy is
  always Food · Family". That subtitle wraps to two lines, so the body is drawn scrolled by the height of the From SMS
  tag, which is left out (as on `09` and `02-everyday/76`): the Amount block starts with ₹450 and nothing shows cut.
- `26` Expense detail (delete, Family) is 60 with the scope row Icon/users "Family" / "Counted in November and in the
  family month" and the family delete body. Its dialog is 306 high.
- `27` Month view (Family) uses 18's layout:
  - Top Bar "Home · November 2026"; Stat Tiles "Family spent" ₹42,300 and "Last month" ₹38,100.
  - Label "By person" with 06/02's Balance Rows, then two category rows (Rent and bills, Groceries).
  - Today with 06/02's BigBasket and Swiggy rows. The Swiggy row runs under the gesture bar.
  - Its "By person" and "By category" labels use the `Label` text style. On 18, "By category" has no text style
    (a plain DM Sans Bold 14); 18 itself is unchanged.
- `28` Friend web page (family invite) uses 06's browser bar and footer with 01's heart Sticker tile, Display/L, Body/M
  and one Info Row (Icon/user-plus, "Get the app") in a List card. The footer holds only Get SumBuddy, a Primary Large
  that hugs its height (57). On 06 the Primary is fixed at 52.
- Not drawn, because the spec does not list them: Family settings with a blank name (as on `106`, with the family copy),
  and Family settings as the partner sees it (the partner row cannot be tapped there).
- On the board: `28` sits right after Join Family (already in a family), `27` after Home (family month, offline), then
  `17` to `24`, `25` and `26` close the row.
- Flow page and `flow.md`:
  - New branches: Without the app (Link without the app) and Family settings (Family settings, then Invite sent).
  - If they leave or are removed: Leave Family now comes before Just you.
  - Family month: its cards now sit side by side (Nothing yet, Family month list).
  - If it repeats gains Family chosen for you.
  - Lane 10: the offline card names Family settings.

## Family sharing added 2026-11-20 (part A)

The design additions of `docs/family.md` for Home, the entry points and joining, on both boards, the Flow page and
`flow.md`.

- New: `06-family/03` to `16`. `06-family/00` and `01` are unchanged: they already match the spec.
- Changed in place: `02-everyday/51` (a `Family card` under the Balance Card: 02's `Auto-tracking tip` frame with its
  styling kept, Tag `Tone=Brand` "Family", Heading/M "Share this month with your partner", the Body/M and one Primary
  Medium "Set up Family" that fills the card; the payment card, split tiles and Latest follow), `06-family/02` (Latest
  gets a second row, Swiggy / "Food · You paid" / ₹450 / Family with Icon/food; Meera's avatar is Green by the avatar
  colour rule), `04-you/00` and `04-you/06` (after the Privacy card: Label "Family", then a List card with one Info Row,
  Icon/users, "Family" / "Home · Arjun and Meera" on 00 and "Share a monthly total with your partner" on 06; on 06 the
  card is below the fold, under the bottom bar). These four bodies, and those of `03`, `04`, `06`, `07` and `09` to `12`,
  clip at the bottom bar or footer, because their content runs under it (`09` is scrolled).
- Home (family month): `03` waiting for your partner (the Family card with Tag `Tone=Yellow` "Invite sent" and Send
  link again; "Just you · 12 expenses", one By person row, Groceries and Food, one Latest row "Groceries · You paid");
  `04` just you (03 with Tag `Tone=Brand` "Family", "Invite your partner", Invite partner); `05` nothing yet (₹0, both
  people at ₹0, Top categories hidden, 21's `Empty state` card under Latest without its button); `06` loading (97's
  `Placeholder card` and `Placeholder row` shapes in place of the Balance Card, the By person rows and the Latest rows,
  and two `Placeholder tile` frames, 68 high, in place of the Stat Tiles; only the section labels have text); `07`
  offline (03's `Offline banner` between the greeting and the Balance Card, with the family copy).
- `08` Sign in (family): 49's layout with the family copy (Icon/users "Family month", Icon/lock "Personal stays
  private"). Only Set up Family and the You row lead here; a family link opened signed out keeps `49`.
- Set up Family: `09` earlier expenses (a fifth Info Row, Icon/calendar, "Earlier Family expenses"; drawn scrolled to
  the end, as `76`, so the sticker is above the fold), `10` name blank (Input `State=Error`, empty Value, the helper;
  everything under it sits 26 lower; Invite partner is disabled: opacity 0.4, layer `Button (disabled)`, as on 133, 142 and 144), `11` offline
  and `12` could not do that (101's and 104's banner frames at the top of the body).
- Join Family: `13` earlier expenses (a third Info Row in the List card), `14` offline and `15` could not do that
  (banners above the sticker), `16` already in a family (50 with 00's pink `Sticker tile`, Icon/users, "You're already in
  a family", OK).
- Alternatives drawn once: the You row's subtitle also reads "Home · waiting for your partner" and "Home · just you".
  The Family card keeps the tip card's yellow stroke and edge whatever its Tag tone.
- On the board: `08` sits before Set up Family, `09` to `12` after it, `13` to `16` after Join Family and `03` to `07`
  after Home (family month).
- Flow page and `flow.md`: 03B rewritten. Main path step 2 reads "By a link they open on their phone."; new branches
  Where to start (Home (Family), no family; You: Family), Signed out, Earlier Family expenses, While waiting, Family
  month (Nothing yet) and If they leave or are removed (Just you); On the partner's phone gains Loading the family month
  and, at the end of its row without an arrow, Already in a family. Family settings, Leave Family, Family month list, Link without the app and Family chosen for
  you come with part B. Lane 10: the offline card names Set up Family and Join Family, and the Field errors card names
  Set up Family (blank name).

## Motion added 2026-11-20

- Design System page: new `Section/Motion` (node `382:220`), between Components and Explorations. It holds the
  spring, duration-target, distance and haptic tables, three rule cards (Physics, Remove animations, Haptic rules) and
  one card per pattern with a static diagram (dashed outline = start, solid = where it settles, arrow = the move),
  built from component instances, colour variables and text styles only.
- `motion.md` is written from that section (`dump.js` does not export it). It follows the owner rules of
  `docs/motion.md`: springs everywhere, durations only as spring targets, a selection tick on a tab change.
- No screen frame, component or Flow change came with the Motion section itself; the screen count (232 per theme) comes
  from Family sharing parts A and B.
- Lead decision 2026-11-20: `haptic/press` plays on every 3D button, Done, Cancel and Not now included; the haptic
  table row (`382:408`) and a new bullet on the Haptic rules card (`439:643`) say so, and so does `motion.md`.

## Splitwise import fixes 2026-11-20

Three places where the app was right and the design did not match it (found by the design check of the Splitwise
import build). Changed on both boards.

- New: `02-everyday/144` Import from Splitwise (name blank): `29` with the Group name blank. The Group name Input is
  `State=Error` with an empty Value and the helper "That does not look right." (as on `106`), so everything under it
  sits 27 lower. The Primary is disabled (opacity 0.4, as on `133`) and reads "Import group". On the board it sits
  right after 29, before `133`.
- Changed in place: `142` (Create group is the disabled Primary, opacity 0.4, layer `Button (disabled)`, because the
  Group name is empty) and `140` (the title breaks as the app draws it: "Flat 302 did not" / "come across").
- `140`: Display/L renders about 2% wider on Android than in Figma, so "come" does not fit on the first line there.
  The title holds a soft line break (U+2028) in place of the space after "not". Read it as "breaks here on a 360
  wide screen", not as part of the text: the app string has a plain space.
- Flow page and `flow.md`: the Field errors card (10 When things go wrong) now lists "Import from Splitwise (blank
  group name)" next to "Group settings (blank name)". The card is 30 taller. No new card.

## Button size fix 2026-11-19

- The Secondary Button's 1.5 inside stroke no longer counts towards its size: every Secondary face is now 52 (Large)
  or 44 (Medium) high, 57 or 49 with the edge space, and as wide as a Primary with the same label (it was 3 taller and
  3 wider). See `components/Button.md`. All frames with a visible Secondary button were re-exported.
- Group page footers (`24`, `40`, `41`, `43`, `87`, `88`, `90`, `91`, `99`, `102`, `110`, `114` to `118`): both
  footer buttons hug their height (57), so the footer is 81 high like the other two-button footers.
- `130` and `131`: the bottom sheet is 3 shorter and still sits on the bottom edge.
- The "People" and "Leaving" section labels on the Group settings frames use the `Label` text style.

## Splitwise import added 2026-11-18

The design additions of `docs/splitwise-import.md`, on both boards, the Flow page and `flow.md`.

- New: `02-everyday/133` to `143`.
- Changed in place: `29` (after the File row: the Group name Input `State=Default` "Flat 302", the Label "Which one
  is you?" and a `People` stack, gap 8, of three Option Cards with Icon/user 3D and the person's balance as subtitle,
  Arjun Mehta `Selected=True`; the three Info Rows follow and the body clips under the footer) and `31` (the card is
  `Invite links`: Label "Invite links", Title in `color/text/brand` "Priya and Kiran", Caption "One message with a link
  for each person."; the button reads "Share invite links").
- `133` no name matches yours: no Option Card selected, and Import Flat 302 is the disabled Primary (opacity 0.4, as on
  `04-you/12`). `134` other currencies: a `Result note` under the File row. `135` reading: 28's drop area reads "Reading
  the file" / "flat-302-export.csv", Choose file disabled. `136` cannot import: 30's red drop area. `137` already here:
  a `Status note` (Body/M, `color/text/primary`) under the File row, Open Flat 302 and Choose a different file.
- `138` Importing: no top bar, 09's `Progress block` (fill at 20 of 46) under the Body/M, and only Ghost Medium
  "Open Flat 302" in the footer. `139` and `141` add the `Offline banner` at the top of the body of `138` and `31`.
  `140` Import failed: the Sticker tile in yellow (`color/accent/yellow-soft`, as on `121`) with Icon/alert 3D.
- `142` New group from a split (Choose people > Make a group): Group name empty and focused, the three friends switched
  on, and no "Import from Splitwise instead". `143` Group settings while nobody else is on the app: Priya Nair and
  Kiran Rao "Not on SumBuddy", and Delete group reads "Removes it for everyone. Nobody else has joined it yet." (the
  row can be tapped; its confirm is `93`).
- Alternatives drawn once:
  - `136` shows "This file does not add up". The other refusals use the same drop area (Title, then the red Caption):
    "This group is too big" / "flat-302-export.csv is over 5 MB. Only smaller groups can come across.", "… has more
    than 50 people. Only groups of up to 50 people can come across." and "… has more than 5,000 expenses. Only groups
    with up to 5,000 can come across."; "An expense is too big" / "… has an expense over ₹1 crore, the most one expense
    can be here."; "Nothing to bring across" / "… has no expenses in rupees. Only rupees can come across."; "Nobody else
    is in this file" / "… has only one person. Pick the export of a group you share." (… is the file name). 30 stays
    "That is not a Splitwise export".
  - `139` and `141` show the Offline banner; the Problem banner (same frame, Icon/alert, "Could not do that now" / "Try
    again in a moment.") takes its place for other errors.
  - `31` with one friend: "Invite link" / "Priya" / "One message with the link for Priya." / "Share invite link". Four
    or more friends: "Priya, Kiran and 3 more".
  - `29` with the Group name blank is drawn since 2026-11-20: `144`.
- On the board: `135` sits after 28, `133` and `134` after 29, `136` and `137` after 30, then `138` to `140`, then 31
  and `141`; `142` sits after 26 and `143` after Group settings (friend's link).

## App states added 2026-11-18 (second round)

States the app shows after its second polish round, added to both boards, the Flow page and `flow.md`.

- New: `02-everyday/113` to `132`, `03-getting-paid-back/18` and `19`.
- Changed in place: `02-everyday/21` (the "Coming from Splitwise?" row is gone; the screen ends after the card),
  `42` (Meera's avatar is Yellow, by the avatar colour rule), `91` (the note "Not deleted. The group changed before it
  was sent." now comes with Try again (Secondary Medium) and Dismiss).
- `113` Groups (could not load): 23's card under 39's title-only header, title "Could not load your groups", no "+ New",
  Groups active in the Bottom Nav. On the board it sits right after 23, beside 21 and 22.
- A Not saved row that cannot be tried again has Dismiss only and says why in its note: `114` and `115` (an add),
  `116` and `117` (an edit), `118` (a delete).
- Split. Sorted.: `119` a split with one friend where nobody owes ("Split with Rahul.", no Balance Row, "All of the ₹450
  counts in your month."); `120` paid for one friend alone ("None of the ₹450 counts in your month."); `124` a payee
  known only by its UPI ID in the sentence and the Remembered row. The Remembered line reads "Your next
  rahul.kumar.sharma@" / "okhdfcbank order can split the same way.", as the app draws it (checked on the emulator in
  both themes); the sentence under the title keeps the ID whole on its second line.
- Same split?: `121` the earlier split was not in the month before the payment's own month ("You've split Swiggy with
  Flat 302 before."); `122` a UPI-ID payee.
- `123` Join group with four other members, all named, the sender first.
- `125` Home (all settled): both split tiles at ₹0 use the Stat Tile's `Tone=Neutral` (`color/text/primary`), never green
  or red. `126` is the same Home with a UPI-ID payee in the payment card and a money-in row.
- UPI IDs: a payee known only by its UPI ID breaks only after the "@" (`122`, `124` and `126` to `129`,
  `03-getting-paid-back/18`). Where a frame forces that break, the text holds a soft line break (U+2028) after the "@";
  read it as "may break here", not as part of the ID. A sentence the app does not break this way keeps the ID whole
  (for example the line under "Split. Sorted." on `124`); 124's Remembered line does break after the "@".
- `127` Review payments: the payee is centred line by line (the Swipe Card's `Payee` text is now centre-aligned in
  every stamp, which changes nothing for a one-line name). The card is 24 taller, and so is the whole stack (472, next
  cards 438), so the two cards behind still peek out under it and the hint sits 24 lower, as in the app.
- `129` Add to expenses: the two-line "Do this every time" row runs under the footer, as the app's first view does.
- `130` and `131`: 46's sheet for a friend with no link from this phone. Remind Priya (Primary Large), Turn off link
  (Secondary Large), Cancel. While the friend owes nothing, Remind is the disabled Primary (opacity 0.4, as on
  `04-you/12`) and the note says why.
- `132` Notification (groups, bundled): one card with the app header and a count, then each notification's line. A lone
  notification stays as drawn on `54`. On the board it sits right after 54.
- `03-getting-paid-back/18` Money received with an account known only by its UPI ID: the caption is centred and "· 12 min
  ago" moves whole to the next line. `19` Remind on WhatsApp with the "Link copied" banner (41's banner frame,
  `color/bg/surface`, Icon/check-circle), shown on Android 12 and older.
- Design System page: an "App icon (stand-in)" block (adaptive icon 108 with the 72 visible circle, and masked as a
  circle and a rounded square at 48; background `green/500`, mark `neutral/950`) and the avatar colour rule as a note
  under the Avatar component (also in `components/Avatar.md`).

## App states added 2026-11-18

States and elements the app shows that the design did not draw, added to both boards and to the Flow page.

- New: `01-onboarding/12` to `18`, `02-everyday/51` to `112`, `03-getting-paid-back/08` to `17`, `04-you/09` to `16`.
- Changed in place: `01-onboarding/04`, `05`, `06`, `08`, `11` (copy; "Bank account" instead of "Savings");
  `02-everyday/06` (check on the chosen category), `08` and `47` (ORIGINAL MESSAGE section), `10` and `11` ("Flat 302,
  by amounts"), `12`, `48` and `26` ("Add someone" row), `15` (CATEGORY and DATE after Split this), `18` (no Change
  action; Previous month and Next month buttons; payments by day), `19` (intro copy), `24` and `40` to `43` ("Group
  settings" row at the end); `04-you/01`, `04`, `05` (copy).
- One frame per state family. A banner that several screens show is drawn on each screen family:
  `Offline banner` (`color/accent/yellow-soft`, Icon/wifi-off, "You're offline" / "Check your connection and try
  again. Nothing is lost.") and `Problem banner` (same frame, Icon/alert, "Could not do that now" / "Try again in a
  moment.") at the top of the body on Group page, Group settings, Join group, Your name (after sign-in), Account and
  Remind on WhatsApp. Remind loses its link line in both.
- Field errors use the Input component's `State=Error` with its helper. Add expense's amount is not an Input: its error
  is an `Amount error` row under the amount (Icon/alert Line 20, Caption in `color/status/negative`).
- Notifications: `02-everyday/53` to `56` reuse the lock-screen `Notification` frames of `04`. `54` has one action
  (Confirm).
- Notes after an action (Needs review result, Tracking start date progress or manual note) are the Privacy promise
  `Note` frame with Body/M in `color/text/primary`, named `Result note` or `Status note`.
- `02-everyday/06`: the chosen category's check is an Icon/check Line instance (24, `color/text/brand`), placed at the
  end of the Food row (`Chosen`, absolute in `Categories`); the row's own trailing slot is hidden.
- Long forms scroll. `02-everyday/15` keeps CATEGORY and DATE below the fold (Body clips at the footer); `76` shows the
  same form scrolled to the end. Bodies that run under a footer clip: `15`, `24`, `40` to `43`, `87`, `90`, `91`,
  `99`, `102`, `110`.
- Remind on the Group page: `87` shows "Reminder sent" (Icon/check-circle); `110` shows "No reminder sent" / "They were
  reminded recently. Try again later." with Icon/clock in the same `Reminder banner`.
- Join group: `32` is a group where you owe, `96` a group that is owed, `111` a direct split (headline "Rahul added you
  to a split", the card titled with the friend's name) and `112` nothing owed ("You owe nothing so far", "0 expenses in
  November"). A group with no other member to name reads "Just you" under its name.
- A direct split has no owner: `89` (Group settings, direct split) shows no Owner tag.
- Friend not on the app: `03-getting-paid-back/09` and `10` keep the group tag ("4 expenses · Flat 302", "Flat 302");
  only "Rahul can confirm" goes (Paid another way reads "Mark it as paid.", Mark as paid has no confirm note).
- `04-you/12`: Add older payments is the disabled Primary (as on `13`) while messages are being read.
- Alternatives drawn once: `73` shows "This payment is already split. You can see it in Activity."
  (Icon/split); "This payment is not here any more." uses Icon/search, and "Only payments in rupees can be split."
  Icon/split. `72` shows parts above the total; "Give everyone a part above 0." and "One of the parts does not look
  right." use the same red note. `83` shows "Added ₹1,200 to November."; the others are "Listed ₹1,200 as money in for
  November. Money in never counts as spending." and "₹1,200 is already in your November payments from another message,
  so it was not added again." `57` shows the added case; an ignored payment reads "You said this payment is not an
  expense." with no button. `95` shows the offline wording; otherwise "Try again in a moment."
- The friends' web page (`03-getting-paid-back/12` to `15`) also has states not drawn yet: several people to pay
  ("Who to pay", a Pay button each), all settled (neutral card, "All settled · Flat 302") and a long list ("Showing the
  latest 50 expenses.").

## Splitting screens added 2026-11-17

- New: `02-everyday/40` to `50`, `03-getting-paid-back/07`, `04-you/07` and `08`.
- Changed in place: `01-onboarding/03` (UPI ID field), `02-everyday/25` (the owner is shown), `03-getting-paid-back/05`
  (a link as long as a real one), `04-you/02` and `03` (UPI ID field, delete copy with "Former member").
- Owner label: the owner's Setting Row in Group settings has a Tag (Tone=Brand, "Owner") where Choose people rows have
  the switch. The tree lists it under `nested` as `Tag`.
- Group page banners reuse the Home offline banner frame: `Joined banner` (`color/accent/yellow-soft`, with a
  Secondary Medium "Undo" button) and `Undone banner` (`color/bg/surface`, no button).
- A change the server refused: the row is Expense Row `Kind=Review` with Meta "Not saved", then a note and the
  Try again (Secondary Medium) and Dismiss (Ghost Medium) buttons. When trying again would be refused too, Dismiss
  only (`02-everyday/114` to `118`).
- Confirm dialogs have a `Body` text under the title: style Body/M, `color/text/secondary`, centred.

## tokens.json and typography.json

- `primitives`: raw palette, name to `#RRGGBB` (for example `green/400`). The semantic colours point at these.
- `color`: semantic colours. `dark` / `light` are the final values; `darkRef` / `lightRef` name the primitive each
  theme points at (`null` would mean a raw value). These names (`color/bg/canvas`) are what the trees refer to.
  `color/google/*` are raw values (refs `null`) taken from Google's sign-in branding guidelines for the
  "Continue with Google" button; do not change them. The four-colour G logo in that button is the one place a
  tree has raw `#RRGGBB` fills: it is Google's brand mark, not a theme colour.
- `size`: numbers in dp, `space/*` for gaps and padding, `radius/*` for corners (`radius/full` = 999, a pill).
- `effects`: the `Edge/*` styles, each a hard drop shadow (x 0, y 5, blur 0): the solid edge under buttons and cards.
  `color` is the dark value; take the per-theme colour from the token in `boundVariables.color`.
- Text styles: `lineHeight` is in px; `letterSpacing` is a percent of the font size (em = value / 100); `textCase:
  "UPPER"` means capitals. Fonts: Bricolage Grotesque (Bold, ExtraBold), DM Sans (Regular, Medium, SemiBold, Bold).
- No local paint styles. `UI/Status` (Status Bar clock) is a library style, not in `typography.json`: Archivo SemiBold 15 / 18.

## Keys in the dumped trees

- Layers that are hidden in Figma are left out, and a key appears only when it applies.
- `t` node type (`FRAME`, `TEXT`, `INSTANCE`, ...); `n` layer name; `x`, `y` position inside the parent (whole px);
  `w`, `h` size (to 0.1 px); `op` opacity 0 to 1, only when below 1; `rot` rotation in degrees, only when rotated.
- `lay` auto layout direction, `row` or `col`. Without it, children are placed by their `x` / `y`.
- `gap` space between children; `gapVar` the `size` token bound to that gap (for example `space/32`);
  `pad` padding as `[top, right, bottom, left]`.
- `main`, `cross` alignment along and across the layout direction (`MIN`, `CENTER`, `MAX`, `SPACE_BETWEEN`, `BASELINE`).
- `wrap` true when children wrap onto new lines (`crossGap` is then the space between lines);
  `abs` true when the layer ignores its parent's auto layout and sits at `x` / `y`.
- `size` `[horizontal, vertical]` sizing, each `FIXED`, `HUG` (fit content) or `FILL` (fill parent).
- `r` corner radius, or `[topLeft, topRight, bottomRight, bottomLeft]`; `clip` true when the frame clips its content.
- `fill`, `stroke` lists of visible paints: a colour token name, or `#RRGGBB` when no token is bound. A trailing
  `@NN` is NN percent opacity. Gradients read `GRADIENT_LINEAR(#stop,#stop@NN)`; other paints show their type (`IMAGE`).
- `sw` stroke weight, or `[top, right, bottom, left]`; `dash` the dash pattern.
- `fx` effects, for example `DROP_SHADOW(0,5,0,color/accent/pink-edge)` = (x, y, blur, colour), where the colour is
  a token name or `#RRGGBB@NN` (NN percent alpha). Blurs read `LAYER_BLUR(radius)`.
- `text` the string; `style` its text style name (see `typography.json`); `font` is `Family Style Size` when the text
  has no style; `align` horizontal alignment when not left; `textCase` when not original.
- `segs` for text with more than one colour: the runs, each `{ text, fill }`.
- `comp` the component an instance comes from; `variant` its variant, for example `Style=Primary, Size=Large, State=Default`.
- `props` the instance's other properties (text, on/off, swapped icon), for example `{ "Label": "Not now" }`.
- `texts` visible text layers inside the instance (`n`, `text`, `style` or `font`, `fill`).
- `nested` visible instances inside it (`n`, `w`, `h`, `comp`, `variant`, `props`; the insides of icons are skipped);
  `hidden` names of layers switched off inside this instance.
- `c` child nodes, in layer order (which is also the auto layout order). In screen files instances have no `c`:
  look the component up in `components/`, whose files use `dumpDeep` and do expand instances.
