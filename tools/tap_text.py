"""通过 uiautomator 文本定位并点击 Android 控件（避免 PowerShell 中文编码问题）。

用法：
    python tools/tap_text.py "记录一组"
    python tools/tap_text.py "开始训练" --dump
"""
import re
import subprocess
import sys
import xml.etree.ElementTree as ET

REMOTE = "/sdcard/lvdong_ui.xml"
LOCAL = r"C:\lvdong\tools\ui.xml"


def adb(*args: str) -> subprocess.CompletedProcess:
    return subprocess.run(["adb", *args], capture_output=True, text=True, encoding="utf-8", errors="replace")


def dump() -> bool:
    result = adb("shell", "uiautomator", "dump", REMOTE)
    if result.returncode != 0 or "dumped" not in (result.stdout + result.stderr):
        print("dump failed:", (result.stdout + result.stderr).strip()[:200])
        return False
    pull = adb("pull", REMOTE, LOCAL)
    return pull.returncode == 0


def bounds_of(text: str):
    tree = ET.parse(LOCAL)
    for node in tree.iter("node"):
        if node.get("text") == text:
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if m:
                x1, y1, x2, y2 = map(int, m.groups())
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 2
    text = sys.argv[1]
    if not dump():
        return 1
    point = bounds_of(text)
    if point is None:
        print(f"未找到控件: {text}")
        return 1
    x, y = point
    adb("shell", "input", "tap", str(x), str(y))
    print(f"tap {text} -> ({x},{y})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
