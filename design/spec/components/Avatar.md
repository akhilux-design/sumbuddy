# Avatar

Figma node 20:63. Files: `Avatar.json` (full dump), `Avatar.png` (all colours, and the photo). The dashed frame in the picture is only Figma's variant container.

**Purpose:** a round avatar showing one initial letter on a coloured circle.

**Properties**
- `Initial` (text, default "R")
- `Color`: Green (default), Yellow, Pink, Purple, Blue, Orange
- `Type`: Initial (default), Photo (added in 0.3.3; one variant, `Color=Purple, Type=Photo`)

**Structure:** a fixed 40 x 40 frame with the initial centred both ways. No inner frames.

**Copy exactly**
- Size 40 x 40, fixed. Corner radius 999 (circle). No padding.
- Initial: text style `Title` (22 high), colour `color/text/on-brand` in every variant.
- No stroke and no shadow.

**Which colour** (a note under the component on the Design System page)
- The person is always Purple.
- Other people take Green, Pink, Blue, Orange, Yellow, then Green again, in the order they first appear (groups
  oldest first, members in stored order).
- Named groups take Green, Yellow, Blue, Pink, Orange, then Green again, oldest first.
- A split with one friend takes that friend's colour.

**Fill per colour**
- Green: `color/brand/primary`
- Yellow: `color/accent/yellow`
- Pink: `color/accent/pink`
- Purple: `color/accent/purple`
- Blue: `color/accent/blue`
- Orange: `color/accent/orange`

## Photo (added in 0.3.3)
- `Type=Photo` is the person's own Google picture, only on their own phone: the You profile row, the Home greeting,
  Account and the person's own row in Split it, Family month and Statistics. Other people always see the initial, and no
  picture address goes to the server.
- It is always `Color=Purple` (the colour rule: the person is Purple). The picture fills the circle, with a 1.5 ring in
  `color/border/subtle`. In Figma the portrait is an illustration standing in for the Google picture (its fills are raw
  `#RRGGBB`, like the Google logo's: it is a picture, not a theme colour).
- While the picture loads, when there is none or when it cannot load, `Type=Initial` is shown.
- Drawn at the size of the place it sits in: 56 on You (`04-you/23`), 44 in a Share Row on Statistics
  (`02-everyday/223`), 40 elsewhere (`02-everyday/148`, `186`, `04-you/32`, `06-family/31`). The note under the
  component on the Design System page adds: "Your own avatar shows your Google picture on your phone (Type=Photo)".
- Every other avatar on the screens is `Type=Initial` (the trees name it in `variant`).
