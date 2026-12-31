"""Counting points and sharing a finished race, on a real Android phone image: a walk of its own beside phone_check.py, so it's
done in minutes. phone.py comes from lostak/powder-report's android-check folder: see .github/workflows/phone-check.yml."""
import re, sys, time
from phone import Phone, sh

g = Phone("com.lostak.whostarts", "com.example.pooltracker.MainActivity")
g.settle(); g.install(sys.argv[1]); g.open()


def fits(where):
    top, nav = g.bars()
    page = [n for n in g.nodes if n["text"] and n["package"] == g.p]
    g.ok(page and min(n["y1"] for n in page) >= top and max(n["y2"] for n in page) <= nav + 2, f"{where}: nothing under the status or navigation bar")


def closed_by_android():
    """Another app is in front, Android needs the memory and closes this one; then it is opened again."""
    sh("input keyevent 3"); alive = True
    for _ in range(15):                             # Android only closes it once it has really left the screen
        time.sleep(3); sh("am kill " + g.p); time.sleep(1); alive = sh("pidof " + g.p).strip()
        if not alive:
            break
    g.ok(not alive, "Android has closed the app")
    g.open(8)                                       # started the same way as the first time, or Android makes a new screen


g.ok(g.wait("Add your first matchup", 60), "a new phone opens on 'Add your first matchup'")
g.press("Add your first matchup", wait=3); g.look()
box = [b for b in g.nodes if "EditText" in b["class"] and b["y2"] - b["y1"] > 40]
if g.ok(box, "a box to type in"):
    named = [n for n in g.nodes if n["text"] == "Player name"]
    at = next((b for b in sorted(box, key=lambda b: b["y1"]) if any(b["x1"] <= n["x1"] and b["y1"] - 30 <= (n["y1"] + n["y2"]) // 2 <= b["y2"] for n in named)), box[0])
    g.tap(at, 2); g.type("Mike"); time.sleep(1)
    for _ in range(2):
        sh("input tap 1000 2180"); time.sleep(2)
    g.type("Ana"); time.sleep(1); g.press("Add", wait=3)
g.ok(g.wait("Mike", 15), "the matchup is there")
if g.wait("Hide tips", 3):
    g.press("Hide tips", wait=2)


def score():
    """(Mike's wins, Ana's wins) as the top card says them out loud, or None."""
    said = " ".join(g.words()); m, a = (re.search(who + r" (\d+) won, \d+ lost", said) for who in ("Mike", "Ana"))
    return (int(m[1]), int(a[1])) if m and a else None


def reaches(want, seconds=12):
    end = time.time() + seconds
    while g.look() is not None and score() != want and time.time() < end:
        time.sleep(1.5)
    return score() == want


def win(who, after):                                # the winner's side of the card, then "Mike won"
    g.press(who, wait=1.5); g.press(who + " won", wait=1)
    g.ok(reaches(after), f"{who} won: the score is {after}, it says {score()}")


def hold_card():
    """A long press on the top card opens its menu."""
    n = g.wait("Last winner: .*", 20)
    if not n:
        g.shot("no-card"); g.fail(f"the card isn't on screen {g.words()[:30]}"); g.finish(); sys.exit(1)
    x, y = (n["x1"] + n["x2"]) // 2, (n["y1"] + n["y2"]) // 2
    sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(2); g.look()


win("Mike", (1, 0)); win("Ana", (1, 1)); time.sleep(12)

# ---- Count points: a point a tap, a foul below 0, runs, Undo, Android closing the app, on its side, and the win in the score and History
def points(who, said, what):
    end = time.time() + 10
    while g.look() is not None and not g.find(f"{who}, {said}") and time.time() < end:
        time.sleep(1.5)
    return g.ok(g.find(f"{who}, {said}"), f"{what}: {who}, {said} {[w for w in g.words() if 'of 5' in w or 'of 4' in w]}")


def count_points():
    hold_card(); g.shot("card-menu"); return g.press("Count points", wait=3)


before = score(); g.ok(before, f"the matchup's score before the points {before}"); count_points()
if g.ok(g.wait(".*plays to", 8) and g.find("8 · one-pocket"), "setting up a game for points opens"):
    g.shot("points-setup"); fits("the points form"); g.press("50", wait=1)
    for i, number in enumerate("54"):               # a tapped box has its number selected: typing replaces it (looked at again each time, the keyboard moves the form)
        g.look(); g.tap(sorted((b for b in g.nodes if "EditText" in b["class"]), key=lambda b: b["y1"])[i], 1.5); g.type(number)
    g.shot("points-typing"); g.press("Start", wait=3); points("Mike", "0 points of 5", "Mike plays to 5"); points("Ana", "0 points of 4", "Ana to 4"); fits("points")
    for _ in range(3):
        g.press("Mike, .*", wait=0.7)
    points("Mike", "3 points of 5, on a run of 3, best run 3", "three balls"); g.shot("points-run")
    g.press("End turn", wait=1); g.press("Foul by Ana.*", wait=1); points("Ana", "-1 points of 4", "a foul before any ball")
    g.press("Undo the last tap", wait=1); points("Ana", "0 points of 4", "Undo"); g.press("Ana, .*", wait=1)
    closed_by_android(); g.look()
    if not g.find("First to .*"):
        g.wait("More options", 20); count_points()
    points("Mike", "3 points of 5, best run 3", "after Android closed the app"); points("Ana", "1 point of 4", "and Ana's")
    sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(5); g.look(); g.shot("points-sideways"); fits("points sideways")
    g.ok(g.find("End turn") and g.find("Foul by Mike.*") and g.find("Ana, .*"), "on its side both sides and the buttons are there")
    sh("settings put system user_rotation 0"); time.sleep(5)
    for _ in range(2):
        g.press("Mike, .*", wait=1)
    g.ok(g.wait("Mike won 5–1", 8), "Mike wins at his number"); g.shot("points-won"); fits("points won")
    g.press("Undo the last tap", wait=1.5); points("Mike", "4 points of 5.*", "Undo works on the winning ball too"); g.press("Mike, .*", wait=1.5); g.ok(g.wait("Mike won 5–1", 8), "won again")
    g.back(2); g.ok(g.on_top() == g.p and before and reaches((before[0] + 1, before[1])), f"Back closes it and the win counts once: {before}, now {score()}")
    g.press("History .*", wait=3); seen = False
    for _ in range(8):
        g.look(); seen = seen or bool(g.find(".*Mike won · 5–1.*"))
        if seen: break
        sh("input swipe 540 1700 540 700 300"); time.sleep(1.2)
    g.ok(seen, "History says 5–1"); g.shot("points-history"); g.back(2)

# ---- a finished race shared as a picture: the card's button opens Android's share sheet with a real picture, and History has it too
def share_sheet(way):
    end = time.time() + 12
    while g.on_top() == g.p and time.time() < end:
        time.sleep(1.5)
    name = sh(f"run-as {g.p} ls cache/pictures").split()
    head = sh(f"run-as {g.p} sh -c 'head -c 24 cache/pictures/{name[0]} | od -An -tx1'").split() if len(name) == 1 else []
    size = (int("".join(head[16:20]), 16), int("".join(head[20:24]), 16)) if len(head) == 24 else None
    g.look(); g.shot("share-" + way)
    g.ok(g.on_top() != g.p and size == (1080, 1350), f"{way}: the share sheet is up with one picture {name} {size}, on top is {g.on_top()}")
    g.back(2.5)
    if g.on_top() != g.p:
        g.back(2.5)
    g.ok(g.on_top() == g.p, f"{way}: Back leaves the share sheet for the app")


g.close(); g.open(6); hold_card(); g.press("Start a race.*", wait=2.5); g.press("Race to 3", wait=1); g.press("One game shorter", wait=1); g.press("Start race to 2", wait=2.5)
g.look(); was = score()
if g.ok(was, f"the score before the race {was}"):
    win("Ana", (was[0], was[1] + 1)); win("Ana", (was[0], was[1] + 2)); time.sleep(12)
    g.ok(g.wait("Ana won the race to 2.*", 8), "Ana has won the race"); g.shot("race-won")
    if g.press("Share the race as a picture", wait=2):
        share_sheet("card")
    hold_card(); g.ok(g.find("Share the race"), "it's in the long-press menu too"); g.back(2)
    g.press("History .*", wait=3)
    for _ in range(8):
        g.look()
        if g.find(".*won the race to 2.* · \\d+ .*"): break
        sh("input swipe 540 1700 540 900 300"); time.sleep(1.2)
    if g.press(".*won the race to 2.* · \\d+ .*", wait=2):
        share_sheet("history")
    g.back(2)
    if g.on_top() != g.p: g.open(5)
g.finish()
