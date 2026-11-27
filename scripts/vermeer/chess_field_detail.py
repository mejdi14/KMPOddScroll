"""Build the play-view board texture from the restored chess painting.

Usage: python3 scripts/vermeer/chess_field_detail.py
Requires Pillow and NumPy. The nearby chess_layers.py defines the painted grid.
"""

import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from chess_layers import BOARD, REFERENCE, homography


DRAWABLES = (Path(__file__).resolve().parents[2]
             / "shared/src/commonMain/composeResources/drawable")
CELL = 96
SIZE = 8 * CELL
# Work inside the painted boundary before joining the cells. The inset avoids
# carrying the rim or a neighbor's pigment across the calibrated grid lines.
INSET = .15


def painted_cells(plate):
    # BOARD runs a1, a8, h8, h1. The texture runs from a8 to h1 in image order.
    corners = np.array(BOARD)[[1, 2, 3, 0]] * (np.array(plate.size) / REFERENCE)
    grid_to_paint = homography(((0, 0), (8, 0), (8, 8), (0, 8)), corners)
    cells = {}
    for rank in range(8, 0, -1):
        for file, letter in enumerate("abcdefgh"):
            cell_to_grid = np.array([
                [(1 - 2 * INSET) / CELL, 0, file + INSET],
                [0, (1 - 2 * INSET) / CELL, 8 - rank + INSET],
                [0, 0, 1],
            ])
            sample = grid_to_paint @ cell_to_grid
            cells[f"{letter}{rank}"] = np.asarray(plate.transform(
                (CELL, CELL), Image.Transform.PERSPECTIVE,
                (sample / sample[2, 2]).ravel()[:8], Image.Resampling.BICUBIC,
            ), dtype=np.float32)
    return cells


def patch(sources, cell, donors, amount, outline=None):
    # Mix two same-color patches with different brush directions. Keep the
    # paint exposed around partial occlusions and feather into the replacement.
    first, second = (sources[name] for name in donors)
    replacement = .72 * first + .28 * second[::-1, ::-1]
    opacity = amount
    if outline:
        mask = Image.new("L", (CELL, CELL))
        ImageDraw.Draw(mask).polygon(
            [(round(x * CELL), round(y * CELL)) for x, y in outline], fill=255,
        )
        opacity = np.asarray(mask.filter(ImageFilter.GaussianBlur(5)))[..., None] * (amount / 255)
    return (1 - opacity) * sources[cell] + opacity * replacement


def noise(random, width, height):
    pixels = random.standard_normal((height, width)).astype(np.float32)
    return np.asarray(Image.fromarray(pixels).resize((SIZE, SIZE), Image.Resampling.BICUBIC))


def field_detail(plate):
    sources = painted_cells(plate)
    cells = sources.copy()
    # Cup and its shadow at the far edge. g7 and h6 retain their exposed paint.
    cells["g8"] = patch(sources, "g8", ("e8", "c8"), 1)
    cells["h8"] = patch(sources, "h8", ("f8", "f6"), 1)
    cells["h7"] = patch(sources, "h7", ("f7", "g6"), 1)
    cells["g7"] = patch(sources, "g7", ("e7", "f6"), 1,
                        ((-.04, -.2), (1.2, -.2), (1.2, 1.2), (.55, 1.2)))
    cells["h6"] = patch(sources, "h6", ("g5", "f6"), 1,
                        ((-.2, -.2), (1.2, -.2), (1.2, .82), (.53, .65), (-.2, .41)))
    # Foreground occlusion near d1/e1 and the area previously filled under e5.
    cells["d1"] = patch(sources, "d1", ("d3", "c2"), 1,
                        ((.99, .33), (1.2, .25), (1.2, 1.2), (-.2, 1.2), (.11, .96)))
    cells["e1"] = patch(sources, "e1", ("e3", "d2"), 1)
    cells["f1"] = patch(sources, "f1", ("g2", "f3"), 1,
                        ((-.2, .96), (1.2, .65), (1.2, 1.2), (-.2, 1.2)))
    cells["g1"] = patch(sources, "g1", ("h2", "f2"), .68)
    cells["e5"] = patch(sources, "e5", ("d4", "c5"), .48)
    paint = np.vstack([
        np.hstack([cells[f"{letter}{rank}"] for letter in "abcdefgh"])
        for rank in range(8, 0, -1)
    ])

    random = np.random.default_rng(1665)
    drift = noise(random, 34, 34)
    # Vary the paint joins by a few pixels and soften them as a single surface.
    # Add low-amplitude brush texture and grain between source-image pixels.
    y, x = np.indices((SIZE, SIZE))
    dx = np.rint(1.35 * drift).astype(int)
    dy = np.rint(1.35 * np.rot90(drift)).astype(int)
    paint = paint[(y + dy).clip(0, SIZE - 1), (x + dx).clip(0, SIZE - 1)]
    paint = Image.fromarray(np.rint(paint).clip(0, 255).astype(np.uint8))
    paint = np.asarray(paint.filter(ImageFilter.GaussianBlur(2.0)), dtype=np.float32)
    brush = noise(random, 95, 151)
    grain = noise(random, 420, 420)
    texture = (1.2 * drift + 1.7 * brush + 1.2 * grain)[..., None]
    return Image.fromarray(np.rint(paint + texture).clip(0, 255).astype(np.uint8))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--plate", type=Path, default=DRAWABLES / "museum_chess_plate.webp")
    parser.add_argument("--output", type=Path, default=DRAWABLES / "museum_chess_field_detail.webp")
    args = parser.parse_args()
    with Image.open(args.plate) as plate:
        field_detail(plate.convert("RGB")).save(args.output, quality=92, method=6)


if __name__ == "__main__":
    main()
