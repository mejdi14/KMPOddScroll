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
# The outer window crosses both the panorama boundary and the front/left cube seam.
CHESS_WINDOW = (-40, 1450, 900, 620)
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
COURTYARD_REAR_Z = -1.4
# Study rows at the back and front of the same horizontal carpet. With
# the step at Z=1, the ratio of their drops below the eye gives wall Z.
LANDING_BACK = 2878
LANDING_LIP = 2964
LANDING_X = (135 - COURTYARD[2]) / COURTYARD[1]
WALL_Z = (LANDING_LIP - COURTYARD[3]) / (LANDING_BACK - COURTYARD[3])
WALL_X = LANDING_X - (WALL_Z - 1)
# The architectural studies use the front elevation as their unit plane.
# Keep the rear jamb on its original ray when projecting the longer divan.
POST_X = WALL_X / WALL_Z
DIVAN_REAR_Z = COURTYARD_REAR_Z * POST_X / LANDING_X
CORNER_POST = .024  # Half the width of a corner pier, in courtyard units.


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
    """Smooth value noise over a fixed lattice."""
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


def garden_light(color, along, inward, height):
    # Project one pattern of broken sunlight across the wall and paving.
    # Both surfaces meet at inward = height = 0, including across cube faces.
    u = along + .48 * height - .28 * inward
    v = inward - .72 * height
    canopy = sky_noise(3 * u, 4 * v)
    leaves = (.42 * canopy + .29 * sky_noise(13 * u, 17 * v)
              + .19 * sky_noise(32 * u, 29 * v) + .10 * sky_noise(71 * u, 65 * v))
    light = smooth(.54, .69, leaves)
    edge = (smooth(-1.4, -1.15, along) * (1 - smooth(.22, .85, along))
            * (1 - smooth(.42, 1.12, inward)) * (1 - smooth(.84, 1.28, height)))
    return color + edge[..., None] * (light[..., None] * (55, 50, 31) - (9, 8, 6))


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


class CourtyardGlaze:
    def __init__(self):
        with Image.open(DRAWABLES / "musicians_portrait.webp") as image:
            portrait = np.asarray(image.convert("RGB"), dtype=np.float32)
        self.tile_border = portrait[46:600, 683:766].copy()
        # Two horizontal and two vertical repeats above the tanbur. The original
        # tilts up four pixels to the right, with a one-pixel drift down a column.
        u, v = np.meshgrid(np.arange(331, dtype=np.float32) / 315,
                           np.arange(201, dtype=np.float32) / 187)
        patch = sample(portrait, 325 + 315 * u + v, 45 - 4 * u + 187 * v)
        horizontal = patch[:, :315].copy()
        horizontal[:, :16] = blend(patch[:, 315:], horizontal[:, :16], smooth(0, 15, np.arange(16)))
        cycle = horizontal[:187].copy()
        cycle[:14] = blend(horizontal[187:], cycle[:14], smooth(0, 13, np.arange(14))[:, None])
        self.green_mean = cycle.mean(axis=(0, 1))
        # Remove the photographed light gradient from the repeat. Its broad
        # blue cast belongs to that patch of wall and would form bands around
        # a whole room. Keep the painted rosettes, glaze and fine joints.
        wrapped = Image.fromarray(np.uint8(np.rint(np.pad(cycle, ((64, 64), (64, 64), (0, 0)), mode="wrap"))))
        fine = np.asarray(wrapped.filter(ImageFilter.GaussianBlur(1.05)), dtype=np.float32)[64:-64, 64:-64]
        broad = np.asarray(wrapped.filter(ImageFilter.GaussianBlur(24)), dtype=np.float32)[64:-64, 64:-64]
        pigment = fine - broad + .21 * (broad - self.green_mean)
        value = .24 * pigment[..., 0] + .63 * pigment[..., 1] + .13 * pigment[..., 2]
        relief = .32 * pigment + .68 * value[..., None]
        self.green_paint = np.pad(relief, ((0, 1), (0, 1), (0, 0)), mode="wrap")

    def green(self, u, v, base):
        # Keep each wall's illumination under the same bottle-green glaze and
        # stencilled flowers. Coordinates are in the front elevation's pixels.
        dx, dy = u - (2062 + 325), v - (2266 + 45)
        det = 315 * 187 + 4
        s, t = (187 * dx - dy) / det, (4 * dx + 315 * dy) / det
        first = sample(self.green_paint, (s % 1) * 315, (t % 1) * 187)
        second = sample(self.green_paint, ((s + .5) % 1) * 315, ((t + .5) % 1) * 187)
        wash = sky_noise(s * .53, t * .46)
        relief = blend(first, second, .18 + .62 * wash)
        light = np.clip(base[..., 1] / 52, 0, 1.5)
        body = .80 * base + .20 * self.green_mean
        return body + relief * (.85 + .48 * light)[..., None] + (wash[..., None] - .5) * (3, 5, 3)

    def blue(self, u, v, base):
        # The reproductions of the surround are warmer than the cobalt vine on
        # the canvas. Recover its cool ivory and blue-green shadows while
        # retaining the large floral brushstrokes and painted window light.
        ink = smooth(0, 76, base[..., 2] - base[..., 0])
        glaze = blend(np.array([-12, -4, 9]), np.array([-19, -6, -17]), ink)
        # Native vine plaques repeat at 138.4 px. A fine worn lip catches light
        # along each joint and the individual firings vary slightly in value.
        s, t = (u - 2829) / 138.4, (v - 2327) / 138.4
        sx, ty = s % 1, t % 1
        seam = 138.4 * np.minimum.reduce((sx, 1 - sx, ty, 1 - ty))
        joint = 1 - smooth(.4, 2.5, seam)
        lip = 1 - smooth(.1, 1.8, np.abs(np.minimum(sx, ty) * 138.4 - 2.4))
        firing = sky_noise(np.floor(s), np.floor(t)) - .5
        return base + glaze + ((3.8 * firing - 9 * joint + 4 * lip) * (1 - .5 * ink))[..., None]

    def border(self, across, v):
        # Cycle three complete repeats of the cobalt vine. The short overlap
        # uses the neighboring painted repeat to soften the join.
        height = 415.5
        row = (v - 1275) / 1.15 % height
        col = (across + .5) * (self.tile_border.shape[1] - 1)
        paint = blend(sample(self.tile_border, col, row + 39),
                      sample(self.tile_border, col, row + 39 - height),
                      smooth(height - 16, height, row))
        return paint * np.array([.88, .87, .86], np.float32)

    def finish_front(self, front):
        # Work only on exposed ceramic. The small corbels sit inside the green
        # rectangle. The carved screen and the original duet overlap its base.
        field = front[1350:2956, 124:2745]
        light = Image.fromarray(np.uint8(field)).resize((162, 100), Image.Resampling.BOX)
        light = np.asarray(light.filter(ImageFilter.GaussianBlur(.9)).resize(
            (field.shape[1], field.shape[0]), Image.Resampling.BILINEAR), dtype=np.float32)
        for top in range(0, len(field), 128):
            part = field[top:top + 128]
            v, u = np.indices(part.shape[:2], dtype=np.float32)
            u += 124
            v += 1350 + top
            green = smooth(2, 10, part[..., 1] - part[..., 0]) * (1 - smooth(52, 74, part[..., 0]))
            cabinet = smooth(938, 952, u) * (1 - smooth(2368, 2382, u)) * smooth(2273, 2284, v)
            native = smooth(2267, 2300, v) * smooth(2049, 2065, u)
            weight = green * (1 - cabinet) * (1 - native)
            weight *= smooth(1353, 1361, v) * (1 - smooth(2946, 2955, v))
            base = np.clip(light[top:top + len(part)], part - 15, part + 8)
            part[:] = blend(part, self.green(u, v, base), weight)

        blue = front[1226:2962, 2827:4875]
        for top in range(0, len(blue), 128):
            part = blue[top:top + 128]
            v, u = np.indices(part.shape[:2], dtype=np.float32)
            u += 2827
            v += 1226 + top
            # Follow the tile field into its existing marble returns.
            weight = (smooth(2830, 2840, u) * (1 - smooth(4851, 4868, u))
                      * smooth(1227, 1238, v) * (1 - smooth(2950, 2960, v)))
            part[:] = blend(part, self.blue(u, v, part), weight)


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
        with Image.open(STUDIES / "chess-window.webp") as window:
            self.window = np.asarray(window.convert("RGBA"), dtype=np.float32)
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
        # Built-in image generation, using art/museum_chess_room_right.webp
        # and chess-room-a-panorama.webp as references. Prompt summary:
        # repaint the isolated limestone hearth, clock, flowers, books and
        # brass tools in the panorama’s loose oils, lit from upper left,
        # with a small fire and transparent surroundings.
        with Image.open(STUDIES / "chess-fireplace.webp") as hearth:
            self.hearth = np.asarray(hearth.convert("RGBA"), dtype=np.float32)
            self.shadow = np.asarray(hearth.getchannel("A").filter(ImageFilter.GaussianBlur(28)),
                                     dtype=np.float32)[..., None] / 255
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
        # Above the windows the top scanline contains curtain rings. Let the
        # plaster show through instead of dragging those rings along the cornice.
        above_window = (depth > 0) & (u >= 0) & (u < 1610) & (v < 0)
        fade = 1 - smooth(1300, 1610, u[above_window])
        extension[above_window] += fade * (
            smooth(0, 12, -v[above_window]) - extension[above_window]
        )
        edge_u[above_window] += fade * (u[above_window] - edge_u[above_window])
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
        room = blend(picture, shell, extension)
        self.furnish_right_wall(ray, room, wall)
        # Project the complete curtain rod and surrounding wall only after
        # joining the panorama to the room, so both faces share the same paint.
        wu, wv, wd = project(ray, CHESS_WINDOW)
        h, w = self.window.shape[:2]
        inside = (wd > 0) & (wu >= 0) & (wu < w) & (wv >= 0) & (wv < h)
        patch = sample(self.window, wu[inside], wv[inside])
        room[inside] = blend(room[inside], patch[:, :3], patch[:, 3] / 255)
        return room

    def furnish_right_wall(self, ray, room, wall):
        # Work in the same right-facing 1000 px pinhole as ChessInterior.
        # Replace the old frame with continuous plaster, leaving the rail intact.
        x, y, z = ray
        scale = 1000 / np.maximum(x, .001)
        u, v = -z * scale, -y * scale

        def feather(left, top, right, bottom, margin):
            gap = np.minimum.reduce((u - left, right - u, v - top, bottom - v))
            return (x > 0) * smooth(-margin, 0, gap)

        erase = ((x > 0) * smooth(-1640, -1337, u) * (1 - smooth(-1040, -900, u))
                 * smooth(-310, -233, v) * (1 - smooth(136, 148, v)))
        old = erase > 0
        room[old] = blend(room[old], wall[old], erase[old])

        # Resample the original gilt frame and its painted shadow directly,
        # translating the inner opening by 1050 px without warping the room.
        opacity = feather(-286, -232, -33, 113, 26)
        frame = opacity > 0
        _, focal, cx, cy = CHESS_PANORAMA
        factor = focal / (1050 - u[frame])
        portrait = sample(self.art, cx + 1000 * factor, cy + v[frame] * factor)
        room[frame] = blend(room[frame], portrait, opacity[frame])

        # Seat the projecting slab just below the wall/floor join. Soft shadows
        # fall to the right, away from the windows, and under the hearth lip.
        h, w = self.hearth.shape[:2]
        area = (x > 0) & (abs(u + 755) < 480) & (abs(v - 245) < 440)
        a = (u[area] + 755) / 680 + .5
        b = (v[area] - 245) / 680 + .5
        shadow = sample(self.shadow, (a - .034) * w, (b - .023) * h)[:, 0]
        contact = np.exp(-((b - .957) / .012) ** 2) * (1 - smooth(.46, .51, abs(a - .5)))
        base = room[area] * (1 - .26 * shadow - .43 * contact)[:, None]
        glow = np.exp(-((a - .48) / .26) ** 2 - ((b - .96) / .105) ** 2)
        base += glow[:, None] * (18, 7, 1)
        paint = sample(self.hearth, a * w, b * h)
        pigment = paint[:, :3] * (.81, .81, .79) + (10, 9, 7)
        room[area] = blend(base, pigment, paint[:, 3] / 255)


class CourtyardFloor:
    FRONT_CONTACT = 3154
    STAIR_TOE = 3197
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

        if self.fountain is not None:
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
                          [3163, 3185, self.STAIR_TOE, 3198, 3162, 3162])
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


def build_pool(output):
    # The broad shadow lives on the paving. Keep a narrow contact shadow
    # attached to the octagonal step in the high-resolution moving-water layer.
    with Image.open(STUDIES / "musicians-fountain.webp") as source:
        pool = source.convert("RGBA")
    pool.putalpha(pool.getchannel("A").point(lambda a: 0 if a <= 2 else a))
    contact = Image.new("L", pool.size)
    contact.paste(pool.getchannel("A"), (0, 7))
    contact.paste(0, (0, 0, pool.width, 760))
    base = Image.new("RGBA", pool.size, (58, 40, 24))
    base.putalpha(contact.filter(ImageFilter.GaussianBlur(7)).point(lambda a: a * .48))
    Image.alpha_composite(base, pool).save(output, quality=97, method=6)


def build_window(output):
    # Daylight shows through the pierced stone. Fill only the interior of each
    # arch row, leaving the outside transparent against the original blue wall.
    with Image.open(STUDIES / "musicians-window.webp") as source:
        arch = source.convert("RGBA")
    solid = np.asarray(arch.getchannel("A")) >= 160
    inside = np.maximum.accumulate(solid, axis=1) & np.maximum.accumulate(solid[:, ::-1], axis=1)[:, ::-1]
    light = Image.new("RGBA", arch.size, (255, 248, 216))
    light.putalpha(Image.fromarray(inside.astype(np.uint8) * 255))
    arch = Image.alpha_composite(light, arch)
    bounds = arch.getchannel("A").point(lambda a: 255 if a >= 128 else 0).getbbox()
    arch = arch.crop(bounds).resize((480, 1260), Image.Resampling.LANCZOS)
    layer = Image.new("RGBA", (576, 1356), (47, 36, 24, 0))
    shade = Image.new("L", layer.size)
    shade.paste(arch.getchannel("A"), (55, 60))
    layer.putalpha(shade.filter(ImageFilter.GaussianBlur(8)).point(lambda a: a * .4))
    layer.alpha_composite(arch, (48, 48))
    layer.save(output, quality=97, method=6)


def furnishing_shadow(image, baseline, scale, *, curved_base=False):
    """Soft cast shadow on the wall and a narrow contact shadow under each foot."""
    alpha = image.getchannel("A")
    cast = Image.new("L", image.size)
    cast.paste(alpha, (round(.018 * scale), round(.018 * scale)))
    shadow = np.asarray(cast.filter(ImageFilter.GaussianBlur(.014 * scale)), np.float32) / 255
    if curved_base:
        # The projecting semicircular step reaches farther forward than the
        # pots. Trace each foot separately so no straight shadow floats below it.
        feet = np.asarray(alpha)[baseline - round(.09 * scale):baseline] >= 128
        bottom = baseline - feet[::-1].argmax(axis=0)
        distance = np.arange(image.height)[:, None] - bottom
        contact = feet.any(axis=0) * np.exp(-(distance / 6) ** 2)
        contact = Image.fromarray(np.uint8(255 * contact))
        soft = np.asarray(contact.filter(ImageFilter.GaussianBlur(14))) / 255
        tight = np.asarray(contact.filter(ImageFilter.GaussianBlur(3))) / 255
        # Stop the downward wall shadow where the projecting stone meets
        # the paving. Keep the softer contact directly under the curved lip.
        floor = Image.fromarray(np.uint8(255 * smooth(-8, 9, distance)))
        floor = np.asarray(floor.filter(ImageFilter.GaussianBlur(6))) / 255
        return np.minimum(.74 * shadow * (1 - floor) + soft + tight, 1)

    feet = np.asarray(alpha, np.float32)[baseline - round(.04 * scale):baseline]
    contact = Image.fromarray(feet.max(axis=0).astype(np.uint8)[None, :])
    spread = np.asarray(contact.filter(ImageFilter.GaussianBlur(.025 * scale)), np.float32) / 255
    y = (np.arange(image.height, dtype=np.float32)[:, None] - baseline) / scale
    shadow *= .78 * (1 - smooth(0, .025, y))
    shadow += spread * np.exp(-(y / .009) ** 2)
    return np.minimum(shadow, 1)


def build_wall_layer(study, output, size, scale, *, ledge=False):
    """Pack a sharp wall painting with its shadow, centred 128 px above the bottom."""
    with Image.open(STUDIES / study) as source:
        art = source.convert("RGBA")
    left, _, right, bottom = art.getchannel("A").point(lambda a: 255 if a >= 128 else 0).getbbox()
    # MusiciansPerformance anchors the horizontal centre and a baseline
    # 128 pixels above the bottom to the ledge or floor.
    layer = Image.new("RGBA", size)
    baseline = layer.height - 128
    layer.paste(art, ((layer.width - left - right) // 2, baseline - bottom))
    shadow = furnishing_shadow(layer, baseline, scale, curved_base=not ledge)
    # The stone lip is narrow. Keep the shadow against the pot bases
    # instead of letting it spill down the carved face of the plinth.
    if ledge:
        rows = np.arange(layer.height)[:, None] - baseline
        shadow *= 1 - smooth(0, 11, rows)
    backing = Image.new("RGBA", layer.size, (43, 29, 18))
    backing.putalpha(Image.fromarray(np.uint8(np.rint(132 * shadow))))
    Image.alpha_composite(backing, layer).save(output, quality=97, method=6)


def galata_elevation(wall):
    """Register the two gilded rails, leaving the portrait and its rig at native scale."""
    u = np.arange(wall.shape[1], dtype=np.float32)
    v = np.arange(620, dtype=np.float32)[:, None]
    # Lower edge of the floral frieze, and centreline of the tapestry rod.
    trim = np.interp(u, [0, 550, 950, 1250, 1550, 1950, 2250, 2592],
                     [121, 121, 119, 116, 110, 107, 102, 97])
    rod = np.interp(u, [0, 1090, 1140, 2050, 2100, 2592], [181, 181, 192, 161, 168, 168])
    offset = (trim - 121) * np.minimum(1, v / 121)
    offset += (rod - 181 - offset) * np.clip((v - 121) / 60, 0, 1)
    offset *= 1 - smooth(181, 620, v)
    wall[:620] = sample(wall, u, v + offset)


def divan_end(wall, contact, scale, height):
    """Project the padded rail and crosswise bolster onto the fixed-eye Galata layer."""
    width = wall.shape[1]
    # The front of the seat is partway across the rug. Project the base
    # and both ends of a roll normal to the wall with the same depth ratio.
    depth = .46 * (WALL_Z - 1)
    ratio = -WALL_X / (-WALL_X - depth)
    eye_u = width / 2 - (1 + DIVAN_REAR_Z) * scale / 2
    eye_v = contact - (LANDING_BACK - COURTYARD[3]) * scale / COURTYARD[1]
    base = eye_v + (contact - eye_v) * ratio
    end = width - .065 * scale
    radius = 57
    cx, cy = end - radius, 784 - radius
    back = eye_u + (cx - eye_u) / ratio

    # Leave space for the roll after the last cushion, and continue the
    # exposed green tile field down to the rug behind it.
    brocade = wall[668:768, 1610:1858].copy()
    v, u = np.mgrid[630:contact, 1580:width].astype(np.float32)
    # Reflect about tile centres so the exposed hexagons close at the join.
    field = sample(wall, 2403 + np.abs(u - 2403), 2 * 607 - v)
    pillows = sample(wall, 1580 + (u - 1580) * (2350 - 1580) / (back - 1580), v)
    seat = wall[630:contact, 1580:]
    pillows = blend(pillows, field, smooth(back - 4, back, u))
    seat[:] = blend(seat, pillows, smooth(630, 632, v) * (1 - smooth(780, 786, v)))
    seam = end - u - np.maximum(0, 798 - v) ** 2 / 22
    shade = .58 + .42 * smooth(0, 60, -seam)
    seat[:] = blend(seat, field * shade[..., None], (1 - smooth(-1, 1, seam)) * smooth(780, 786, v))
    corner = smooth(end - 26, end, u) * smooth(782, 792, v) * (1 - smooth(end, end + 2, u))
    seat *= (1 - .38 * corner)[..., None]

    # Intersect each viewing ray with the cylindrical upholstery. Depth
    # along the ray runs from 1 at the round cap to ratio at the wall.
    dx, dy = u - eye_u, v - eye_v
    a = dx * dx + dy * dy
    b = dx * (cx - eye_u) + dy * (cy - eye_v)
    c = (cx - eye_u) ** 2 + (cy - eye_v) ** 2 - radius ** 2
    t = np.clip((b - np.sqrt(np.maximum(0, b * b - a * c))) / a, 1, ratio)
    ny = (dy * t + eye_v - cy) / radius
    along = (ratio - t) / (ratio - 1)
    # Wrap the empty brocade of the long pillow around the roll. Its
    # round end uses the rosette under the sultan's elbow.
    cloth = sample(brocade, (brocade.shape[1] - 1) * along, 49 + 48 * ny)
    cloth *= (.75 - .41 * ny)[..., None]
    cap = np.hypot(u - cx, v - cy)
    rosette = sample(wall, 615 + 55 * (u - cx) / radius, 732 + 51 * (v - cy) / radius)
    roll = blend(cloth, rosette, 1 - smooth(radius - 1, radius, cap))
    nearest = np.clip(b / a, 1, ratio)
    edge = np.hypot(dx * nearest + eye_u - cx, dy * nearest + eye_v - cy) - radius
    seat *= (.52 + .48 * smooth(0, 18, edge))[..., None]
    seat[:] = blend(seat, roll, 1 - smooth(-.8, .8, edge))

    # A recessed braid continues under the props. Its contact shadow is
    # transparent so the courtyard carpet shows through right up to the foot.
    v, u = np.mgrid[contact:height, :width].astype(np.float32)
    braid = sample(wall, 1460 + mirror(u - 1460, 990), 875 + 14 * (v - contact) / (base - contact))
    mask = (1 - smooth(base - 1, base, v)) * (1 - smooth(end - 10, end - 8, u))
    shade = (1 - smooth(base, base + 10, v)) * (1 - smooth(end - 8, end + 22, u))
    rgb = blend(np.array([23, 14, 11]), braid * .84, mask)
    return Image.fromarray(np.uint8(np.dstack((rgb, 255 * np.maximum(.7 * shade, mask)))))


def build_galata(output):
    # Keep the curtain, table feet, robe and hookah below the original
    # wall contact, leaving the old rug transparent.
    width, contact = 2592, 890
    wall = room_study("musicians-galata.webp", (width, 1045))
    galata_elevation(wall)
    feet = Image.new("L", (width, 80))
    trace = ImageDraw.Draw(feet)
    trace.polygon([(0, 0), (150, 0), (163, 19), (123, 30), (86, 35), (62, 33),
                   (29, 52), (0, 58)], fill=255)
    for x, w, h in ((410, 15, 52), (458, 17, 61), (526, 20, 64), (586, 15, 59)):
        trace.rectangle((x, 0, x + w, h), fill=255)
    trace.polygon([(835, 0), (992, 0), (981, 15), (948, 21), (918, 18),
                   (899, 23), (870, 18), (842, 9)], fill=255)
    trace.polygon([(1317, 0), (1381, 0), (1390, 17), (1383, 42), (1369, 48),
                   (1408, 54), (1411, 67), (1384, 76), (1347, 79), (1300, 74),
                   (1281, 67), (1284, 57), (1325, 48), (1306, 40), (1303, 18)], fill=255)
    trace.line([(1251, 0), (1262, 14), (1285, 30), (1314, 36)], fill=255, width=9)
    trace.line([(1355, 0), (1316, 22), (1290, 29), (1229, 38), (1210, 45),
                (1210, 51), (1229, 63), (1288, 67)], fill=255, width=10)
    trace.line([(1380, 37), (1407, 43), (1414, 53), (1405, 66)], fill=255, width=8)
    # Brass coupling at (1248, 931), the endpoint of CourtyardSultan's hose.
    trace.ellipse((1243, 36, 1253, 46), fill=255)

    # Reproject the foreground strip to the depth of the new side carpet.
    # Leave a little rug in front of the brass foot, even at oblique angles.
    scale = width / (1 - 2 * CORNER_POST - DIVAN_REAR_Z)
    reach = scale * (WALL_X / LANDING_X - 1) * (LANDING_BACK - COURTYARD[3]) / COURTYARD[1]
    height = contact + int(reach) - 2
    foot = divan_end(wall, contact, scale, height)
    layer = Image.fromarray(np.uint8(np.clip(wall[:height], 0, 255))).convert("RGBA")
    props = Image.fromarray(np.uint8(wall[contact:contact + feet.height]))
    props.putalpha(feet.filter(ImageFilter.GaussianBlur(.7)))
    shadow = Image.new("RGBA", feet.size, (25, 16, 11))
    shadow.putalpha(feet.filter(ImageFilter.GaussianBlur(5)).point(lambda a: a * .65))
    props = Image.alpha_composite(shadow, props)
    foot.alpha_composite(props.resize(foot.size, Image.Resampling.LANCZOS))
    layer.paste(foot, (0, contact))
    x = np.arange(width, dtype=np.float32) + .5
    y = np.arange(height, dtype=np.float32)[:, None] + .5
    edge = np.minimum(np.minimum(x, width - x), y)
    alpha = np.asarray(layer.getchannel("A")) * smooth(0, .004 * scale, edge)
    layer.putalpha(Image.fromarray(np.uint8(alpha)))
    layer.save(output, quality=97, method=6)


class Courtyard:
    # One elevation for the front and both sides. Below the
    # balcony, start each tile field clear of its old painted brackets.
    FASCIA = 1227
    SOFFIT = 1356
    PLINTH = 2958
    LEVELS = (0, 152, 940, 1168, FASCIA, SOFFIT, PLINTH, CourtyardFloor.FRONT_CONTACT)
    LEFT_ROWS = (0, 58, 322, 402, 422, 479, 871, CourtyardFloor.LEFT_CONTACT)
    RIGHT_ROWS = (0, 57, 317, 399, 420, 473, 839, CourtyardFloor.RIGHT_CONTACT)
    FRONT_COLUMNS = (135, 805, 1490, 2160, 2845, 3515, 4198, 4875)
    LEFT_COLUMNS = (1270, 1055, 807, 560, 310, 60)
    RIGHT_COLUMNS = (207, 457, 712, 963, 1215, 1467)

    # The rail follows the stair lip. The back of the slab meets the
    # screen and Galata planes, a full landing depth beyond the rail.
    DEPTH = WALL_Z - 1
    BACK_WALL = DIVAN_REAR_Z * WALL_Z
    REAR_RAIL = BACK_WALL + DEPTH
    # Raise the fascia to clear the pierced window and the divan frieze.
    # Row 500 at the lip puts the stone handrail at 940 - (1227 - 500).
    LIP_ROW = 500
    HEIGHT = (COURTYARD[3] - LIP_ROW) / COURTYARD[1]

    def __init__(self, face_size=1024):
        self.pixel_step = 2 / face_size
        self.front = room_study("musicians-front-wide.webp", (5016, 3763),
                                join="musicians-front-join.webp", origin=(1483, 1227))
        self.glaze = CourtyardGlaze()
        self.glaze.finish_front(self.front)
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
        # Extract the side wall's light without baking its square tile seams
        # or the pale stonework into the portrait's hexagonal glaze.
        green_study = self.left[440:880]
        weight = smooth(2, 10, green_study[..., 1] - green_study[..., 0])
        weighted = np.dstack((green_study * weight[..., None], 255 * weight))
        soft = Image.fromarray(np.uint8(np.rint(weighted))).filter(ImageFilter.GaussianBlur(12))
        soft = np.asarray(soft, dtype=np.float32)
        self.left_green_light = 255 * soft[..., :3] / np.maximum(soft[..., 3:], 1)
        # Use the empty green fields for the rear wall's light falloff through
        # the height of the tile course. The glaze supplies its surface detail.
        near_green = self.left[479:859, 5:32].reshape(19, 20, 27, 3).mean(axis=(1, 2))
        open_green = self.left[479:859, 904:1200].reshape(19, 20, 296, 3).mean(axis=(1, 2))
        self.rear_green_light = np.stack((near_green, open_green), axis=1)
        _, focal, cx, _ = COURTYARD
        # Keep the rear elevation and paving registered to the original study.
        self.left_x = LANDING_X
        self.right_x = (self.FRONT_COLUMNS[-1] - cx) / focal
        # Extend the blue return to the back corner of the overhang.
        self.blue_wall = self.right_x + self.DEPTH
        self.right_post = self.blue_wall / WALL_Z
        self.right_front = self.right_x / self.right_post
        self.right_rear = self.right_x * self.BACK_WALL / self.blue_wall
        self.rear_z = COURTYARD_REAR_Z
        self.floor = CourtyardFloor(
            self.front, self.left, self.right, self.left_x, self.right_x, self.rear_z,
            fountain=(-.66, .49, .48),
        )

    def balcony(self, color, ray, wall_height):
        """Intersect the open arcade and the horizontal stonework beneath it."""
        _, focal, cx, _ = COURTYARD
        x, y, z = ray
        inner_x = np.maximum(x / self.left_x, x / self.right_x)
        inner_z = np.maximum(z, z / self.REAR_RAIL)
        inner = np.maximum(inner_x, inner_z)
        ceiling = y / self.HEIGHT
        above = ceiling >= inner
        under = (wall_height >= self.HEIGHT) & ~above
        # A soft contact shadow just below the joint with the tilework.
        shade = (wall_height < self.HEIGHT) & (wall_height > .84 * self.HEIGHT)
        color[shade] *= (1 - .34 * smooth(.84 * self.HEIGHT, self.HEIGHT, wall_height[shade]))[:, None]
        if np.any(under):
            color[under] = self.soffit(x[under] / ceiling[under], z[under] / ceiling[under])
            self.brackets(color, ray, under, inner, inner_x > inner_z)
        if not np.any(above):
            return

        distance = 1 / np.maximum(.0001, inner[above])
        row = self.FASCIA - focal * (y[above] * distance - self.HEIGHT)
        sky = row < 0
        arcade = np.empty((len(row), 3), dtype=np.float32)
        ax, ay, az = x[above], y[above], z[above]
        arcade[sky] = daylight_sky(ax[sky], ay[sky], az[sky])
        side = inner_x[above] > inner_z[above]
        front = ~side & ~sky & (az > 0)
        arcade[front] = sample(self.front, cx + focal * ax[front] * distance[front], row[front])
        back = ~side & ~sky & (az < 0)
        along = (ax[back] * distance[back] - self.left_x) / (self.right_x - self.left_x)
        arcade[back] = self.rear_arcade(along, row[back])
        for sign, study, columns, rows in ((-1, self.left, self.LEFT_COLUMNS, self.LEFT_ROWS),
                                          (1, self.right, self.RIGHT_COLUMNS, self.RIGHT_ROWS)):
            use = side & ~sky & (sign * ax > 0)
            bay = self.side_bay(az[use] * distance[use], self.REAR_RAIL)
            u = np.interp(bay, range(6), columns)
            v = np.interp(row[use], self.LEVELS, rows)
            # The right study ends just before the last capital.
            if sign > 0:
                u = np.where(u > 1418, u - 503, u)
            arcade[use] = sample(study, u, v)
        color[above] = arcade

    def rear_arcade(self, along, row):
        left_v = np.interp(row, self.LEVELS, self.LEFT_ROWS)
        right_v = np.interp(row, self.LEVELS, self.RIGHT_ROWS)
        # Set the joins on the columns and use a different painted bay in each span.
        bays = ((self.left, 307, 60), (self.left, 1055, 808),
                (self.right, 453, 711), (self.left, 808, 560),
                (self.right, 711, 964), (self.left, 560, 307),
                (self.right, 1209, 964))
        bay_fraction = np.clip(7 * along, 0, 7)
        arcade = np.empty((along.size, 3), dtype=np.float32)
        for index, (study, first, last) in enumerate(bays):
            in_bay = (bay_fraction >= index) & (bay_fraction < index + 1)
            if index == len(bays) - 1:
                in_bay |= bay_fraction == len(bays)
            v = left_v if study is self.left else right_v
            u = first + (last - first) * (bay_fraction[in_bay] - index)
            arcade[in_bay] = sample(study, u, v[in_bay])
        return arcade

    def brackets(self, color, ray, under, inner, side):
        # The carved ends hang vertically from the lip, in front of the ribs.
        _, focal, cx, _ = COURTYARD
        x, y, z = ray
        band = under & (y > (self.HEIGHT - 168 / focal) * inner)
        drop = (self.HEIGHT - y[band] / inner[band]) * focal
        u = cx + focal * x[band] / inner[band]
        offset = np.min(np.abs(u[:, None] - self.FRONT_COLUMNS), axis=1)
        bay = self.side_bay(z[band] / inner[band], self.REAR_RAIL)
        pitch = focal * (1 - self.REAR_RAIL) / 5
        offset = np.where(side[band], np.abs(bay - np.rint(bay)) * pitch, offset)
        # Profile of the intact corbel centred at (2505, 1227).
        half_width = np.interp(drop, [0, 12, 27, 51, 74, 124, 163, 168],
                               [59, 57, 41, 39, 28, 27, 23, 0])
        stone = sample(self.front, 2505 - np.minimum(offset, half_width), self.FASCIA + drop)
        color[band] = blend(color[band], stone, smooth(-2, 2, half_width - offset))

    def soffit(self, x, z):
        """Stonework in plan view. A rib runs out from each column to the wall."""
        _, focal, cx, _ = COURTYARD
        dx = np.maximum(self.left_x - x, x - self.right_x)
        dz = np.maximum(z - 1, self.REAR_RAIL - z)
        depth = np.maximum(dx, dz)
        along = np.where(dx > dz, z, x)
        # Continue the end ribs across the square where the two runs meet.
        columns = (np.array(self.FRONT_COLUMNS) - cx) / focal
        cross = np.min(np.abs(x[:, None] - columns), axis=1)
        pitch = (1 - self.REAR_RAIL) / 5
        bay = (1 - z) / pitch
        lengthwise = np.abs(bay - np.clip(np.rint(bay), 0, 5)) * pitch
        rib = np.minimum(np.where(dz > 0, cross, np.inf),
                         np.where(dx > 0, lengthwise, np.inf))

        # Sample only intact limestone between the central painted corbels.
        # The light falls away towards the back and under each raised moulding.
        face = grain(self.front[1235:1348, 2170:2425], along * 840, depth * 570)
        light = 1 - .26 * depth / self.DEPTH - .18 * smooth(self.DEPTH - .12, self.DEPTH, depth)
        light -= .22 * (1 - smooth(.035, .105, rib))
        face *= light[:, None]
        # Shallow transverse joints divide each long bay into three panels.
        joint = np.abs((depth / self.DEPTH * 3 + .5) % 1 - .5)
        face *= (.86 + .14 * smooth(0, .016, joint))[:, None]
        trim = grain(self.front[1175:1224, 2230:2450], depth * 810, rib * focal)
        profile = .91 - .22 * smooth(.014, .022, rib) + .18 * smooth(.023, .026, rib)
        trim *= (profile * light)[:, None]
        return blend(face, trim, 1 - smooth(.033, .037, rib))

    @staticmethod
    def side_bay(z, rear=COURTYARD_REAR_Z):
        return 5 * (1 - z) / (1 - rear)

    def left_plinth_u(self, z):
        return 756 + mirror(13 * 70 * (1 - z) / (1 - self.rear_z), 7 * 70)

    def right_plinth_u(self, z):
        # All thirteen niches fit in the study, unlike the last arch above.
        return 182 + (1428 - 182) * (1 - z) / (1 - self.rear_z)

    @staticmethod
    def rear_door_u(along):
        # Viewed from the courtyard, screen right runs toward decreasing X.
        # Register the carpeted steps and their floor contact to the same jambs.
        return 572 + (.422 - along) * 2125

    def rear_plinth_u(self, along):
        door = self.rear_door_u(along)
        return np.where((door > 400) & (door < 741), door, 808 + mirror(7 * 247 * along, 247))

    def rear_wall(self, along, wall_v):
        # Keep the original painted tile and plinth heights below the new slab.
        divider = .625
        turn = np.clip((along - divider + .014) / .028, 0, 1)
        tile_top = (1 - turn) * 1355 + turn * 1225
        plinth_top = (1 - along) * 2955 + along * 2959
        tile = np.clip((wall_v - tile_top) / (plinth_top - tile_top), 0, 1)
        base = np.clip((wall_v - plinth_top) / (CourtyardFloor.FRONT_CONTACT - plinth_top), 0, 1)
        left_v = 458 + (870 - 458) * tile + (CourtyardFloor.LEFT_CONTACT - 870) * base
        right_v = 437 + (838 - 437) * tile + (CourtyardFloor.RIGHT_CONTACT - 838) * base

        # An uninterrupted stone course runs under the green and floral bays.
        # The blue return draws from a section without the arched lattice.
        plinth_join = .42
        left_plinth_u = 756 + (1251 - 756) * np.clip(along / plinth_join, 0, 1.02)
        right_plinth_u = 279 + (1242 - 279) * np.clip((along - plinth_join) / (1 - plinth_join), -.014, 1)
        plinth = blend(sample(self.left, left_plinth_u, left_v),
                       sample(self.right, right_plinth_u, right_v),
                       smooth(plinth_join - .007, plinth_join + .007, along))
        front_width = (self.right_x - self.left_x) * COURTYARD[1]
        side_width = (1 - self.rear_z) * COURTYARD[1]
        green_u = 135 - side_width - front_width * along
        green_light = sample(self.rear_green_light, smooth(0, .28, along), (left_v - 489) / 20)
        green = self.glaze.green(green_u, wall_v, green_light)

        flowers_u = 208 + (964 - 208) * np.clip((along - divider) / (1 - divider), 0, 1)
        blue_u = 4875 + side_width + front_width * (1 - along)
        # Fill behind the rear corbels with the next painted repeat of the vine.
        donor_column = np.abs((flowers_u - 208 + 125) % 250 - 125)
        fill_corbel = (1 - smooth(18, 30, donor_column)) * (1 - smooth(464, 479, right_v))
        floral_study = blend(sample(self.right, flowers_u, right_v),
                             sample(self.right, flowers_u, right_v + 72), fill_corbel)
        flowers = self.glaze.blue(blue_u, wall_v, floral_study)
        tiles = blend(green, flowers, smooth(divider - .005, divider + .005, along))
        # The cobalt vine beside the musicians marks the change of tile field.
        border_width = 92 / front_width
        border_u = (along - divider) / border_width
        border = self.glaze.border(border_u, wall_v)
        border_edge = 1 - smooth(.42, .5, np.abs(border_u))
        tiles = blend(tiles, border, border_edge)
        tiles = blend(tiles, plinth, smooth(-4, 5, wall_v - plinth_top))

        # The inlaid doorway and grille now share the rear green wall with
        # the separately animated jasmine fountain.
        door_u = self.rear_door_u(along)
        doorway = smooth(400, 405, door_u) * (1 - smooth(736, 741, door_u))
        tiles = blend(tiles, sample(self.left, door_u, left_v), doorway * smooth(507, 512, left_v))
        window_u = 91 + (.56 - along) * 2380
        window = smooth(44, 48, window_u) * (1 - smooth(135, 139, window_u))
        window *= smooth(582, 587, left_v) * (1 - smooth(728, 733, left_v))
        tiles = blend(tiles, sample(self.left, window_u, left_v), window)

        return tiles

    def corner_posts(self, color, px, pz, wall_v, front, sides):
        focal = COURTYARD[1]
        wall = front | sides
        rear = np.where(px < 0, DIVAN_REAR_Z, self.right_rear)
        near = np.where(px < 0, 1, self.right_front)
        gap = np.where(sides, np.minimum(near - pz, pz - rear),
                       np.minimum(px - POST_X, self.right_post - px))
        post = wall & (gap < CORNER_POST)
        color[post] = sample(self.front, 138 - (CORNER_POST - gap[post]) * focal, wall_v[post])

    def finish_landing(self, color, ray):
        """Intersect the L-shaped carpet and each marble tread in the same floor plan."""
        _, focal, cx, cy = COURTYARD
        x, y, z = ray
        # The front stair keeps its native projection at Z=1. The bottom
        # step touches the paving, so its study row gives the tread depth.
        lip = LANDING_LIP - cy
        floor_drop = CourtyardFloor.FRONT_CONTACT - cy
        run = 1 - floor_drop / (CourtyardFloor.STAIR_TOE - cy)
        drop = -focal * y
        wall = np.maximum(z / WALL_Z, x / WALL_X)
        toe = np.maximum(z / (1 - run), x / (LANDING_X + run))
        # Clip to the rear jamb and blend back into the native rug before
        # reaching the portrait. The same rays continue across cube gutters.
        region = ((x < 0) & (z > self.rear_z * x / (LANDING_X + run)) &
                  (focal * x < (1960 - cx) * z) & (drop > (lip - 2) * wall) &
                  (drop < (floor_drop + 14) * toe))
        x, z, drop = x[region], z[region], drop[region]

        # Intersect the horizontal plane. The outer and inner boundaries
        # are parallel Ls separated by WALL_Z - 1 on both legs.
        t = lip / drop
        px, pz = x * t, z * t
        gap = np.minimum(px - WALL_X, WALL_Z - pz)
        edge = np.minimum(px - LANDING_X, 1 - pz)
        rear = self.rear_z * px / LANDING_X
        rug = self.carpet(px, pz, gap)
        u = cx + focal * x / np.maximum(z, .0001)
        alpha = (smooth(-.015, .005, gap) * (1 - smooth(-.009, .009, edge)) *
                 smooth(rear - .005, rear, pz) * (1 - smooth(1730, 1960, u)))

        # The ray enters a step once it crosses its top and either riser.
        # Take the nearest of the three solids and unfold it to the original
        # marble strip beside the runner (study columns 610..1046).
        start, end = 610, 1046
        stone = (edge > -.01) & (u < start + 40)
        sx, sz, dy = x[stone], z[stone], drop[stone]
        t = np.full_like(sx, np.inf)
        for inset, top in ((0, LANDING_LIP), (run / 2, 3064), (run, 3160)):
            face = np.minimum((1 - inset) / np.maximum(sz, .0001), (LANDING_X + inset) / sx)
            tread = (top - cy) * (1 - inset) / dy
            t = np.minimum(t, np.maximum(face, tread))

        sx, sz, fall = sx * t, sz * t, dy * t
        inward = sx - LANDING_X
        depth = 1 - np.minimum(inward, 1 - sz)
        row = cy + fall / depth
        stone_u = cx + focal * (sx + sz - depth) / depth
        marble = sample(self.front, start + mirror(stone_u - start, end - start), row)
        marble *= (.88 + .12 * smooth(0, .20, np.maximum(inward, 1 - sz)))[:, None]
        marble = garden_light(marble, sz, inward, np.maximum(0, floor_drop - fall) / focal)
        opacity = (smooth(self.rear_z - .005, self.rear_z, sz) *
                   (1 - smooth(start, start + 40, stone_u)) *
                   (1 - smooth(floor_drop, floor_drop + 13, fall)))
        base = color[region]
        base[stone] = blend(base[stone], marble, opacity)
        color[region] = blend(base, rug, alpha)

    def carpet(self, x, z, gap):
        # Reflect across the corner diagonal. The pattern meets itself on
        # the mitre, with the same repeat length and weave on both runs.
        _, focal, cx, cy = COURTYARD
        along = LANDING_X + np.maximum(x - LANDING_X, 1 - z)
        across = np.maximum(z - 1, LANDING_X - x)
        # Reproject a clean rectangle of the musicians' rug back into the
        # study. Repeating in world coordinates preserves its perspective.
        tile_z = 1.025 + mirror(across - .025, .36)
        tile_x = -.76 + mirror(along + .76, .20)
        rug = sample(self.front, cx + focal * tile_x / tile_z, cy + (LANDING_LIP - cy) / tile_z)
        return rug * (.62 + .38 * smooth(0, .24, gap))[:, None]

    def __call__(self, ray):
        x, y, z = ray
        _, focal, cx, cy = COURTYARD
        # Match the two front returns to the outer corners of the slab.
        # Keep the rear jambs on their original sightlines from the paving.
        side_depth = np.maximum(x / POST_X, x / self.right_x)
        side = side_depth > np.maximum(z / np.where(x < 0, 1, self.right_front),
                                       z / np.where(x < 0, DIVAN_REAR_Z, self.right_rear))
        end_depth = np.maximum(z, z / self.rear_z)
        floor_depth = -y * focal / (CourtyardFloor.FRONT_CONTACT - cy)
        # The lower paving still stops at the original stair, so use its
        # footprint before intersecting the recessed elevations.
        floor = floor_depth >= np.maximum(np.maximum(x / LANDING_X, x / self.right_x), end_depth)
        depth = np.where(side, side_depth, end_depth)
        distance = 1 / np.maximum(.0001, np.where(floor, floor_depth, depth))
        px, py, pz = x * distance, y * distance, z * distance
        wall_v = cy - py * focal
        # Meet the underside at the same height on all four walls. The
        # lower studies retain their original registration at eye level.
        outer_x = np.maximum(x / WALL_X, x / self.blue_wall)
        outer_z = np.maximum(z / WALL_Z, z / self.BACK_WALL)
        wall_height = y / np.maximum(.0001, np.maximum(outer_x, outer_z))
        wall = ~floor & (wall_height < self.HEIGHT)
        front = wall & ~side & (z > 0)
        left = wall & side & (x < 0)
        right = wall & side & (x > 0)
        back = wall & ~side & (z < 0)
        high = (right | back) & (y > 0)
        wall_v[high] = cy - (cy - self.SOFFIT) * wall_height[high] / self.HEIGHT

        color = np.zeros((*px.shape, 3), dtype=np.float32)
        front_u, front_v = cx + focal * px[front], wall_v[front]
        color[front] = sample(self.front, front_u, front_v)

        left_u = np.interp(self.side_bay(pz[left], DIVAN_REAR_Z), range(6), self.LEFT_COLUMNS)
        left_v = np.interp(wall_v[left], self.LEVELS, self.LEFT_ROWS)
        light = sample(self.left_green_light, 904 + mirror(left_u, 290), left_v - 440)
        tiles = self.glaze.green(self.FRONT_COLUMNS[0] - focal * (1 - pz[left]), wall_v[left], light)
        skirting = sample(self.left, self.left_plinth_u(pz[left]), left_v)
        color[left] = blend(tiles, skirting, smooth(867, 872, left_v))

        # Carry the first two blue bays around the front corner, leaving
        # the window and the remaining wall at their painted positions.
        right_z = np.interp(pz[right], [self.right_rear, .04, self.right_front], [self.rear_z, .04, 1])
        right_u = np.interp(self.side_bay(right_z), range(6), self.RIGHT_COLUMNS)
        # Where the return passes Z=1, meet the original front step at
        # its painted height. The window end still meets the side paving.
        right_row = cy + (wall_v[right] - cy) / np.maximum(1, pz[right])
        right_v = np.interp(np.where(y[right] < 0, right_row, wall_v[right]), self.LEVELS, self.RIGHT_ROWS)
        # Complete the missing edge with the tilework two bays earlier.
        right_wall = blend(sample(self.right, right_u, right_v),
                           sample(self.right, right_u - 503, right_v),
                           smooth(1415, 1445, right_u))
        blue = 1 - smooth(836, 841, right_v)
        # Continue the floral tile repeat behind the separate pierced window.
        replace = smooth(1095, 1106, right_u) * (1 - smooth(1312, 1320, right_u))
        replace *= smooth(473, 479, right_v) * (1 - smooth(827, 836, right_v))
        right_wall = blend(right_wall, sample(self.right, right_u - 503, right_v), replace)
        tiled_right = self.glaze.blue(self.FRONT_COLUMNS[-1] + focal * (1 - pz[right]), wall_v[right], right_wall)
        right_wall = blend(right_wall, tiled_right, blue)
        border_u = (right_u - 835) / 29
        border_edge = 1 - smooth(.39, .5, np.abs(border_u))
        border_edge *= smooth(436, 442, right_v) * (1 - smooth(832, 838, right_v))
        right_wall = blend(right_wall, self.glaze.border(border_u, wall_v[right]), border_edge)
        plinth = sample(self.right, self.right_plinth_u(right_z), right_v)
        color[right] = blend(right_wall, plinth, smooth(837, 840, right_v))

        back_along = (px[back] - self.left_x) / (self.right_x - self.left_x)
        color[back] = self.rear_wall(back_along, wall_v[back])
        self.corner_posts(color, px, pz, wall_v, front, left | right)

        back_along = (px[floor] - self.left_x) / (self.right_x - self.left_x)
        color[floor] = self.floor(px[floor], pz[floor], self.left_plinth_u(pz[floor]),
                                  self.right_plinth_u(pz[floor]), self.rear_plinth_u(back_along),
                                  self.pixel_step)
        sun = floor & (px < self.left_x + 1.12)
        color[sun] = garden_light(color[sun], pz[sun], px[sun] - self.left_x, 0)
        self.finish_landing(color, ray)
        self.balcony(color, ray, wall_height)
        return color


def faces(size, gutter=0):
    # Continue each face's rays past its edges while keeping the core texels registered.
    ramp = (2 * (np.arange(-gutter, size + gutter, dtype=np.float32) + .5) / size) - 1
    a, b = np.meshgrid(ramp, ramp)
    one = np.ones_like(a)
    return ((a, -b, one), (one, -b, -a), (-a, -b, -one),
            (-one, -b, a), (a, one, b), (a, -one, -b))


def build(scene, filename, size):
    # Both rooms use the same overlap in PaintedRoomCamera.
    gutter = 16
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
        build_galata(args.output / "musicians_galata.webp")
        build_wall_layer("musicians-tulips.webp", args.output / "musicians_tulips.webp",
                         (1640, 1280), COURTYARD[1] / .78, ledge=True)
        build_wall_layer("musicians-wall-fountain.webp", args.output / "musicians_wall_fountain.webp",
                         (1504, 1824), 1000)
        build_wall_layer("musicians-garden-bench.webp", args.output / "musicians_garden.webp",
                         (1728, 1216), 984 / .94)
        build_window(args.output / "musicians_window.webp")
        build_pool(args.output / "musicians_pool.webp")
        build(Courtyard(args.size), args.output / "musicians_courtyard_cube.webp", args.size)


if __name__ == "__main__":
    main()
