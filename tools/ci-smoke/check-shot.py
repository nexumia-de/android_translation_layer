#!/usr/bin/env python3
"""Judge screenshots of the CI smoke test (tools/ci-smoke/run.sh). Needs Pillow.

  check-shot.py blank SHOT          exit 1 if the picture is blank: one colour, or nearly
  check-shot.py same SHOT1 SHOT2    exit 1 if the two pictures are the same, or nearly

Prints the numbers it judged by."""
import sys

from PIL import Image, ImageChops, ImageStat


def blank(path):
    image = Image.open(path).convert("RGB")
    pixels = image.width * image.height
    # the share of the most frequent colour, and how far the brightness spreads
    top = max(count for count, _ in image.getcolors(pixels))
    deviation = ImageStat.Stat(image.convert("L")).stddev[0]
    print(f"{path}: {image.width}x{image.height}, most frequent colour {100 * top / pixels:.1f} %, "
          f"brightness deviation {deviation:.1f}")
    return top / pixels > 0.98 or deviation < 3


def same(path1, path2):
    image1 = Image.open(path1).convert("RGB")
    image2 = Image.open(path2).convert("RGB")
    if image1.size != image2.size:
        print(f"{path1} and {path2}: sizes differ")
        return False
    # pixels whose colour changed by more than noise
    changed = ImageChops.difference(image1, image2).convert("L").point(lambda value: 255 if value > 16 else 0)
    share = ImageStat.Stat(changed).mean[0] / 255
    print(f"{path1} and {path2}: {100 * share:.1f} % of the pixels changed")
    return share < 0.01


if len(sys.argv) == 3 and sys.argv[1] == "blank":
    sys.exit(1 if blank(sys.argv[2]) else 0)
if len(sys.argv) == 4 and sys.argv[1] == "same":
    sys.exit(1 if same(sys.argv[2], sys.argv[3]) else 0)
sys.exit(__doc__)
