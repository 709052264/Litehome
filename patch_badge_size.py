#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch: bigger notification count badges  (run AFTER patch_badges.py)

Run it from the repo root (the folder that contains `app/`):

    python3 patch_badge_size.py

The red badge and its number are about 25% bigger (a 38 dp home icon: badge 14 dp -> 18 dp, number 9 -> 12 dp; a 46 dp drawer
icon: 17 dp -> 22 dp). They still grow a little with the icon size. To change it later, edit the numbers in BadgeIconView.kt:
  val h = (width * 0.48f).coerceIn(17f * d, 24f * d)   <- badge height (share of the icon width, min, max)
  text.textSize = h * 0.68f                           <- number size (share of the badge height)

Safe to run twice. If an anchor is not found it stops BEFORE writing anything.
"""
import pathlib
import sys

ROOT = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(".")
PKG = ROOT / "app/src/main/java/com/lite/launcher"


def locate(name):
    p = PKG / name
    if p.exists():
        return p
    hits = [h for h in ROOT.rglob(name) if "launcher" in str(h)]
    if not hits:
        sys.exit(f"ERROR: {name} not found under {ROOT.resolve()} - run this from the repo root (and run patch_badges.py first).")
    return hits[0]


def read(p):
    raw = p.read_bytes().decode("utf-8")
    return raw.replace("\r\n", "\n"), "\r\n" in raw


def write(p, text, crlf):
    if crlf:
        text = text.replace("\n", "\r\n")
    p.write_bytes(text.encode("utf-8"))


def sub(text, old, new, label):
    if old in new:
        if new in text:
            print(f"  = {label}: already applied")
            return text
    elif old not in text and new in text:
        print(f"  = {label}: already applied")
        return text
    n = text.count(old)
    if n == 1:
        print(f"  + {label}")
        return text.replace(old, new)
    sys.exit(f"ERROR: {label}: expected exactly 1 match, found {n}. Nothing was written.")


def main():
    p = locate("BadgeIconView.kt")
    t, crlf = read(p)
    print("BadgeIconView.kt:")
    t = sub(t,
            "        val h = (width * 0.38f).coerceIn(14f * d, 19f * d) // grows a little with the icon\n"
            "        text.textSize = h * 0.64f\n",
            "        val h = (width * 0.48f).coerceIn(17f * d, 24f * d) // grows a little with the icon\n"
            "        text.textSize = h * 0.68f\n",
            "bigger badge and number")
    write(p, t, crlf)
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")


if __name__ == "__main__":
    main()
