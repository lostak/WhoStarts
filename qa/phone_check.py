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

# ---- two teams typed on the phone's own keyboard: Next goes from box to box, the tick adds the matchup
g.press("Add your first matchup", wait=3); g.look(); g.shot("new-matchup")
corner = lambda: (sh("input tap 1000 2180"), time.sleep(2))         # the keyboard's own Next / tick key


def typed(who):
    k = g.keyboard(); g.look(); at = next((b for b in boxes() if b["focused"]), None)
    g.ok(k, "the keyboard is open"); g.ok(at and who in at["text"], f"the box takes {who}")
    g.ok(at and at["y2"] <= (k or 9999), f"{who}'s box is above the keyboard ({at and at['y2']} / {k})")
    add = g.find("Add"); g.ok(add and add["y2"] <= (k or 9999), f"Add can be tapped with the keyboard open ({add and add['y2']} / {k})")


free = boxes("Player name")
if g.ok(free, "a box for a player's name is there from the start"):
    g.tap(free[0], 2); g.type("Mike"); typed("Mike"); g.shot("typed")
    corner(); corner(); g.type("Ana"); typed("Ana")                 # past team 2's name, to its player
    # turned on its side and back while typing: what was typed is still there
    sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(5); g.shot("sideways")
    sh("settings put system user_rotation 0"); time.sleep(5); g.look(); said = [b["text"] for b in boxes()]
    sh("input swipe 540 700 540 1700 400"); time.sleep(1.5); g.look(); said += [b["text"] for b in boxes()]
    g.ok("Ana" in said and "Mike" in said, f"names typed are kept when the phone is turned {said}")
    g.shot("back-upright"); g.press("Add", wait=3)
if not g.ok(g.wait("Mike", 10) and g.find("Ana"), "the matchup is there, with a side for each player"):
    g.shot("no-matchup"); g.finish()

# ---- games, Undo, and the score after Android closed the app
def win(who):                                       # the winner's side of the card, then "Mike won"
    g.press(who, wait=1.5); g.press(who + " won", wait=2.5)


if g.wait("Hide tips", 3):
    g.press("Hide tips", wait=2)
for who in ("Mike", "Mike", "Ana"):
    win(who)
g.look(); print("on screen:", g.words()); g.shot("three-games"); fits("three games logged")
score = lambda: [w for w in g.words() if re.fullmatch(r"\d+", w)]
three = score(); g.ok("2" in three and "1" in three, f"2 games for Mike, 1 for Ana {three}")
win("Ana"); g.press("Undo", seconds=6, wait=2); g.look()
g.ok(score() == three, f"Undo takes the game back {score()}")
g.close(); g.open(6); g.wait("Mike", 20)
g.ok(score() == three, f"the score is kept after the app was closed {score()}")

# ---- every way in and Back out
for name, by in (("Player leaderboard", "Mike"), ("Scoreboard", "Mike.*"), ("Matchup settings", "Delete matchup")):
    if g.press(name, wait=2.5):
        g.look(); g.shot(name.lower().replace(" ", "-")); g.ok(g.find(by), f"{name} opens")
        g.back(2); g.ok(g.on_top() == g.p and g.wait("Mike", 8), f"Back closes {name}, not the app")

# ---- the widget on the home screen: it counts a game, and the app knows
g.press("More options"); g.press("Add home-screen widget", wait=4); g.look(); print("widget:", g.words()); g.shot("widget-ask")
g.press(r"(?i)add( to home screen| automatically|)", seconds=8, wait=5); sh("input keyevent 3"); time.sleep(4); g.look()
print("home:", g.words())
if not g.find(".*Mike.*"):                         # it can land on the next page of the home screen
    sh("input swipe 900 1200 150 1200 250"); time.sleep(3); g.look(); print("next page:", g.words())
g.shot("widget")
g.ok(g.find(".*Mike.*") and g.find(".*Ana.*"), "the widget shows both players")
won = g.find("(?i).*Mike won.*")
if g.ok(won, "the widget has a button for Mike"):
    g.tap(won, 4); g.shot("widget-tapped"); g.open(5); g.wait("Mike", 20)
    g.ok("3" in score() and "1" in score(), f"a win tapped on the widget is in the app {score()}")
g.back(2); g.ok(g.on_top() != g.p, "Back on the first screen leaves the app")
g.finish()
