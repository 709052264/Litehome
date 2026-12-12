#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch, round 5  (run AFTER patch_round4.py)

Run it from the repo root (the folder that contains `app/`):

    python3 patch_round5.py

The shrink-back-into-the-icon used to wait for the window focus. When you come home with the swipe up from the bottom, the
window only gets focus once the desktop is already showing, so the animation started late. It now starts as soon as the
launcher comes back (onStart), so it runs while the app is still leaving. The back gesture from the side edges is unaffected
in the way you liked it, because it gets there at about the same moment.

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
    if "ghostPending" not in t:
        sys.exit("ERROR: run patch_return_anim.py, patch_round3.py and patch_round4.py first. Nothing was written.")
    print("MainActivity.kt:")
    t = sub(t,
            "        ghostPending = true\n"
            "        window.decorView.postDelayed(ghostFallback, 700) // in case window focus never reports\n"
            "    }\n",
            "        runGhost() // start at once: waiting for the window focus made it begin only after the desktop was already showing\n"
            "    }\n",
            "shrink starts as soon as the launcher is back")
    write(p, t, crlf)
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")


if __name__ == "__main__":
    main()
