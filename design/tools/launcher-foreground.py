#!/usr/bin/env python3
"""Writes the launcher icon's clay foreground (app/src/main/res/mipmap-*dpi/ic_launcher_foreground.webp).

Figma's exports of the clay layers come out on an opaque backdrop, so the foreground is exported twice per density,
once on black and once on white (design/brand/README.md, "Updating"), and the transparency is recovered here:
over black a pixel is a*F, over white a*F + (1 - a)*255, so a = 1 - (white - black)/255 and F = black/a. Every layer
of the clay icon uses the normal blend mode, so this gives back exactly what Figma draws over the tile.

    python3 design/tools/launcher-foreground.py <dir>

<dir> holds black-108.png, white-108.png, ... black-432.png, white-432.png (108dp at mdpi to xxxhdpi). Needs Pillow
(pip install pillow) and cwebp (Homebrew: brew install webp); the files are written as lossless WebP.
"""
import os
import subprocess
import sys
import tempfile

from PIL import Image

DENSITIES = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}
REPO = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", ".."))


def unblend(black_path, white_path, size):
    black = Image.open(black_path).convert("RGB")
    white = Image.open(white_path).convert("RGB")
    if black.size != (size, size) or white.size != (size, size):
        sys.exit(f"{black_path} and {white_path} must be {size} x {size}")
    out = Image.new("RGBA", (size, size))
    b, w, o = black.load(), white.load(), out.load()
    for y in range(size):
        for x in range(size):
            kb, kw = b[x, y], w[x, y]
            a = min(255.0, max(0.0, sum(255 - (kw[i] - kb[i]) for i in range(3)) / 3.0))
            if a < 0.5:
                o[x, y] = (0, 0, 0, 0)
            else:
                o[x, y] = tuple(min(255, round(kb[i] * 255.0 / a)) for i in range(3)) + (round(a),)
    return out


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    src = sys.argv[1]
    with tempfile.TemporaryDirectory() as tmp:
        for density, size in DENSITIES.items():
            png = os.path.join(tmp, f"{density}.png")
            unblend(os.path.join(src, f"black-{size}.png"), os.path.join(src, f"white-{size}.png"), size).save(png)
            dest = os.path.join(REPO, "app", "src", "main", "res", f"mipmap-{density}", "ic_launcher_foreground.webp")
            os.makedirs(os.path.dirname(dest), exist_ok=True)
            subprocess.run(["cwebp", "-quiet", "-lossless", "-z", "9", "-exact", png, "-o", dest], check=True)
            print(f"{dest}: {size} x {size}")


if __name__ == "__main__":
    main()
