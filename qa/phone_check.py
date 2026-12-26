"""WhoStarts used on a real Android phone image the way a person does: names typed on the phone's keyboard, the phone turned
on its side, Back, games logged, the app closed and opened, and the home-screen widget added and tapped.
phone.py (the hands and eyes) comes from lostak/powder-report's android-check folder: see .github/workflows/phone-check.yml."""
import re, sys, time
from phone import Phone, sh

g = Phone("com.lostak.whostarts", "com.example.pooltracker.MainActivity")
g.settle(); g.install(sys.argv[1]); g.open()


def boxes(label=""):
    """The text boxes on screen, top first; with a label, those that carry it."""
    named = [n for n in g.nodes if n["text"] == label]
    inside = lambda b, n: b["x1"] <= n["x1"] and n["x2"] <= b["x2"] and b["y1"] - 30 <= (n["y1"] + n["y2"]) // 2 <= b["y2"]
    return sorted((b for b in g.nodes if "EditText" in b["class"] and b["y2"] - b["y1"] > 40 and (not label or b["text"] == label or any(inside(b, n) for n in named))),
                  key=lambda b: b["y1"])


def fits(where):
    top, nav = g.bars()
    page = [n for n in g.nodes if n["text"] and n["package"] == g.p]
    g.ok(page and min(n["y1"] for n in page) >= top and max(n["y2"] for n in page) <= nav + 2, f"{where}: nothing under the status or navigation bar")


g.ok(g.wait("Add your first matchup", 60), "a new phone opens on 'Add your first matchup'")
fits("first screen"); g.shot("first")

# ---- two teams typed on the phone's own keyboard
g.press("Add your first matchup", wait=2)
for i, who in enumerate(("Mike", "Ana")):
    g.look()
    if i:                                          # the second team is further down: scroll inside the box, as a thumb would
        if g.keyboard():
            g.back()
        sh("input swipe 540 1300 540 700 400"); time.sleep(1.5); g.look()
    more = [n for n in g.nodes if n["text"] == "Add player"]
    if g.ok(more, f"'Add player' for {who}'s team"):
        g.tap(more[-1], 2); g.look()
    free = [b for b in boxes("Player name") if not b["text"] or b["text"] == "Player name"]
    if not g.ok(free, f"a box for {who}'s name"):
        print([(n["class"], n["text"], n["y1"]) for n in g.nodes if n["text"] or "Edit" in n["class"]]); continue
    g.tap(free[-1], 2); g.type(who); k = g.keyboard(); g.look(); at = next((b for b in boxes() if b["focused"]), None)
    g.ok(k, "the keyboard opens"); g.ok(at and who in at["text"], f"the box takes {who}")
    g.ok(at and at["y2"] <= (k or 9999), f"{who}'s box is above the keyboard ({at and at['y2']} / {k})")
    add = g.find("Add"); g.ok(add and add["y2"] <= (k or 9999), f"the Add button can be reached with the keyboard open ({add and add['y2']} / {k})")
g.shot("typed")

# ---- the phone turned on its side while typing: what was typed is still there
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(5); g.look(); g.shot("sideways")
g.ok(any("Mike" in w or "Ana" in w for w in g.words()), "names typed are kept when the phone is turned")
sh("settings put system user_rotation 0"); time.sleep(4)
if g.keyboard():
    g.back()
g.press("Add", wait=3)
g.ok(g.wait("Mike won", 10) and g.find("Ana won"), "the matchup is there, with a button for each player")

# ---- games, Undo, and the score after Android closed the app
for who in ("Mike", "Mike", "Ana"):
    g.press(who + " won", wait=2)
g.look(); print("on screen:", g.words()); g.shot("three-games"); fits("three games logged")
score = lambda: [w for w in g.words() if re.fullmatch(r"\d+", w)]
three = score(); g.ok("2" in three and "1" in three, f"2 games for Mike, 1 for Ana {three}")
g.press("Ana won", wait=1); g.press("Undo", seconds=6, wait=2); g.look()
g.ok(score() == three, f"Undo takes the game back {score()}")
g.close(); g.open(6); g.wait("Mike won", 20)
g.ok(score() == three, f"the score is kept after the app was closed {score()}")

# ---- every way in and Back out
for name, by in (("Player leaderboard", "Mike"), ("Scoreboard", "Mike.*"), ("Matchup settings", "Delete matchup")):
    if g.press(name, wait=2.5):
        g.look(); g.shot(name.lower().replace(" ", "-")); g.ok(g.find(by), f"{name} opens")
        g.back(2); g.ok(g.on_top() == g.p and g.wait("Mike won", 8), f"Back closes {name}, not the app")

# ---- the widget on the home screen: it counts a game, and the app knows
g.press("More options"); g.press("Add home-screen widget", wait=4); g.look(); print("widget:", g.words()); g.shot("widget-ask")
g.press(r"(?i)add( to home screen| automatically|)", seconds=8, wait=5); sh("input keyevent 3"); time.sleep(4); g.look()
print("home:", g.words())
if not g.find(".*Mike.*"):                         # it can land on the next page of the home screen
    sh("input swipe 900 1200 150 1200 250"); time.sleep(3); g.look(); print("next page:", g.words())
g.shot("widget")
g.ok(g.find(".*Mike.*") and g.find(".*Ana.*"), "the widget shows both players")
won = g.find("(?i).*Mike won.*") or g.find("Mike")
if g.ok(won, "the widget has a button for Mike"):
    g.tap(won, 4); g.shot("widget-tapped"); g.open(5); g.wait("Mike won", 20)
    g.ok("3" in score() and "1" in score(), f"a win tapped on the widget is in the app {score()}")
g.back(2); g.ok(g.on_top() != g.p, "Back on the first screen leaves the app")
g.finish()
