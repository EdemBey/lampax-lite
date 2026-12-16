#!/usr/bin/env python3
# Draws the launcher icon and the TV banner into app/res: python3 tools/logo.py app/res
# The LampaX Lite mark: a black square, a white "L" of two bars, an amber square (the app's accent) in the L's corner.
import sys
from PIL import Image, ImageDraw, ImageFont
WHITE, AMBER, BLACK = (255, 255, 255), (255, 176, 32), (0, 0, 0)

def mark(d, x, y, s):  # the mark in a box s wide at (x, y), on a 12-unit grid
    u = s / 12
    d.rectangle([x + 3*u, y + 2*u, x + 5*u - 1, y + 10*u - 1], fill=WHITE)      # the L's upright
    d.rectangle([x + 3*u, y + 8*u, x + 9*u - 1, y + 10*u - 1], fill=WHITE)      # its foot
    d.rectangle([x + 7*u, y + 2*u, x + 9*u - 1, y + 4*u - 1], fill=AMBER)       # the accent

def icon(n, out):
    im = Image.new("RGB", (n, n), BLACK); mark(ImageDraw.Draw(im), 0, 0, n); im.save(out)

def banner(w, h, out):  # the mark and the name, centred together
    im = Image.new("RGB", (w, h), BLACK); d = ImageDraw.Draw(im)
    s = h * 0.5; u = s / 12
    f = ImageFont.truetype("/System/Library/Fonts/Helvetica.ttc", int(h * 0.17), index=1)  # bold
    t = "LampaX Lite"; tb = d.textbbox((0, 0), t, font=f)
    gap = h * 0.08; total = 6 * u + gap + (tb[2] - tb[0])
    x0 = (w - total) / 2 - 3 * u  # the mark's ink starts 3 units into its box
    mark(d, x0, (h - s) / 2, s)
    d.text((x0 + 9 * u + gap - tb[0], (h - (tb[3] - tb[1])) / 2 - tb[1]), t, font=f, fill=WHITE)
    im.save(out)

res = sys.argv[1]
icon(96, f"{res}/drawable-xhdpi/icon.png"); icon(192, f"{res}/drawable-xxxhdpi/icon.png")
banner(320, 180, f"{res}/drawable-xhdpi/banner.png"); banner(640, 360, f"{res}/drawable-xxxhdpi/banner.png")
