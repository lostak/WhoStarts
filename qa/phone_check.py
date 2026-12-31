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

# ---- a game night with winner stays on: a third name typed in, the line set up, and three wins logged on it. After each one
# the loser is at the back and the next one up is at the table, also after Undo and after the app was closed.
def at_table(holder, challenger, waiting, what):
    """Who the two big buttons and the line show."""
    end = time.time() + 12
    while True:
        g.look(); seats = [n["text"] for n in g.nodes if n["text"].startswith("Record a win for ")][:2]
        first = g.find(".*, 1st in line"); right = (len(seats) == 2 and any(re.match(rf"Record a win for {holder}\. (Stays on|\d+ in a row)", s) for s in seats)
            and any(re.match(rf"Record a win for {challenger}\. Challenger", s) for s in seats) and (first["text"] if first else "") == (waiting and waiting + ", 1st in line"))
        if right or time.time() > end:
            return g.ok(right, f"{what}: {holder} stays on, {challenger} is up, {waiting or 'nobody'} waits {seats, first and first['text']}")
        time.sleep(1.5)


g.open(5); g.wait("Mike", 20)
g.press("More options"); g.press("Game night", wait=2.5); g.wait("Start game night", 10)
if g.ok(boxes("Add a player"), "the night's form has a box for a new name"):
    g.tap(boxes("Add a player")[0], 3); g.type("Cy"); corner(); g.back(3); g.look()
    g.ok(g.find("Cy"), "Cy is on the list"); g.shot("night-form")
g.press("Start game night", wait=3)
if not g.wait("Standings", 6):
    g.press("Game night, .*", wait=3)
g.ok(g.wait("Winner stays on", 10), "three players: the night offers winner stays on"); fits("game night")
g.press("Set up", wait=3); g.ok(g.wait("First game: .*", 8), "setting up the line opens")
for who in ("Mike", "Ana", "Cy"):                   # the names behind the dialog aren't in reach, so these are its chips
    g.press(who, wait=1)
g.look(); g.ok(g.find("First game: Mike vs Ana"), "the first two tapped play first"); g.shot("line-setup"); fits("line setup")
g.press("Start", wait=2.5)
g.ok(g.wait("Record a win for Mike.*", 8) and g.find("Record a win for Ana.*") and g.find("Cy, 1st in line"), "Mike and Ana at the table, Cy waits"); g.shot("line")
g.press("Record a win for Mike.*", wait=1); bar = g.wait("Mike won.*", 6); print("bar:", bar and bar["text"]); g.shot("line-won")
g.ok(bar and "Cy is up" in bar["text"], "the bar says who is up next")
g.press("Lost on the 8", seconds=5, wait=1); g.ok(g.wait("Mike won.*Ana lost it on the 8.*", 6), "one tap says how it was won")
at_table("Mike", "Cy", "Ana", "first game")
g.press("Record a win for Cy.*", wait=1.5); at_table("Cy", "Ana", "Mike", "second game")
g.press("Undo", seconds=6, wait=1); at_table("Mike", "Cy", "Ana", "Undo")
g.press("Record a win for Cy.*", wait=1.5); at_table("Cy", "Ana", "Mike", "second game again")
g.press("Record a win for Cy.*", wait=1.5); at_table("Cy", "Mike", "Ana", "third game")
closed_by_android(); g.look()
if not g.find("Record a win for .*"):               # the night's own screen need not be the one that comes back
    g.press("Game night, .*", seconds=20, wait=3)
at_table("Cy", "Mike", "Ana", "after Android closed the app"); fits("the line"); g.shot("line-after")
if g.press("Ana, 1st in line", wait=2):
    g.ok(g.wait("Ana leaves the line", 6), "a waiting name opens its menu"); g.back(2); g.look()
    g.ok(not g.find("Ana leaves the line") and g.find("Ana, 1st in line"), "Back closes that menu, not the night")
    g.press("Ana, 1st in line", wait=2); g.press("Ana leaves the line", wait=2); at_table("Cy", "Mike", "", "Ana went home")
g.close(); g.open(6); g.wait("Mike", 20)
g.ok(reaches((4, 1)), f"the line's games are in the matchup too {score()}"); g.shot("home-after-line")

# ---- Killer: a life each fewer for a miss, the turn goes round, Undo, Android closing the app, the last one left wins and it's saved
def shooting(who, lives, what):
    end = time.time() + 10
    while True:
        g.look(); said = [n["text"] for n in g.nodes]; now = said[said.index("To shoot") + 1:] if "To shoot" in said else []
        if (now[:2] == [who, lives]) or time.time() > end:
            return g.ok(now[:2] == [who, lives], f"{what}: {who} to shoot with {lives} {now[:3]}")
        time.sleep(1.5)


g.press("More options"); g.press("Killer", wait=3); g.ok(g.wait("Lives each", 8), "setting up Killer opens")
for who in ("Mike", "Ana", "Cy"):                   # the night's two are in already: Cy joins them, last to shoot
    if not g.find(rf"\d  {who}"):
        g.press(who, wait=1.5); g.look()
g.ok(g.find("1  Mike") and g.find("3  .*"), f"three are playing {[w for w in g.words() if re.match(r'[0-9]  ', w)]}"); g.shot("killer-setup"); fits("Killer's form")
order = [g.find(rf"{i}  .*")["text"][3:] for i in (1, 2, 3) if g.find(rf"{i}  .*")]
g.press("Start", wait=3); a, b, c = (order + ["?"] * 3)[:3]
shooting(a, "3 lives", "first shot"); fits("Killer"); g.shot("killer")
g.press("Missed", wait=1.5); shooting(b, "3 lives", "after a miss"); g.ok(g.find(f"{a}, 2 lives"), f"{a} has lost one")
g.press("Potted the black.*", wait=1.5); shooting(c, "3 lives", "after the black"); g.ok(g.find(f"{b}, 4 lives"), f"{b} has gained one")
g.press("Undo the last shot", wait=1.5); shooting(b, "3 lives", "Undo")
closed_by_android(); g.look()
if not g.find("To shoot"):
    g.wait("More options", 20); g.press("More options"); g.press("Killer", wait=3)
shooting(b, "3 lives", "after Android closed the app")
sh("settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(5); g.look(); g.shot("killer-sideways")
g.ok(g.find("Missed") and g.find("Potted") and g.find(b), "on its side the buttons and the name are there"); fits("Killer sideways")
sh("settings put system user_rotation 0"); time.sleep(5)
g.press("Potted", wait=1.5); g.press("Missed", wait=1.5); shooting(a, "2 lives", "round again")
for who in (a, b, c, a, b, c):                      # everyone misses: the first is out first, and the second has one more than the third
    g.press("Missed", wait=1.5)
g.ok(g.wait("Winner", 8) and g.find(b), f"{b} is the last one left"); g.shot("killer-won"); fits("Killer won")
g.press("Undo the last shot", wait=1.5); g.ok(g.wait("To shoot", 6), "Undo works on the winning shot too")
g.press("Missed", wait=1.5); g.ok(g.wait("Winner", 8), "won again"); g.back(2)
g.ok(g.on_top() == g.p and g.wait("More options", 8), "Back closes Killer, not the app")
g.press("Player leaderboard", wait=3); g.look(); print("leaderboard:", g.words()); g.shot("leaderboard-after-killer"); fits("leaderboard"); g.back(2)

# ---- Count points: a point a tap, a foul below 0, runs, Undo, Android closing the app, on its side, and the win in the score and History
def points(who, said, what):
    end = time.time() + 10
    while g.look() is not None and not g.find(f"{who}, {said}") and time.time() < end:
        time.sleep(1.5)
    return g.ok(g.find(f"{who}, {said}"), f"{what}: {who}, {said} {[w for w in g.words() if 'of 5' in w or 'of 4' in w]}")


def count_points():
    n = g.find("Last winner: .*"); x, y = (n["x1"] + n["x2"]) // 2, (n["y1"] + n["y2"]) // 2
    sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(2); return g.press("Count points", wait=3)


before = score(); g.ok(before, f"the matchup's score before the points {before}"); g.shot("points-menu") if count_points() else None
if g.ok(g.wait(".*plays to", 8) and g.find("8 · one-pocket"), "setting up a game for points opens"):
    g.shot("points-setup"); fits("the points form"); g.press("50", wait=1)
    for box, number in zip(sorted((b for b in g.nodes if "EditText" in b["class"]), key=lambda b: b["y1"]), "54"):
        g.tap(box, 1.5); sh("input keyevent 123 67 67 67"); g.type(number)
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


g.close(); g.open(6); g.wait("Last winner: .*", 20)
n = g.find("Last winner: .*"); x, y = (n["x1"] + n["x2"]) // 2, (n["y1"] + n["y2"]) // 2
sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(2); g.press("Start a race.*", wait=2.5); g.press("Race to 3", wait=1); g.press("One game shorter", wait=1); g.press("Start race to 2", wait=2.5)
was = score()
if g.ok(was, f"the score before the race {was}"):
    win("Ana", (was[0], was[1] + 1)); win("Ana", (was[0], was[1] + 2)); time.sleep(12)
    g.ok(g.wait("Ana won the race to 2.*", 8), "Ana has won the race"); g.shot("race-won")
    if g.press("Share the race as a picture", wait=2):
        share_sheet("card")
    n = g.wait("Last winner: .*", 10); x, y = (n["x1"] + n["x2"]) // 2, (n["y1"] + n["y2"]) // 2
    sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(2); g.ok(g.find("Share the race"), "it's in the long-press menu too"); g.back(2)
    g.press("History .*", wait=3)
    for _ in range(8):
        g.look()
        if g.find(".*won the race to 2.* · \\d+ .*"): break
        sh("input swipe 540 1700 540 900 300"); time.sleep(1.2)
    if g.press(".*won the race to 2.* · \\d+ .*", wait=2):
        share_sheet("history")
    g.back(2)
    if g.on_top() != g.p: g.open(5)

# ---- the tall ones: longer than the screen, they still end above the navigation bar
for way in (["History .*"], ["More options", "Year in review"], ["More options", "Achievements", ".*Mike.*"], ["More options", "Achievements"]):
    for step in way:
        g.press(step, wait=2.5)
    g.look(); g.shot("tall-" + re.sub(r"\W+", "-", way[-1].lower()).strip("-")); fits(" > ".join(way))
    for _ in way:
        if not g.find("More options"):
            g.back(2); g.look()
g.press("Game night, .*", wait=3); g.press("Record a win for Mike.*", wait=1); g.ok(g.wait("Undo", 6), "the bar on the game night shows Undo"); fits("the night's result bar"); g.shot("night-bar")
g.press("Undo", seconds=4, wait=1); at_table("Cy", "Mike", "", "taken back")
g.finish()
