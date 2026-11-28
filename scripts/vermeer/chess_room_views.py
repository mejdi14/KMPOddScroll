"""Prepare the three room studies and bundle the playable board patch.

Run after chess_layers.py with the forward, left and right studies as arguments.
"""

import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter


DRAW = Path(__file__).resolve().parents[2] / "shared/src/commonMain/composeResources/drawable"
STUDIES = Path(__file__).resolve().parents[1] / "museum/art"
PAINTED_GRID = ((770, 866), (1131, 866), (1154, 1078), (725, 1084))
ROOM_GRID = ((681, 773), (924, 773), (944, 906), (656, 906))
PATCH = (638, 735, 968, 923)
MUSICIANS_CANVAS = (575, 57, 785, 363)
PORTRAIT_OPENING = ((224, 126), (319, 119), (322, 281), (225, 284))
PORTRAIT_FRAME = (
    (189, 96), (198, 92), (245, 90), (255, 84), (268, 82), (279, 88),
    (309, 85), (322, 79), (337, 79), (345, 81), (349, 110),
    (352, 306), (350, 314), (191, 315), (186, 309), (188, 225),
    (184, 205), (187, 188), (188, 142), (185, 112),
)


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


def hang_musicians(room, painting):
    left, top, right, bottom = MUSICIANS_CANVAS
    border = 22
    width, height = right - left + 2 * border, bottom - top + 2 * border

    # Reuse the room's gilded carving, with shallow moulding around the larger canvas.
    mask = Image.new("L", room.size)
    ImageDraw.Draw(mask).polygon(PORTRAIT_FRAME, fill=255)
    frame = room.convert("RGBA")
    frame.putalpha(mask.filter(ImageFilter.GaussianBlur(0.55)))
    opening = ((48, 49), (144, 49), (144, 210), (48, 210))
    frame = frame.transform((192, 249), Image.Transform.PERSPECTIVE,
                            perspective(PORTRAIT_OPENING, opening), Image.Resampling.BICUBIC)

    mounted = Image.new("RGBA", (width, height))
    source_x = (0, 48, 144, frame.width)
    source_y = (0, 49, 210, frame.height)
    target_x = (0, border, width - border, width)
    target_y = (0, border, height - border, height)
    for row in range(3):
        for column in range(3):
            box = (target_x[column], target_y[row], target_x[column + 1], target_y[row + 1])
            if (row, column) == (1, 1):
                tile = painting
            else:
                tile = frame.crop((source_x[column], source_y[row],
                                   source_x[column + 1], source_y[row + 1]))
            mounted.paste(tile.resize((box[2] - box[0], box[3] - box[1]),
                                      Image.Resampling.LANCZOS), box)

    shadow = Image.new("L", room.size)
    shadow.paste(mounted.getchannel("A"), (left - border + 4, top - border + 5))
    room.paste((36, 24, 15), mask=shadow.filter(ImageFilter.GaussianBlur(4)).point(lambda a: a * .45))
    room.paste(mounted, (left - border, top - border), mounted)
    return room


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for view in ("front", "left", "right"):
        parser.add_argument(view, type=Path)
    args = parser.parse_args()
    for view, size in (("front", (1569, 1002)), ("left", (1536, 1024)), ("right", (1536, 1024))):
        with Image.open(getattr(args, view)) as image:
            if image.size != size:
                parser.error(f"{view} view must be {size[0]} × {size[1]} pixels")
            room = image.convert("RGB")
            if view == "right":
                with Image.open(DRAW / "musicians_portrait.webp") as painting:
                    hang_musicians(room, painting.convert("RGB"))
            room.save(STUDIES / f"museum_chess_room_{view}.webp", quality=94, method=6)

    with Image.open(DRAW / "museum_chess_plate.webp") as image:
        board_patch(image.convert("RGB")).save(DRAW / "museum_chess_room_board.webp", lossless=True, method=6)


if __name__ == "__main__":
    main()
