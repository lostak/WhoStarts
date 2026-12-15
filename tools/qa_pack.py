"""Pack a QA run (app/src/androidTest/.../QaScreens.kt) for a person to look over.

The screenshots workflow (suite "qa") commits the result to the branch under qa-screens/;
delete that folder before merging.

  python3 tools/qa_pack.py <screens dir> <out dir>

Copies every screenshot as a smaller JPEG with its layout dump, and writes issues.txt:
tappable things under 48dp, tappable things with no label for TalkBack, text under
the status bar and text running off the screen, found from the layout dumps.
"""
import glob
import os
import re
import shutil
import sys
import xml.etree.ElementTree as ET

from PIL import Image

PACKAGE = "com.lostak.whostarts"


def bounds(text):
    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", text))
    return x1, y1, x2, y2


def labelled(node):
    if node.get("text") or node.get("content-desc"):
        return True
    return any(labelled(child) for child in node)


def check(xml_path, width, height):
    """Problems in one layout dump. The phone is 420dpi (2.625 px/dp), the tablets 320dpi."""
    px = 2.625 if width in (1080, 1920) else 2.0
    status_bar = 24 * px
    found = set()
    root = ET.parse(xml_path).getroot()
    for n in root.iter("node"):
        if n.get("package") != PACKAGE:
            continue
        x1, y1, x2, y2 = bounds(n.get("bounds"))
        w, h = x2 - x1, y2 - y1
        what = (n.get("text") or n.get("content-desc") or "")[:60]
        if n.get("clickable") == "true" and n.get("enabled") == "true" and w > 0 and h > 0:
            # Only what's wholly on screen: a row half scrolled away looks short.
            whole = y1 > status_bar and y2 < height - 10
            if whole and (h < 48 * px - 2 or w < 48 * px - 2):
                found.add(f"under 48dp: {w / px:.0f}x{h / px:.0f}dp '{what}' ({n.get('class')})")
            if not labelled(n):
                found.add(f"no TalkBack label: {n.get('class')} at {n.get('bounds')}")
        if n.get("text") and h > 0 and y1 < status_bar - 2 and y2 > 0:
            found.add(f"text under the status bar: '{what}'")
        if n.get("text") and (x2 > width + 2 or x1 < -2):
            found.add(f"text off the screen: '{what}' {n.get('bounds')}")
    return sorted(found)


def main(src, out):
    os.makedirs(out, exist_ok=True)
    report = []
    for png in sorted(glob.glob(os.path.join(src, "*.png"))):
        name = os.path.basename(png)[:-4]
        image = Image.open(png).convert("RGB")
        width, height = image.size
        scale = min(1.0, 720 / min(width, height))
        image.resize((int(width * scale), int(height * scale))).save(os.path.join(out, name + ".jpg"), quality=80)
        xml_path = os.path.join(src, name + ".xml")
        if os.path.exists(xml_path):
            shutil.copy(xml_path, out)
            try:
                report += [f"{name}: {line}" for line in check(xml_path, width, height)]
            except ET.ParseError as e:
                report.append(f"{name}: unreadable layout dump ({e})")
    for extra in glob.glob(os.path.join(src, "*.txt")):
        shutil.copy(extra, out)
    with open(os.path.join(out, "issues.txt"), "w") as f:
        f.write("\n".join(report) + "\n")
    print(f"{len(report)} possible issues")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
