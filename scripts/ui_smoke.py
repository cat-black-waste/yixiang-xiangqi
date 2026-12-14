#!/usr/bin/env python3
"""Small UI automation helper for the emulator smoke test (adb + uiautomator).

The uiautomator XML sometimes contains hidden Compose text nodes without a
clickable ancestor (ghosts). When a match has a clickable ancestor we tap the
ancestor's bounds, which is also the real touch target of Miuix buttons/rows.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def adb(*args):
    result = subprocess.run(["adb", *args], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    return result.stdout.decode("utf-8", "replace")


def parse_bounds(text):
    m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", text or "")
    if not m:
        return None
    return (int(m.group(1)), int(m.group(2)), int(m.group(3)), int(m.group(4)))


def dump_xml(attempts=6):
    for _ in range(attempts):
        adb("shell", "rm", "-f", "/sdcard/window_dump.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/window_dump.xml")
        xml = adb("exec-out", "cat", "/sdcard/window_dump.xml")
        if xml.lstrip().startswith("<?xml"):
            return xml
        time.sleep(1.2)
    raise RuntimeError("uiautomator dump failed")


def screen_size():
    out = adb("shell", "wm", "size")
    m = re.search(r"(\d+)x(\d+)", out)
    if not m:
        return 1080, 1920
    return int(m.group(1)), int(m.group(2))


def scroll_down():
    w, h = screen_size()
    adb("shell", "input", "swipe", str(w // 2), str(int(h * 0.78)), str(w // 2), str(int(h * 0.32)), "400")


def collect():
    root = ET.fromstring(dump_xml())
    items = []

    def walk(el, click_bounds):
        if el.tag == "node":
            b = parse_bounds(el.get("bounds", ""))
            if b is not None:
                cb = b if el.get("clickable") == "true" else click_bounds
                items.append({
                    "text": el.get("text", ""),
                    "desc": el.get("content-desc", ""),
                    "bounds": b,
                    "click": cb,
                })
            for child in el:
                walk(child, cb if b is not None else click_bounds)
        else:
            for child in el:
                walk(child, click_bounds)

    walk(root, None)
    return items


def area(b):
    if b is None:
        return 0
    return max(0, b[2] - b[0]) * max(0, b[3] - b[1])


def find(substring, scroll=True, attempts=6):
    for attempt in range(attempts):
        items = collect()
        matches = [n for n in items if substring in n["text"] or substring in n["desc"]]
        if matches:
            clickable = [n for n in matches if n["click"] is not None]
            pool = clickable or matches
            pool.sort(key=lambda n: area(n["click"] if n["click"] is not None else n["bounds"]))
            return pool[0]
        if attempt < attempts - 1 and scroll:
            scroll_down()
            time.sleep(1.5)
    return None


def tap_bounds(b):
    x = (b[0] + b[2]) // 2
    y = (b[1] + b[3]) // 2
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)
    return x, y


def main():
    cmd = sys.argv[1]
    if cmd == "tap":
        target = sys.argv[2]
        n = find(target)
        if n is None:
            print("NOT_FOUND", target)
            sys.exit(2)
        b = n["click"] if n["click"] is not None else n["bounds"]
        x, y = tap_bounds(b)
        print("TAP", target, repr(n["text"] or n["desc"]), "at", x, y, "bounds", b)
    elif cmd == "has":
        n = find(sys.argv[2], scroll=False, attempts=1)
        print("HAS" if n else "MISSING", sys.argv[2])
        sys.exit(0 if n else 1)
    elif cmd == "board":
        file = "abcdefghi".index(sys.argv[2])
        rank = int(sys.argv[3])
        items = collect()
        matches = [n for n in items if "中国象棋棋盘" in n["desc"]]
        if not matches:
            print("BOARD_NOT_FOUND")
            sys.exit(2)
        # The live game board is the largest board node.
        b = max(matches, key=lambda n: area(n["bounds"]))["bounds"]
        w = b[2] - b[0]
        h = b[3] - b[1]
        cell = min(w / (8.0 + 2 * 0.62), h / (9.0 + 2 * 0.62))
        ox = b[0] + (w - 8.0 * cell) / 2.0
        oy = b[1] + (h - 9.0 * cell) / 2.0
        x = int(ox + file * cell)
        y = int(oy + (9 - rank) * cell)
        print("BOARD_TAP", sys.argv[2], rank, x, y, "board", b)
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(1.5)
    else:
        print("unknown command")
        sys.exit(1)


if __name__ == "__main__":
    main()
