"""Lift the near cup and its saucer off the chess painting's room plate."""

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from build import sample, smooth
from chess_layers import BOARD, homography, transform


# Trace the saucer and cup, including the matchbox whose string crosses both.
# These coordinates refer to the 508 x 604 reproduction inside the wide plate.
OUTLINE = (
    (260.5, 431), (259.5, 425.5), (261.5, 421.5), (268, 417.5),
    (280.5, 415), (278.5, 409.5), (277, 403.5), (278.5, 399),
    (284, 395.5), (292, 392.5), (306, 391.5), (320.5, 391.4),
    (331.5, 392.5), (337, 396), (338.5, 401), (337, 410),
    (336.5, 416), (341.5, 417), (348, 420), (353.5, 425),
    (355.5, 429), (352, 433.5), (346, 438), (340, 441),
    (345, 445), (352, 449), (355.5, 451), (355.5, 462.5),
    (351, 465.5), (329, 470), (321, 467.5), (313, 464),
    (312.5, 452.5), (297, 452), (283, 449.5), (270, 444),
    (264, 438.5),
)


def board_paint(wide, detail, x, y, origin):
    """Project the restored squares and extend the lacquered board edges."""
    a1, a8, h8, h1 = np.array(BOARD)
    width, height = detail.size
    to_texture = homography((a8, h8, h1, a1),
                            ((0, 0), (width, 0), (width, height), (0, height)))
    texture_x, texture_y = transform(
        to_texture, np.column_stack((x.ravel() + .5, y.ravel() + .5)),
    ).T.reshape((2, *x.shape))
    squares = sample(detail, texture_x - .5, texture_y - .5)
    # Continue the front wood finish at the same height from an exposed strip
    # immediately to the left of the cup. Follow the slope of its painted lip.
    front_slope = (h8[1] - h1[1]) / (h8[0] - h1[0])
    front_offset = y - (h1[1] + (x - h1[0]) * front_slope)
    donor_x = 263 - 8 * (.5 - .5 * np.cos((x - 263) / 19))
    donor_y = y - (x - donor_x) * front_slope
    front = sample(wide, origin[0] + donor_x, origin[1] + donor_y)
    front_alpha = smooth(-.7, .6, front_offset) * (1 - smooth(15, 17, front_offset))
    front_alpha *= 1 - smooth(h8[0] + 2, h8[0] + 4, x)

    # Sample the right-hand bevel higher up the same oblique edge. The sample
    # includes the dark vertical wood below the lit lip.
    side_slope = (a8[0] - h8[0]) / (a8[1] - h8[1])
    side_offset = x - (h8[0] + (y - h8[1]) * side_slope)
    rise = 23 + .10 * (y - 399)
    side = sample(wide, origin[0] + x - rise * side_slope, origin[1] + y - rise)
    side_alpha = smooth(-.7, .6, side_offset) * smooth(h8[0] - 2, h8[0] + 2, x) * (1 - smooth(14, 16, side_offset))
    side_alpha *= 1 - smooth(15, 17, front_offset)
    # The field owns its own outer edge. The side faces join underneath it.
    square_alpha = (
        smooth(-.75, .75, np.minimum(texture_x, width - texture_x) / 6)
        * smooth(-.75, .75, np.minimum(texture_y, height - texture_y) / 26)
    )
    return ((front, front_alpha), (side, side_alpha), (squares, square_alpha))


def split_tabletop(wide, detail, origin=(514, 210)):
    """Return the clean room plate, the RGBA props, and their wide-plate bounds."""
    points = [(x + origin[0], y + origin[1]) for x, y in OUTLINE]
    mask = Image.new("L", (wide.width * 4, wide.height * 4))
    ImageDraw.Draw(mask).polygon([(4 * x, 4 * y) for x, y in points], fill=255)
    mask = mask.resize(wide.size, Image.Resampling.BOX)
    # Take the rim's soft painted fringe with its foreground, so the plate has
    # no pale saucer edge resting over the new perspective.
    mask = mask.filter(ImageFilter.MaxFilter(3)).filter(ImageFilter.GaussianBlur(.65))
    bounds = mask.getbbox()
    x0, y0, x1, y1 = bounds
    box = (x0 - 2, y0 - 2, x1 + 2, y1 + 2)
    y, x = np.mgrid[box[1]:box[3], box[0]:box[2]]
    layers = board_paint(wide, detail, x - origin[0], y - origin[1], origin)
    original = np.asarray(wide.crop(box), dtype=float)
    alpha = np.asarray(mask.crop(box), dtype=float)[..., None] / 255

    # Spread the neighboring cloth and table colors to the repaired region,
    # holding the extended board edges fixed while the paint settles.
    holes = alpha[..., 0] > 0
    board_blend = np.zeros_like(alpha)
    board_color = np.zeros_like(original)
    for paint, opacity in layers:
        opacity = opacity[..., None]
        board_color = board_color * (1 - opacity) + paint * opacity
        board_blend = board_blend * (1 - opacity) + opacity
    background = original.copy()
    background[holes] = original[~holes].mean(axis=0)
    for _ in range(320):
        neighbors = (np.roll(background, 1, axis=0) + np.roll(background, -1, axis=0)
                     + np.roll(background, 1, axis=1) + np.roll(background, -1, axis=1)) / 4
        background[holes] = (neighbors * (1 - board_blend) + board_color)[holes]

    # Borrow fine table texture to give the restored cloth some of the original
    # brush grain. Fade it at the matte boundary and across the painted board.
    table = wide.crop((origin[0] + 361, origin[1] + 453, origin[0] + 382, origin[1] + 478))
    grain = np.asarray(table, dtype=float) - np.asarray(table.filter(ImageFilter.GaussianBlur(1.5)))
    dx, dy = np.abs(x - x0), np.abs(y - y0)
    width, height = table.size
    tx, ty = dx % (2 * width), dy % (2 * height)
    texture = grain[np.minimum(ty, 2 * height - 1 - ty), np.minimum(tx, 2 * width - 1 - tx)]
    background += .3 * texture * alpha * (1 - board_blend)
    repaired = original + (background - original) * np.minimum(1, alpha * 5)
    repaired = np.rint(repaired).clip(0, 255).astype(np.uint8)
    clean = wide.copy()
    clean.paste(Image.fromarray(repaired), box)

    # Remove the underpainting's contribution from the feathered edge so
    # assembling the layers in the entry pose recovers the original plate.
    props = repaired + (original - repaired) / np.maximum(alpha, 1 / 255)
    props = Image.fromarray(np.rint(props).clip(0, 255).astype(np.uint8))
    props.putalpha(mask.crop(box))
    return clean, props.crop((2, 2, x1 - x0 + 2, y1 - y0 + 2)), bounds
