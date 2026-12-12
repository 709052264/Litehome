#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch: Home layout without scrolling  (run AFTER patch_badge_round.py)

Run it from the repo root (the folder that contains `app/`):

    python3 patch_layout_tabs.py

The Layout tab had nine rulers, more than fit in the window, so Icon size and the ones below it sat under the bottom edge and
had to be scrolled to. Now nothing needs scrolling:
  - Layout tab : Icons left, Icons top, Icon size, Row spacing, Text size, Letters up / down  (+ the note and Reset layout)
  - Clock tab  : Clock left, Clock top, Clock size            (new tab, between Layout and Apps)
  - The compact rulers are a little shorter again (72 dp instead of 84 dp).
  - With four tabs, each tab head has a bit less padding so they still fit next to Done.
  - The window is about 64% of the screen high (it shrinks to its content when that is less).
Reset layout still resets everything, the clock too.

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
    # ---- RulerView.kt: shorter compact rulers --------------------------------------------------
    rp = locate("RulerView.kt")
    r, rcrlf = read(rp)
    if "compact" not in r:
        sys.exit("ERROR: run patch_badge_round.py first (RulerView has no compact mode yet). Nothing was written.")
    print("RulerView.kt:")
    r = sub(r, "A shorter ruler (84 dp instead of 108 dp)", "A shorter ruler (72 dp instead of 108 dp)", "doc")
    r = sub(r, "((if (compact) 84f else 108f) * d).toInt()", "((if (compact) 72f else 108f) * d).toInt()", "height 72")
    r = sub(r, "val baseY = height - (if (compact) 11f else 12f) * d", "val baseY = height - (if (compact) 10f else 12f) * d", "baseline")
    r = sub(r, "val h = (base + lift * (if (compact) 16f else 22f) * f) * d", "val h = (base + lift * (if (compact) 14f else 22f) * f) * d", "lift")
    r = sub(r, "val by = (if (compact) 22f else 36f) * d", "val by = (if (compact) 14f else 36f) * d", "bubble position")
    r = sub(r, "val r = (if (compact) 14f else 17f) * d * (0.6f + 0.4f * lift)", "val r = (if (compact) 13f else 17f) * d * (0.6f + 0.4f * lift)", "bubble size")
    r = sub(r, "dark.textSize = (if (compact) 13f else 14f) * d * (0.6f + 0.4f * lift)", "dark.textSize = (if (compact) 12f else 14f) * d * (0.6f + 0.4f * lift)", "bubble text")
    r = sub(r, "c.drawCircle(vx, baseY + 7f * d, 2.4f * d, dot)", "c.drawCircle(vx, baseY + (if (compact) 6f else 7f) * d, 2.4f * d, dot)", "value dot")

    # ---- MainActivity.kt -------------------------------------------------------------------------
    mp = locate("MainActivity.kt")
    m, mcrlf = read(mp)
    if "hlStripY" not in m:
        sys.exit("ERROR: run the earlier patches first (patch_left_strip.py ...). Nothing was written.")
    print("MainActivity.kt:")
    m = sub(m,
            '''        val rulers = HashMap<String, RulerView>()
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            keys.forEachIndexed { i, (k, d) -> val r = ruler(names[i], k, d); rulers[k] = r; addView(r) }
''',
            '''        val rulers = HashMap<String, RulerView>()
        fun rulerFor(k: String): RulerView { val i = keys.indexOfFirst { it.first == k }; val r = ruler(names[i], k, keys[i].second); rulers[k] = r; return r }
        // the Layout tab holds the icons and the letters, the Clock tab the clock: each fits the window, so nothing has to be scrolled to
        val clockTab = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            listOf("hlClockLeft", "hlClockTop", "hlClock").forEach { addView(rulerFor(it)) }
            addView(note("Clock left, Clock top and Clock size place and size the simple clock. The icons and the letter strip do not move with it."))
        }
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            listOf("hlLeft", "hlTop", "hlIcon", "hlGap", "hlText", "hlStripY").forEach { addView(rulerFor(it)) }
''', "Layout tab / Clock tab")
    m = sub(m,
            "The clock has its own Clock left and Clock top, and the letter strip has its own Letters up / down ruler (the invisible left edge follows it).",
            "The clock has its own tab, and the letter strip has its own Letters up / down ruler (the invisible left edge follows it).",
            "Layout note")
    m = sub(m,
            '''        // tall enough (about 60% of the screen) to show five rulers at once, so "Letters up / down" is not hidden below the fold
        val winH = maxOf(430, (resources.displayMetrics.heightPixels / resources.displayMetrics.density * 0.6f).toInt())
''',
            '''        // tall enough (about 64% of the screen) for the tallest tab, so nothing has to be scrolled to
        val winH = maxOf(430, (resources.displayMetrics.heightPixels / resources.displayMetrics.density * 0.64f).toInt())
''', "window height")
    m = sub(m,
            'showFloat(listOf("Style" to style, "Layout" to layout, "Apps" to appsCol), winH, ',
            'showFloat(listOf("Style" to style, "Layout" to layout, "Clock" to clockTab, "Apps" to appsCol), winH, ',
            "tabs: Style / Layout / Clock / Apps")
    m = sub(m,
            "        val heads = tabs.map { (t, _) -> TextView(this).apply { text = t; textSize = 14f; gravity = Gravity.CENTER; setPadding(dp(16), dp(8), dp(16), dp(8)) } }\n",
            "        val hp = if (tabs.size > 3) dp(11) else dp(16) // four tabs need a little less room each to fit next to Done\n"
            "        val heads = tabs.map { (t, _) -> TextView(this).apply { text = t; textSize = 14f; gravity = Gravity.CENTER; setPadding(hp, dp(8), hp, dp(8)) } }\n",
            "tab heads: less padding with four tabs")

    # everything was checked; only now write
    write(rp, r, rcrlf)
    write(mp, m, mcrlf)
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")


if __name__ == "__main__":
    main()
