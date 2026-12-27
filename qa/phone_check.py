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
    g.shot("back-upright")
    closed_by_android(); g.look(); said = [b["text"] for b in boxes()]
    for swipe in ("700 540 1700", "1500 540 700"):      # both ends of the form: it need not come back scrolled as it was
        sh(f"input swipe 540 {swipe} 400"); time.sleep(1.5); g.look(); said += [b["text"] for b in boxes()]
    g.ok("Ana" in said and "Mike" in said, f"names typed are kept when Android closes the app in the background {said}")
    g.shot("back-after-android-closed-it"); g.press("Add", wait=3)
if not g.ok(g.wait("Mike", 10) and g.find("Ana"), "the matchup is there, with a side for each player"):
    g.shot("no-matchup"); g.finish()

# ---- games, Undo, and the score after Android closed the app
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


if g.wait("Hide tips", 3):
    g.press("Hide tips", wait=2)
win("Mike", (1, 0)); win("Mike", (2, 0)); win("Ana", (2, 1))
g.shot("three-games"); fits("three games logged")
win("Ana", (2, 2)); g.press("Undo", seconds=6, wait=1)
g.ok(reaches((2, 1)), f"Undo takes the game back {score()}")
g.press("Ana", wait=1.5); g.ok(g.wait("Ana won", 6), "a tapped name asks before it counts"); g.press("Ana", wait=2); g.look()
g.ok(not g.find("Ana won") or g.find("Undo"), "a second tap on the name takes it back"); g.ok(score() == (2, 1), f"and nothing was counted {score()}")
g.close(); g.open(6); g.wait("Mike", 20)
g.ok(reaches((2, 1)), f"the score is kept after the app was closed {score()}")
closed_by_android(); g.ok(reaches((2, 1), 25), f"and after Android closed it in the background {score()}")

# ---- every way in and Back out: a word only that screen has
for name, only in (("Player leaderboard", "Across 1 matchup"), ("Scoreboard", ".*(This session|(?i:shot clock)).*"), ("Matchup settings", "Save")):
    if g.press(name, wait=2.5):
        there = g.wait(only, 8); print(name, "says:", g.words()); g.shot(name.lower().replace(" ", "-")); g.ok(there, f"{name} opens")
        g.back(2); g.ok(g.on_top() == g.p and g.wait("Last winner: .*", 8), f"Back closes {name}, not the app")

# ---- Back closes an open menu, and only that. (Since Android 16 a menu has to ask for Back itself: on his Pixel 10 it stayed
# open and Back did nothing, Dec 27 2026. The phone here has to be Android 16 or newer to see it.)
g.ok(int(sh("getprop ro.build.version.sdk").strip() or 0) >= 36, "this phone is on Android 16 or newer")


def menu(name, only, still):
    """Opens it, sees a line only it has, goes Back: the line is gone and what was behind is there."""
    if not g.press(name, wait=2.5):
        return
    there = g.wait(only, 8); g.shot("menu-" + re.sub(r"\W+", "-", name.lower())); g.ok(there, f"the menu '{name}' opens")
    g.back(2); g.look(); gone = not g.find(only)
    g.ok(gone and g.on_top() == g.p and g.find(still), f"Back closes the menu '{name}' and nothing else")
    if not gone:                                    # out of the way for what comes next
        sh("input tap 540 2250"); time.sleep(2)


menu("More options", "Year in review", "Last winner: .*")
menu("House rule: .*", "(Loser breaks|Alternat.*)", "Last winner: .*")
if g.press("Scoreboard", wait=2.5):
    menu("Shot clock settings", "Beep", "Shot clock settings")
    g.close(); g.open(6); g.wait("Mike", 20)

# ---- every form with a box to type in: the lowest box is tapped first, before any other, and the keyboard goes again.
# (In Tee Watch that box stayed hidden behind the keyboard, and the last button could be cut off afterwards: Dec 26 2026.)
def lowest_first(form, way, last):
    g.close(); g.open(6); g.wait("More options", 20)
    for step in way:
        g.press(step, wait=2.5)
    if not g.ok(g.wait(last, 10), f"{form} opens"):
        g.shot("form-missing"); return
    for _ in range(2):
        sh("input swipe 540 1300 540 700 300"); time.sleep(1)
    time.sleep(1); g.look()
    if g.keyboard():                                # Rename opens with the keyboard up: its own size is without it
        g.back(3); g.look()
    for _ in range(3):                              # only a sliver of the lowest box left under the heading: a little back
        if not boxes() or boxes()[-1]["y2"] - boxes()[-1]["y1"] > 100:
            break
        sh("input swipe 540 900 540 1050 600"); time.sleep(1.5); g.look()
    before = g.find(last); there = boxes()
    if not g.ok(before and there, f"{form}: a box to type in, and {last}"):
        g.shot("form-no-box"); return
    g.tap(there[-1], 5); g.look(); k = g.keyboard(); at = next((b for b in boxes() if b["focused"]), None); end = g.find(last)
    name = form.lower().replace(" ", "-"); g.shot("lowest-" + name)
    g.ok(k and at and at["y2"] <= k and at["y2"] - at["y1"] > 100, f"{form}: the lowest box shows whole above the keyboard ({at and (at['y1'], at['y2'])} / {k})")
    g.ok(k and end and end["y2"] <= k, f"{form}: {last} can be tapped with the keyboard open ({end and end['y2']} / {k})")
    g.back(3); g.look(); end = g.find(last)
    g.ok(not g.keyboard() and end and abs(end["y2"] - before["y2"]) <= 30, f"{form}: back to its size without the keyboard ({before['y2']} -> {end and end['y2']})")
    g.press("Cancel", wait=2)


lowest_first("New matchup", ["Add matchup"], "Add")
lowest_first("Matchup settings", ["Matchup settings"], "Save")
lowest_first("New tournament", ["More options", "Tournaments", "New tournament"], "Start tournament")
lowest_first("Game night", ["More options", "Game night"], "Start game night")
lowest_first("Rename", ["Player leaderboard", ".*Mike.*", "Rename Mike"], "Rename")
g.close(); g.open(6); g.ok(g.wait("Mike", 20) and reaches((2, 1)), f"nothing was changed by looking {score()}")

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
    g.ok(reaches((3, 1)), f"a win tapped on the widget is in the app {score()}")
g.back(2); g.ok(g.on_top() != g.p, "Back on the first screen leaves the app")
g.finish()
