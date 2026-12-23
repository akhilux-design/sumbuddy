# SumBuddy

SumBuddy adds up your month for you. It reads the bank and UPI SMS already on your Android phone, finds the
payments in them, and asks you to add, split or ignore each one. Your SMS never leave the phone.

- **Your month, without typing.** Spending by category for this month or any month before, and card bills: what is due,
  what friends owe you of it, and a reminder 3 days before.
- **Private.** SMS, photos, and payment notifications if you turn them on, are read on the phone. No ads, and the app
  collects no analytics of its own; photo reading uses Google's ML Kit, which sends Google usage details, never the
  photo. Push messages for groups use Google's Firebase Cloud Messaging, only after you sign in.
- **Free and open source** (GPL-3.0-or-later). No subscription and no paid features.
- **Split with friends.** Groups, who owes whom, settle up by UPI, cash or bank transfer, and a WhatsApp link for
  friends who don't have the app.
- **Family month.** Share one monthly total with your partner, with no owing between you.
- **Income.** Add salary or pocket money, or count money that came in; Home shows it beside your spending. Kept on
  your phone only.
- **Money lent and borrowed.** Mark a payment as lent, or money that came in as borrowed from a friend; lending and
  paying back stay out of your spending. One list shows what is still to come back and still to give back. Kept on
  your phone only.
- **Fill in from a photo.** Take a photo of a bill or price tag, and the amount, what it was for, the category and the
  date are filled in for you to check. Read on the phone; the photo is kept with the expense, on the phone only,
  unless you turn that off.
- **Quick add and payment notifications.** Open Add expense straight from Quick Settings, or by touching and holding
  the app icon. As an experiment, SumBuddy can also find payments in bank emails and in notifications from payment and
  bank apps (off unless you turn it on).
- **Import from Splitwise.** Bring a group across from a Splitwise export file.

Made for India: rupees, Indian banks and UPI. Spending in other currencies too, kept apart. Android 8.0 or later.

## Screenshots

| Home | Review payments | Statistics | A card bill |
|---|---|---|---|
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="200" alt="Home with spending and income, and a payment picked up"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="200" alt="Review payments, one card at a time"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="200" alt="Statistics for this month by category"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="200" alt="A card bill with who owes what"> |
| **Month** | **Group** | **Family month** | **Import from Splitwise** |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="200" alt="Your month with spending, income and categories"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="200" alt="A group page with balances"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.png" width="200" alt="Family month on Home"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.png" width="200" alt="Import a group from Splitwise"> |

The screenshots use the app's made-up sample data.

## Download

- **Latest APK:** <https://github.com/akhilux-design/sumbuddy/releases/latest/download/sumbuddy.apk>
- **All releases and notes:** <https://github.com/akhilux-design/sumbuddy/releases>
- **[Obtainium](https://github.com/ImranR98/Obtainium)** (installs and updates apps straight from GitHub): Add App,
  paste `https://github.com/akhilux-design/sumbuddy`, then Add. Each release carries two APKs with the same content
  (`sumbuddy.apk` and `sumbuddy-<version>.apk`); if Obtainium asks, either one is fine.
- **[Orion Store](https://github.com/RookieEnough/Orion-Store):** listed since 25 Nov 2026, under Productivity. Search for
  SumBuddy in the app. Orion installs the same signed APK from these GitHub releases, so it updates with them. Orion may
  call it a "debug build" because of the certificate's name; the key is private ([`docs/releasing.md`](docs/releasing.md)).
- **F-Droid:** later. F-Droid's main repository does not allow Google Play services or Firebase, which SumBuddy uses
  for sign-in, push and reading photos, so it needs a separate build without them (`docs/publishing.md`).

SumBuddy is not on Google Play. From 0.3.3 the app tells you when a new version is out and can download and install it
itself (You > App version), after checking the file against `SHA256SUMS`; Android asks you before it installs. If
Obtainium or Orion installed it, they bring the updates and the app's own check starts off.

### Installing an APK safely

1. Download only from the links above (GitHub, `github.com/akhilux-design/sumbuddy`), or let Obtainium do it.
2. Open the file. Android asks once to let your browser or file manager "install unknown apps": allow it for that one
   app, and turn it off again afterwards if you like (Settings > Apps > Special app access > Install unknown apps).
3. On Android 13 and later, Android locks some settings for an app installed from a downloaded file: notification
   access, and on Android 15 and later SMS access too. When SumBuddy asks for one, Android may say "Restricted
   setting" or "App was denied access". Then open Settings > Apps > SumBuddy, tap the three dots (⋮) at the top right,
   then Allow restricted settings (Android shows this item only after that message), confirm, and go back to SumBuddy;
   the app shows these steps when it happens. Installs through Obtainium are usually not locked this way.
4. Updates install over the old version only when they are signed with the same key, so a tampered APK cannot
   replace SumBuddy quietly. To check a download yourself, compare its SHA-256 with `SHA256SUMS` on the release page,
   or compare the signing certificate with the fingerprint in [`docs/releasing.md`](docs/releasing.md) (for example
   with the AppVerifier app, or `apksigner verify --print-certs sumbuddy.apk`).
5. Play Protect may warn about an app it has not seen before. That is expected for apps from outside Google Play.

## What it reads, and what never leaves your phone

| | Stays on your phone | Goes to the SumBuddy server |
|---|---|---|
| SMS text and senders | Always. Read on the phone; the app's database keeps the SMS behind each payment and those in Needs review, and for any other SMS the sender, the time and the result (for example "not a payment"), never the text; never in logs, never uploaded. | Never |
| Notifications of the listed apps (only if you turn on Payment notifications) | Read on the phone. Of a payment the app keeps the amount, who, when, how it was paid, the app and the reference number, never the text; of every notification it looks at, the app, the time and short codes so it is not read twice. Never in logs. | Never. A payment found this way is treated like any other payment below. |
| Your own payments that you do not split, mark Family or settle up with, and your accounts, cards, card bills and notes | Always | Never |
| Money you lent or borrowed: the friend's name, amounts, dates, notes and what was paid back | Always (a reminder leaves only if you send it) | Never, signed in or not |
| Income you add or count: amounts, who it came from, its kind | Always | Never, signed in or not |
| A photo you fill an expense from | Read on the phone. Kept with the expense unless you turn off "Keep this photo" (saved smaller, without location, deleted with the expense); a photo used while "Split this" is on is not kept. Google's ML Kit sends Google usage details, never the photo. | Never the photo. What it filled in goes only if you split the expense or mark it Family. |
| An expense you split or mark Family, and a settle-up | Yes | Only that expense: description, category, amount, date, who paid and the shares. For a settle-up: who paid whom, how much, how and when, and a mark if it was matched from a message |
| Your name, and the phone number and UPI ID you choose to add | Yes | Yes, after you sign in, to show to people in your groups |
| A Splitwise export file | Read once, never saved | Only the group it holds (names, expenses, amounts, dates), as for any group |

- **Permissions:** read and receive SMS (to find payments; you can say no and add expenses by hand), notifications (to
  tell you about a new payment, or money that looks like a friend paying you back), notification access (optional,
  given in Android's settings, to find payments in bank emails, payment apps and bank apps), internet (for sign-in,
  splitting, Family and Import from Splitwise, a daily check for a new version on GitHub, and the usage details
  Google's ML Kit sends from the first time you tap Fill in from a photo) and installing an update you chose to
  download. The full list, with the ones the libraries add, is under [Permissions](#permissions).
- **Without signing in** SumBuddy is a tracker that works offline (reading a photo needs internet once, to set up),
  and nothing about you is stored on the server.
- **Sign-in is only for splitting, Family and Import from Splitwise**, with your Google account. The server keeps
  your Google account id and name, never your email or picture.
- Backups to Google Drive are switched off, so your data stays in the app on this phone. Uninstalling deletes it.
- You > Account > "Delete account and data" removes your account from the server and the data on this phone.

The full policy is in [PRIVACY.md](PRIVACY.md).

### Permissions

Every permission in the release APK's merged manifest:

| Permission | Added by | Why |
|---|---|---|
| `READ_SMS` | the app | Reads the bank and UPI SMS already on the phone to find payments, on the phone only. Optional: say no and add expenses by hand. |
| `RECEIVE_SMS` | the app | Reads a new bank SMS when it arrives, to show "Payment detected". Optional, as above. |
| `POST_NOTIFICATIONS` | the app | Notifications for a payment found, or split or settled by itself, for a card bill due soon, for money that came in and looks like a friend paying you back, for changes in your groups and for a new version (asked for on Android 13 and later). |
| `INTERNET` | the app | For sign-in, splitting, Family and Import from Splitwise (the SumBuddy server, Google sign-in and push), a daily check for a new version on GitHub that sends nothing about you (turn it off in You > App version), and, from the first time you tap Fill in from a photo, the usage details Google's ML Kit sends to Google (never the photo). |
| `REQUEST_INSTALL_PACKAGES` | the app | Installs a SumBuddy update you chose to download, after it matches `SHA256SUMS`; Android asks you first, and asks once to allow it in "Install unknown apps". |
| `ACCESS_NETWORK_STATE` | the app (also WorkManager, Firebase Messaging) | Syncs groups only when there is a network, shows when you are offline, and tells whether the photo reader can be downloaded. |
| `WAKE_LOCK` | WorkManager, Firebase Messaging | Keeps the phone awake for the moment background work runs: reading a new SMS, a group sync, a push message. |
| `RECEIVE_BOOT_COMPLETED` | WorkManager | Puts waiting background work (an SMS still to read, the 12-hour group sync) back in the queue after a restart. |
| `FOREGROUND_SERVICE` | WorkManager | On Android 11 and older, urgent background work (reading SMS, an update you chose to download) runs as a short foreground service with a quiet notification that shows no message content. |
| `com.google.android.c2dm.permission.RECEIVE` | Firebase Cloud Messaging | Receives push messages ("group X changed") through Google Play services, only after you sign in. |
| `com.akhilux.xpense.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | AndroidX Core | The app's own signature permission, which keeps its internal broadcast receivers private on older Android versions. No other app can hold it. |

The Credential Manager library would also add `USE_BIOMETRIC` and `USE_FINGERPRINT` (for passkeys). SumBuddy signs
in with Google only, so `app/src/main/AndroidManifest.xml` removes both.

Fill in from a photo needs no permission: your camera app takes the photo, and Android's photo picker hands over only
the one you choose.

Two services Android binds to, which are not permissions the app holds: the notification listener
(`BIND_NOTIFICATION_LISTENER_SERVICE`, only after you give notification access) and the Quick Settings tile
(`BIND_QUICK_SETTINGS_TILE`). The manifest's `<queries>` names the apps Payment notifications can read, so the app can
tell which are installed.

## How it works

- **On-device parser** (`parser/`, plain Kotlin): turns an SMS into a payment, a card bill, or "not a payment"
  (OTPs, offers, loyalty points), and a notification from a listed app into a payment, if you turn that on. It has no
  Android or network code and is tested with over a hundred cases of made-up SMS from Indian banks, cards, wallets and
  UPI apps.
- **Photos** are read on the phone with Google's ML Kit (text and labels); the app's own rules then pick out the
  amount, what it was for, the category and the date.
- **The app** (`app/`, Kotlin and Jetpack Compose) stores everything in a local database first and works offline.
  Splits wait in an outbox and sync when there is a network.
- **The server** (`server/`) is a Cloudflare Worker with a D1 database and one Durable Object per group for live
  updates. It holds only what is shared: groups, members, split expenses and settlements. Balances are worked out the
  same way on the phone and the server (`splits/` and `server/test/vectors/`).
- **Push** uses Firebase Cloud Messaging with data-only messages ("group X changed"): the phone syncs and writes the
  notification itself, so no expense passes through Google.
- **The friends' page** (`server/web/`) is the link a friend without the app opens from WhatsApp: their share, the
  expenses behind it, and Pay by UPI. No sign-in and no third-party requests.

## Build from source

You need JDK 21 and the Android SDK (compile SDK 37). Set `JAVA_HOME` and `ANDROID_HOME` (or `local.properties`),
then from the repository root:

```bash
./gradlew :app:assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:installDebug           # onto a connected phone or emulator
```

What a self-built app can do:

- **Tracking works fully**: reading SMS, payment notifications and photos, Home, Review payments, Month, card bills,
  Activity, income, and money lent and borrowed need no server.
- **A self-built app has no push, and cannot sign in to the public server.** Google sign-in works only for an app
  signed with the maintainer's key, and the app's Firebase values (needed for push) are not in this repository.
  Without push the app still syncs when it is opened, over the live connection while it is open, and every 12 hours.
- A **debug** build has its own app id (`com.akhilux.xpense.debug`, version name ending in `-debug`), so it installs
  next to the public app and can never replace it. It talks to a server on your computer (below) and offers "Dev
  sign-in" there, so you can try splitting end to end without any Google set-up.
- A **release** build (`./gradlew :app:assembleRelease`) builds from a clean clone: `gradle.properties` holds the
  public server's address, its Google web client id and the link host, none of them secret. To point it at your own
  server, override them in `~/.gradle/gradle.properties` (see [`docs/server-setup.md`](docs/server-setup.md)). The
  old link host in that file belongs to the public link host only, so your build does not inherit it.
  Without the maintainer's keystore it comes out unsigned.

### Tests

```bash
./gradlew :parser:test :splits:test :splitwise:test :app:testDebugUnitTest
(cd server && npm ci && npm test)
(cd server/web && npm ci && npm test)
```

### Run the server locally

```bash
cd server
npm ci
cp .dev.vars.example .dev.vars        # a local secret only
npm run db:migrate:local
npm run dev                           # http://127.0.0.1:8787
```

The Android emulator reaches it at `http://10.0.2.2:8787`, which is where debug builds look. To put your own server
online on free Cloudflare and Google accounts, follow [`docs/server-setup.md`](docs/server-setup.md).

## Repository map

| Path | What it is |
|---|---|
| `app/` | The Android app (package `com.expenses.app`) |
| `parser/` | SMS and payment notifications to payments, pure Kotlin, no Android dependencies |
| `splits/` | Split rounding and balances, pure Kotlin; same answers as the server |
| `splitwise/` | Reads a Splitwise export (CSV) on the phone |
| `server/` | Cloudflare Worker: sign-in, groups, sync, push |
| `server/web/` | The friends' link page (Cloudflare Pages) |
| `design/spec/` | Exported copy of the Figma design: tokens, components, every screen in dark and light, the flow |
| `design/icons/` | SVG sources of the icons |
| `design/brand/` | The logo (Pocket Pal): its sources and where each one is used |
| `docs/product.md` | Product decisions and version 1 scope |
| `docs/architecture.md`, `docs/server.md` | How the app is built; the server contract |
| `docs/server-setup.md` | Run your own server |
| `docs/releasing.md`, `docs/publishing.md` | How releases are made and where they are listed |
| `fastlane/metadata/` | Store listing text and images (the layout F-Droid and other stores read) |

The design is the source of truth for the screens. `design/spec` is the exported copy of the maintainer's Figma file,
which is private (the Figma link in `docs/product.md` opens only for the maintainer); the export holds everything
needed to build the screens.

## Contributing

Bug reports and ideas are welcome: see [CONTRIBUTING.md](CONTRIBUTING.md). Please never paste real SMS, account
numbers or UPI IDs into an issue. Security problems go privately: [SECURITY.md](SECURITY.md).

## Contact

akhilu.design@gmail.com, for questions, privacy requests (also from people who are not on GitHub) and anything that
should not be in a public issue.

## How this was made

akhilux designed SumBuddy in Figma: what it does, its flows and how every screen looks (`design/spec` is an export of
that file). It was developed by akhilux with Claude Code, an AI coding tool from Anthropic, which wrote most of the
code, tests and documentation. Changes are checked by the automated tests in this repository, by separate AI review
passes, and on an Android emulator against the design. Commits written with Claude carry a "Co-Authored-By: Claude"
line.

## Licence

Copyright (C) 2026 akhilux

SumBuddy is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License
as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version.

SumBuddy is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; without even the implied
warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU General Public License for more details.
The full text is in [LICENSE](LICENSE). SPDX identifier: `GPL-3.0-or-later`.

**Additional permission under GNU GPL version 3 section 7:** If you modify this Program, or any covered work, by
linking or combining it with the Google Play services client libraries, Firebase Cloud Messaging, the Google Identity
Services library (googleid), the Credential Manager Play services module or the Google ML Kit libraries (or modified
versions of those libraries), containing parts covered by the terms of the Android Software Development Kit License or
the ML Kit Terms of Service, the licensors of this Program grant you additional permission to convey the resulting
work.

Fonts, icons and other parts that come from others keep their own licences: see
[THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

SumBuddy is an independent project. It is not affiliated with or endorsed by Splitwise, Google, NPCI or any bank;
their names are used only to say what SumBuddy works with.
