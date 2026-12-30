# SumBuddy privacy policy

Last updated: 30 December 2026

SumBuddy is a free, open-source Android app that tracks your monthly spending from the bank and UPI SMS on your
phone, and lets you split shared expenses with friends and family. It is made and run by its maintainer, akhilux
(<https://github.com/akhilux-design>, akhilu.design@gmail.com). This policy says what the app and its server do with your information. The
code that does all of this is public in this repository, so every statement here can be checked.

**In short:** your SMS, and the notifications the app reads if you turn that on, never leave your phone. Nothing about
you is sent to the SumBuddy server unless you sign in to split. Unless you turn it off, the app asks GitHub once a day
whether a new version exists; that request carries nothing about you beyond what any web request does (your IP
address). No ads, and the app collects no analytics of its own. If you use "Fill in from a photo", Google's ML Kit
reads the photo on your phone. From the first time you tap it, ML Kit sends Google usage details, such as your phone
model, never the photo or what it shows. Push messages for groups use Google's Firebase Cloud Messaging, only after
you sign in. Your data is never sold.

## 1. On your phone

- **SMS.** With your permission, SumBuddy reads the SMS on your phone and the new ones that arrive, to find payments
  and card bills. This happens on the phone only. SMS text and senders are never uploaded, never sent to us or to
  anyone else, and never written to logs. You choose during set-up how far back to read, and you can refuse the SMS
  permission and add expenses by hand instead.
- **Payment notifications (optional, off unless you turn them on).** If you turn on You > Payment notifications and
  give SumBuddy Android's notification access, the app looks at new notifications from a fixed list of apps, on the
  phone only, to find payments: Gmail and Outlook (for bank alert emails), Google Pay, PhonePe, Paytm, BHIM, Amazon
  and CRED, and the apps of ICICI Bank, HDFC Bank, SBI, Kotak and Axis Bank. You > Payment notifications shows the
  ones found on your phone, and the whole list is in the code. Of a notification from any other app, SumBuddy looks
  only at which app it came from, and skips it. From Gmail and Outlook it looks at each new email notification, on the
  phone, only to tell whether it is a bank alert about a payment. For a payment it finds, the app keeps the amount and
  currency, whether money went out or came in, who it was paid to or came from (and their UPI ID when it is shown),
  how it was paid and which of your accounts it was when it can tell, the time, the app's name, and the reference
  number when there is one. For every notification it looks at from a listed app, it also keeps the app's name, the
  time and short codes worked out from the notification, so the same one is not read twice. The notification's text is
  never stored, never written to logs and never sent anywhere; a notification it cannot read is only counted. A
  payment found this way is then treated like one found in an SMS: section 3 says when a payment is shared. It reads
  only notifications that arrive after you turn it on. Turn it off, or turn off one app, in You > Payment
  notifications; take the access away in Android's settings.
- **What the app keeps.** The payments it found, your categories and notes, accounts and cards named in the SMS,
  card bills, and your rules (for example "Swiggy is always Food"). It also keeps the text and sender of each SMS a
  payment came from, so you can see the original message (never the text of a notification), and of each SMS it could
  not read, so you can fix it in Needs review. For any other SMS it looks at, it keeps the sender, the time and what
  reading it gave (for example "a card bill" or "not a payment"), never the text, so the same one is not read twice.
  All of this is stored in the app's private storage on the phone only.
- **Money you lent or borrowed.** When you mark a payment as lent to a friend, mark money that came in as borrowed
  from a friend, mark a payment as giving a friend back what you borrowed, or add a loan by hand, the app keeps the
  friend's name (one you type, the name in the message about the money, or the name of a friend from your groups), the
  amount, the date, your note and what has been paid back. For a friend you pick from your groups it also keeps the
  account id or phone number the group knows them by, so they keep the same colour and are recognised in your groups;
  this stays after you sign out, while you have a loan with that friend. This list is stored on the phone only. It is
  never sent to the SumBuddy server, signed in or not, and your friend is not told and sees nothing. "Remind", for
  money you lent, writes a short message on the phone and hands it to the app you pick in Android's share sheet; it
  leaves the phone only if you send it, and we never receive it. Signing out keeps the list; a friend is forgotten
  when their last loan is deleted; uninstalling the app or "Delete account and data" deletes it all, and it is not
  backed up.
- **Income.** When you add income by hand, or count money that came in as income, the app keeps the amount, the date,
  who it came from, how it came in and its kind (Salary, Pocket money, Gift, Interest or Other income). Money your
  bank's message calls salary counts by itself, and the same details are kept. If you choose "Every time", or tell the
  app not to count or ask about money from someone, it remembers their name and UPI ID for next time. All of this is
  stored on the phone only and never sent to the SumBuddy server, a group, Family or the friends' link.
- **Currencies.** The currencies you add, and the one you are using now, are kept on this phone with your other
  settings. Nothing is converted, and no exchange rates are fetched.
- **Photos (optional).** On Add expense, "Fill in from a photo" lets you take a photo with your camera app or choose
  one from your photos. SumBuddy asks for no camera or storage permission and sees only the one photo you take or
  choose. The photo is read on the phone by Google's ML Kit (section 4) to fill in the amount, what it was for, the
  category and the date, which you check before adding. The photo is never uploaded and never sent to us, your groups
  or Family, and neither the photo nor its text is written to logs. What it fills in is treated like something you
  typed: if you split the expense or mark it Family, the group or your family gets the amount, what it was for (this
  can be the shop's name read from the bill), the category and the date, never the photo. The photo is kept with the
  expense unless you turn off "Keep this photo". A photo you do not keep, or use while "Split this" is on, is deleted
  when the expense is added (for a split, when you leave the page that says it is done), or when the form is closed or
  emptied. If you split an expense later, its kept photo stays on this phone and the group never gets it. If you leave
  Add expense unfinished, its photo stays on this phone with what you typed; it is deleted at the latest the next time
  you open SumBuddy on a later day. A kept photo is saved smaller and without its location, in the app's private
  storage on this phone, and shown only on that expense's page. It is deleted when you remove it, when you delete the
  expense, or with the app's data. It is never in the CSV export and never backed up. Your camera app may save its own
  copy in your gallery; SumBuddy does not control that.
- **Your Google profile picture.** If you sign in with Google and your account has a profile picture, the phone keeps
  the picture's address (from the sign-in or, if you were already signed in when you updated to version 1.0 and the
  phone has no picture, from asking Google again) and a copy of the picture, to show it in your own avatar on this
  phone. They are never stored or used by the SumBuddy server, and never shared with anyone else: the sign-in token
  Google gives, which the server checks, carries the address, but the server reads only your account id and name.
  Other people see the first letter of your name. Both are deleted when you sign out.
- **Export as CSV.** From Statistics you can save the expenses shown as a CSV file in your phone's Downloads, or hand
  it to an app you pick in Android's share sheet. The file is made on the phone and holds each expense's date, payee,
  category, amount and currency, your share, account, whose it is and your note, never the text or sender of an SMS,
  the text of a notification or a photo. It leaves the phone only if you share it; we never receive it.
- **Backups.** Android backup is switched off for SumBuddy, so this data is not copied to Google Drive or another
  phone. Uninstalling the app, or "Delete account and data", deletes it from the phone.
- **Notifications.** If you allow them, the app shows a notification when it finds a payment, when a payment was split
  or settled by itself, when a card bill is due soon, when money that came in looks like a friend paying you back,
  when something changes in your groups, and when a new version of the app is ready. The notification text is written
  on the phone.
- **Update check.** Once a day, while "Check for updates" is on (You > App version), and when you tap "Check now",
  the app downloads one small public file, `latest.json`, from the newest SumBuddy release on GitHub to see whether a
  newer version exists. Nothing about you, your payments or your phone is sent with that request: no account, no
  installation id, no SMS. Only when you tap "Download and install" does the app read `latest.json` and `SHA256SUMS`
  from the release again and download the new version; it is checked against `SHA256SUMS` and then installed by
  Android after it asks you. The switch starts off when another app store (such as Obtainium)
  installed SumBuddy, and you can turn it off at any time. Debug builds never ask GitHub.

## 2. When you sign in (optional)

Sign-in is needed only to split with friends, to share a Family month and to import a group from Splitwise. If you
never sign in, nothing about you is stored on the server.

You sign in with your Google account through Android's Credential Manager. The server checks the token Google gives
and keeps:

- your **Google account id** (a number that identifies the account) and your **name**. Your email address and
  profile picture are never stored on the server (the picture stays on your phone, see section 1);
- the **phone number** and **UPI ID** you choose to add, if any. Your phone number is shown only to people in your
  groups and is never shown on the friends' web page. Your UPI ID is shown to people in your groups and, on the
  friends' web page, to someone who owes you, so they can pay you. It is not checked by us;
- **sessions**: hashed sign-in tokens, so you stay signed in;
- a **count of how much your account used the server** on the last day you used it, so that one account cannot use up
  the free server for everyone. It holds no names, amounts or text, and is deleted with your account;
- a **push token** for each of your phones (at most three), so the server can tell the phone that a group changed.
  It is stored with an **installation id**, a random id the app makes once when it is installed, so the server knows
  which phone a token belongs to.

## 3. What you share, and with whom

The server stores only what you put in a shared place:

- **Groups and splits:** the group's name, its members, and each expense you split: description, category, amount,
  date, who paid and each person's share; and settlements (who paid whom, how much, and how: UPI, cash, or bank
  transfer or other). Everyone in the group sees these. Your own payments that you do not split, mark Family or settle
  up with, the money you lent or borrowed, and your income never leave the phone, and neither do the account, card,
  note, exact time, SMS, notification or photo behind a split. While you are signed in, the app can settle a balance by
  itself: when an SMS, or a notification from a payment app, shows a payment you started with Pay by UPI, or money from
  a friend that is exactly what they owe you. The group then gets who paid whom, the amount, how it was paid, the date
  and a mark that it was matched from a message, never the message. If you chose "Yes, every month" for a payment you
  split, later payments to the same person or shop are split and shared the same way, without asking. A payment read
  from an email always waits for you, and so does one from an app's notification whose wording SumBuddy does not know.
- **Friends without the app:** when you add a friend who does not use SumBuddy, the name and phone number you type, or
  pick from your contacts, are stored and shown to the group. SumBuddy has no contacts permission: Android's contact
  picker gives it only the name and number of the one contact you pick. Their phone number is never shown on the web
  page.
- **Links for friends:** "Remind on WhatsApp" and invites make a link (`https://<link host>/pay/...`). Anyone who has
  the link can open a page with your name, what that friend owes and the expenses behind it, and your UPI ID for Pay
  by UPI. Links expire after 90 days (Family invite links after 7 days) and can be revoked. You send the message from
  your own WhatsApp; SumBuddy does not send it.
- **Family month:** only the payments you mark as Family are shared with your family: description, category, amount,
  date and who paid. Never the note, account, card, SMS, notification, photo or exact time.
- **Import from Splitwise:** the export file you pick is read once on the phone and never saved, logged or uploaded.
  Only the group it holds (names, expenses, amounts, dates and shares) is sent, as for any group you make. Friends'
  phone numbers are not imported.

## 4. Who processes the data

- **Cloudflare** hosts the server (Cloudflare Workers, the D1 database and Durable Objects) and the friends' web page
  (Cloudflare Pages). Their privacy policy: <https://www.cloudflare.com/privacypolicy/>.
- **Google** provides sign-in (Google Identity Services, through Android's Credential Manager) and push messages
  (Firebase Cloud Messaging). Push messages carry only ids (a group id with a version number, or a group id and a member
  id for a reminder), never names, amounts or text; the phone then fetches the change from our server and writes any
  notification itself, so no expense passes through Google. The app sets up the Firebase library itself at start-up,
  with Firebase's automatic start-up and automatic push token switched off, and asks for a push token only while you are
  signed in. The phone then registers a Firebase installation id (Firebase's own, not the app's installation id above)
  with Google and gets the push token through Google Play services. Signing out deletes the token. Firebase Analytics is
  not included in the app. To show your profile picture, the phone downloads it from Google's servers once it has the
  picture's address; Google sees that request, as it sees any request from your phone, and nothing of your SumBuddy
  session is sent with it. If you were already signed in when you updated to version 1.0 and the phone has no picture
  for you, it first asks Google, through Google Play services, for the account you use with SumBuddy on this phone,
  and reads the picture's address from the answer. Google may ask you which account. If Google gives no answer, the
  app asks again when it next starts, three times at most. Nothing of this is sent to the SumBuddy server. Google's
  privacy policy: <https://policies.google.com/privacy>.
- **Google ML Kit** reads a photo when you use "Fill in from a photo". It runs on the phone, through Google Play
  services, which downloads the reader the first time you use it and may update it later. ML Kit may also contact
  Google from time to time for fixes and updates. The photo and the text read from it are not sent to Google. From the
  first time you tap "Fill in from a photo", ML Kit sends Google details about the phone and about how the reader is
  used: the phone's maker and model, its Android version and any special chip it has for this work; the app's name and
  version, and the reader's version; an identifier for the device and one for this installation; when the reader is
  set up, downloaded and used, how long reading took, the format and size of the photo, how big the result was, and
  error codes. Google says it uses them to find problems and to see how ML Kit is used, sends them encrypted and does
  not share them with others. Details: <https://developers.google.com/ml-kit/android-data-disclosure>.

- **GitHub** hosts the app's releases. The daily update check (section 1) and a download you ask for are requests to
  GitHub's servers, which see your IP address as they see any request from your phone; nothing else about you is sent
  with them. GitHub's privacy statement:
  <https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement>.

Nobody else receives your data. We do not sell or rent it, and we do not use it for advertising.

## 5. Logs

The server logs one line per request: the method, the route pattern (for example `/v1/groups/:gid/expenses`, never
the real ids), the status, an error code and how long it took. It never logs names, phone numbers, UPI IDs, amounts,
descriptions, tokens, request or response bodies, or IP addresses. Cloudflare keeps these lines for a few days.

## 6. How long data is kept

- Your account, and the groups you are in, are kept until you delete them.
- Expired or signed-out sessions are deleted 30 days later; expired or revoked links 30 days after they end.
- A deleted group is removed from the database by a daily job, a little at a time.
- That you left or were removed from a group is kept for 90 days, and the ids of your requests for 7 days.

## 7. Deleting your data

- **On the phone:** uninstall the app or, if you are signed in, use "Delete account and data".
- **On the server:** You > Account > "Delete account and data" deletes your account, your name, phone number, UPI ID,
  sessions and push tokens. Groups that only you use are deleted. In groups shared with others, your expenses stay so
  everyone's balances stay right, and your name becomes "Former member". Your Family payments leave the family.
- **Removing someone else's details:** anyone in a group can edit or remove a friend who does not use the app.
  If you were added to a group without using SumBuddy and want your name or number removed, ask anyone in that group,
  or contact us (below).

## 8. Security

Connections to the server use HTTPS. Sign-in tokens are stored hashed on the server and encrypted on the phone with
a key from the Android Keystore. Share links are random, stored hashed and expire. Security problems can be reported
privately: see [SECURITY.md](SECURITY.md).

## 9. Children

SumBuddy is not directed at children.

## 10. Changes

When this policy changes, the new version is published here with a new date. The history of every change is in this
repository.

## 11. Contact

Email **akhilu.design@gmail.com** for any privacy question or request, such as removing your details. You do not
need a GitHub account or the app. You can also open an issue at <https://github.com/akhilux-design/sumbuddy/issues>;
please do not post SMS text, account numbers or other personal details in a public issue. Security problems can be
reported privately as described in [SECURITY.md](SECURITY.md).
