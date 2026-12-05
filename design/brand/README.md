# Logo: Pocket Pal

A green jeans back pocket that smiles (two eyes, a smile) with a gold coin peeking out. Designed by akhilux in Figma;
picked on 5 Dec 2026. Source of truth: Figma file "SumBuddy - Research & Design", page "Logo exploration" (`991:2`),
frame "Shortlist 1 · Pocket Pal" (`1037:160064`). Every file here is exported from that frame; do not draw the logo
anywhere else. The logo is not an icon of the app's icon set (`design/icons`), so it lives here.

| File | Figma source | What it is |
|---|---|---|
| `mark-colour-dark.svg` | `SumBuddy mark · Colour` (`1037:160091`), Dark mode | The mark in colour on dark: pocket `color/brand/primary` and edge `color/brand/edge` (dark), coin `yellow/400` with a `yellow/800` rim, face `neutral/950` |
| `mark-colour-light.svg` | the same component in Light mode (`1037:160117`) | The mark in colour on light (the light theme's brand green and edge) |
| `mark-one-colour.svg` | `SumBuddy mark · One colour` (`1037:160097`) | One colour (black here; white on dark): the face and the hem cut out, the coin a disc apart from the pocket |
| `mark-detail.svg` | `SumBuddy mark · Detail` (`1037:160107`) | The colour mark with stitches and rivets, for 128 px and up only |
| `app-icon-foreground.svg` | the colour mark on "108 dp · 72 shown · 66 safe" (`1039:13819`) | Launcher icon foreground: 108 dp canvas, the mark 52 dp wide at (28, 28), inside the 66 dp safe circle; strokes outlined |
| `app-icon-monochrome.svg` | the one-colour mark of "Themed (Android 13)" (`1039:13866`), placed as the foreground | Launcher icon monochrome layer (themed icons), white |
| `notification.svg` | the one-colour mark (`1037:160123`), 20 dp wide, centred on 24 dp | The notifications' small icon, white on transparent |
| `favicon-32.png` | the colour mark as "True 32" draws it (`1039:14236`), Dark mode | The favicon of the website and the friends' link page |

The launcher icon's tile is `color/brand/edge` of the light theme (`#0A622D`, `green/800`), in
`app/src/main/res/values/ic_launcher_colors.xml`. The store icon,
`fastlane/metadata/android/en-US/images/icon.png` (512 x 512), is the "Soft 3D · clay" app icon (`1039:13861`) as a
full square, rendered by Figma; the website's `app-icon.png` and `apple-touch-icon.png` are made from it
(`node scripts/site-assets.mjs`). The clay version has soft shadows a vector drawable cannot draw, so the launcher uses
the flat mark.

## Updating

1. Change the logo in Figma, then export the nodes above as SVG. For the three files the app uses, export a copy
   placed on its canvas (108 x 108 or 24 x 24) with every stroke outlined; delete the copy afterwards.
2. Convert them (Google's SVG converter, as for the icons):

```bash
cd design/tools/svg2vd && JAVA_HOME=/opt/homebrew/opt/openjdk@21 gradle run -Pbrand
```

   It writes `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml` and `ic_notification.xml` in
   `app/src/main/res/drawable` and fails if a stroke, a gradient or a second colour (in the one-colour files) survives.
3. Rebuild the website's icons with `node scripts/site-assets.mjs`; the friends' page copies `favicon-32.png` when it
   is built (`server/web/build.mjs`).

Never add the logo to the Google sign-in Branding page: any Branding change needs a new Google review.
