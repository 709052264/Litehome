#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch: the last letters (X, Y, Z ...) land level with A too  (run AFTER patch_drag_level.py)

Run it from the repo root (the folder that contains `app/`):

    python3 patch_drag_level2.py

Bug: the letters at the end of the alphabet did not get the new position. The list cannot scroll past its end, so a header near the
end cannot move up to the level of A, and the old rule "the block goes where the header ends up" put the block low again.
Now there is room under the list too: when the header cannot reach the block's level, an empty space is added at the end of the
list, just enough for that jump (like the one above the list for A, B ...). The block always sits level with A. The space goes
away the next time the drawer is opened, when the list is rebuilt.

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
    mp = locate("MainActivity.kt")
    t, crlf = read(mp)
    if "spacerView" not in t:
        sys.exit("ERROR: run patch_drag_level.py first. Nothing was written.")
    print("MainActivity.kt:")
    t = sub(t,
            '''        // the list cannot scroll past its end, so a header near the end ends up lower: the block goes there too
        heads[key]?.let { hd ->
            if (drawerCol.height > 0 && hd.height > 0) {
                val lowest = drawerScroll.height - drawerScroll.paddingBottom - (drawerCol.height - hd.top)
                blockTop = maxOf(blockTop, lowest)
            }
        }
''',
            '''        // (a header near the end of the list cannot scroll up to this level by itself: alignAndShow adds room below the list for it)
''',
            "the block no longer drops for the last letters")
    t = sub(t,
            "    private var spacerView: View? = null // the empty space above the drawer list\n",
            "    private var spacerView: View? = null // the empty space above the drawer list\n"
            "    private var bottomSpacerView: View? = null // room added below the list for the last letters\n",
            "field bottomSpacerView")
    t = sub(t,
            "            if (want != sp.height) { sp.layoutParams.height = want; sp.requestLayout() }\n        }\n",
            "            if (want != sp.height) { sp.layoutParams.height = want; sp.requestLayout() }\n        }\n"
            "        // and the same below the list: the last letters (X, Y, Z) can only scroll up to the block's level if there is room under them\n"
            "        if (h != null && h.height > 0 && drawerCol.height > 0) {\n"
            "            val bsp = bottomSpacerView?.takeIf { it.parent === drawerCol }\n"
            "            val below = drawerCol.height - h.top - (bsp?.height ?: 0)\n"
            "            val need = maxOf(0, drawerScroll.height - drawerScroll.paddingBottom - blockTop - below)\n"
            "            if (need > 0 && bsp == null) {\n"
            "                val v = View(this).apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, need) }\n"
            "                bottomSpacerView = v; drawerCol.addView(v)\n"
            "            } else if (bsp != null && bsp.height != need) { bsp.layoutParams.height = need; bsp.requestLayout() }\n"
            "        }\n",
            "alignAndShow: room below the list")
    write(mp, t, crlf)
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")


if __name__ == "__main__":
    main()
