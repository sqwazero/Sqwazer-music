"""Install separately, then exercise the installed package on a clean emulator."""
import re
import subprocess as sp
import time
import xml.etree.ElementTree as ET
from pathlib import Path

PACKAGE = "com.sqwazer.music.v2"
OUT = Path("device-check")
OUT.mkdir(exist_ok=True)


def adb(*args, binary=False):
    data = sp.check_output(["adb", *args], timeout=30)
    return data if binary else data.decode("utf-8", errors="replace")


def shell(*args):
    return adb("shell", *args)


def find(label, wait=25):
    deadline = time.monotonic() + wait
    while time.monotonic() < deadline:
        shell("uiautomator", "dump", "/sdcard/sq-ui.xml")
        tree = adb("exec-out", "cat", "/sdcard/sq-ui.xml")
        (OUT / "last-ui.xml").write_text(tree)
        try:
            root = ET.fromstring(tree)
        except ET.ParseError:
            continue
        for n in root.iter("node"):
            if label in (n.get("text"), n.get("content-desc")):
                print("Found", label, flush=True)
                return n
        time.sleep(0.7)
    raise RuntimeError("Missing UI element: " + label)


def tap(label):
    node = find(label)
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    shell("input", "tap", str((left+right)//2), str((top+bottom)//2))
    time.sleep(0.8)


def capture(name):
    (OUT / (name+".png")).write_bytes(adb("exec-out", "screencap", "-p", binary=True))


try:
    shell("input","keyevent","KEYCODE_WAKEUP")
    shell("wm", "dismiss-keyguard")
    for setting in ["window_animation_scale", "transition_animation_scale", "animator_duration_scale"]:
        shell("settings", "put", "global", setting, "0")
    shell("am", "start", "-W", "-n", PACKAGE+"/com.sqwazer.music.MainActivity")
    find("Ночной драйв")
    capture("home")
    tap("Ночной драйв")
    find("Пауза")
    find("Свернуть плеер")
    capture("player")
    shell("input","keyevent","KEYCODE_HOME")
    time.sleep(2)
    sessions = shell("dumpsys", "media_session")
    (OUT / "media.txt").write_text(sessions)
    assert PACKAGE in sessions and ("state=3" in sessions or "PLAYING" in sessions)
    print("Background playback active", flush=True)
    shell("am", "start", "-W", "-n", PACKAGE+"/com.sqwazer.music.MainActivity")
    tap("Следующий трек")
    find("Тёплый винил")
    tap("Пауза")
    tap("Свернуть плеер")
    tap("Медиатека")
    find("Избранное")
    capture("collection")
    tap("Офлайн")
    find("Выбрать файлы")
    capture("offline")
    print("Device smoke test passed", flush=True)
    tap("Поиск")
    find("В тренде на Audius")
    time.sleep(8)
    capture("search")
    xml = adb("shell", "uiautomator", "dump", "/sdcard/sq-ui.xml")
    text = adb("exec-out", "cat", "/sdcard/sq-ui.xml")
    (OUT / "search.xml").write_text(text)
    print("Audius listed tracks:", text.count("Меню трека"), flush=True)

    # Check the public catalogue separately from deterministic offline assertions.
    if "Меню трека" in text:
        tap("Фонк")
        try:
            find("Треки на Audius")
            find("Меню трека", 18)
            ui = ET.parse(OUT / "last-ui.xml")
            result = next(n for n in ui.iter("node") if n.get("text", "").endswith("  ·  Audius"))
            print("Online search yielded a result", flush=True)
            tap(result.get("text"))
            find("Свернуть плеер")
            find("Пауза", 22)
            time.sleep(3)
            online = shell("dumpsys", "media_session")
            (OUT / "online.txt").write_text(online)
            capture("stream")
            if PACKAGE in online and "PLAYING" in online:
                print("Audius stream playing", flush=True)
            tap("Пауза")
        except (RuntimeError, StopIteration):
            capture("stream-unavailable")
            print("Online playback could not be confirmed", flush=True)

    # Add a labelled local file on this new emulator, then verify the MediaStore path.
    shell("am", "force-stop", PACKAGE)
    adb("push", "app/src/main/res/raw/tide.m4a", "/sdcard/Music/SqFixture.m4a")
    shell("am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE",
          "-d", "file:///sdcard/Music/SqFixture.m4a")
    shell("pm", "grant", PACKAGE, "android.permission.READ_MEDIA_AUDIO")
    time.sleep(3)
    shell("am", "start", "-W", "-n", PACKAGE+"/com.sqwazer.music.MainActivity")
    tap("Офлайн")
    capture("library")
    tap("SqFixture")
    find("Свернуть плеер")
    find("Пауза")
    print("Local MediaStore playback active", flush=True)
    tap("В избранное")
    find("Убрать из избранного")
    tap("Пауза")
    tap("Свернуть плеер")
    tap("Медиатека")
    tap("Избранное")
    find("SqFixture")
    print("Favorite saved", flush=True)
finally:
    capture("last")
    (OUT/"logcat.txt").write_text(adb("logcat", "-d", "-t", "500"))
