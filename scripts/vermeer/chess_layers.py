"""Extract the painted chessmen and restore the board behind their silhouettes.

Usage: python3 scripts/vermeer/chess_layers.py path/to/painting.jpg
Requires Pillow and NumPy. The source must have the same framing as the traced
1920 × 1228 reproduction. Coordinates are in that reproduction's pixel space.
"""

import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from chess_arm import arm_atlas


REFERENCE = (1920, 1228)
# Grid corners in renderer order: a1, a8, h8, h1.
BOARD = ((725, 1084), (770, 866), (1131, 866), (1154, 1078))

# Outlines were traced on a 2× enlargement of the board crop. Each foot
# marks the center of the piece at the height of the painted contact edge.
TRACE_ORIGIN = np.array((704, 818))
PIECES = {
    "f8": ((617, 126), (
        (601, 35), (614, 39), (621, 37), (636, 38), (640, 47),
        (637, 53), (628, 56), (628, 73), (630, 91), (631, 103),
        (638, 110), (646, 115), (649, 122), (641, 128), (618, 133),
        (601, 130), (588, 125), (586, 119), (591, 111), (602, 104),
        (603, 92), (602, 69), (600, 60), (593, 55), (595, 43),
    )),
    "c5": ((330, 262), (
        (327, 123), (334, 125), (335, 133), (331, 137), (341, 137),
        (351, 143), (351, 153), (345, 163), (337, 167), (343, 177),
        (340, 184), (342, 209), (345, 220), (355, 225), (363, 234),
        (369, 242), (368, 253), (360, 263), (346, 270), (326, 273),
        (309, 269), (291, 264), (285, 256), (285, 243), (290, 234),
        (296, 225), (310, 221), (316, 213), (321, 189), (316, 183),
        (313, 177), (321, 166), (311, 158), (309, 150), (312, 141),
        (320, 137), (320, 128),
    )),
    "e5": ((520, 258), (
        (513, 141), (520, 141), (523, 148), (532, 158), (531, 168),
        (525, 179), (527, 185), (532, 190), (529, 198), (526, 201),
        (526, 223), (534, 231), (536, 239), (545, 244), (552, 250),
        (553, 257), (545, 263), (522, 269), (502, 265), (486, 260),
        (482, 253), (486, 245), (492, 241), (495, 232), (503, 225),
        (508, 211), (508, 200), (502, 194), (500, 188), (507, 182),
        (508, 178), (502, 170), (503, 156), (507, 148),
    )),
    "d3": ((405, 381), (
        (392, 252), (401, 250), (405, 246), (413, 249), (420, 254),
        (427, 261), (425, 269), (415, 278), (418, 284), (414, 293),
        (417, 314), (417, 327), (421, 338), (437, 345), (446, 357),
        (450, 371), (445, 382), (429, 389), (405, 393), (385, 391),
        (374, 385), (367, 376), (366, 363), (371, 351), (380, 344),
        (389, 338), (395, 321), (396, 306), (392, 294), (393, 286),
        (397, 279), (391, 272), (384, 263), (387, 255),
    )),
    "f2": ((627, 446), (
        (600, 270), (613, 272), (620, 262), (629, 263), (634, 271),
        (646, 270), (650, 278), (646, 286), (650, 298), (645, 310),
        (635, 315), (640, 323), (638, 333), (635, 340), (639, 352),
        (637, 371), (639, 388), (646, 397), (660, 405), (672, 417),
        (675, 431), (670, 443), (655, 450), (627, 456), (605, 451),
        (592, 444), (585, 434), (583, 420), (588, 407), (603, 395),
        (605, 384), (602, 374), (590, 371), (589, 362), (597, 348),
        (605, 336), (603, 323), (608, 314), (594, 308), (590, 301),
        (593, 289), (597, 284),
    )),
    "g2": ((730, 436), (
        (718, 285), (727, 288), (735, 295), (739, 308), (737, 318),
        (740, 325), (742, 334), (738, 341), (740, 358), (744, 375),
        (753, 393), (761, 401), (770, 407), (771, 420), (761, 432),
        (750, 439), (722, 446), (702, 444), (692, 437), (686, 427),
        (691, 413), (697, 404), (703, 394), (707, 372), (711, 350),
        (705, 343), (706, 334), (711, 326), (709, 320), (707, 308),
        (710, 296),
    )),
    "e1": ((517, 515), (
        (507, 411), (517, 414), (523, 422), (526, 433), (522, 446),
        (517, 451), (520, 462), (525, 466), (522, 474), (527, 484),
        (536, 490), (548, 496), (553, 505), (545, 514), (532, 519),
        (506, 523), (489, 518), (481, 512), (481, 504), (488, 493),
        (500, 484), (503, 472), (498, 466), (498, 461), (504, 452),
        (499, 440), (498, 428), (501, 418),
    )),
    "g1": ((740, 507), (
        (723, 407), (729, 408), (733, 418), (730, 425), (737, 431),
        (739, 441), (730, 449), (733, 464), (741, 471), (759, 474),
        (768, 481), (776, 490), (774, 501), (765, 512), (742, 516),
        (722, 512), (706, 505), (702, 496), (704, 487), (714, 477),
        (720, 465), (722, 450), (717, 440), (715, 428), (718, 418),
    )),
    "h1": ((846, 508), (
        (811, 404), (829, 400), (842, 400), (855, 393), (870, 391),
        (874, 404), (879, 420), (877, 439), (878, 453), (889, 467),
        (893, 485), (893, 502), (885, 512), (872, 518), (856, 520),
        (845, 516), (826, 516), (807, 522), (798, 520), (793, 511),
        (797, 498), (797, 475), (800, 460), (809, 444), (816, 433),
        (817, 421), (812, 414),
    )),
}


# Puzzle-only sprites come from captured pieces on the carpet. They stay in
# the background plate and are not part of the board restoration mask.
CAPTURED_PIECES = {
    "white_knight": ((1040, 1070), 3, (117, 306), (
        (107, 79), (116, 93), (129, 95), (141, 107), (146, 123),
        (163, 131), (177, 148), (175, 159), (166, 174), (155, 176),
        (154, 185), (162, 200), (165, 223), (163, 241), (156, 251),
        (162, 266), (174, 275), (174, 286), (159, 301), (137, 313),
        (112, 318), (92, 315), (75, 301), (69, 291), (73, 277),
        (80, 267), (80, 256), (87, 245), (79, 235), (77, 222),
        (83, 213), (88, 197), (84, 184), (77, 172), (73, 149),
        (76, 126), (86, 105), (97, 93),
    )),
    "white_pawn": ((1040, 1070), 3, (456, 281), (
        (437, 120), (448, 117), (459, 121), (468, 130), (473, 145),
        (469, 158), (465, 166), (471, 174), (473, 181), (467, 189),
        (469, 210), (476, 224), (486, 234), (491, 245), (497, 255),
        (500, 268), (491, 280), (476, 290), (454, 295), (433, 293),
        (416, 285), (406, 273), (403, 258), (410, 245), (418, 236),
        (423, 224), (430, 216), (435, 196), (431, 187), (426, 180),
        (428, 174), (437, 167), (431, 160), (425, 148), (425, 136),
        (430, 126),
    )),
}


def painting_coordinates(points):
    return np.asarray(points) / 2 + TRACE_ORIGIN


# Lavery's grid is slightly bowed and its horizontal paint transitions are not
# uniformly spaced. These knots follow visible boundaries in the board crop.
FILE_EDGES = np.array((
    (123, 213, 300, 389, 482, 574, 664, 756, 853),
    (43, 146, 250, 355, 463, 575, 683, 791, 900),
))
RANK_EDGES = np.array((
    (96, 137, 180, 226, 277, 337, 404, 465, 532),
    (97, 136, 179, 222, 272, 329, 394, 463, 529),
    (99, 134, 177, 220, 271, 328, 393, 456, 520),
))


def board_position(points):
    """Map enlarged board-crop pixels into the hand-painted squares."""
    x, y = points.T
    rows = np.array([np.interp(x, (80, 480, 880), edge) for edge in RANK_EDGES.T]).T
    rank = grid_position(y, rows)
    columns = FILE_EDGES[0] + (FILE_EDGES[1] - FILE_EDGES[0]) * np.clip(rank / 8, 0, 1)[:, None]
    return np.column_stack((rank, grid_position(x, columns)))


def grid_position(values, edges):
    cell = np.clip(np.sum(values[:, None] >= edges, axis=1) - 1, 0, 7)
    indices = np.arange(len(values))
    near, far = edges[indices, cell], edges[indices, cell + 1]
    return cell + (values - near) / (far - near)


def sample_positions(positions):
    rank, file = positions.T
    x = np.interp(file, np.arange(9), FILE_EDGES[0]) * (1 - rank / 8)
    x += np.interp(file, np.arange(9), FILE_EDGES[1]) * (rank / 8)
    heights = np.array([np.interp(rank, np.arange(9), edges) for edges in RANK_EDGES])
    fraction = np.clip((x - 80) / 400, 0, 2)
    side = np.minimum(fraction.astype(int), 1)
    blend = fraction - side
    indices = np.arange(len(x))
    y = heights[side, indices] * (1 - blend) + heights[side + 1, indices] * blend
    return painting_coordinates(np.column_stack((x, y)))


def texture_restoration(rgb, holes, scale, area):
    """Sample the same local point in nearby unobscured, same-color squares."""
    y, x = np.nonzero(area)
    crop = (np.column_stack((x, y)) / scale - TRACE_ORIGIN) * 2
    board = board_position(crop)
    valid = ((board >= 0) & (board < 8)).all(axis=1)
    positions = board[valid]
    samples = np.zeros((len(positions), 3), dtype=float)
    weights = np.zeros(len(positions), dtype=float)
    cells = np.floor(positions).astype(int)
    for rank in range(8):
        for file in range(8):
            target_cell = np.array((rank, file))
            sample = sample_positions(positions % 1 + target_cell) * scale
            sx, sy = np.rint(sample).astype(int).T
            distance = np.sum((cells - target_cell) ** 2, axis=1)
            same_color = (cells.sum(axis=1) - rank - file) % 2 == 0
            weight = (same_color & ~holes[sy, sx]) / (1 + distance)**2
            samples += rgb[sy, sx] * weight[:, None]
            weights += weight
    available = weights > 0
    selected_y, selected_x = y[valid][available], x[valid][available]
    texture = samples[available] / weights[available, None]

    # Carry the back trim horizontally beneath the rook's silhouette.
    trim = board[:, 0] < 0
    trim_y, trim_x = y[trim], x[trim]
    offset = round(29 * scale[0])
    return (np.append(selected_y, trim_y), np.append(selected_x, trim_x),
            np.vstack((texture, (rgb[trim_y, trim_x - offset].astype(float) +
                                rgb[trim_y, trim_x + offset]) / 2)))


def restore(source, masks, scale):
    """Diffuse surrounding paint into off-board gaps and patch board pixels."""
    merged = Image.fromarray(np.max(masks, axis=0))
    # Clear the painted fringe and the narrow gaps between adjacent traces.
    hole_mask = merged.point(lambda opacity: 255 if opacity > 20 else 0)
    radius = max(1, round(3 * scale.min()))
    hole_mask = hole_mask.filter(ImageFilter.MaxFilter(2 * radius + 1))
    # Fill narrow gaps between contours where individual edge fringes meet.
    closing = 2 * radius + 1
    hole_mask = hole_mask.filter(ImageFilter.MaxFilter(closing)).filter(ImageFilter.MinFilter(closing))
    box = hole_mask.getbbox()
    margin = round(8 * scale.max())
    x0, y0, x1, y1 = box
    x0, y0, x1, y1 = x0 - margin, y0 - margin, x1 + margin, y1 + margin
    box = (x0, y0, x1, y1)
    original = np.asarray(source)
    holes = np.asarray(hole_mask) > 0
    patch = original[y0:y1, x0:x1].astype(float)
    local_holes = holes[y0:y1, x0:x1]
    ring_size = 2 * radius + 1
    area = np.asarray(hole_mask.filter(ImageFilter.MaxFilter(ring_size))) > 0
    sy, sx, texture = texture_restoration(original, holes, scale, area)
    py, px = sy - y0, sx - x0
    textured = np.zeros_like(local_holes)
    textured[py, px] = True
    texture_holes = local_holes & textured

    # Continue local variations in color across the join. Diffusing only the
    # difference keeps the restored squares' light/dark transitions intact.
    residual = np.zeros_like(patch)
    residual[py, px] = np.clip(patch[py, px] - texture, -23, 23)
    residual[local_holes] = 0
    for _ in range(round(120 * scale.max())):
        north = np.roll(residual, 1, axis=0)
        south = np.roll(residual, -1, axis=0)
        east = np.roll(residual, 1, axis=1)
        west = np.roll(residual, -1, axis=1)
        residual[texture_holes] = ((north + south + east + west) / 4)[texture_holes]
    patch[py, px] = texture + residual[py, px]

    # Diffuse through the near/right wooden trim, where no cell supplies paint.
    diffusion = local_holes & ~textured
    for _ in range(round(60 * scale.max())):
        north = np.roll(patch, 1, axis=0)
        south = np.roll(patch, -1, axis=0)
        east = np.roll(patch, 1, axis=1)
        west = np.roll(patch, -1, axis=1)
        patch[diffusion] = ((north + south + east + west) / 4)[diffusion]
    blend = np.asarray(hole_mask.crop(box).filter(ImageFilter.GaussianBlur(1.5 * scale.max())))
    blend = np.minimum(blend.astype(float) / 205, 1)[..., None]
    patch = patch * blend + original[y0:y1, x0:x1] * (1 - blend)
    replacement = Image.fromarray(np.rint(patch).clip(0, 255).astype(np.uint8))
    plate = source.copy()
    plate.paste(replacement, box, hole_mask.crop(box))
    return plate


def complete_bishop(foreground, bishop_mask, pawn_mask):
    """Reconstruct the part of the rear bishop's base hidden by the pawn."""
    occluded = (bishop_mask > 0) & (pawn_mask > 0)
    visible = (bishop_mask > 220) & (pawn_mask == 0)
    for y in np.flatnonzero(occluded.any(axis=1)):
        known = np.flatnonzero(visible[y])
        missing = np.flatnonzero(occluded[y])
        if known.size:
            for channel in range(foreground.shape[2]):
                foreground[y, missing, channel] = np.interp(
                    missing, known, foreground[y, known, channel])


def extract(source):
    scale = np.array(source.size) / REFERENCE
    print(f"Board corners (a1, a8, h8, h1): {(np.array(BOARD) * scale).tolist()}")
    traces = {name: (painting_coordinates(foot), painting_coordinates(outline))
              for name, (foot, outline) in PIECES.items()}
    traces.update((name, (np.asarray(foot) / zoom + origin, np.asarray(outline) / zoom + origin))
                  for name, (origin, zoom, foot, outline) in CAPTURED_PIECES.items())
    masks = {}
    # Supersample each local mask so the edge follows the original brushwork.
    supersampling = 4
    for name, (_, outline) in traces.items():
        polygon = outline * scale
        low = np.floor(polygon.min(axis=0)).astype(int)
        high = np.ceil(polygon.max(axis=0)).astype(int) + 1
        local_size = high - low
        mask = Image.new("L", tuple(local_size * supersampling))
        points = [tuple(point) for point in (polygon - low) * supersampling]
        ImageDraw.Draw(mask).polygon(points, fill=255)
        mask = mask.resize(tuple(local_size), Image.Resampling.BOX)
        full_mask = Image.new("L", source.size)
        full_mask.paste(mask, tuple(low))
        masks[name] = np.asarray(full_mask)

    plate = restore(source, [masks[name] for name in PIECES], scale)
    # Remove the reconstructed background's contribution from translucent
    # pixels. Replacing the sprites at rest reconstructs the supplied artwork.
    original = np.asarray(source).astype(float)
    background = np.asarray(plate).astype(float)
    atlas = Image.new("RGBA", source.size)
    cursor_x, cursor_y, shelf_height = 0, 0, 0
    for name, mask in masks.items():
        foot, _ = traces[name]
        alpha_mask = Image.fromarray(mask)
        box = alpha_mask.getbbox()
        x0, y0, x1, y1 = box
        opacity = mask[y0:y1, x0:x1, None] / 255
        foreground = background[y0:y1, x0:x1] + (
            original[y0:y1, x0:x1] - background[y0:y1, x0:x1]
        ) / np.maximum(opacity, 1 / 255)
        if name == "g2":
            complete_bishop(foreground, mask[y0:y1, x0:x1], masks["g1"][y0:y1, x0:x1])
        sprite = Image.fromarray(np.rint(foreground).clip(0, 255).astype(np.uint8))
        sprite.putalpha(alpha_mask.crop(box))
        width, height = sprite.size
        if cursor_x + width > atlas.width:
            cursor_x, cursor_y, shelf_height = 0, cursor_y + shelf_height + 2, 0
        atlas.paste(sprite, (cursor_x, cursor_y))
        print(f"{name:22} crop={(cursor_x, cursor_y, width, height)!s:22} "
              f"source={(x0, y0)!s:13} foot={tuple((np.array(foot) * scale).tolist())}")
        cursor_x += width + 2
        shelf_height = max(shelf_height, height)
    return plate, atlas.crop(atlas.getbbox())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("painting", type=Path)
    parser.add_argument("--output", type=Path, default=Path(__file__).resolve().parents[2] /
                        "shared/src/commonMain/composeResources/drawable")
    args = parser.parse_args()

    with Image.open(args.painting) as image:
        source = image.convert("RGB")
        plate, atlas = extract(source)
        arm_atlas(source).save(args.output / "museum_chess_arm.webp", lossless=True)
    plate.save(args.output / "museum_chess_plate.webp", lossless=True)
    atlas.save(args.output / "museum_chess_pieces.png", optimize=True)


if __name__ == "__main__":
    main()
