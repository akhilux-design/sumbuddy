# Icons

58 icons from the Figma design system (Design System page, block "Icons"; `medical`, `sun`, `moon`, `download`,
`pet`, `gift`, `fuel` and `school` came with 0.3.3; `half`, for a loan that is part repaid, came with
0.4.0 and is on the Design System page since the merge of 5 Dec 2026), each in two styles:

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
The notifications' small icon, `ic_notification`, is the "₹" of the design's App badge (02-everyday/04: the
glyph in DM Sans Medium, the Caption font), drawn from the font's outline, white on transparent, 24dp. Every
notification uses it with the brand colour (`appLook` in `ui/theme/NotificationLook.kt`).

## Names

alert, bag, ban, bank, bell, bell_off, box, calculator, calendar, car, card, cart, cash, chart, check, check_circle,
clock, copy, download, edit, eye, eye_off, file, film, folder, food, fuel, gift, half, heart, help, home, link, lock,
logout, mail, medical, message, moon, pet, phone, plane, plus, pointer, receipt, repeat, school, search, sparkle, split,
sprout, sun, target, trash, user, user_plus, users, wifi_off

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
