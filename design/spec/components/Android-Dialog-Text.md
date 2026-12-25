# Android Dialog/Text

Figma node 1175:97115 (single component, added in 1.0.0). Files: `Android-Dialog-Text.json` (full dump),
`Android-Dialog-Text.png`.

**Purpose:** Android's own dialog with text buttons, drawn in our tokens for the flow. **Not built by the app:** Android
shows it. Used for "App was denied access to SMS" (`01-onboarding/19`) and "App was denied access" (`04-you/100`), both
with the lock (`Icon/lock`, Style=3D) and one button, "Close". The default words below are on no screen.

**Properties**
- `Title` (text, default "Restricted setting"), `Body` (text), `Show body` (on/off, default on)
- `Show icon` (on/off, default off), `Icon` (instance swap)
- `Button 1` (text, default "OK"; the main one, at the right), `Button 2` (text, default "Learn more"), `Show button 2`
  (on/off, default off)

**As drawn**
- 328 wide, column, padding 24, gap 16, radius 32, fill `color/bg/surface-raised`. Title in style Title, body in Body/M
  `color/text/secondary`, buttons in style Button, `color/text/brand`, each at least 48 x 48, at the end of the row.
- The real dialog follows the phone's Android version and maker, so it may look different.
