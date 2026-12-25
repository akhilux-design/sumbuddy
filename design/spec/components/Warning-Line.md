# Warning Line

Figma node 1174:96538 (component set, added in 1.0.0). Files: `Warning-Line.json` (full dump), `Warning-Line.png` (both
styles). The dashed frame in the
picture is only Figma's variant container.

**Purpose:** a problem said in words, with the alert icon. Both are `color/text/warning`, so it is never said by colour
alone.

**Properties**
- `Text` (text, default "Needs access in Android")
- `Style`: Line (default), Subtitle

**Copy exactly**
- Line: Body/M with a 20 alert icon, gap 8 (`space/8`). It fills the column above a footer or under a form.
- Subtitle: Caption with a 16 alert icon, gap 4 (`space/4`), in place of the subtitle of a row ("Payment
  notifications" on `04-you/63`).
- The icon is `Icon/alert` (Style=Line) and stays at the top; the text wraps and the line grows.
