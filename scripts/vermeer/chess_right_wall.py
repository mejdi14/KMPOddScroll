"""Reproject the stove study as one continuous wall and hearth surface."""

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from build import mesh, sample, smooth, xyz


# Coordinates in a 750 x 562 copy of the study. The strip left of the room
# corner belongs to the perpendicular wall and the floor begins under the trim.
STUDY_WIDTH, STUDY_HEIGHT = 750, 562
CORNER_X, SKIRT_TOP, FLOOR_Y = 73, 423, 455
SKIRT_HEIGHT = .19
PICTURE_CENTER_X, PICTURE_CENTER_Y = 325, 238
PICTURE_HEIGHT = 156


def build_right_wall(study, corner, end_z, height, texture_path, picture_aspect, corner_colors=None):
    """Return the textured right wall and the corners of the picture opening.

    Optionally match the plaster and skirting at the front corner with two RGB
    colors in `corner_colors`. Draw this layer over the room's floor.
    """
    wall_x, floor_y, start_z = corner
    scale = (height - SKIRT_HEIGHT) / SKIRT_TOP
    wall_span = end_z - start_z
    source_right = CORNER_X + wall_span / scale
    padded_height = STUDY_HEIGHT - 1

    # Preserve the stove and coat's scale. Past the study, continue only the
    # wall's own grain over the color at its edge, without repeating either prop.
    size = (round(wall_span * 245), 960)
    px, py = np.meshgrid(np.linspace(CORNER_X, source_right, size[0]),
                         np.linspace(0, padded_height, size[1]))
    study_rgb = study.convert("RGB")
    x_scale, y_scale = study.width / STUDY_WIDTH, study.height / STUDY_HEIGHT
    paint = sample(study_rgb, px * x_scale, py * y_scale)
    if source_right > STUDY_WIDTH:
        donor = study_rgb.crop((round(245 * x_scale), 0, round(508 * x_scale), study.height))
        soft = donor.filter(ImageFilter.GaussianBlur(9))
        dx = smooth(STUDY_WIDTH, source_right, px) * (donor.width - 1)
        grain = sample(donor, dx, py * y_scale) - sample(soft, dx, py * y_scale)
        paint += smooth(STUDY_WIDTH, STUDY_WIDTH + 70, px)[..., None] * grain
    if corner_colors is not None:
        plaster, skirting = map(np.asarray, corner_colors)
        skirt = smooth(SKIRT_TOP - 2, SKIRT_TOP + 3, py)[..., None]
        target = plaster * (1 - skirt) + skirting * skirt
        seam = (1 - smooth(CORNER_X, CORNER_X + 51, px)) * (1 - smooth(FLOOR_Y, FLOOR_Y + 3, py))
        paint += (target - paint) * seam[..., None]

    half_w, half_h = PICTURE_HEIGHT * picture_aspect / 2, PICTURE_HEIGHT / 2
    x0, x1 = PICTURE_CENTER_X - half_w, PICTURE_CENTER_X + half_w
    y0, y1 = PICTURE_CENTER_Y - half_h, PICTURE_CENTER_Y + half_h
    paint_frame(paint, px, py, x0, y0, x1, y1)
    picture_x = wall_x - .002
    picture_y = floor_y + height - np.array([y0, y0, y1, y1]) * scale
    picture_z = start_z + (np.array([x0, x1, x0, x1]) - CORNER_X) * scale
    opening = xyz(picture_x, picture_y, picture_z)

    # Trace the contact shadow and the slab's sloping edges. Away from the
    # hearth, blend just the floor pixels under the skirting.
    hearth = Image.new("L", size)
    outline = [(60, 495), (71, 483), (90, 468), (103, 461), (115, 452),
               (195, 450), (224, 454), (239, 464), (239, 479), (235, 496),
               (211, 499), (87, 498)]
    ImageDraw.Draw(hearth).polygon([
        (round((x - CORNER_X) * (size[0] - 1) / (source_right - CORNER_X)),
         round(y * (size[1] - 1) / padded_height))
        for x, y in outline
    ], fill=255)
    shadow = np.asarray(hearth.filter(ImageFilter.GaussianBlur(5))) / 255
    alpha = np.maximum(1 - smooth(FLOOR_Y, FLOOR_Y + 3, py), shadow)
    pixels = np.dstack((paint, 255 * alpha))
    plate = Image.fromarray(np.uint8(np.clip(pixels, 0, 255)))
    plate.save(texture_path, quality=92, method=6)

    # A virtual pinhole aimed squarely at the study preserves its silhouette
    # as the stove bows out of the wall and its hearth folds onto the floor.
    # Sample densely across the curves of the pipe, body and coat. The
    # unbroken plaster and wood need far fewer stops.
    columns = np.unique(np.clip([
        CORNER_X, 92, 104, 113, 120, 128, 144, 155, 166, 177, 191, 204, 216, 228,
        285, 370, 460, 530,
        568, 583, 596, 608, 620, 651, 680, 697, 709, 720, 731, 750, source_right,
    ], CORNER_X, source_right))
    rows = [
        0, 36, 70, 83, 96, 110, 145, 205, 246, 262, 274, 286, 296, 309, 325,
        348, 364, 381, 395, 405, SKIRT_TOP, 440, FLOOR_Y, 464, 474, 479, 487,
        498, 508, 524, 542, padded_height,
    ]
    x, y = np.meshgrid(columns, rows)
    wall_height = np.interp(y, [0, SKIRT_TOP, FLOOR_Y, padded_height],
                            [height, SKIRT_HEIGHT, 0, -(padded_height - FLOOR_Y) * scale])
    stove = (smooth(92, 129, x) * (1 - smooth(191, 228, x))
             * smooth(262, 304, y) * (1 - smooth(479, 508, y)))
    pipe = (smooth(113, 128, x) * (1 - smooth(155, 177, x))
            * (1 - smooth(261, 310, y)))
    coat = (smooth(568, 620, x) * (1 - smooth(697, 731, x))
            * smooth(70, 110, y) * (1 - smooth(348, 405, y)))
    relief = .29 * stove + .10 * pipe + .09 * coat
    camera_distance, camera_height = 3.0, 1.45
    camera_z = start_z + (370 - CORNER_X) * scale
    depth = np.minimum(1 - relief / camera_distance,
                       camera_height / np.maximum(.01, camera_height - wall_height))
    world_x = wall_x - camera_distance * (1 - depth)
    world_y = floor_y + np.maximum(.002, camera_height + (wall_height - camera_height) * depth)
    world_z = camera_z + (start_z + (x - CORNER_X) * scale - camera_z) * depth
    uv = np.stack((.5 + (size[0] - 1) * (x - CORNER_X) / (source_right - CORNER_X),
                   .5 + (size[1] - 1) * y / padded_height), axis=-1)
    return mesh(1, xyz(world_x, world_y, world_z), uv), opening


def paint_frame(paint, x, y, x0, y0, x1, y1):
    """Paint the bevels, wood grain and cast shadow surrounding the opening."""
    depth = np.stack((x0 - x, y0 - y, x - x1, y - y1))
    side = depth.argmax(axis=0)
    rim = depth.max(axis=0)
    shadow = np.maximum.reduce((x0 - x + 1.6, x - x1 - 1.6,
                                y0 - y + 2.1, y - y1 - 2.1))
    paint *= 1 - .44 * (1 - smooth(10, 16, shadow))[..., None]

    # The light falls from the upper left. At each miter the grain runs
    # along the corresponding side, while the beads follow the bevel.
    along = np.where(side % 2 == 0, y, x)
    grain = (np.sin(4.8 * rim + np.sin(.10 * along))
             + .6 * np.sin(8.5 * rim + .02 * along)
             + .3 * np.sin(.63 * along + rim)) * 2.4
    bevel = np.interp(rim, [0, .7, 1.8, 3, 4.5, 6.8, 8.8, 9.6, 10.8, 11.5],
                      [11, 33, 21, 9, 17, 24, 19, 29, 14, 0])
    light = np.asarray([14, 20, -4, -8])[side]
    wood = np.array([52, 32, 19]) + (light + bevel + grain)[..., None]
    wood = np.where((rim >= 0)[..., None], wood, np.array([42, 29, 21]))
    edge = 1 - smooth(10.9, 11.6, rim)
    paint += (wood - paint) * edge[..., None]
