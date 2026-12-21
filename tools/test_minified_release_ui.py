"""Black-box smoke test for the exact nondebuggable AAB-derived APK on an emulator.

Install the APK before running. Requires a clean, disposable English Android
emulator, with network disabled so no live ad request is made. Does not use
run-as, app internals, reflection or a separately compiled instrumentation APK.
"""
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PKG = "fi.vladi.renovateit"
PROJECT = "RenovateR8QA"
ACTIVITY = f"{PKG}/.MainActivity"
DUMP = "/sdcard/renovate-r8-ui.xml"


def adb(*args, check=True):
    return subprocess.run(
        ["adb", *args], check=check, capture_output=True, text=True, timeout=30
    ).stdout


def nodes():
    adb("shell", "rm", "-f", DUMP)
    adb("shell", "uiautomator", "dump", DUMP, check=False)
    try:
        return ET.fromstring(adb("exec-out", "cat", DUMP, check=False))
    except ET.ParseError:
        return ET.Element("hierarchy")


def labels(node):
    return {
        line
        for key in ("text", "content-desc")
        for line in (node.get(key) or "").splitlines()
    }


def wait_node(*names, timeout=30, selector=None, scroll=False):
    end = time.monotonic() + timeout
    visible = []
    scroll_count = 0
    while time.monotonic() < end:
        root = nodes()
        parents = {child: parent for parent in root.iter() for child in parent}
        current = [n for n in root.iter("node") if n.get("package") == PKG]
        visible = sorted({line for n in current for line in labels(n) if line})
        for n in current:
            if names and not any(line == name or line.startswith(name + " (")
                                 for name in names for line in labels(n)):
                continue
            # Compose can expose a text label as a separate child of its action.
            target = n
            while target is not None and target.get("package") == PKG:
                if selector is None or selector(target):
                    x1, y1, x2, y2 = bounds(target)
                    if x2 > x1 and y2 > y1:
                        return target
                if not names:
                    break
                target = parents.get(target)
        if scroll:
            # Scroll the actual UI surface rather than injecting test-only
            # application data or altering the production build.
            container = next(
                (n for n in current if n.get("scrollable") == "true"), None
            )
            if container is not None:
                x1, y1, x2, y2 = bounds(container)
                x = (x1 + x2) // 2
                low, high = (y1 + 4*y2) // 5, (4*y1 + y2) // 5
                if scroll_count % 8 >= 4:
                    low, high = high, low
                adb("shell", "input", "swipe", str(x), str(low), str(x), str(high), "300")
                scroll_count += 1
        time.sleep(0.35)
    raise RuntimeError(f"Did not find {names}: {visible}")


def bounds(node):
    coordinates = tuple(map(int, re.findall(r"-?\d+", node.get("bounds", ""))))
    return coordinates if len(coordinates) == 4 else (0, 0, 0, 0)


def tap(node):
    x1, y1, x2, y2 = bounds(node)
    assert x2 > x1 and y2 > y1, node.attrib
    adb("shell", "input", "tap", str((x1+x2)//2), str((y1+y2)//2))


def start():
    assert "Status: ok" in adb("shell", "am", "start", "-W", "-n", ACTIVITY)
    for _ in range(4):
        screen = wait_node("Choose language", "Please read the user guide",
                           "What are we renovating today?", "Continue")
        if "What are we renovating today?" in labels(screen):
            return
        tap(wait_node("Continue", selector=lambda n: n.get("clickable") == "true"
                      and n.get("enabled") == "true"))
    wait_node("What are we renovating today?")


def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")


def main():
    # The test process never changes another app or existing user data. CI
    # supplies a fresh virtual device; abort if this looks like a real device.
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == "1"
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    assert adb("shell", "pm", "clear", PKG).strip() == "Success"
    adb("logcat", "-c")
    try:
        start()
        tap(wait_node("Advanced tools", scroll=True,
                      selector=lambda n: n.get("clickable") == "true"))
        tap(wait_node("Quick calculation", selector=lambda n: n.get("clickable") == "true"))
        tap(wait_node("Tiles", selector=lambda n: n.get("clickable") == "true"))
        wait_node("Tile width", scroll=True)
        back()
        tap(wait_node("Wall panels / wood paneling", scroll=True,
                      selector=lambda n: n.get("clickable") == "true"))
        wait_node("Wall width", scroll=True)
        back()
        back()
        back()
        tap(wait_node("My projects", scroll=True,
                      selector=lambda n: n.get("clickable") == "true"))
        tap(wait_node("New project", selector=lambda n: n.get("clickable") == "true"))
        tap(wait_node("Name", selector=lambda n: n.get("class") == "android.widget.EditText"))
        adb("shell", "input", "text", PROJECT)
        wait_node(PROJECT, selector=lambda n: n.get("class") == "android.widget.EditText")
        tap(wait_node("Save", selector=lambda n: n.get("clickable") == "true"
                      and n.get("enabled") == "true"))
        wait_node(PROJECT)
        adb("shell", "am", "force-stop", PKG)
        start()
        tap(wait_node("My projects", scroll=True,
                      selector=lambda n: n.get("clickable") == "true"))
        tap(wait_node(PROJECT, selector=lambda n: n.get("clickable") == "true"))
        wait_node("No rooms yet")
        wait_node("Create PDF", selector=lambda n: n.get("enabled") == "true")
        print("Minified release: onboarding, tile and panel tools, saved project after cold start, and PDF entry point passed.")
    finally:
        crashes = adb("logcat", "-d", "-b", "crash")
        print(crashes)
        assert f"Process: {PKG}," not in crashes, "App crashed during minified-release smoke test"


if __name__ == "__main__":
    main()
