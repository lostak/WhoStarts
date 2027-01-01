"""WhoStarts on phones that are hard to fit on: a small one with bigger letters, the biggest letters, the biggest display size, and on its side.
Every page is swept to its end: nothing beside the screen, nothing under the bars, no word cut into a column of letters. Its pictures are in the log.
phone.py and the looking (whole) come from lostak/powder-report's android-check folder: see .github/workflows/phone-check.yml."""
import re, sys, time
from phone import Phone, sh

g = Phone("com.lostak.whostarts", "com.example.pooltracker.MainActivity")
KINDS = {"on its side": ("1080x2400", 420, 1.0, 1), "small": ("720x1280", 320, 1.3, 0), "biggest letters": ("1080x2400", 420, 2.0, 0), "biggest display": ("1080x2400", 540, 1.0, 0)}
sh("settings put system accelerometer_rotation 0")


def cur():
    return tuple(map(int, re.search(r"cur=(\d+)x(\d+)", sh("dumpsys window displays")).groups()))


def turn(side):
    """The phone on its side (1) or upright (0), with the app on screen: the home screen stays upright, and a new screen size forgets the turn."""
    for way in (f"settings put system accelerometer_rotation 0; settings put system user_rotation {side}", f"wm user-rotation lock {side}"):
        if (cur()[0] > cur()[1]) == bool(side):
            return True
        sh(way); time.sleep(4)
    return (cur()[0] > cur()[1]) == bool(side)


def whole(name, sweeps=2):
    for i in range(sweeps + 1):
        g.look(); g.shot(f"{name} {i + 1}"); top, nav = g.bars(); w, h = map(int, re.search(r"cur=(\d+)x(\d+)", sh("dumpsys window displays")).groups())
        mine = [n for n in g.nodes if n["package"] == g.p and n["text"] and n["y2"] > n["y1"] and n["x2"] > n["x1"]]
        # the scoreboard's colors are meant to reach the edge; side by side, with the phone on its side, the right one starts past 0
        out = [n["text"][:30] for n in mine if n["x1"] < 0 or n["x2"] >= w and n["x1"] > 0 and "scoreboard" not in name]
        g.ok(mine and not out, f"{name}: nothing runs off the side {out[:6]}")
        # a dialog's buttons stand above the bar at the bottom; only the first screen's list and the scoreboard's colors go on under it
        under = [n["text"][:30] for n in mine if n["y1"] < nav < n["y2"] - 3 or n["y1"] >= nav]
        g.ok("first screen" in name or "scoreboard" in name or not under, f"{name}: nothing under the navigation bar {under[:6]}")
        # a long word in a narrow, tall box stands letter by letter
        stacked = [(n["text"][:30], n["x2"] - n["x1"], n["y2"] - n["y1"]) for n in mine if "TextView" in n["class"] and max(map(len, n["text"].split())) >= 4 and n["y2"] - n["y1"] > 3.2 * (n["x2"] - n["x1"])]
        g.ok(not stacked, f"{name}: no word stands letter by letter {stacked[:4]}")
        was = g.words()
        sh(f"input swipe {w // 2} {int(h * .72)} {w // 2} {int(h * .32)} 400"); time.sleep(1.5); g.look()
        if g.words() == was:
            break


g.settle(); g.install(sys.argv[1]); g.open()
g.ok(g.wait("Add your first matchup", 60), "a new phone opens on 'Add your first matchup'")
g.press("Add your first matchup", wait=3); g.look()
box = [b for b in g.nodes if "EditText" in b["class"] and b["y2"] - b["y1"] > 40]
if g.ok(box, "a box to type in"):
    named = [n for n in g.nodes if n["text"] == "Player name"]
    at = next((b for b in sorted(box, key=lambda b: b["y1"]) if any(b["x1"] <= n["x1"] and b["y1"] - 30 <= (n["y1"] + n["y2"]) // 2 <= b["y2"] for n in named)), box[0])
    g.tap(at, 2); g.type("Christopher"); time.sleep(1)
    for _ in range(2):
        sh("input tap 1000 2180"); time.sleep(2)
    g.type("Alexandria"); time.sleep(1); g.press("Add", wait=3)
g.ok(g.wait("Christopher", 15), "the matchup is there")
if g.wait("Hide tips", 3):
    g.press("Hide tips", wait=2)
for who in ("Christopher", "Christopher", "Alexandria"):
    g.press(who, wait=1.5); g.press(who + " won", wait=3)

WAYS = {"player leaderboard": ["Player leaderboard"], "a player": ["Player leaderboard", "1st, Christopher.*"], "scoreboard": ["Scoreboard"], "matchup settings": ["Matchup settings"], "new matchup": ["Add matchup"],
        "more options": ["More options"], "new tournament": ["More options", "Tournaments", "New tournament"], "game night": ["More options", "Game night"],
        "points form": ["hold Last winner: .*", "Count points"], "counting points": ["hold Last winner: .*", "Count points", "8 · one-pocket", "Start"]}
for kind, (size, dpi, letters, side) in KINDS.items():
    print("=====", kind); g.close()
    sh(f"wm size {size}"); sh(f"wm density {dpi}"); sh(f"settings put system font_scale {letters}"); sh(f"settings put system user_rotation {side}"); time.sleep(8); g.settle()
    g.open(6); g.ok(turn(side), f"{kind}: the screen is {'on its side' if side else 'upright'} {cur()}"); g.ok(g.wait(".*Christopher.*", 30), f"{kind}: the matchup is on screen"); whole(f"{kind}: first screen")
    for page, way in WAYS.items():
        g.close(); g.open(5); there = turn(side); g.wait("More options", 20)
        for step in way:
            hold, step = step.startswith("hold "), step.removeprefix("hold ")
            for _ in range(5):                      # with big letters it may be further down
                if g.wait(step, 3):
                    break
                sh("input swipe 360 900 360 500 300"); time.sleep(1)
            n = g.find(step) if hold else None
            if n:                                   # a long press opens the card's menu
                x, y = (n["x1"] + n["x2"]) // 2, (n["y1"] + n["y2"]) // 2; sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(2.5)
            else:
                there = there and bool(g.press(step, wait=2.5))
        if g.ok(there, f"{kind}: {page} can be reached"):
            if page == "player leaderboard" and side:       # height is short there: the first player shows without scrolling
                first, close = g.find("1st, Christopher.*"), g.find("Close")
                g.ok(first and close and first["y2"] - first["y1"] > 150 and first["y2"] <= close["y1"], f"{kind}: a player is on the leaderboard's first screen {first and (first['y1'], first['y2'])} {close and close['y1']}")
            if page == "a player":
                g.ok(g.wait("Rename Christopher.*", 8), f"{kind}: it is the player's own card")
            whole(f"{kind}: {page}")
            if page == "counting points":           # played to its end and closed, or the next size opens this game instead of the form
                for _ in range(8):
                    g.press("Christopher, .*", wait=1)
                g.ok(g.wait("Christopher won 8–0", 8), f"{kind}: eight balls win it"); g.shot(f"{kind}: points won"); g.back(2)
        else:
            g.shot(f"{kind}: {page} missing")
for c in ("wm size reset", "wm density reset", "settings put system font_scale 1.0", "settings put system user_rotation 0", "wm user-rotation lock 0"):
    sh(c)
g.finish()
