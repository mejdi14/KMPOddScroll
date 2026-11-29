"""Crop the approved balcony listeners for the animated front-wall mesh."""
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
FRONT = ROOT / "scripts/museum/studies/musicians-balcony-listeners.webp"
DRAWABLES = ROOT / "shared/src/commonMain/composeResources/drawable"
# BalconyAudience.bounds in scene coordinates. Keep all three source pixels
# per scene unit so an upward look retains the brushwork around the listeners.
BOUNDS = (100, 238, 650, 322)


def build():
    with Image.open(FRONT) as front:
        if front.size != (2388, 3763):
            raise ValueError("The balcony rig requires the registered 2388 × 3763 front study")
        strip = front.crop(tuple(value * 3 for value in BOUNDS))
        strip.save(DRAWABLES / "musicians_balcony.webp", lossless=True, method=6)


if __name__ == "__main__":
    build()
