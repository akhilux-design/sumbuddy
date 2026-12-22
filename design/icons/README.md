# Icons

58 icons from the Figma design system (Design System page, block "Icons"; `medical`, `sun`, `moon`, `download`,
`pet`, `gift`, `fuel` and `school` came with 0.3.3; `half`, for a loan that is part repaid, came with
0.4.0 and is on the Design System page since the merge of 5 Dec 2026), each in two styles:

New in 1.0.0, on the Figma page `v1.0.0` (Group/01 New components and icons) until 1.0.0 is merged into the Design
System page: `camera` (Fill in from a photo, part F) and `coins` (other currencies, part G). Both are converted to
drawables like the rest (`ic_camera_line`, `ic_camera_3d`, `ic_coins_line`, `ic_coins_3d`) and are in the names below.

| Style | SVG source | Android drawable | Size | Colour |
|---|---|---|---|---|
| Line | `svg/<name>_line.svg` | `app/src/main/res/drawable/ic_<name>_line.xml` | 24dp | White, tinted in code |
| 3D | `svg/<name>_3d.svg` | `app/src/main/res/drawable/ic_<name>_3d.xml` | 32dp | Fixed gradients, never tinted |

`<name>` is the Figma name after `Icon/`, with `-` replaced by `_` (`Icon/check-circle` is `check_circle`).
In Kotlin each icon is an entry of `AppIcon` (`AppIcon.CheckCircle`), generated from the drawables.

Rows, tiles and empty states use the 3D style (`ArtIcon`). The bottom bar and top bars use the line style.
The line icons, the bottom bar icons and the back arrow are based on Feather (https://feathericons.com, MIT
licence, Copyright (c) 2013-2023 Cole Bemis); `pet`, `fuel` and `school` are drawn on Lucide shapes (https://lucide.dev,
ISC licence, a fork of Feather). The notices are in `THIRD_PARTY_NOTICES.md`.
`pet`, `gift`, `fuel` and `school` are offered only to categories of your own (`CustomCategoryIcons`).
The bottom bar and back arrow have their own drawables (`ic_nav_home`, `ic_nav_groups`, `ic_nav_activity`,
`ic_nav_you`, `ic_back`), taken from the Bottom Nav and Top Bar components.
The launcher icon and the notifications' small icon (`ic_notification`) are the logo, not icons: their sources are in
`design/brand/` (see its README). Every notification uses the small icon with the brand colour (`appLook` in
`ui/theme/NotificationLook.kt`).

## Names

alert, bag, ban, bank, bell, bell_off, box, calculator, calendar, camera, car, card, cart, cash, chart, check,
check_circle, clock, coins, copy, download, edit, eye, eye_off, file, film, folder, food, fuel, gift, half, heart, help,
home, link, lock, logout, mail, medical, message, moon, pet, phone, plane, plus, pointer, receipt, repeat, school,
search, sparkle, split, sprout, sun, target, trash, user, user_plus, users, wifi_off

## Currency signs

`currency/aed.svg`, `sar.svg` and `omr.svg` are the official signs of the UAE dirham (Unicode U+20C3), the Saudi riyal
(U+20C1) and the Omani rial (U+20C4). They are not icons: no font has them yet, so the app draws them on currency tiles
(`DrawnCurrencySign`; amounts keep the code, "AED 1,240"). One colour, tinted in code, each with its own proportions.
In Figma: `Currency Sign`, page `v1.0.0`, Group/01. After changing one:

```bash
python3 design/tools/gen_currency_signs.py
```

The central bank of the UAE asks for at least 12 px in height, a clear space of a third of the height on every side, and
the shape unchanged; `CurrencySignImage` keeps the first two at every text size, for all three signs. Its guide also
says (page 11): "Never use the currency symbol and 'AED' together — use one or the other, not both." The app reads that
as a rule for amounts, and no amount carries the sign; the chip and the rows are labels that name the currency, where
the sign is new and the code is what tells people which it is (build/keep/v1.0.0/questions.md OW-4). Where the signs
come from: `THIRD_PARTY_NOTICES.md`.

## Updating icons

1. Export the changed icons from Figma as SVG into `svg/` with the names above.
2. Convert them (uses Google's own SVG converter, the one behind Android Studio's Vector Asset import):

```bash
cd design/tools/svg2vd && JAVA_HOME=/opt/homebrew/opt/openjdk@21 gradle run
```

3. Regenerate the Kotlin list:

```bash
python3 design/tools/gen_icons.py
```

The converter fails loudly if an icon would not survive the conversion. It keeps elliptical radial
gradients (which Android draws only as circles) by drawing the circle inside a squashed group.
