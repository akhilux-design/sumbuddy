#!/usr/bin/env python3
"""Generates app/src/main/res/drawable/ic_currency_<code>.xml from design/icons/currency/<code>.svg: the official signs
of currencies that no font has yet (design/icons/README.md, "Currency signs"). One colour, written in white, tinted by
the app. Each is 24 high and as wide as its shape.

Run from the project root after changing a sign:
    python3 design/tools/gen_currency_signs.py
"""
import pathlib
import xml.etree.ElementTree as ET

root = pathlib.Path(__file__).resolve().parents[2]
out = root / "app/src/main/res/drawable"
svg = "{http://www.w3.org/2000/svg}"

for source in sorted((root / "design/icons/currency").glob("*.svg")):
    tree = ET.parse(source).getroot()
    x, y, width, height = (float(n) for n in tree.attrib["viewBox"].split())
    shapes = [e for e in tree.iter() if e is not tree]
    if (x, y) != (0, 0) or any(e.tag != svg + "path" or set(e.attrib) != {"fill", "d"} for e in shapes):
        raise SystemExit(f"{source.name}: only plain filled paths in a viewBox from 0 0")
    paths = "".join(f'  <path\n      android:pathData="{e.attrib["d"]}"\n      android:fillColor="#FFFFFFFF"/>\n' for e in shapes)
    target = out / f"ic_currency_{source.stem}.xml"
    target.write_text(
        f"<!-- Generated from design/icons/currency/{source.name} by design/tools/gen_currency_signs.py. Do not edit. -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:width="{24 * width / height:.2f}dp"\n    android:height="24dp"\n'
        f'    android:viewportWidth="{width:g}"\n    android:viewportHeight="{height:g}">\n{paths}</vector>\n'
    )
    print("wrote", target.relative_to(root))
