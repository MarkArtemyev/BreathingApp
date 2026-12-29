"""Exercise the debug app on a fresh Android 14 GitHub-hosted emulator."""

import argparse
import os
from pathlib import Path
import re
import struct
import subprocess
import time
import xml.etree.ElementTree as ET
import zlib


PACKAGE = "com.example.breathingapp"
OUTPUT = Path("build/phone-screens")
DRAGON = "Дыхание дракона"
DONE = "Готово"
HISTORY = "Моя практика"


def adb(*args, timeout=30):
    result = subprocess.run(
        ["adb", *args], check=True, timeout=timeout, stdout=subprocess.PIPE
    )
    return result.stdout


def emulator():
    if (os.getenv("GITHUB_ACTIONS"), os.getenv("RUNNER_ENVIRONMENT")) != (
        "true", "github-hosted"
    ):
        raise RuntimeError("Only run on a GitHub-hosted Actions runner")
    devices = adb("devices").decode().strip().splitlines()[1:]
    if len(devices) != 1 or not re.fullmatch(r"emulator-\d+\s+device", devices[0]):
        raise RuntimeError("Expected a single Android emulator")
    serial = devices[0].split()[0]

    def shell(*args):
        return adb("-s", serial, "shell", *args).decode("utf-8", "replace").strip()

    if not (
        shell("getprop", "ro.kernel.qemu") == "1"
        and shell("getprop", "ro.build.version.sdk") == "34"
        and shell("getprop", "ro.product.cpu.abi") == "x86_64"
        and shell("getprop", "sys.boot_completed") == "1"
    ):
        raise RuntimeError("Expected a booted Android 14 x86_64 emulator")
    if f"package:{PACKAGE}" in shell("pm", "list", "packages", PACKAGE).splitlines():
        raise RuntimeError("Expected a clean AVD without BreathingApp")
    return serial, shell


def check_png(data):
    if not data.startswith(b"\x89PNG\r\n\x1a\n"):
        raise ValueError("screencap did not return a PNG")
    pos = 8
    size = None
    pixels = bytearray()
    while pos + 12 <= len(data):
        length, kind = struct.unpack_from(">I4s", data, pos)
        end = pos + 8 + length
        if end + 4 > len(data) or zlib.crc32(data[pos + 4:end]) != struct.unpack_from(">I", data, end)[0]:
            raise ValueError("Truncated PNG or invalid chunk checksum")
        if kind == b"IHDR":
            size = struct.unpack_from(">II", data, pos + 8)
        elif kind == b"IDAT":
            pixels.extend(data[pos + 8:end])
        elif kind == b"IEND":
            if size and 0 < size[0] < size[1] and len(zlib.decompress(pixels)) >= size[0] * size[1]:
                return size
            break
        pos = end + 4
    raise ValueError("Expected a complete portrait PNG from the emulator")


def find(nodes, label):
    for node in nodes:
        for key in ("content-desc", "text"):
            text = " ".join(node.get(key, "").split())
            if re.match(re.escape(label) + r"(?:$|[\s·,:—])", text):
                return node
    return None


def exercise(serial, shell):
    def wait(*labels, without=None, timeout=48):
        deadline = time.monotonic() + timeout
        nodes = []
        while time.monotonic() < deadline:
            xml = shell(
                "p=/data/local/tmp/breath-$$.xml; "
                "timeout 13 uiautomator dump --compressed $p >/dev/null && cat $p; rm -f $p"
            )
            try:
                root = ET.fromstring(xml[xml.index("<hierarchy"):])
            except (ET.ParseError, ValueError):
                time.sleep(.3)
                continue
            nodes = [node for node in root.iter("node") if node.get("package") == PACKAGE]
            if all(find(nodes, s) is not None for s in labels) and (
                not without or find(nodes, without) is None
            ):
                return nodes
            time.sleep(.3)
        shown = [n.get("content-desc") or n.get("text") for n in nodes]
        raise RuntimeError(f"Expected {labels}, saw {[s for s in shown if s][:24]}")

    def target(nodes, label):
        node = find(nodes, label)
        if node is None or node.get("enabled") != "true":
            raise RuntimeError(f"Unavailable action: {label}")
        x, y, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds", "")))
        if right <= x or bottom <= y:
            raise RuntimeError(f"Empty hit target: {label}")
        return str((x + right) // 2), str((y + bottom) // 2)

    def tap(nodes, label):
        shell("input", "tap", *target(nodes, label))

    def shot(name, expected=None, settle=.32):
        time.sleep(settle)
        data = adb("-s", serial, "exec-out", "screencap", "-p")
        size = check_png(data)
        if expected and size != expected:
            raise RuntimeError(f"{name}: expected {expected}, got {size}")
        print(f"{name}: {size[0]} × {size[1]}", flush=True)
        (OUTPUT / f"{name}.png").write_bytes(data)

    def home():
        return wait("Начать", "Выбрать ритм", "Длительность", "Настройки", HISTORY)

    def launch():
        shell("am", "start", "-W", "--activity-single-top", "-n", PACKAGE + "/.MainActivity")

    OUTPUT.mkdir(parents=True, exist_ok=True)
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    shell("wm", "size", "800x1720")
    shell("wm", "density", "320")
    time.sleep(4)
    launch()
    shot("00-open", settle=2)
    nodes = home()
    shot("01-home")
    tap(nodes, "Настройки")
    settings = wait("Настройки", "Меньше движения", DONE)
    shot("02-settings")
    tap(settings, DONE)
    tap(home(), "Выбрать ритм")
    rhythms = wait(DRAGON, without="Начать")
    shot("03-rhythms")
    tap(rhythms, DRAGON)
    tap(home(), "Длительность")
    duration = wait("1 цикл", DRAGON, DONE)
    tap(duration, "1 цикл")
    duration = wait("1 цикл", "0:10", DONE)
    shot("04-duration")
    tap(duration, DONE)
    ready = home()
    shot("05-ready")
    tap(ready, "Начать")
    # UI Automator waits for accessibility idle. A one-second countdown can
    # keep it blocked for the entire 10-second session. First exercise onPause,
    # then use the bounds of the same toggle in its two states.
    shot("06-breathing", settle=2.25)
    shell("input", "keyevent", "KEYCODE_HOME")
    time.sleep(.7)
    launch()
    paused = wait("Дальше", "Завершить", "ЦИКЛ 1 ИЗ 1", DRAGON)
    toggle = target(paused, "Дальше")
    shell("input", "tap", *toggle)
    time.sleep(1.25)
    shell("input", "tap", *toggle)
    paused = wait("Дальше", "Завершить", "На паузе")
    shot("07-paused")
    tap(paused, "Дальше")
    time.sleep(5)
    result = wait("Практика завершена", DRAGON, "0:10", "1 цикл", DONE)
    shot("08-completed")
    tap(result, DONE)
    tap(home(), HISTORY)
    wait(HISTORY, DRAGON, "За 7 дней · 0:10", "Всего занятий · 1", "0:10")
    shot("09-history")
    shell("input", "keyevent", "KEYCODE_BACK")
    home()

    try:
        shell("wm", "size", "720x1440")
        shell("wm", "density", "320")
        time.sleep(1)
        launch()
        nodes = home()
        shot("10-home-360dp", (720, 1440))
        tap(nodes, "Выбрать ритм")
        wait(DRAGON, without="Начать")
        shot("11-rhythms-360dp", (720, 1440))
    finally:
        shell("wm", "density", "reset")
        shell("wm", "size", "reset")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, default=Path("app/build/outputs/apk/debug/app-debug.apk"))
    args = parser.parse_args()
    if not args.apk.is_file():
        parser.error(f"Build debug APK first: {args.apk}")
    serial, shell = emulator()
    result = adb("-s", serial, "install", "-t", str(args.apk), timeout=120)
    if b"Success" not in result:
        raise RuntimeError(result.decode("utf-8", "replace"))
    try:
        exercise(serial, shell)
    except Exception:
        print(adb("-s", serial, "logcat", "-b", "crash", "-d", "-t", "70").decode("utf-8", "replace"), flush=True)
        (OUTPUT / "error.png").write_bytes(adb("-s", serial, "exec-out", "screencap", "-p"))
        raise


if __name__ == "__main__":
    main()
