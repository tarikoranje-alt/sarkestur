#!/usr/bin/env python3
"""Simgeler: Sarkestur'un eski Android (7) simgeleri + Sarkestur Yonetici simgesi (kalkan + kilit)."""
from PIL import Image, ImageDraw
import os
ROOT = os.path.expanduser("~/Dinle")
DENS = {"mdpi": 1, "hdpi": 1.5, "xhdpi": 2, "xxhdpi": 3, "xxxhdpi": 4}
YEL, NAVY, CORAL = (255, 201, 60), (27, 20, 64), (255, 90, 78)

def rounded(im, r):
    m = Image.new("L", im.size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, im.size[0] - 1, im.size[1] - 1], r, fill=255)
    out = Image.new("RGBA", im.size, (0, 0, 0, 0)); out.paste(im, (0, 0), m); return out

# 1) Sarkestur: eski tip ic_launcher.png
src = Image.open(ROOT + "/trailer/icon.png").convert("RGBA")
for d, k in DENS.items():
    s = int(48 * k)
    im = rounded(src.resize((s * 4, s * 4), Image.LANCZOS), s * 4 * 0.22).resize((s, s), Image.LANCZOS)
    im.save(f"{ROOT}/app/src/main/res/mipmap-{d}/ic_launcher.png")

# 2) Yonetici: kalkan (sari) + kilit (lacivert) + kucuk nota (mercan)
def emblem(S):
    """S x S seffaf tuval, kalkan ortada ~%60."""
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0)); g = ImageDraw.Draw(im)
    cx, top, w, h = S / 2, S * 0.27, S * 0.40, S * 0.48
    pts = [(cx - w / 2, top + h * 0.12), (cx, top), (cx + w / 2, top + h * 0.12),
           (cx + w / 2, top + h * 0.50), (cx, top + h), (cx - w / 2, top + h * 0.50)]
    g.polygon(pts, fill=YEL)
    # kilit
    bw, bh = w * 0.46, h * 0.30; bx, by = cx - bw / 2, top + h * 0.40
    g.rounded_rectangle([bx, by, bx + bw, by + bh], S * 0.02, fill=NAVY)
    aw = bw * 0.62; t = S * 0.028
    g.arc([cx - aw / 2, by - aw * 0.75, cx + aw / 2, by + aw * 0.25], 180, 360, fill=NAVY, width=int(t))
    g.line([cx - aw / 2 + t / 2 - 1, by - aw * 0.25, cx - aw / 2 + t / 2 - 1, by + 2], fill=NAVY, width=int(t))
    g.line([cx + aw / 2 - t / 2, by - aw * 0.25, cx + aw / 2 - t / 2, by + 2], fill=NAVY, width=int(t))
    kr = bw * 0.11; ky = by + bh * 0.42
    g.ellipse([cx - kr, ky - kr, cx + kr, ky + kr], fill=YEL)
    g.rectangle([cx - kr * 0.4, ky, cx + kr * 0.4, ky + bh * 0.32], fill=YEL)
    # nota
    nx, ny = cx + w * 0.40, top + h * 0.05; nr = S * 0.036
    g.ellipse([nx - nr * 1.3, ny + S * 0.08 - nr, nx + nr * 0.7, ny + S * 0.08 + nr], fill=CORAL)
    g.rectangle([nx, ny - S * 0.02, nx + S * 0.015, ny + S * 0.08], fill=CORAL)
    g.polygon([(nx + S * 0.018, ny - S * 0.02), (nx + S * 0.07, ny + S * 0.02), (nx + S * 0.018, ny + S * 0.03)], fill=CORAL)
    return im

Y = ROOT + "/yonetici/src/main/res"
for d, k in DENS.items():
    os.makedirs(f"{Y}/mipmap-{d}", exist_ok=True)
    fg = int(108 * k)
    big = emblem(fg * 4)
    # uyarlanabilir on yuz: guvenli alan ortadaki 66/108
    big.resize((fg, fg), Image.LANCZOS).save(f"{Y}/mipmap-{d}/ic_launcher_fg.png")
    s = int(48 * k)
    full = Image.new("RGBA", (s * 4, s * 4), NAVY + (255,))
    e = emblem(int(s * 4 * 108 / 72))
    off = (e.size[0] - s * 4) // 2
    full.alpha_composite(e.crop((off, off, off + s * 4, off + s * 4)))
    rounded(full, s * 4 * 0.22).resize((s, s), Image.LANCZOS).save(f"{Y}/mipmap-{d}/ic_launcher.png")
os.makedirs(os.path.expanduser("~/Pictures/claude"), exist_ok=True)
prev = Image.open(f"{Y}/mipmap-xxxhdpi/ic_launcher.png")
prev.resize((384, 384), Image.LANCZOS).save("/tmp/claude-1000/s/076634121393/scratchpad/yonetici-ikon.png")
print("ok")
