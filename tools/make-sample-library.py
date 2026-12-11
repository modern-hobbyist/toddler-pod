#!/usr/bin/env python3
"""Makes sample-library/ToddlerPod with placeholder covers and tone tracks, for the emulator.

No real music or cover art: drawn shapes and sine tones only.
Needs Pillow and ffmpeg.
"""
import math
import pathlib
import subprocess

from PIL import Image, ImageDraw

ROOT = pathlib.Path(__file__).resolve().parent.parent / "sample-library" / "ToddlerPod"

ITEMS = [
    ("01 Sunny Songs", (244, 162, 97), "sun", 3),
    ("02 Ocean Tunes", (95, 168, 211), "fish", 3),
    ("03 Bedtime Story.book", (61, 64, 122), "moon", 2),
    ("04 Farm Friends", (106, 176, 76), "flower", 3),
    ("05 Star Dance", (142, 125, 190), "star", 3),
    ("06 Bath Time", (42, 157, 143), "bubbles", 2),
]


def cover(path, bg, shape, size=600):
    im = Image.new("RGB", (size, size), bg)
    d = ImageDraw.Draw(im)
    c = size / 2
    white = (255, 255, 255)
    if shape == "sun":
        for i in range(12):
            a = i * math.pi / 6
            d.line([(c + 150 * math.cos(a), c + 150 * math.sin(a)), (c + 240 * math.cos(a), c + 240 * math.sin(a))],
                   fill=(255, 230, 120), width=28)
        d.ellipse([c - 120, c - 120, c + 120, c + 120], fill=(255, 220, 90))
    elif shape == "fish":
        d.ellipse([c - 190, c - 110, c + 110, c + 110], fill=(255, 140, 60))
        d.polygon([(c + 90, c), (c + 230, c - 110), (c + 230, c + 110)], fill=(255, 140, 60))
        d.ellipse([c - 130, c - 40, c - 90, c], fill=white)
    elif shape == "moon":
        d.ellipse([c - 180, c - 180, c + 180, c + 180], fill=(250, 235, 170))
        d.ellipse([c - 90, c - 230, c + 230, c + 110], fill=bg)
        for x, y in [(120, 120), (470, 160), (430, 470), (160, 480)]:
            d.ellipse([x - 10, y - 10, x + 10, y + 10], fill=white)
    elif shape == "flower":
        for i in range(6):
            a = i * math.pi / 3
            x, y = c + 110 * math.cos(a), c + 110 * math.sin(a)
            d.ellipse([x - 90, y - 90, x + 90, y + 90], fill=(255, 200, 220))
        d.ellipse([c - 80, c - 80, c + 80, c + 80], fill=(255, 210, 70))
    elif shape == "star":
        pts = []
        for i in range(10):
            r = 240 if i % 2 == 0 else 100
            a = -math.pi / 2 + i * math.pi / 5
            pts.append((c + r * math.cos(a), c + r * math.sin(a)))
        d.polygon(pts, fill=(255, 225, 90))
    elif shape == "bubbles":
        for x, y, r in [(220, 380, 130), (400, 220, 100), (430, 450, 60), (180, 170, 50)]:
            d.ellipse([x - r, y - r, x + r, y + r], outline=white, width=16)
    im.save(path, quality=90)


def tone(path, freq, seconds):
    subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-f", "lavfi",
                    "-i", f"sine=frequency={freq}:duration={seconds}",
                    "-af", "volume=0.3", "-b:a", "64k", str(path)], check=True)


def main():
    for n, (name, bg, shape, tracks) in enumerate(ITEMS):
        folder = ROOT / name
        folder.mkdir(parents=True, exist_ok=True)
        cover(folder / "cover.jpg", bg, shape)
        book = name.endswith(".book")
        for t in range(tracks):
            label = "Chapter" if book else "Song"
            tone(folder / f"{t + 1:02d} {label} {t + 1}.mp3", 220 + 60 * n + 30 * t, 240 if book else 30)
    print(f"wrote {len(ITEMS)} items to {ROOT}")


if __name__ == "__main__":
    main()
