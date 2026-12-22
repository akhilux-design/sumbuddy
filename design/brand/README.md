# Logo: Pocket Pal

A green jeans back pocket that smiles (two eyes, a smile) with a gold coin peeking out. Designed by akhilux in Figma;
picked on 5 Dec 2026. Source of truth: Figma file "SumBuddy - Research & Design", page "Logo exploration" (`991:2`),
frame "Shortlist 1 · Pocket Pal" (`1037:160064`), whose marks and lockups now live on the Design System page,
`Section/Logo` (`1059:708`: `Logo/Mark`, `Logo/Lockup`, `Logo/App icon`). Every file here is exported from Figma; do
not draw the logo anywhere else. The logo is not an icon of the app's icon set (`design/icons`), so it lives here.

| File | Figma source | What it is |
|---|---|---|
| `mark-colour-dark.svg` | `Logo/Mark`, Style=Colour (`1037:160091`), Dark mode | The mark in colour on dark: pocket `color/brand/primary` and edge `color/brand/edge` (dark), coin `color/accent/yellow` with a `yellow/800` rim, face `color/text/on-brand`. The website's nav and footer (`assets/site/logo-mark-dark.svg`) |
| `mark-colour-light.svg` | the same component in Light mode (`1037:160117`) | The mark in colour on light (the light theme's brand green and edge). The website in the light theme (`assets/site/logo-mark-light.svg`) |
| `mark-one-colour.svg` | `Logo/Mark`, Style=One colour (`1037:160097`) | One colour (black here; white on dark): the face and the hem cut out, the coin a disc apart from the pocket |
| `mark-detail.svg` | `Logo/Mark`, Style=Detail (`1037:160107`) | The colour mark with stitches and rivets, for 128 px and up only |
| `app-icon-monochrome.svg` | the one-colour mark of "Themed (Android 13)" (`1039:13866`), 52 dp wide at (28, 28) on the 108 dp canvas | Launcher icon monochrome layer (themed icons), white |
| `notification.svg` | the one-colour mark (`1037:160123`), 20 dp wide, centred on 24 dp | The notifications' small icon, white on transparent. The design draws it in each notification's `App badge` (Screens boards) as `Logo/Mark` One colour in `color/text/on-brand`, 11.1 wide in the 20 px badge, as Android shows it (16 dp in a 24 dp circle) |
| `favicon-32.png` | the colour mark as "True 32" draws it (`1039:14236`), Dark mode | The favicon of the website and the friends' link page |

**Launcher icon.** The "Soft 3D · clay" app icon (`1039:13861`; Design System `Logo/App icon`, Style=Clay 3D), as the
owner saw it on the home screen and the splash in Shortlist 1's "In context". Its layers frame "Clay layers"
(`1039:14198`, 450 x 450 = the 108 dp canvas; the icon frame shows its middle 300 = 72 dp) splits into the adaptive
icon's two layers:

- Background, `app/src/main/res/drawable/ic_launcher_background.xml`: the layer "Tile", a vertical gradient
  (#11914A, `color/brand/edge` light #0A622D at 0.55 from `values/ic_launcher_colors.xml`, #063A1C) and a white light
  at the top left (16% to 0, centre (126, 90), radius 225 on 450). Written by hand from Figma's SVG of that layer.
- Foreground, `app/src/main/res/mipmap-*dpi/ic_launcher_foreground.webp` (108, 162, 216, 324, 432 px): every other
  layer (coin, pocket, stitch, rivets, face) with their soft shadows, rendered by Figma per density. The solid shapes
  stay inside the 66 dp safe circle (29.3 dp from the centre at most); only the pocket's soft shadow reaches further.

Welcome's illustration shows the same two layers in a circle of 64 (1.0.0, `design/spec/v1.0.0` H 239;
`RoundAppIcon` in `WelcomeScreen.kt`), so it follows the launcher icon with no export of its own.

The flat mark on the tile (Style=Flat) is not used by the app. The store icon,
`fastlane/metadata/android/en-US/images/icon.png` (512 x 512), is the same clay icon as a full square (Figma renders
`1039:13861` at 512/300 without the corner radius; the stores round it); the website's `apple-touch-icon.png` is made
from it (`node scripts/site-assets.mjs`).

**Figma file cover.** The page "Cover" (`582:61398`) is a picture of tilted phones (made from
`build/keep/portfolio/cover-src/cover-dark.html`); an instance of `Logo/App icon` Clay 3D (`1126:2`) sits on it where
the old rupee icon was drawn.

**Website.** The nav and the footer show the Horizontal lockup (`Logo/Lockup`, `1047:1152`) as the Website page draws
it: the mark (`assets/site/logo-mark-*.svg`, one per theme) and "SumBuddy" in Bricolage Grotesque ExtraBold, scaled
0.38 (phone nav), 0.42 (desktop nav) and 0.3048 (footer); see `.brandmark` in `assets/site/site.css`.

## Updating

1. Change the logo in Figma (Design System, `Section/Logo`), then export the nodes above as SVG. For the two vector
   files the app uses, export a copy placed on its canvas (108 x 108 or 24 x 24) with every stroke outlined; delete
   the copy afterwards. Convert them (Google's SVG converter, as for the icons):

```bash
cd design/tools/svg2vd && JAVA_HOME=/opt/homebrew/opt/openjdk@21 gradle run -Pbrand
```

   It writes `ic_launcher_monochrome.xml` and `ic_notification.xml` in `app/src/main/res/drawable` and fails if a
   stroke, a gradient or a second colour survives.
2. The clay foreground: Figma's exports come out on an opaque backdrop, so duplicate "Clay layers", hide "Tile", and
   export the copy at scale 0.24, 0.36, 0.48, 0.72 and 0.96 twice, once with the frame filled black and once white,
   as `black-108.png`, `white-108.png` ... `black-432.png`, `white-432.png`. Delete the copy. Then
   `python3 design/tools/launcher-foreground.py <that folder>` recovers the transparency and writes the five WebPs.
   If the tile changes, edit `ic_launcher_background.xml` from the SVG of "Tile".
3. Rebuild the website's icons with `node scripts/site-assets.mjs`; the friends' page copies `favicon-32.png` when it
   is built (`server/web/build.mjs`).

Never add the logo to the Google sign-in Branding page: any Branding change needs a new Google review.
