"""Black-box scanner cancellation through the real RenovateIt material catalog."""
import time
from test_minified_release_ui import PKG, adb, bounds, labels, nodes, start, tap, wait_node


def action(label):
    return wait_node(label, selector=lambda n: n.get("clickable") == "true"
                     and n.get("enabled") == "true", scroll=True)


def scanner_back(width, height):
    adb("shell", "wm", "size", f"{width}x{height}")
    end = time.monotonic() + 40
    while time.monotonic() < end:
        current = [n for n in nodes().iter("node") if n.get("package") == PKG]
        prompt = any("Scan barcode" in labels(n) for n in current)
        active = "BarcodeCaptureActivity" in adb("shell", "dumpsys", "activity", "activities")
        for n in current:
            if ("Back" in labels(n) and n.get("class") == "android.widget.Button"
                    and n.get("enabled") == "true" and n.get("clickable") == "true"):
                x1, y1, x2, y2 = bounds(n)
                # Require the entire visible action to remain on-screen, with
                # sufficient height and bottom clearance for gesture navigation.
                if (prompt and active and 0 <= x1 < x2 <= width
                        and 0 <= y1 < y2 <= height - 8 and y2 - y1 >= 40):
                    return n
        time.sleep(0.5)
    raise AssertionError(f"Scanner prompt and Back button not visible at {width}x{height}")


def main():
    assert adb("shell", "getprop", "ro.kernel.qemu").strip() == "1"
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "pm", "grant", PKG, "android.permission.CAMERA")
    adb("logcat", "-c")
    try:
        start()
        tap(action("My materials"))
        tap(action("Tiles"))
        tap(action("Scan barcode"))
        adb("shell", "wm", "user-rotation", "lock", "0")
        scanner_back(900, 1400)
        button = scanner_back(1400, 900)
        tap(button)
        wait_node("Search name or barcode", scroll=True)
        print("Scanner: localized Back remained visible after resize and returned to material catalog.")
    finally:
        adb("shell", "wm", "size", "reset", check=False)
        adb("shell", "wm", "user-rotation", "free", check=False)
        crashes = adb("logcat", "-d", "-b", "crash")
        print(crashes)
        assert f"Process: {PKG}," not in crashes


if __name__ == "__main__":
    main()
