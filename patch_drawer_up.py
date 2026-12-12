#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch: move the drawer list up by about two app rows.

Run it from the repo root (the folder that contains `app/`):

    python3 patch_drawer_up.py

The drawer list starts below a spacer (20% of the screen height). That spacer is now two app rows shorter (2 x 56 dp = 112 dp),
so the first icon sits two rows higher. The small preview block that shows while you slide on the letter strip, and the spot a
letter header is scrolled to when you let go, move up by the same amount, so nothing jumps when the list fades in.

To change the amount later, edit the number in  private fun drawerLift() = dp(112).

It does not depend on the other patches. Safe to run twice. If an anchor is not found it stops BEFORE writing anything.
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
        sys.exit(f"ERROR: {name} not found under {ROOT.resolve()} - run this from the repo root.")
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
    p = locate("MainActivity.kt")
    t, crlf = read(p)
    print("MainActivity.kt:")
    t = sub(t,
            "    private fun topSpacer() = View(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, (resources.displayMetrics.heightPixels * 0.2f).toInt()) }\n",
            "    /** The drawer list (and its letter preview block) start this much higher than the old 20% / 30% spots: about two app rows (2 x 56 dp). */\n"
            "    private fun drawerLift() = dp(112)\n\n"
            "    private fun topSpacer() = View(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, ((resources.displayMetrics.heightPixels * 0.2f).toInt() - drawerLift()).coerceAtLeast(0)) }\n",
            "list spacer two rows shorter")
    t = sub(t,
            "        blockTop = minOf((h * 0.30f).toInt(), h - navB - dp(24) - blockH).coerceAtLeast(topB + dp(16))\n",
            "        blockTop = minOf((h * 0.30f).toInt() - drawerLift(), h - navB - dp(24) - blockH).coerceAtLeast(topB + dp(16))\n",
            "preview block / letter spot higher")
    t = sub(t,
            "                topMargin = (resources.displayMetrics.heightPixels * 0.30f).toInt(); marginStart = dp(45); marginEnd = dp(80)\n",
            "                topMargin = (resources.displayMetrics.heightPixels * 0.30f).toInt() - drawerLift(); marginStart = dp(45); marginEnd = dp(80)\n",
            "preview block start position")
    write(p, t, crlf)
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")


if __name__ == "__main__":
    main()
