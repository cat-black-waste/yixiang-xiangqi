#!/usr/bin/env python3
"""Small UI automation helper for the emulator smoke test (uses adb + uiautomator)."""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


def adb(*args, binary=False):
    result = subprocess.run(["adb", *args], stdout=subprocess.PIPE, stderr=subprocess.PIPE)
    if binary:
        return result.stdout
    return result.stdout.decode("utf-8", "replace")


def dump_xml(attempts=5):
    for _ in range(attempts):
        adb("shell", "uiautomator", "dump", "/sdcard/window_dump.xml")
        xml = adb("exec-out", "cat", "/sdcard/window_dump.xml")
        if xml.strip().startswith("<?xml"):
            return xml
        time.sleep(1.5)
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


def nodes(xml):
    root = ET.fromstring(xml)
    for node in root.iter("node"):
        bounds = node.get("bounds", "")
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", bounds)
        if not m:
            continue
        yield {
            "text": node.get("text", ""),
            "desc": node.get("content-desc", ""),
            "left": int(m.group(1)),
            "top": int(m.group(2)),
            "right": int(m.group(3)),
            "bottom": int(m.group(4)),
        }


def find(substring, require_tap=True, scroll=True):
    attempts = 6 if scroll else 1
    for attempt in range(attempts):
        xml = dump_xml()
        matches = [n for n in nodes(xml) if (substring in n["text"] or substring in n["desc"])]
        if require_tap:
            matches = [n for n in matches if n["right"] > n["left"] and n["bottom"] > n["top"]]
        if matches:
            # Prefer the smallest matching box (the label rather than a big container).
            matches.sort(key=lambda n: (n["right"] - n["left"]) * (n["bottom"] - n["top"]))
            return matches[0]
        if attempt < attempts - 1 and scroll:
            # Scroll down (finger moves up) to reveal lower content.
            scroll_down()
            time.sleep(1.2)
    return None


def tap_node(n):
    x = (n["left"] + n["right"]) // 2
    y = (n["top"] + n["bottom"]) // 2
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def main():
    cmd = sys.argv[1]
    if cmd == "tap":
        target = sys.argv[2]
        n = find(target)
        if n is None:
            print("NOT_FOUND", target)
            sys.exit(2)
        print("TAP", target, n["text"] or n["desc"], n["left"], n["top"], n["right"], n["bottom"])
        tap_node(n)
    elif cmd == "tapdesc":
        target = sys.argv[2]
        xml = dump_xml()
        matches = [n for n in nodes(xml) if target in n["desc"]]
        if not matches:
            print("NOT_FOUND_DESC", target)
            sys.exit(2)
        matches.sort(key=lambda n: (n["right"] - n["left"]) * (n["bottom"] - n["top"]))
        print("TAP_DESC", target, matches[0]["desc"], matches[0]["left"], matches[0]["top"])
        tap_node(matches[0])
    elif cmd == "board":
        file = "abcdefghi".index(sys.argv[2])
        rank = int(sys.argv[3])
        xml = dump_xml()
        matches = [n for n in nodes(xml) if "中国象棋棋盘" in n["desc"]]
        if not matches:
            print("BOARD_NOT_FOUND")
            sys.exit(2)
        b = matches[0]
        w = b["right"] - b["left"]
        h = b["bottom"] - b["top"]
        cell = min(w / (8.0 + 2 * 0.62), h / (9.0 + 2 * 0.62))
        ox = b["left"] + (w - 8.0 * cell) / 2.0
        oy = b["top"] + (h - 9.0 * cell) / 2.0
        x = int(ox + file * cell)
        y = int(oy + (9 - rank) * cell)
        print("BOARD_TAP", sys.argv[2], rank, x, y, "board", b["left"], b["top"], b["right"], b["bottom"])
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(1.5)
    elif cmd == "has":
        n = find(sys.argv[2], scroll=False)
        print("HAS" if n else "MISSING", sys.argv[2])
        sys.exit(0 if n else 1)
    else:
        print("unknown command")
        sys.exit(1)


if __name__ == "__main__":
    main()
