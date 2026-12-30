#!/usr/bin/env python3
"""Plays the installed app on a running Android, the way a person would: it reads the screen and taps.

    tools/phone_test.py --old before.apk --new after.apk --package io.github.abecedapo.tabiji --out build/phone
                        [--anki AnkiDroid.apk --anki-test integration-anki-androidTest.apk]

It installs the old version, plays, installs the new one over it, and checks that nothing got lost. Then it turns the
phone, changes the letters and the colours, and taps around at random. With --anki it also reviews cards from a
real AnkiDroid. The run ends with an error as soon as the game crashes or something is missing.
"""
import argparse
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ACTIVITY = "io.github.abecedapo.tabiji.MainActivity"
ANKI = "com.ichi2.anki"


class Missing(Exception):
    pass


class Node:
    def __init__(self, element):
        self.text, self.says = element.get("text", ""), element.get("content-desc", "")
        self.kind, self.clickable, self.enabled = element.get("class", ""), element.get("clickable") == "true", element.get("enabled") == "true"
        self.package = element.get("package", "")
        self.left, self.top, self.right, self.bottom = map(int, re.findall(r"-?\d+", element.get("bounds", "[0,0][0,0]")))

    @property
    def middle(self):
        return (self.left + self.right) // 2, (self.top + self.bottom) // 2

    def named(self, name, exact=True):
        both = (self.text, self.says)
        return any(name == b for b in both) if exact else any(name in b for b in both)


class Phone:
    def __init__(self, package, out):
        self.package, self.out, self.count = package, out, 0
        out.mkdir(parents=True, exist_ok=True)
        self.level = int(self.sh("getprop ro.build.version.sdk"))
        self.width, self.height = map(int, re.findall(r"(\d+)x(\d+)", self.sh("wm size"))[-1])

    def adb(self, *args, check=True, seconds=180):
        done = subprocess.run(["adb", *args], capture_output=True, timeout=seconds)
        text = (done.stdout + done.stderr).decode("utf-8", "replace")
        if check and done.returncode != 0:
            raise RuntimeError(f"adb {' '.join(args)}: {text.strip()}")
        return text

    def sh(self, command, check=True):
        return self.adb("shell", command, check=check).strip()

    def install(self, apk):
        said = self.adb("install", "-r", str(apk), seconds=300)
        if "Success" not in said:
            raise RuntimeError(f"{apk} was not installed: {said}")

    def nodes(self):
        for _ in range(6):
            said = self.sh("uiautomator dump /data/local/tmp/screen.xml", check=False)
            if "dumped" in said:
                raw = self.adb("exec-out", "cat", "/data/local/tmp/screen.xml")
                try:
                    return [Node(e) for e in ET.fromstring(raw[raw.index("<"):raw.rindex(">") + 1]).iter("node")]
                except (ET.ParseError, ValueError):
                    pass
            time.sleep(1)
        raise Missing(f"The screen could not be read: {said}")

    def texts(self):
        return [t for n in self.nodes() if n.package == self.package for t in (n.text or n.says,) if t]

    def find(self, name, exact=True, nodes=None):
        return next((n for n in nodes or self.nodes() if n.named(name, exact) and n.bottom - n.top > 4), None)

    def shot(self, name):
        self.count += 1
        png = subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True, timeout=60).stdout
        (self.out / f"{self.count:02d}-{name}.png").write_bytes(png)

    def touch(self, x, y):
        self.sh(f"input tap {x} {y}")
        time.sleep(0.6)

    def swipe(self, down=True):
        a, b = (0.72, 0.34) if down else (0.34, 0.72)
        self.sh(f"input swipe {self.width // 2} {int(self.height * a)} {self.width // 2} {int(self.height * b)} 350")
        time.sleep(0.7)

    def look(self, name, exact=True, seconds=8):
        """Waits for a text without scrolling."""
        end = time.time() + seconds
        while True:
            node = self.find(name, exact)
            if node:
                return node
            if time.time() > end:
                raise Missing(f'"{name}" is not on the screen')
            time.sleep(0.5)

    def reach(self, name, exact=True, swipes=14):
        """Scrolls until a text shows, first down and then up again."""
        for down in (True, False):
            before = None
            for _ in range(swipes):
                nodes = self.nodes()
                node = self.find(name, exact, nodes)
                if node:
                    return node
                here = [(n.text, n.says, n.top) for n in nodes]
                if here == before:
                    break
                before = here
                self.swipe(down)
        raise Missing(f'"{name}" is nowhere on this page')

    def tap(self, name, then=None, exact=True, gone=False):
        """Taps on a text. [then] has to show up afterwards, or with [gone] the text has to leave."""
        for attempt in range(3):
            x, y = self.reach(name, exact).middle
            self.touch(x, y)
            if then is None and not gone:
                return
            try:
                if then:
                    self.look(then, exact=False, seconds=6)
                    return
                if not self.find(name, exact):
                    return
            except Missing:
                if attempt == 2:
                    raise
        raise Missing(f'"{name}" stayed after three taps')

    def alive(self):
        return bool(self.sh(f"pidof {self.package}", check=False))

    def healthy(self, when):
        crash = self.adb("logcat", "-b", "crash", "-d", check=False)
        if self.package in crash:
            raise RuntimeError(f"The game crashed {when}:\n{crash[-6000:]}")
        stuck = [l for l in self.adb("logcat", "-d", "-s", "ActivityManager:E", check=False).splitlines() if "ANR in " + self.package in l]
        if stuck:
            raise RuntimeError(f"The game did not answer {when}: {stuck[-1]}")
        if not self.alive():
            raise RuntimeError(f"The game was gone {when}")

    def start(self):
        said = self.sh(f"am start -W -n {self.package}/{ACTIVITY}")
        time.sleep(1.5)
        return int((re.search(r"TotalTime: (\d+)", said) or [0, "0"])[1])

    def stop(self):
        self.sh(f"am force-stop {self.package}")

    def memory(self):
        found = re.search(r"TOTAL(?: PSS)?:?\s+(\d+)", self.sh(f"dumpsys meminfo {self.package}"))
        return int(found[1]) // 1024 if found else 0


def say(*words):
    print(*words, flush=True)


def begin(p):
    """A new character that talks, travels, keeps a moment and learns the first lesson."""
    p.shot("title")
    p.tap("Begin the journey", then="New character")
    field = next(n for n in p.nodes() if n.kind.endswith("EditText"))
    p.touch(*field.middle)
    p.sh("input keyevent --longpress 123")
    p.sh("input keyevent " + " ".join(["67"] * 16))
    p.sh("input text Mika")
    time.sleep(1)
    p.look("Mika")
    if "mInputShown=true" in p.sh("dumpsys input_method"):
        p.sh("input keyevent 111")
        time.sleep(1)
    p.shot("create")
    p.tap("Bow")
    p.tap("Begin", then="Village square")
    p.shot("square")
    p.tap("Haru", then="Nice to meet you, Haru.")
    p.tap("Nice to meet you, Haru.", then="What do you need?")
    p.tap("What do you need?", then="I will have a look.")
    p.tap("I will have a look.", then="I will remember.")
    p.tap("I will remember.", then="Get ready at Tetsu")
    p.tap("Forge", then="Forge, ")
    # Now and then somebody stands in the middle of the road.
    if p.find("Leave"):
        p.shot("road")
        p.tap("Leave", gone=True)
    p.look("Smith")
    p.shot("forge")
    say("  learning the first lesson")
    p.tap("Learn", then="Learn: ")
    p.tap("Learn: ", exact=False)
    lesson(p)
    p.shot("learn")


SIGNS = dict(zip("あいうえおかきくけこ", "a i u e o ka ki ku ke ko".split()))


def spell(sound):
    """The signs of a word written in Latin letters, or nothing if some of them are unknown."""
    signs = []
    while sound:
        sign = next((s for s, l in SIGNS.items() if len(l) == 2 and sound.startswith(l)), None) or next((s for s, l in SIGNS.items() if sound.startswith(l)), None)
        if not sign:
            return []
        signs.append(sign)
        sound = sound[len(SIGNS[sign]):]
    return signs


def lesson(p):
    """Reads the signs like somebody who knows them, and otherwise never gives the same wrong answer twice."""
    tried = {}
    for step in range(120):
        nodes = [n for n in p.nodes() if n.package == p.package]
        done = p.find("Done", nodes=nodes)
        if done:
            p.shot("lesson-end")
            p.touch(*done.middle)
            say(f"  finished after {step} pages")
            return
        on = p.find("Go on", nodes=nodes)
        if on:
            if step < 2:
                p.shot(f"lesson-{step}")
            p.touch(*on.middle)
            continue
        if p.find("Take back", nodes=nodes):
            # A word to put together: tap its signs in order. A sign may be needed twice and is there twice then.
            signs, used = next((w for w in (spell(n.text) for n in nodes if n.text.isascii() and n.text.islower()) if w), []), []
            for sign in signs or ["か"]:
                tile = next((n for n in nodes if n.text == sign and n not in used and n.top > p.height * 0.25), None)
                if tile:
                    used.append(tile)
                    p.touch(*tile.middle)
            p.touch(*p.look("Check").middle)
            continue
        # An answer is a wide button in the lower half. Its words are nodes of their own inside of it.
        buttons = [n for n in nodes if n.clickable and n.enabled and n.right - n.left > p.width * 0.3 and n.top > p.height * 0.25]
        words = [n for n in nodes if n.text]
        options = {}
        for b in buttons:
            inside = [n.text for n in words if n.left >= b.left and n.right <= b.right and n.top >= b.top and n.bottom <= b.bottom]
            if inside:
                options[inside[0]] = b
        if not options:
            time.sleep(0.6)
            continue
        asked = tuple(n.text for n in words if not any(b.left <= n.left and n.right <= b.right and b.top <= n.top and n.bottom <= b.bottom for b in buttons) and not n.text.endswith(" left"))
        right = [o for o in options if any(SIGNS.get(t) == o or SIGNS.get(o) == t for t in asked)]
        before = tried.setdefault(asked, [])
        choice = next((o for o in right + list(options) if o not in before), next(iter(options)))
        before.append(choice)
        p.touch(*options[choice].middle)
    raise Missing("The lesson never came to an end")


PAGES = ("World", "Learn", "Journal", "Bag", "Hero")


def tab(p, name):
    nodes = [n for n in p.nodes() if n.text == name or n.says.startswith(name)]
    if not nodes:
        raise Missing(f"There is no way to {name}")
    p.touch(*max(nodes, key=lambda n: n.top).middle)


def pages(p, shots=None):
    """What the first screen of every section says."""
    said = {}
    for name in PAGES:
        tab(p, name)
        time.sleep(0.8)
        said[name] = p.texts()
        if shots:
            p.shot(f"{shots}-{name.lower()}")
    tab(p, "World")
    return said


def compare(before, after, strict):
    # The day in the game goes on meanwhile.
    before, after = ({name: [re.sub(r"(?i)\b(night|morning|day|evening)\b", "some time", t) for t in said[name]] for name in PAGES} for said in (before, after))
    for name in PAGES:
        gone, came = [t for t in before[name] if t not in after[name]], [t for t in after[name] if t not in before[name]]
        if gone or came:
            say(f"  {name}: no longer {gone}, now {came}")
            if strict:
                raise RuntimeError(f"{name} is not what it was before")


def edition(p):
    tab(p, "Hero")
    p.tap("Settings", then="Restore points")
    text = p.reach("ersion ", exact=False).text
    p.shot("settings")
    p.sh("input keyevent 4")
    time.sleep(1)
    return text


def fight(p):
    """One fight for practice, with whatever is allowed, until it is over."""
    tab(p, "Hero")
    p.tap("Settings", then="Restore points")
    p.tap("Practise a fight")
    p.shot("fight")
    for step in range(120):
        nodes = p.nodes()
        if p.find("Fight again", nodes=nodes):
            p.shot("fight-end")
            p.tap("Back", gone=True)
            return step
        options = [n for n in nodes if n.package == p.package and n.clickable and n.enabled and n.top > p.height * 0.45]
        attack = p.find("Attack", nodes=nodes)
        pick = attack if attack and step % 4 else (options[step % len(options)] if options else None)
        if pick:
            p.touch(*pick.middle)
    raise Missing("The fight never came to an end")


def looks(p):
    """Turned, dark and with large letters. The page has to stay, and nothing may crash."""
    tab(p, "Journal")
    before = p.texts()
    p.sh("settings put system accelerometer_rotation 0")
    p.sh("settings put system user_rotation 1")
    time.sleep(3)
    p.width, p.height = p.height, p.width
    p.shot("lying")
    if not set(before[:2]) & set(p.texts()):
        raise RuntimeError("Turning the phone led to another page")
    pages(p, "lying")
    p.sh("settings put system user_rotation 0")
    p.width, p.height = p.height, p.width
    time.sleep(3)
    p.sh("settings put system font_scale 1.8")
    if p.level >= 29:
        p.sh("cmd uimode night yes")
    time.sleep(3)
    p.healthy("after the letters grew")
    pages(p, "large-dark")
    p.sh("settings put system font_scale 1.0")
    if p.level >= 29:
        p.sh("cmd uimode night no")
    time.sleep(3)


def smooth(p):
    """How long a moving page takes. Without a graphics chip the pictures take most of it, so this looks at the game's own part."""
    for name in ("World", "Learn", "Hero"):
        tab(p, name)
        time.sleep(1)
        p.sh(f"dumpsys gfxinfo {p.package} reset")
        for down in (True, True, True, False, False, False):
            p.swipe(down)
        rows = [line.split(",") for line in p.sh(f"dumpsys gfxinfo {p.package} framestats").splitlines() if line.count(",") > 8]
        heads = next((r for r in rows if r[0] == "Flags"), None)
        if not heads:
            continue
        begin, end = heads.index("HandleInputStart"), heads.index("SyncQueued")
        own = sorted((int(r[end]) - int(r[begin])) / 1e6 for r in rows if r[0] == "0" and int(r[begin]) > 0)
        if own:
            say(f"  {name}: {len(own)} frames, half of them within {own[len(own) // 2]:.1f} ms, nine of ten within {own[len(own) * 9 // 10]:.1f} ms")


def anki(p, apk, test):
    """Installs AnkiDroid next to the game, opens it once and reviews two cards from the game."""
    p.install(apk)
    if p.level >= 30:
        p.sh(f"appops set {ANKI} MANAGE_EXTERNAL_STORAGE allow", check=False)
    for right in ("READ_EXTERNAL_STORAGE", "WRITE_EXTERNAL_STORAGE", "POST_NOTIFICATIONS"):
        p.sh(f"pm grant {ANKI} android.permission.{right}", check=False)
    p.sh(f"monkey -p {ANKI} -c android.intent.category.LAUNCHER 1")
    time.sleep(12)
    p.shot("anki")
    for step in range(8):
        nodes = p.nodes()
        words = [n.text or n.says for n in nodes if n.text or n.says]
        say(f"  AnkiDroid shows {words[:14]}")
        if any(n.named("Collection is empty") or n.named("Default") or n.named("Create deck") for n in nodes):
            break
        on = next((n for n in (p.find(t, nodes=nodes) for t in ("Get started", "GET STARTED", "Continue", "CONTINUE", "OK", "Allow", "ALLOW", "Close", "CLOSE", "Skip", "SKIP")) if n), None)
        if on:
            p.touch(*on.middle)
        time.sleep(4)
    p.shot("anki-ready")
    p.install(test)
    said = p.sh("am instrument -w -r io.github.abecedapo.tabiji.anki.test/androidx.test.runner.AndroidJUnitRunner")
    say(said[-3500:])
    if "OK (2 tests)" not in said:
        raise RuntimeError("The test against AnkiDroid failed")
    p.start()
    tab(p, "Learn")
    p.tap("Your own cards", then="Allow access")
    p.shot("cards-ask")
    p.tap("Allow access")
    time.sleep(2)
    p.shot("cards-permission")
    allow = next((n for n in p.nodes() if n.text.lower() in ("allow", "while using the app")), None)
    if allow:
        p.touch(*allow.middle)
    p.look("Your decks", seconds=10)
    p.shot("cards-decks")
    p.tap("Screens", exact=False)
    p.reach("2 due", exact=False) if p.find("2 due", exact=False) else p.reach("2 new", exact=False)
    p.shot("cards-chosen")
    p.tap("Turn cards over", exact=False)
    for n in range(2):
        p.tap("Show the answer", then="Easy")
        p.shot(f"cards-back-{n}")
        p.tap("Easy", exact=False)
        time.sleep(2)
    p.look("2 answers went to AnkiDroid.", seconds=10)
    p.shot("cards-end")
    p.tap("Back to your decks", then="Your decks")
    p.reach("0 due, 0 new", exact=False)
    p.healthy("while reviewing cards")
    p.sh("input keyevent 4")


def main():
    ask = argparse.ArgumentParser()
    ask.add_argument("--old", type=Path, required=True)
    ask.add_argument("--new", type=Path, required=True)
    ask.add_argument("--package", required=True)
    ask.add_argument("--out", type=Path, required=True)
    ask.add_argument("--anki", type=Path)
    ask.add_argument("--anki-test", type=Path)
    a = ask.parse_args()
    p = Phone(a.package, a.out)
    say(f"Android API {p.level}, {p.width} x {p.height}")
    p.sh("settings put global window_animation_scale 0; settings put global transition_animation_scale 0; settings put global animator_duration_scale 0")
    p.sh("svc power stayon true")
    p.sh("input keyevent 82")
    p.sh("settings put system user_rotation 0")
    p.sh(f"pm uninstall {p.package}", check=False)
    p.adb("logcat", "-c", check=False)
    try:
        say(f"Installing the version before: {a.old.stat().st_size / 1e6:.1f} MB")
        p.install(a.old)
        p.start()
        begin(p)
        old = edition(p)
        say(f"  it says {old}")
        before = pages(p, "before")
        p.healthy("in the version before")

        say("Closing and opening it again")
        p.stop()
        p.start()
        compare(before, pages(p), strict=True)

        say(f"Installing the new version over it: {a.new.stat().st_size / 1e6:.1f} MB")
        p.install(a.new)
        starts = []
        for _ in range(4):
            p.stop()
            starts.append(p.start())
        say(f"  opens in {sorted(starts[1:])[1]} ms, the first time in {starts[0]} ms")
        new = edition(p)
        say(f"  it says {new}")
        if new == old:
            raise RuntimeError("The new version has the same number as the one before")
        after = pages(p, "after")
        compare(before, after, strict=False)
        for page, text in (("World", "Tetsu"), ("Journal", "Get ready at Tetsu"), ("Hero", "Mika")):
            if not any(text in t for t in after[page]):
                raise RuntimeError(f'"{text}" got lost with the update')
        p.healthy("after the update")

        say("A fight")
        say(f"  over after {fight(p)} taps")
        p.healthy("in a fight")

        say("Android needs the memory while the game is in the background")
        p.stop()
        p.start()
        steady = pages(p)
        p.sh("input keyevent 3")
        time.sleep(2)
        p.sh(f"am kill {p.package}")
        time.sleep(1)
        say(f"  {'still there' if p.alive() else 'closed by Android'}")
        p.start()
        compare(steady, pages(p), strict=True)

        say("Turned, dark, large letters")
        looks(p)
        p.healthy("with other settings")
        say("Moving a long page")
        smooth(p)
        say(f"  {p.memory()} MB of memory in use")

        if a.anki:
            say("Cards from AnkiDroid")
            anki(p, a.anki, a.anki_test)

        say("Tapping around at random")
        p.sh(f"monkey -p {p.package} --throttle 60 --pct-syskeys 0 --pct-appswitch 4 --ignore-security-exceptions -s 7 4000", check=False)
        crash = p.adb("logcat", "-b", "crash", "-d", check=False)
        if p.package in crash:
            raise RuntimeError(f"The game crashed:\n{crash[-6000:]}")
        p.start()
        p.healthy("after random taps")
        p.shot("random")
        say(f"  {p.memory()} MB of memory in use")
        p.stop()
        p.start()
        p.healthy("when it was opened again")
        say("Everything works.")
    except Exception as problem:
        try:
            p.shot("problem")
            say("On the screen:", [n.text or n.says for n in p.nodes() if n.text or n.says])
        except Exception as second:
            say(f"The screen could not be read: {second}")
        (a.out / "log.txt").write_text(p.adb("logcat", "-d", "-t", "4000", check=False))
        say(f"FAILED: {problem}")
        sys.exit(1)


if __name__ == "__main__":
    main()
