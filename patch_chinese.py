#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
Lite Home patch: Chinese translation

Run it from the repo root (the folder that contains `app/`):

    python3 patch_chinese.py

- New file Tr.kt: the dictionary (about 165 English texts -> Chinese) and LText, a TextView that translates the plain texts it
  is given. Every TextView of MainActivity becomes an LText, toasts and the slider titles go through the dictionary too.
- Home menu > Language: Auto (follows the phone: Chinese on a Chinese phone, English otherwise) / English / 中文.
  Changing it rebuilds the screen in the new language.
- Not translated on purpose: app names, the font names of the clock, date samples, "Lite Home", debug texts.
- Texts that other patches add later are English until they are added to the dictionary in Tr.kt (ZH).

It does not depend on the other patches. Safe to run twice. If an anchor is not found it stops BEFORE writing anything.
"""
import pathlib
import re
import sys

ROOT = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else pathlib.Path(".")
PKG = ROOT / "app/src/main/java/com/lite/launcher"


def locate(name, must_exist=True):
    p = PKG / name
    if p.exists() or not must_exist:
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


TR_KT = r'''package com.lite.launcher

import android.content.Context
import android.content.SharedPreferences
import android.widget.TextView

/**
 * Chinese translation. The texts of the app are English strings in the code; every text that reaches the screen goes through [t]:
 * the TextViews are [LText], the toasts and the ruler titles call it. It swaps the English text for the Chinese one when Chinese is on.
 * Language: Home menu > Language (Auto = follow the phone's language).
 */
object Tr {
    @Volatile var zh = false

    /** Reads the language setting: "auto" (follow the phone), "en" or "zh". */
    fun init(ctx: Context, prefs: SharedPreferences) {
        zh = when (prefs.getString("lang", "auto")) {
            "zh" -> true
            "en" -> false
            else -> ctx.resources.configuration.locales[0].language == "zh"
        }
    }

    fun t(s: String): String {
        if (!zh || s.isEmpty()) return s
        ZH[s]?.let { return it }
        // a few texts carry a name or a number: translate the fixed part
        if (s.startsWith("Alarm set for ")) return "已设置闹钟：" + s.removePrefix("Alarm set for ")
        if (s.startsWith("Copied ")) return "已复制 " + s.removePrefix("Copied ")
        if (s.startsWith("Added ") && s.endsWith(" to Lite Home")) return "已将 " + s.removePrefix("Added ").removeSuffix(" to Lite Home") + " 添加到 Lite Home"
        if (s.startsWith("Drawer animation: ")) return "抽屉动画：" + t(s.removePrefix("Drawer animation: "))
        return s
    }

    private val ZH: Map<String, String> = hashMapOf(
        "Size" to "大小",
        "Left / right" to "左右",
        "Up / down" to "上下",
        "Reset size and position" to "重置大小和位置",
        "Style" to "样式",
        "Stacked" to "上下排列",
        "Inline" to "并排",
        "Joined" to "连写",
        "Font" to "字体",
        "Date" to "日期",
        "Hour format" to "小时制",
        "12 hour" to "12 小时制",
        "24 hour" to "24 小时制",
        "Drag the digits to set an alarm" to "拖动数字设置闹钟",
        "On" to "开",
        "Off" to "关",
        "Drag the hours or the minutes up and down, let go to set it." to "上下拖动小时或分钟，松手即设置。",
        "Position" to "位置",
        "Touch" to "触控",
        "Couldn't set the alarm" to "无法设置闹钟",
        "Done" to "完成",
        "Clock" to "时钟",
        "Simple" to "简洁",
        "Original" to "原版",
        "Date under the simple clock" to "简洁时钟下方的日期",
        "Letter strip" to "字母条",
        "Show" to "显示",
        "Hide" to "隐藏",
        "The simple clock uses the font chosen for the original clock. Hold the original clock itself for its size and position. The apps listed here come from the Apps tab. The letter strip opacity is in Drawer feel. The left edge is an invisible mirror of the letter strip: it works only while the strip is shown and plays the same animation on the right." to "简洁时钟使用原版时钟所选的字体。要调整原版时钟的大小和位置，请长按原版时钟本身。这里列出的应用来自“应用”页。字母条的透明度在“抽屉手感”里设置。左边缘是字母条的隐形镜像：只有字母条显示时才有效，并会在右边播放同样的动画。",
        "Icons left" to "图标左右位置",
        "Icons top" to "图标上下位置",
        "Clock left" to "时钟左右位置",
        "Clock top" to "时钟上下位置",
        "Letters up / down" to "字母条上下位置",
        "Row spacing" to "行间距",
        "Icon size" to "图标大小",
        "Text size" to "文字大小",
        "Clock size" to "时钟大小",
        "Clock left, Clock top and Clock size place and size the simple clock. The icons and the letter strip do not move with it." to "时钟左右位置、时钟上下位置和时钟大小用来调整简洁时钟的位置和大小。图标和字母条不会跟着它移动。",
        "Icons left and Icons top move only the app icons. The clock has its own tab, and the letter strip has its own Letters up / down ruler (the invisible left edge follows it). Apps that do not fit above the bottom of the screen are not shown: make the spacing or icons smaller to fit more." to "图标左右位置和图标上下位置只移动应用图标。时钟有自己的页面，字母条有自己的“字母条上下位置”滑块（隐形的左边缘会跟着它）。放不进屏幕底部的应用不会显示：把行间距或图标调小可以放下更多。",
        "Reset layout" to "重置布局",
        "No apps on the home screen yet." to "桌面上还没有应用。",
        "Add apps…" to "添加应用…",
        "Home apps" to "桌面应用",
        "Ticked apps are listed on the home screen" to "勾选的应用会显示在桌面上",
        "Layout" to "布局",
        "Apps" to "应用",
        "Default launcher" to "默认桌面",
        "Icon style" to "图标样式",
        "Home layout" to "桌面布局",
        "Dock" to "程序坞",
        "Letter shadows: on" to "字母阴影：开",
        "Letter shadows: off" to "字母阴影：关",
        "Drawer feel" to "抽屉手感",
        "Drawer background" to "抽屉背景",
        "Return animation: on" to "返回动画：开",
        "Return animation: off" to "返回动画：关",
        "Hidden apps" to "隐藏的应用",
        "Backup & restore" to "备份与恢复",
        "Language" to "语言",
        "The wallpaper cannot blur: that needs Android 12 or newer." to "壁纸无法模糊：需要 Android 12 或更高版本。",
        "The wallpaper does not blur right now: this phone has window blur switched off (battery saver, or Developer options > Disable window-level blurs) or does not support it." to "壁纸目前无法模糊：这台手机关闭了窗口模糊（省电模式，或开发者选项里的“停用窗口级模糊”），或者不支持。",
        "Window blur is on, so the wallpaper blurs too." to "窗口模糊已开启，壁纸也会一起模糊。",
        "Blur (%)" to "模糊（%）",
        "Transparency (%)" to "透明度（%）",
        "Blur 1 = none. Transparency 100 = no dark layer at all. The home screen behind this window shows the result." to "模糊 1 = 不模糊。透明度 100 = 完全没有深色层。这个窗口后面的桌面会实时显示效果。",
        "Bend strength" to "弯曲强度",
        "Resistance" to "阻力",
        "Letter density on the home screen" to "桌面字母条的浓度",
        "Open the app when only one matches" to "只有一个匹配时直接打开应用",
        "Icons" to "图标",
        "System" to "系统",
        "Follow system" to "跟随系统",
        "Follow system: system icons in light mode, Lite Home icons in dark mode." to "跟随系统：浅色模式用系统图标，深色模式用 Lite Home 图标。",
        "Notification count" to "通知数量",
        "A red number at the top right of an app's icon: how many notifications it has showing." to "应用图标右上角的红色数字：它当前显示的通知条数。",
        "Needs notification access (the same as the music card). Tap here to allow it." to "需要通知访问权限（和音乐卡片相同）。点这里去开启。",
        "If it says the setting is unavailable: Settings > Apps > Lite Home > ⋮ > Allow restricted settings" to "如果提示该设置不可用：设置 > 应用 > Lite Home > ⋮ > 允许受限制的设置",
        "Shape" to "形状",
        "Circle" to "圆形",
        "Squircle" to "超椭圆",
        "Rounded" to "圆角",
        "Number of icons" to "图标数量",
        "Rearrange dock" to "重新排列程序坞",
        "Reset dock" to "重置程序坞",
        "Dock app" to "程序坞应用",
        "Search apps" to "搜索应用",
        "Save" to "保存",
        "Cancel" to "取消",
        "System apps can't be uninstalled" to "系统应用无法卸载",
        "App info" to "应用信息",
        "Uninstall" to "卸载",
        "Rename" to "重命名",
        "Show in drawer" to "在抽屉中显示",
        "Hide from drawer" to "从抽屉中隐藏",
        "Icon" to "图标",
        "Auto couldn't make a clean logo for this app." to "“自动”无法为这个应用生成干净的标志。",
        "Auto" to "自动",
        "Layer" to "前景层",
        "Grayscale" to "灰度",
        "Stock glyph" to "原始图案",
        "Letter" to "字母",
        "Own image" to "自选图片",
        "Logo size" to "标志大小",
        "Pick new image" to "选择新图片",
        "Remove from Lite Home" to "从 Lite Home 移除",
        "Change app" to "更换应用",
        "Hidden. Bring it back from Hidden apps in the home menu" to "已隐藏。可在主菜单的“隐藏的应用”里恢复",
        "Back in the drawer" to "已恢复到抽屉",
        "Ticked apps stay out of the drawer and search" to "勾选的应用不会出现在抽屉和搜索里",
        "App name" to "应用名称",
        "Name shown in the drawer and search" to "在抽屉和搜索里显示的名称",
        "Reset to the original name" to "恢复原名称",
        "Battery" to "电池",
        "Nothing playing" to "没有在播放",
        "Flashlight" to "手电筒",
        "Do Not Disturb" to "勿扰模式",
        "Previous" to "上一首",
        "Next" to "下一首",
        "Play or pause" to "播放或暂停",
        "Battery saver" to "省电模式",
        "Charging" to "充电中",
        "No flashlight found" to "没有找到手电筒",
        "Flashlight is busy (camera in use)" to "手电筒被占用（相机正在使用）",
        "Allow Lite Home under Do Not Disturb access, then tap again" to "请在“勿扰权限”里允许 Lite Home，然后再点一次",
        "Music apps" to "音乐应用",
        "Pick none to allow any player" to "不选则允许任何播放器",
        "Enable music card" to "启用音乐卡片",
        "Tap to allow notification access" to "点按以允许通知访问",
        "No apps found" to "没有找到应用",
        "Tap to copy" to "点按复制",
        "Fade" to "淡入淡出",
        "Slide" to "滑动",
        "Bounce" to "弹跳",
        "Spring" to "弹簧",
        "Cascade" to "瀑布",
        "Zoom" to "缩放",
        "Pull" to "下拉",
        "Opening" to "打开",
        "Closing" to "关闭",
        "Strength" to "强度",
        "Soft" to "柔和",
        "Normal" to "正常",
        "Strong" to "强烈",
        "Speed" to "速度",
        "Turbo" to "极速",
        "Fast" to "快",
        "Slow" to "慢",
        "Opening plays when you swipe up on the home screen; closing plays however the drawer closes. Strength is how far the list travels and how much it bounces; for Zoom it is how much it scales." to "打开动画在你于桌面上滑时播放；关闭动画在抽屉以任何方式关闭时都会播放。强度决定列表移动的距离和回弹的程度；对于“缩放”则是缩放的幅度。",
        "Try it (opens, then closes)" to "试一试（先打开，再关闭）",
        "Drawer animation" to "抽屉动画",
        "Fade in when coming back home" to "回到桌面时淡入",
        "Shrink back into the app icon" to "缩回应用图标",
        "Each one works on its own. The shrink goes into the app's icon on the home screen, or down to the home bar for an app that is not listed there." to "两项互相独立。缩回动画会缩进应用在桌面上的图标；如果应用不在桌面上，则缩向底部的主屏幕指示条。",
        "Usage access is on: the shrink goes to the app you really came from, even after you switched apps with the gesture." to "使用情况访问已开启：缩回动画会去往你真正离开的那个应用，即使你用手势切换过应用。",
        "After you switch apps with the gesture, the shrink would still go to the last app you opened from here. To make it go to the app you really came from, tap here and allow Usage access for Lite Home." to "用手势切换应用之后，缩回动画仍会去往你最后一次从这里打开的应用。想让它去往你真正离开的应用，请点这里并为 Lite Home 开启使用情况访问权限。",
        "Return animation" to "返回动画",
        "A backup holds your layout, clock, dock, icon style, hidden apps, names and your own icon images." to "备份包含你的布局、时钟、程序坞、图标样式、隐藏的应用、名称和你自己的图标图片。",
        "Save backup file" to "保存备份文件",
        "Restore from backup file" to "从备份文件恢复",
        "Backup saved" to "备份已保存",
        "Couldn't save the backup" to "无法保存备份",
        "Backup restored" to "备份已恢复",
        "That isn't a Lite Home backup" to "这不是 Lite Home 的备份文件",
        "Auto follows the phone's language: Chinese on a Chinese phone, English otherwise." to "“自动”跟随手机的语言：中文手机用中文，其他情况用英文。"
    )
}

/** A TextView that shows its plain-string texts translated (app names and other data pass through unchanged: they are not in the dictionary). */
open class LText(ctx: Context) : TextView(ctx) {
    override fun setText(text: CharSequence?, type: TextView.BufferType?) {
        super.setText(if (text is String) Tr.t(text) else text, type)
    }
}
'''

LANG_WINDOW = r'''    /** Home menu > Language: Auto follows the phone, or force English or Chinese. */
    private fun languageWindow() {
        val col = column()
        col.addView(label("Language"))
        col.addView(chips(listOf("Auto", "English", "中文"), { when (prefs.getString("lang", "auto")) { "en" -> 1; "zh" -> 2; else -> 0 } }) {
            prefs.edit().putString("lang", when (it) { 1 -> "en"; 2 -> "zh"; else -> "auto" }).apply()
            Tr.init(this, prefs)
            recreate() // every window is built again, in the new language
        })
        col.addView(LText(this).apply {
            text = "Auto follows the phone's language: Chinese on a Chinese phone, English otherwise."
            textSize = 12f; setTextColor(Color.argb(150, 255, 255, 255)); setPadding(dp(2), 0, dp(2), dp(6))
        })
        showFloat(listOf("Language" to col), 230, { fadeViews(homeLayer, strip, out = true) }, { restoreAll() })
    }

'''

STR = r'"(?:[^"\\]|\\.)*"'


def wrap_toasts(text, label):
    out = []
    n = 0
    for ln in text.split("\n"):
        if "Toast.makeText(" in ln and "Home return" not in ln:
            m = re.search(r"(Toast\.makeText\([^,]+,\s*)(.*?)(,\s*Toast\.LENGTH_)", ln)
            if m and "Tr.t(" not in m.group(2):
                arg = re.sub(STR, lambda q: f"Tr.t({q.group(0)})", m.group(2))
                ln = ln[: m.start(2)] + arg + ln[m.end(2):]
                n += 1
        out.append(ln)
    print(f"  + {label}: {n} toast(s) wrapped" if n else f"  = {label}: already applied")
    return "\n".join(out)


def main():
    tp = locate("Tr.kt", must_exist=False)
    mp = locate("MainActivity.kt")
    t, crlf = read(mp)
    print("MainActivity.kt:")

    # every TextView the code creates becomes an LText (it translates the plain texts it is given)
    t2, n = re.subn(r"(?<![\w.])TextView\((?=this)", "LText(", t)
    print(f"  + TextView(...) -> LText(...): {n}" if n else "  = TextViews: already LText")
    t = t2
    t = sub(t, 'this.hint = "Search apps"', 'this.hint = Tr.t("Search apps")', "search field hint")
    t = wrap_toasts(t, "toasts")
    if "Drawer background" in t or "$blurNote" in t:  # only there if patch_drawer_bg.py was applied
        t = sub(t,
                'text = "Blur 1 = none. Transparency 100 = no dark layer at all. The home screen behind this window shows the result. $blurNote"',
                'text = Tr.t("Blur 1 = none. Transparency 100 = no dark layer at all. The home screen behind this window shows the result.") + " " + Tr.t(blurNote)',
                "drawer background note")
    else:
        print("  = drawer background note: no such window here, skipped")
    t = sub(t,
            "    override fun onCreate(b: Bundle?) {\n        super.onCreate(b)\n",
            "    override fun onCreate(b: Bundle?) {\n        super.onCreate(b)\n        Tr.init(this, prefs) // Chinese or English\n",
            "onCreate: read the language")
    t = sub(t,
            '            Triple(9, "Backup & restore") { backupMenu() }\n',
            '            Triple(9, "Backup & restore") { backupMenu() },\n            Triple(6, "Language") { languageWindow() }\n',
            "home menu: Language")
    t = sub(t, "    private fun homeMenu() {\n", LANG_WINDOW + "    private fun homeMenu() {\n", "Language window")

    rp = locate("RulerView.kt")
    r, rcrlf = read(rp)
    print("RulerView.kt:")
    r = sub(r, "c.drawText(title, 2f * d, 16f * d, ttl)", "c.drawText(Tr.t(title), 2f * d, 16f * d, ttl)", "slider titles")

    pp = locate("PinShortcutActivity.kt")
    p, pcrlf = read(pp)
    print("PinShortcutActivity.kt:")
    p = wrap_toasts(p, "toast")

    # everything was checked; only now write
    if tp.exists() and "object Tr" in tp.read_text(encoding="utf-8"):
        print("Tr.kt: already there")
    else:
        tp.write_text(TR_KT, encoding="utf-8")
        print("Tr.kt: created")
    write(mp, t, crlf)
    write(rp, r, rcrlf)
    write(pp, p, pcrlf)
    print("\nDone. Check with `git diff`, then commit and run the Build APK action.")
    print("Then: hold empty space > Language (Auto / English / 中文).")


if __name__ == "__main__":
    main()
