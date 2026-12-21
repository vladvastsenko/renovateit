"""Smoke an exact-AAB 47 to 48 in-place update on a disposable Android 36 AVD."""
import os
import pathlib
import subprocess
import time

from test_minified_release_ui import (
    PKG, adb, back, bounds, labels, nodes, start, tap, wait_node
)

PROJECT = "RenovateUpgradeQA"
ROOM = "UpgradeFixtureRoom"
DOCS = {"com.google.android.documentsui", "com.android.documentsui"}


def action(label):
    return wait_node(label, selector=lambda n: n.get("clickable") == "true"
                     and n.get("enabled") == "true", scroll=True)


def edit_name(text):
    tap(wait_node("Name", selector=lambda n: n.get("class") == "android.widget.EditText"))
    adb("shell", "input", "text", text)
    wait_node(text, selector=lambda n: n.get("class") == "android.widget.EditText")
    tap(action("Save"))


def geometry_size(width, height):
    adb("shell", "wm", "size", f"{width}x{height}")
    end = time.monotonic() + 30
    while time.monotonic() < end:
        for node in nodes().iter("node"):
            if node.get("package") == PKG:
                x1, y1, x2, y2 = bounds(node)
                if x2 - x1 >= width - 40 and y2 - y1 >= height - 250:
                    return
        time.sleep(0.5)
    raise AssertionError(f"App never reached {width}x{height} viewport")


def export_pdf():
    tap(action("Create PDF"))
    end = time.monotonic() + 30
    while time.monotonic() < end:
        button = next((n for n in nodes().iter("node")
                       if n.get("package") in DOCS and n.get("clickable") == "true"
                       and n.get("enabled") == "true"
                       and any(label.casefold() == "save" for label in labels(n))), None)
        if button is not None:
            tap(button)
            break
        time.sleep(0.4)
    else:
        raise AssertionError("Android file picker did not expose Save")
    out = pathlib.Path(os.environ["RUNNER_TEMP"]) / "RenovateUpgradeQA.pdf"
    end = time.monotonic() + 25
    while time.monotonic() < end:
        found = adb("shell", "find", "/sdcard/Download", "/sdcard/Documents",
                    "-name", "renovateit-project.pdf", check=False).splitlines()
        for filename in found:
            if not filename.startswith("/sdcard/"):
                continue
            adb("pull", filename, str(out), check=False)
            if out.exists() and out.stat().st_size > 100 and out.read_bytes().rstrip().endswith(b"%%EOF"):
                subprocess.run(["pdftoppm", "-f", "1", "-l", "1", "-r", "48",
                                "-singlefile", "-png", str(out), str(out.with_suffix(""))], check=True)
                assert out.with_suffix(".png").stat().st_size > 100
                return
        time.sleep(0.5)
    raise AssertionError("Export did not produce a readable PDF in Android Downloads/Documents")


def main():
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == "1"
    adb("shell", "cmd", "connectivity", "airplane-mode", "enable")
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    adb("logcat", "-c")
    try:
        # Both packages were independently derived from the exact release AABs,
        # then signed with the same disposable QA key. Never reuse the Play key.
        assert "Success" in adb("install", os.path.join(os.environ["RUNNER_TEMP"], "play47.apk"))
        assert "versionCode=47 " in adb("shell", "dumpsys", "package", PKG)
        start()
        tap(action("My projects"))
        tap(action("New project"))
        edit_name(PROJECT)
        tap(action(PROJECT))
        tap(action("New room"))
        edit_name(ROOM)
        wait_node(ROOM)
        print("Saved project and room on build 47.")

        assert "Success" in adb("install", "-r", os.path.join(os.environ["RUNNER_TEMP"], "play48.apk"))
        assert "versionCode=48 " in adb("shell", "dumpsys", "package", PKG)
        start()
        tap(action("My projects"))
        tap(action(PROJECT))
        wait_node(ROOM)
        print("Build 48 preserved the project and room without clearing data.")
        export_pdf()
        print("Exported and rendered the project PDF.")

        back()
        back()
        tap(action("Advanced tools"))
        tap(action("Quick calculation"))
        tap(action("Wall panels / wood paneling"))
        adb("shell", "wm", "user-rotation", "lock", "0")
        geometry_size(900, 1400)
        tap(wait_node("Wall width", selector=lambda n: n.get("class") == "android.widget.EditText", scroll=True))
        adb("shell", "input", "text", "321")
        wait_node("321", selector=lambda n: n.get("class") == "android.widget.EditText")
        adb("shell", "input", "keyevent", "KEYCODE_ESCAPE", check=False)
        geometry_size(1400, 900)
        wait_node("321", selector=lambda n: n.get("class") == "android.widget.EditText", scroll=True)
        print("47 to 48 upgrade: project and room preserved, exported PDF reopened, draft preserved on resize.")
    finally:
        adb("shell", "wm", "size", "reset", check=False)
        adb("shell", "wm", "user-rotation", "free", check=False)
        crashes = adb("logcat", "-d", "-b", "crash")
        print(crashes)
        assert f"Process: {PKG}," not in crashes


if __name__ == "__main__":
    main()
