"""Bundle the three room studies and the playable board patch.

Run after chess_layers.py with the forward, left and right studies as arguments.
"""

import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter


DRAW = Path(__file__).resolve().parents[2] / "shared/src/commonMain/composeResources/drawable"
PAINTED_GRID = ((770, 866), (1131, 866), (1154, 1078), (725, 1084))
ROOM_GRID = ((681, 773), (924, 773), (944, 906), (656, 906))
PATCH = (638, 735, 968, 923)


def perspective(source, target):
    """Return Pillow's inverse map from a target quadrilateral to its source."""
    rows = []
    values = []
    for (x, y), (u, v) in zip(target, source):
        rows.extend(([x, y, 1, 0, 0, 0, -u * x, -u * y], [0, 0, 0, x, y, 1, -v * x, -v * y]))
        values.extend((u, v))
    return np.linalg.solve(rows, values)


def board_patch(plate):
    left, top, right, bottom = PATCH
    # Keep the original photograph's board detail when the player approaches.
    scale = 2
    size = ((right - left) * scale, (bottom - top) * scale)
    corners = [((x - left) * scale, (y - top) * scale) for x, y in ROOM_GRID]
    board = plate.transform(size, Image.Transform.PERSPECTIVE, perspective(PAINTED_GRID, corners),
                            Image.Resampling.BICUBIC)
    board = ImageEnhance.Color(board).enhance(1.25)
    mask = Image.new("L", (right - left, bottom - top))
    brush = ImageDraw.Draw(mask)
    # Cover the innermost rim and the king's crown above it. The rest of the
    # board frame and the scattered off-board pieces belong to the room art.
    brush.polygon(((679 - left, 770 - top), (926 - left, 770 - top),
                   (946 - left, 908 - top), (654 - left, 908 - top)), fill=255)
    brush.ellipse((834 - left, 750 - top, 860 - left, 785 - top), fill=255)
    board.putalpha(mask.filter(ImageFilter.GaussianBlur(1.1)).resize(size, Image.Resampling.BICUBIC))
    return board


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for view in ("front", "left", "right"):
        parser.add_argument(view, type=Path)
    args = parser.parse_args()
    for view, size in (("front", (1569, 1002)), ("left", (1536, 1024)), ("right", (1536, 1024))):
        with Image.open(getattr(args, view)) as image:
            if image.size != size:
                parser.error(f"{view} view must be {size[0]} × {size[1]} pixels")
            image.convert("RGB").save(DRAW / f"museum_chess_room_{view}.webp", quality=94, method=6)

    with Image.open(DRAW / "museum_chess_plate.webp") as image:
        board_patch(image.convert("RGB")).save(DRAW / "museum_chess_room_board.webp", lossless=True, method=6)


if __name__ == "__main__":
    main()
