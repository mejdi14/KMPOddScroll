"""Build the chess room and musician courtyard cubemaps from the room studies.

Requires Pillow and NumPy. The camera looks along +Z with +Y up. The six
square tiles are front, right, back, left, up and down in row-major order.
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter


STUDIES = Path(__file__).resolve().parent / "studies"
DRAWABLES = Path(__file__).resolve().parents[2] / "shared/src/commonMain/composeResources/drawable"
# Pinhole calibration of the 5120 × 2048 approved panorama, also used by ChessInterior.
CHESS_PANORAMA = (0, 2345, 2530, 558)
CHESS_EYE_HEIGHT = .176
CHESS_LEFT_WALL_OFFSET = .49
CHESS_LEFT_WALL_SLOPE = .27
# The skirting under the gilt frame reaches (5119, 1953) at the right edge.
# Follow that painted line through the join and the back-wall corner at x=.40.
CHESS_RIGHT_WALL_OFFSET = .333
CHESS_RIGHT_WALL_SLOPE = -.023
CHESS_RIGHT_FAR_SLOPE = (.40 - (CHESS_RIGHT_WALL_OFFSET + .52 * CHESS_RIGHT_WALL_SLOPE)) / .48
# The wide study extends the registered musicians' painting 1314 pixels to the left.
# The animated layers still use the narrow study's origin and the same focal length.
WIDE_FRONT_OFFSET = 1314
COURTYARD = (0, 1410, 1132 + WIDE_FRONT_OFFSET, 2784)


def smooth(start, end, value):
    t = np.clip((value - start) / (end - start), 0, 1)
    return t * t * (3 - 2 * t)


def blend(a, b, weight):
    return a + (b - a) * weight[..., None]


def room_study(name, size, *, join=None, origin=None):
    with Image.open(STUDIES / name) as image:
        if image.size != size:
            raise ValueError(f"{name} must retain its registered {size} framing")
        painting = image.convert("RGB")
    if join is not None:
        with Image.open(STUDIES / join) as paint:
            painting.paste(paint, origin, paint.getchannel("A"))
    return np.asarray(painting, dtype=np.float32)


def sample(image, u, v):
    """Bilinear sampling in pixel coordinates."""
    u = np.clip(u, 0, image.shape[1] - 1)
    v = np.clip(v, 0, image.shape[0] - 1)
    x = u.astype(np.int32)
    y = v.astype(np.int32)
    dx = (u - x).astype(np.float32)
    dy = (v - y).astype(np.float32)
    x1 = np.minimum(x + 1, image.shape[1] - 1)
    y1 = np.minimum(y + 1, image.shape[0] - 1)
    return blend(blend(image[y, x], image[y, x1], dx),
                 blend(image[y1, x], image[y1, x1], dx), dy)


def project(ray, camera):
    x, y, z = ray
    yaw, focal, cx, cy = camera
    angle = np.radians(yaw)
    s, c = np.sin(angle), np.cos(angle)
    across = c * x - s * z
    depth = s * x + c * z
    safe_depth = np.maximum(depth, .0001)
    return cx + focal * across / safe_depth, cy - focal * y / safe_depth, depth


def mirror(value, span):
    return span - np.abs(value % (2 * span) - span)


def chess_right_wall_x(z):
    return np.maximum(CHESS_RIGHT_WALL_OFFSET + CHESS_RIGHT_WALL_SLOPE * z,
                      .40 + CHESS_RIGHT_FAR_SLOPE * (z - 1))


def grain(image, x, y):
    return sample(image, mirror(x, image.shape[1] - 1), mirror(y, image.shape[0] - 1))


def sky_noise(u, v):
    """Smooth value noise over a fixed lattice on the cloud plane."""
    iu, iv = np.floor(u), np.floor(v)
    blend_u, blend_v = smooth(0, 1, u - iu), smooth(0, 1, v - iv)
    iu, iv = iu.astype(np.int32).astype(np.uint32), iv.astype(np.int32).astype(np.uint32)

    def corner(x, y):
        value = x * np.uint32(0x9E3779B1) ^ y * np.uint32(0x85EBCA77)
        value = (value ^ (value >> 16)) * np.uint32(0x7FEB352D)
        value = (value ^ (value >> 15)) * np.uint32(0x846CA68B)
        return (value >> 8).astype(np.float32) / 16777216

    a, b = corner(iu, iv), corner(iu + 1, iv)
    c, d = corner(iu, iv + 1), corner(iu + 1, iv + 1)
    top, bottom = a + (b - a) * blend_u, c + (d - c) * blend_u
    return top + (bottom - top) * blend_v


def daylight_sky(x, y, z):
    elevation = y / np.sqrt(x * x + y * y + z * z)
    clear = blend(np.array([196, 212, 216]), np.array([127, 174, 197]),
                  smooth(.70, 1, elevation))

    # Intersect the same overhead plane from every face, including at the zenith.
    # Stretch the field along the wind, then gently displace its brushy edges.
    along = (.85 * x + .53 * z) / y
    across = (-.53 * x + .85 * z) / y
    u, v = along * 2.6 + 8.1, across * 6.2 + 2.7
    warp = sky_noise(u * 1.45 + 3.1, v * 1.35 - 6.7) - .5
    u += warp * .35
    v += warp * .8
    broad = sky_noise(u, v)
    folds = sky_noise(u * 2.25 - 4.9, v * 2.1 + 8.2)
    edges = sky_noise(u * 5.4 + 7.3, v * 4.75 - 1.9)
    wisps = sky_noise(u * 12 + 2.5, v * 14 + 9.3)
    density = .62 * broad + .24 * folds + .10 * edges + .04 * wisps
    cloud = smooth(.40, .70, density) * .78
    light = smooth(.40, .69, density + .13 * (folds - .5))
    paint = blend(np.array([197, 205, 209]), np.array([242, 235, 219]), light)
    clear += (1.8 * (edges - .5) + 2.0 * (wisps - .5))[..., None]
    return blend(clear, paint, cloud)


class ChessParquet:
    def __init__(self):
        # A plan view painted from the exposed boards between the back runner and
        # the green tablecloth. Its cut follows matching wood grain at both edges.
        with Image.open(STUDIES / "chess-parquet.webp") as study:
            wood = np.asarray(study.convert("RGB"), dtype=np.float32)
        self.wood = np.pad(wood, ((0, 1), (0, 1), (0, 0)), mode="wrap")

    def __call__(self, x, z):
        h, w = self.wood.shape[:2]
        # Match the width of the diagonal staves visible between the runner and the table.
        wood = sample(self.wood, (x * 2450 + 230) % (w - 1), (-z * 2450 + 85) % (h - 1))
        left_gap = (x + CHESS_LEFT_WALL_OFFSET - CHESS_LEFT_WALL_SLOPE * z) / np.hypot(
            1, CHESS_LEFT_WALL_SLOPE
        )
        wall_gap = np.minimum.reduce((left_gap, chess_right_wall_x(z) - x, 1 - np.abs(z)))
        daylight = (1 - smooth(-.29, .38, x)) * (.25 + .75 * smooth(-.76, .27, z))
        shade = 1 - smooth(0, .068, wall_gap)
        return wood * (.79 + .18 * daylight - .075 * shade)[..., None]


class ChessRoom:
    def __init__(self):
        self.art = room_study("chess-room-a-panorama.webp", (5120, 2048),
                              join="chess-room-join.webp", origin=(1339, 487))
        with Image.open(STUDIES / "chess-wall-panels.webp") as study:
            wall = np.asarray(study.convert("RGB"), dtype=np.float32)
            self.wall_underpaint = np.asarray(study.filter(ImageFilter.GaussianBlur(10)), dtype=np.float32)
        self.wall_paint = np.pad(wall, ((0, 0), (0, 1), (0, 0)), mode="wrap")
        # Two narrow color profiles capture how the window light falls on the
        # plaster and wood at the left and right ends of the painted panorama.
        ends = [self.art[:, :18].mean(axis=1), self.art[:, -18:].mean(axis=1)]
        self.edge_color = np.stack([
            np.asarray(Image.fromarray(np.uint8(end[:, None])).filter(ImageFilter.GaussianBlur(18)),
                       dtype=np.float32)[:, 0] for end in ends
        ], axis=1)
        self.ceiling = self.art[3:71, 2100:3440]
        self.cornice = self.art[89:117, 2210:2680]
        self.parquet = ChessParquet()
        # Exposed plaster on the window pier, back wall and portrait wall of
        # the registered panorama. Reserve the cornice, furniture and frames.
        mask = Image.new("L", (5120, 960))
        plaster = ImageDraw.Draw(mask)
        plaster.polygon([(1003, 0), (1314, 0), (1319, 717), (1000, 752)], fill=255)
        plaster.polygon([(2013, 119), (3470, 119), (3910, 0), (5119, 0),
                         (5119, 942), (3510, 694), (2970, 660), (2017, 629)], fill=255)
        for box in [(2230, 351, 2562, 627), (2642, 277, 3005, 725),
                    (2996, 489, 3240, 726), (3443, 349, 3609, 680)]:
            plaster.rectangle(box, fill=0)
        plaster.polygon([(4261, 135), (4700, 40), (4740, 841), (4262, 764)], fill=0)
        self.plaster_mask = np.asarray(mask.filter(ImageFilter.GaussianBlur(12)), dtype=np.float32)[..., None] / 255

    def __call__(self, ray):
        x, y, z = ray
        _, focal, cx, cy = CHESS_PANORAMA
        u, v, depth = project(ray, CHESS_PANORAMA)
        height, width = self.art.shape[:2]

        # Match the left wall's footprint to the painted baseboard from the
        # panorama edge to the back corner. Continue that plane around the viewer.
        left_wall = (-x + CHESS_LEFT_WALL_SLOPE * z) / CHESS_LEFT_WALL_OFFSET
        right_wall = np.minimum((x - CHESS_RIGHT_WALL_SLOPE * z) / CHESS_RIGHT_WALL_OFFSET,
                                (x - CHESS_RIGHT_FAR_SLOPE * z) / (.40 - CHESS_RIGHT_FAR_SLOPE))
        side_depth = np.maximum(left_wall, right_wall)
        walls = np.maximum(side_depth, np.abs(z))
        down = np.maximum(-y, 0) / CHESS_EYE_HEIGHT
        distance = 1 / np.maximum(walls, np.maximum(down, .001))
        px, py, pz = x * distance, y * distance, z * distance
        side = side_depth > np.abs(z)
        along = np.where(side, pz, px)
        left = side & (left_wall > right_wall)
        # The painted cornices meet the front wall at (2010, 93) and (3472, 93).
        # Continue their slopes along the side walls, then level them off behind
        # the viewer. At the rear, the trim turns at the same corners as the dado.
        rise = (cy - 93) / focal
        wall_z = z / np.maximum(walls, .001)
        cornice_z = np.where(wall_z >= .4, wall_z, .2 + np.maximum(wall_z, 0) ** 2 / .8)
        left_height = .29 * CHESS_LEFT_WALL_OFFSET
        left_height += (rise - left_height) * cornice_z
        right_height = .265 * chess_right_wall_x(cornice_z) + (rise - .265 * .40) * cornice_z
        left_x = -CHESS_LEFT_WALL_OFFSET + CHESS_LEFT_WALL_SLOPE * wall_z
        right_x = chess_right_wall_x(wall_z)
        across = np.clip((x / np.maximum(walls, .001) - left_x) / (right_x - left_x), 0, 1)
        cornice_height = left_height + (right_height - left_height) * across
        lintel = walls * cornice_height
        # Set the dado to the rail on the left pier and under the framed duet.
        # Both endpoints of the rear rail meet the side mouldings at the corner
        # stiles. The skirting meets the floor on all three elevations.
        rail = -.046 - .004 * across
        skirting = -.150 + .012 * across
        panel = np.where(side, np.where(left, (1 + pz) * 9.5, (1 - pz) * 9),
                         (1 - across) * 11)
        # The ten-bay elevation is straight on: rows 395 and 723 mark the
        # top of the rail and foot of the skirting, respectively.
        wall_u = (panel / 10 % 1) * (self.wall_paint.shape[1] - 1)
        wall_v = np.where(py >= rail, 395 * (cornice_height - py) / (cornice_height - rail),
                          395 + 263 * (rail - py) / (rail - skirting))
        wall_v = np.where(py < skirting, 658 + 65 * (skirting - py) / (skirting + CHESS_EYE_HEIGHT), wall_v)
        pigment = sample(self.wall_paint, wall_u, wall_v)
        # Cool the recesses at the corners. The windows are in the left wall:
        # their diffuse light falls obliquely over the facing plaster and dado.
        corner_gap = np.where(side, 1 - np.abs(pz), np.minimum(px - left_x, right_x - px))
        contact = 1 - smooth(0, .13, corner_gap)
        cornice_shadow = 1 - smooth(.004, .036, cornice_height - py)
        exposure = np.where(left, .87, .95) - .075 * contact - .048 * cornice_shadow
        wall = pigment * exposure[..., None]
        light_z = pz - .53 * py
        spill = np.exp(-((light_z - .08) / .23) ** 2 - ((py - .002) / .12) ** 2)
        mullion = .52 + .48 * smooth(.006, .027, np.abs(light_z - .085))
        window = spill * mullion * smooth(-.24, .38, px)
        wall += window[..., None] * (26, 19, 9)
        edge_z = np.where(left, CHESS_LEFT_WALL_OFFSET / (cx / focal + CHESS_LEFT_WALL_SLOPE),
                          CHESS_RIGHT_WALL_OFFSET / ((width - 1 - cx) / focal - CHESS_RIGHT_WALL_SLOPE))
        edge_row = cy - py * focal / edge_z
        seam = side & (np.abs(pz - edge_z) < .14) & (down < walls) & (y < lintel)
        # Carry each side's color into the new wall while preserving the sharp
        # edges of its mouldings. Above the painting only the elevation is visible.
        exterior = sample(self.wall_underpaint, wall_u[seam], wall_v[seam]) * exposure[seam, None]
        exterior += window[seam, None] * (26, 19, 9)
        target = sample(self.edge_color, (~left[seam]).astype(np.float32), edge_row[seam])
        tint = ((1 - smooth(.004, .14, np.abs(pz[seam] - edge_z[seam]))) *
                smooth(-150, 15, edge_row[seam]))
        wall[seam] += np.clip(target - exterior, -24, 24) * tint[..., None]
        trim_v = (lintel - y) * distance * focal
        trim = sample(self.cornice, mirror(along * 2345, self.cornice.shape[1] - 1), trim_v)
        wall = blend(wall, trim, 1 - smooth(19, 27, trim_v))
        ceiling_depth = rise / np.maximum(y, .001)
        top = grain(self.ceiling, (x * 1750 + z * 360) * ceiling_depth,
                    (z * 560 - x * 105) * ceiling_depth)
        shell = np.where((y >= lintel)[..., None], top, wall)
        ground = down >= walls
        shell[ground] = self.parquet(px[ground], pz[ground])

        # Carry edge paint a short way onto the shell beyond the photographed field of view.
        outside = np.maximum.reduce((-u, u - (width - 1), -v, v - (height - 1)))
        extension = np.where(depth > 0, smooth(0, 72, outside), 1)
        # Let the floorboards overlap on the clear side of the rug, book and
        # curtain hem. The last scanline of the panorama cannot supply a floor plane.
        clear_floor = np.interp(u, [0, 345, 900, 1080, 1430, 1595, 2100, 3530, 4050, 4800, 5119],
                                [1800, 1690, 1470, 1890, 1900, 1960, 1960, 1905, 1900, 1640, 1760])
        floor_edge = np.minimum.reduce((u, width - 1 - u, height - 1 - v))
        overlap = (1 - smooth(-20, 200, floor_edge)) * smooth(clear_floor, clear_floor + 70, v)
        extension = np.where(ground & (depth > 0), np.maximum(extension, overlap), extension)
        # Continue the top moulding along its painted slope through the feather.
        # Simply reflecting the image there would fold the cornice back on itself.
        side_slope = np.where(u < cx, .29, -.265)
        edge_u = u - np.minimum(v, 0) / side_slope
        side_edge = seam & (depth > 0) & (v >= 0) & ((u < 0) | (u > width - 1))
        edge_v = np.where(side_edge, edge_row, np.maximum(v, 0))
        picture = sample(self.art, edge_u, edge_v)
        # Restore the brushwork through the two vertical outpainting joins.
        # Use the same projected wall elevation on either side while retaining
        # the existing light around the doorway and the shadows of the frames.
        painted = (depth > 0) & (v >= 0) & (v < 960) & (extension < 1)
        mask = sample(self.plaster_mask, u[painted], v[painted])[:, 0]
        wash = sample(self.wall_underpaint, wall_u[painted], wall_v[painted])
        join = np.minimum(np.abs(u[painted] - 1024), np.abs(u[painted] - 4096))
        mix = .20 + .29 * (1 - smooth(8, 118, join))
        picture[painted] += mask[:, None] * (
            (wall[painted] - picture[painted]) * mix[:, None] + .63 * (pigment[painted] - wash)
        )
        return blend(picture, shell, extension)


class CourtyardFloor:
    FRONT_CONTACT = 3154
    LEFT_CONTACT = 944
    RIGHT_CONTACT = 929
    PORTRAIT_X = 2062
    PORTRAIT_Y = 2266
    PAVING_VANISH = (685, 450)
    PAVING_REFERENCE_Y = 1000

    def __init__(self, front, left, right, left_x, right_x, rear_z, fountain):
        self.front, self.left, self.right = front, left, right
        self.left_x, self.right_x, self.rear_z = left_x, right_x, rear_z
        self.fountain = fountain
        with Image.open(DRAWABLES / "musicians_portrait.webp") as portrait:
            original = np.asarray(portrait.convert("RGB"), dtype=np.float32)

        # The intact motif between the two pairs of slippers contains a
        # lozenge panel and the full ruled band to its right. Straighten the
        # hand-painted convergence before making it periodic on the ground.
        vanish_x, vanish_y = self.PAVING_VANISH
        self.paving_start = 316
        self.paving_width = 311
        self.paving_far = 1 / (1025 - vanish_y)
        self.paving_length = self.paving_far - 1 / (1113 - vanish_y)
        width, depth = 622, 244
        edge_x, edge_z = 14, 12
        u, t = np.meshgrid(np.arange(width + edge_x) / width,
                           np.arange(depth + edge_z) / depth)
        rect_x = self.paving_start + u * self.paving_width
        source_y = vanish_y + 1 / (self.paving_far - t * self.paving_length)
        source_x = vanish_x + (rect_x - vanish_x) * (
            (source_y - vanish_y) / (self.PAVING_REFERENCE_Y - vanish_y)
        )
        paving = sample(original, source_x, source_y)
        horizontal = paving[:, :width].copy()
        horizontal[:, :edge_x] = blend(
            paving[:, width:], horizontal[:, :edge_x], smooth(0, edge_x, np.arange(edge_x)),
        )
        cycle = horizontal[:depth].copy()
        cycle[:edge_z] = blend(
            horizontal[depth:], cycle[:edge_z], smooth(0, edge_z, np.arange(edge_z))[:, None],
        )
        # Prefilter the fine engraved lines for the small footprint of a distant tile.
        self.paving = []
        level = Image.fromarray(np.uint8(np.rint(cycle)))
        while min(level.size) >= 4:
            pixels = np.asarray(level, dtype=np.float32)
            self.paving.append(np.pad(pixels, ((0, 1), (0, 1), (0, 0)), mode="wrap"))
            level = level.resize((level.width // 2, level.height // 2), Image.Resampling.BOX)

        # Extract the painted daylight along the single right window's
        # diagonal. The local baseline removes the old paving and its grout.
        luma = Image.fromarray(np.uint8(right)).convert("L")
        soft = np.asarray(luma.filter(ImageFilter.GaussianBlur(3.2)), dtype=np.float32)
        ambient = np.asarray(luma.filter(ImageFilter.GaussianBlur(22)), dtype=np.float32)
        y, x = np.indices(soft.shape, dtype=np.float32)
        spill_axis = 1001 - .075 * (x - 500)
        spill = (smooth(410, 530, x) * (1 - smooth(1300, 1380, x))
                 * (1 - smooth(17, 34, np.abs(y - spill_axis)))
                 * smooth(929, 938, y))
        self.window_light = (np.clip(soft - ambient - 4, 0, 68) * spill)[..., None]

    def __call__(self, x, z, left_u, right_u, back_u, pixel_step):
        """Paint the ground at a ray's intersection with the floor plane."""
        _, focal, cx, cy = COURTYARD
        vanish_x, vanish_y = self.PAVING_VANISH
        # Multiply the inverse perspective by world depth before dividing.
        # This extends the exact same painted grid through and behind the eye.
        denominator = self.FRONT_CONTACT - cy + (cy - self.PORTRAIT_Y - vanish_y) * z
        rect_x = vanish_x + (self.PAVING_REFERENCE_Y - vanish_y) * (
            focal * x + (cx - self.PORTRAIT_X - vanish_x) * z
        ) / denominator
        rect_z = z / denominator
        u = (rect_x - self.paving_start) / self.paving_width
        t = (self.paving_far - rect_z) / self.paving_length
        # Ground area covered by a single cube texel, and its area in the painted swatch.
        eye_height = (self.FRONT_CONTACT - cy) / focal
        ray_depth = np.maximum(eye_height, np.maximum(np.abs(x), np.abs(z)))
        ground_area = pixel_step ** 2 * ray_depth ** 3 / eye_height
        height, width = self.paving[0].shape[:2]
        texels_x = (width - 1) * focal * (self.PAVING_REFERENCE_Y - vanish_y) / self.paving_width
        texels_z = (height - 1) * (self.FRONT_CONTACT - cy) / self.paving_length
        area = ground_area * texels_x * texels_z / denominator ** 3
        lod = np.clip(.5 * np.log2(area), 0, len(self.paving) - 1)
        ground = np.zeros((len(x), 3), dtype=np.float32)
        for i, level in enumerate(self.paving):
            weight = 1 - np.abs(lod - i)
            use = weight > 0
            h, w = level.shape[:2]
            ground[use] += weight[use, None] * sample(level, (u[use] % 1) * (w - 1),
                                                     (t[use] % 1) * (h - 1))

        # Vary individual panels and the broader pigment without disturbing the ruled lines.
        panel_u, panel_t = u % 1, t % 1
        panel_edge = np.minimum.reduce((panel_u, 1 - panel_u, panel_t, 1 - panel_t))
        panel = sky_noise(np.floor(u) + 32, np.floor(t) + 41) - .5
        ground += (panel * smooth(0, .13, panel_edge))[..., None] * (7, 6, 3)
        glaze = sky_noise(1.7 * x + 5.2, 1.5 * z + 4.9) - .5
        ground += glaze[..., None] * (12, 9, 6)
        right_light = smooth(.16, 1.48, x) * smooth(.96, -.8, z)
        ground += right_light[..., None] * (13, 15, 22)
        threshold_shadow = smooth(-.12, -.64, x) * smooth(.38, 1, z)
        ground -= threshold_shadow[..., None] * (14, 16, 12)

        # The last few pixels of each side plate preserve the skirting contact,
        # then fall away into the patterned paving in the open courtyard.
        left_offset = (x - self.left_x) * 250
        right_offset = (self.right_x - x) * 250
        back_offset = (z - self.rear_z) * 250
        # Use the same registration as the plate at the wall and open out the
        # compressed study a little as the spill moves across the ground.
        light_v = self.RIGHT_CONTACT + right_offset / (1 + right_offset / 255)
        light = sample(self.window_light, right_u, light_v)
        ground += light * (1.55, 1.36, 1.14)
        ground = blend(ground, sample(self.left, back_u, self.LEFT_CONTACT + back_offset),
                       1 - smooth(2, 40, back_offset))
        ground = blend(ground, sample(self.left, left_u, self.LEFT_CONTACT + left_offset),
                       1 - smooth(3, 43, left_offset))
        ground = blend(ground, sample(self.right, right_u, self.RIGHT_CONTACT + right_offset),
                       1 - smooth(3, 55, right_offset))

        # The study registers the near lip, so put the footprint behind that
        # point and bias the penumbra away from the right window.
        fountain_x, fountain_z, diameter = self.fountain
        distance = np.hypot(fountain_x, fountain_z)
        radial_x, radial_z = fountain_x / distance, fountain_z / distance
        dx = x - fountain_x - .53 * diameter * radial_x
        dz = z - fountain_z - .53 * diameter * radial_z
        across = radial_z * dx - radial_x * dz
        along = radial_x * dx + radial_z * dz
        footprint = np.hypot(across / (.44 * diameter), along / (.68 * diameter))
        penumbra = np.hypot((dx + .25 * diameter) / (.63 * diameter),
                            (dz - .04 * diameter) / (.60 * diameter))
        shadow = .66 * (1 - smooth(.68, 1.13, footprint)) + .34 * (1 - smooth(.59, 1.18, penumbra))
        ground *= 1 - shadow[..., None] * (.16, .17, .18)

        # Keep the front stair and rug right up to their hems, and retain the
        # original floor and slippers within the bounds of the portrait.
        depth = np.maximum(z, .01)
        u = cx + focal * x / depth
        v = cy + (self.FRONT_CONTACT - cy) / depth
        stair = np.interp(u, [0, 1300, 1360, 2115, 2190, 5015],
                          [3163, 3185, 3197, 3198, 3162, 3162])
        threshold = 1 - smooth(stair, stair + 22, v)
        hem = np.interp(u, [2062, 2170, 4220, 4360], [3270, 3272, 3263, 3261])
        # Feather outside the rug's slanted ends and just below its fringe.
        left_hem = 2062 + 1.10 * (3270 - v)
        right_hem = 4360 - .88 * (3261 - v)
        rug = (smooth(-18, 0, u - left_hem) * smooth(-18, 0, right_hem - u)
               * (1 - smooth(hem, hem + 16, v)))
        portrait_edge = np.minimum.reduce((u - self.PORTRAIT_X,
                                           self.PORTRAIT_X + 767 - u,
                                           self.PORTRAIT_Y + 1119 - v))
        native_floor = smooth(0, 24, portrait_edge)
        preserve = np.maximum(np.maximum(threshold, rug), native_floor)
        return blend(ground, sample(self.front, u, v), preserve)


class CourtyardFurnishing:
    def __init__(self, study, x, z, width, foot_row):
        with Image.open(STUDIES / study) as image:
            # Interpolate premultiplied paint so the thin streams keep clean edges.
            paint = np.asarray(image.convert("RGBa"), dtype=np.float32)
        alpha = paint[..., 3]
        rows = np.arange(paint.shape[0])[:, None]
        opaque_bottom = np.max(np.where(alpha >= 250, rows, -1), axis=0)
        # Separate the pale ground matte below the silhouette from the object paint.
        # Its coverage darkens the existing rug or stone with a warm contact shadow.
        ground = (rows > opaque_bottom) & (rows >= .79 * (paint.shape[0] - 1))
        matte = ground * (1 - smooth(240, 249, alpha))
        shadow = matte * alpha / 255
        self.paint = np.concatenate((paint * (1 - matte[..., None]), shadow[..., None]), axis=-1)
        height, pixels = self.paint.shape[:2]
        distance = np.hypot(x, z)
        focal = pixels * distance / width
        floor_y = (COURTYARD[3] - CourtyardFloor.FRONT_CONTACT) / COURTYARD[1]
        # Register the painted feet to the floor along the camera ray to the item.
        # Each study faces the eye at its own bearing, including across cube edges.
        self.camera = (np.degrees(np.arctan2(x, z)), focal, (pixels - 1) / 2,
                       foot_row * (height - 1) + focal * floor_y / distance)

    def draw(self, ray, color):
        u, v, depth = project(ray, self.camera)
        height, width = self.paint.shape[:2]
        hit = (depth > 0) & (u >= 0) & (u < width) & (v >= 0) & (v < height)
        paint = sample(self.paint, u[hit], v[hit])
        shade = 1 - paint[:, 3:4] / 255 - paint[:, 4:] * (.38, .45, .52)
        color[hit] = paint[:, :3] + color[hit] * shade


class Courtyard:
    def __init__(self, face_size=1024):
        self.pixel_step = 2 / face_size
        self.front = room_study("musicians-front-wide.webp", (5016, 3763),
                                join="musicians-front-join.webp", origin=(1483, 1227))
        # Clear the painted-in listeners with the registered empty arcade.
        # The performance draws the new audience even before their first wave.
        with Image.open(STUDIES / "musicians-high-balcony-lattice.webp") as arcade:
            left, top, right, bottom = 270, 685, 1995, 995
            plaster = np.asarray(arcade.crop((left, top, right, bottom)), dtype=np.float32)
            band = self.front[top:bottom, left + WIDE_FRONT_OFFSET:right + WIDE_FRONT_OFFSET]
            y, x = np.ogrid[:bottom - top, :right - left]
            edge = np.minimum(np.minimum(x, right - left - 1 - x),
                              np.minimum(y, bottom - top - 1 - y))
            band[:] = blend(band, plaster, smooth(0, 24, edge))
        self.left = room_study("musicians-side-left.webp", (1448, 1086))
        self.right = room_study("musicians-side-right.webp", (1448, 1086))
        _, focal, cx, _ = COURTYARD
        # Turn on the axes of the two outer columns. Seven front arcade bays
        # span the width; five bays at the same scale run down each side.
        self.left_x = (135 - cx) / focal
        self.right_x = (4875 - cx) / focal
        self.rear_z = -1.4
        fountain_x, fountain_z, fountain_width = -.66, .49, .48
        self.floor = CourtyardFloor(
            self.front, self.left, self.right, self.left_x, self.right_x, self.rear_z,
            (fountain_x, fountain_z, fountain_width),
        )
        self.fountain = CourtyardFurnishing(
            "musicians-fountain.webp", x=fountain_x, z=fountain_z, width=fountain_width, foot_row=.93,
        )

    def side_columns(self, z):
        along = (1 - z) / (1 - self.rear_z)
        return 1270 + (57 - 1270) * along, 200 + (1467 - 200) * along

    def back_column(self, x):
        # Carry seven complete, unoccupied arcade bays between the rear posts.
        along = (x - self.left_x) / (self.right_x - self.left_x)
        return 808 + mirror(7 * 247 * along, 247)

    def __call__(self, ray):
        x, y, z = ray
        _, focal, cx, cy = COURTYARD
        side_depth = np.maximum(x / self.left_x, x / self.right_x)
        end_depth = np.maximum(z, z / self.rear_z)
        floor_depth = -y * focal / (CourtyardFloor.FRONT_CONTACT - cy)
        distance = 1 / np.maximum(np.maximum(side_depth, end_depth), np.maximum(floor_depth, .0001))
        px, py, pz = x * distance, y * distance, z * distance
        wall_v = cy - py * focal
        floor = floor_depth >= np.maximum(side_depth, end_depth)
        sky = (wall_v < 0) & ~floor
        wall = ~(floor | sky)
        side = side_depth > end_depth
        front = wall & ~side & (z > 0)
        left = wall & side & (x < 0)
        right = wall & side & (x > 0)
        back = wall & ~side & (z < 0)

        color = np.empty((*px.shape, 3), dtype=np.float32)
        color[front] = sample(self.front, cx + focal * px[front], wall_v[front])

        # The slab projects deeper over the green wall. Register each side's
        # cornice, rail, slab, plinth and floor to its own end of the facade.
        left_levels = [0, 152, 940, 1131, 1355, 2955, CourtyardFloor.FRONT_CONTACT]
        left_rows = [0, 58, 322, 402, 458, 870, CourtyardFloor.LEFT_CONTACT]
        right_levels = [0, 152, 940, 1131, 1225, 2959, CourtyardFloor.FRONT_CONTACT]
        right_rows = [0, 57, 317, 399, 437, 838, CourtyardFloor.RIGHT_CONTACT]
        left_u, _ = self.side_columns(pz[left])
        left_v = np.interp(wall_v[left], left_levels, left_rows)
        # The little lattice window extends past the rear column's axis in the
        # study. Set its green panel inside the corner, clear of the stonework.
        panel = smooth(458, 575, left_v) * (1 - smooth(740, 870, left_v))
        left_u -= 52 * (1 - smooth(195, 395, left_u)) * panel
        color[left] = sample(self.left, left_u, left_v)
        _, right_u = self.side_columns(pz[right])
        right_v = np.interp(wall_v[right], right_levels, right_rows)
        # The right study ends just short of its fifth column. Complete its
        # spring and capital with the same detail from two bays earlier.
        color[right] = blend(sample(self.right, right_u, right_v),
                             sample(self.right, right_u - 503, right_v),
                             smooth(1415, 1445, right_u))
        color[back] = sample(self.left, self.back_column(px[back]),
                             np.interp(wall_v[back], left_levels, left_rows))

        left_u, right_u = self.side_columns(pz[floor])
        color[floor] = self.floor(px[floor], pz[floor], left_u, right_u,
                                  self.back_column(px[floor]), self.pixel_step)
        color[sky] = daylight_sky(x[sky], y[sky], z[sky])
        self.fountain.draw(ray, color)
        return color


def faces(size, gutter=0):
    # Continue each face's rays past its edges while keeping the core texels registered.
    ramp = (2 * (np.arange(-gutter, size + gutter, dtype=np.float32) + .5) / size) - 1
    a, b = np.meshgrid(ramp, ramp)
    one = np.ones_like(a)
    return ((a, -b, one), (one, -b, -a), (-a, -b, -one),
            (-one, -b, a), (a, one, b), (a, -one, -b))


def build(scene, filename, size, gutter=0):
    stride = size + 2 * gutter
    atlas = Image.new("RGB", (stride * 3, stride * 2))
    for index, ray in enumerate(faces(size, gutter)):
        pixels = np.uint8(np.clip(np.rint(scene(ray)), 0, 255))
        atlas.paste(Image.fromarray(pixels), (index % 3 * stride, index // 3 * stride))
    atlas.save(filename, quality=92, method=6)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--size", type=int, default=1024, help="Width of each cube face")
    parser.add_argument("--output", type=Path, default=DRAWABLES)
    parser.add_argument("--scene", choices=("chess", "courtyard", "both"), default="both")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    if args.scene in ("chess", "both"):
        build(ChessRoom(), args.output / "museum_chess_room_cube.webp", args.size)
    if args.scene in ("courtyard", "both"):
        build(Courtyard(args.size), args.output / "musicians_courtyard_cube.webp", args.size, gutter=16)


if __name__ == "__main__":
    main()
