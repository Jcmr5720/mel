"""Build a reference/actual/diff contact sheet from instrumented MEL screenshots.

Requires Pillow. The supplied mocks contain status/navigation bars and real photos;
those regions, dynamic telemetry, and fixture photos are masked before scoring.
Scores are evidence, not a declaration of visual certification.
"""
import argparse
import json
from pathlib import Path
from PIL import Image, ImageChops, ImageDraw, ImageStat

ROOT = Path(__file__).resolve().parents[1]
VIEWS = ("home", "camera", "pairing", "viewfinder", "gallery")
# Normalized content coordinates after removing OS status/navigation bars.
MASKS = {
    "home": [(0.20, .40, .80, .49)],
    "camera": [],
    "pairing": [(0.20, .05, .80, .13)],
    "viewfinder": [(0,.09,1,.80),(.76,0,1,.095),(.09,.85,.25,.97)],
    "gallery": [(0,.24,1,.735),(0,.80,1,1)],
}
def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("captures", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    scores = {}
    for name in VIEWS:
        ref = Image.open(ROOT / "docs/design/references" / f"{name}.webp").convert("RGB")
        ref = ref.crop((0, 60, ref.width, 1460))
        actual = Image.open(args.captures / f"{name}.png").convert("RGB")
        size = (350, 700)
        ref, actual = (im.resize(size, Image.Resampling.LANCZOS) for im in (ref, actual))
        mask = Image.new("L", size, 255)
        for left, top, right, bottom in MASKS[name]:
            ImageDraw.Draw(mask).rectangle((int(left*size[0]), int(top*size[1]),int(right*size[0]),int(bottom*size[1])), fill=0)
        diff = ImageChops.difference(ref, actual)
        scores[name] = round(sum(ImageStat.Stat(diff, mask).mean) / (3*255), 5)
        visual_diff = Image.composite(diff, Image.new("RGB", size), mask)
        sheet = Image.new("RGB", (size[0]*3, size[1]+27), (20,20,20))
        for index, (label, frame) in enumerate(zip(("Referencia", "Compose real", "Diferencia (sin datos dinámicos)"), (ref, actual, visual_diff))):
            sheet.paste(frame, (index*size[0],27))
            ImageDraw.Draw(sheet).text((index*size[0]+8,7), label, fill=(245,245,245))
        sheet.save(args.output / f"{name}.png")
    (args.output / "scores.json").write_text(json.dumps(scores, indent=2))
    print(json.dumps(scores, indent=2))

if __name__ == "__main__":
    main()
