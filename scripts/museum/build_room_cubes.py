"""Build the chess room and musician courtyard cubemaps from the room studies.

Requires Pillow and NumPy. The camera looks along +Z with +Y up. The six
square tiles are front, right, back, left, up and down in row-major order.
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image


STUDIES = Path(__file__).resolve().parent / "studies"
DRAWABLES = Path(__file__).resolve().parents[2] / "shared/src/commonMain/composeResources/drawable"
# Pinhole calibration of the 5120 × 2048 approved panorama, also used by ChessInterior.
CHESS_PANORAMA = (0, 2345, 2530, 558)
# The wide study extends the registered musicians' painting 1314 pixels to the left.
# The animated layers still use the narrow study's origin and the same focal length.
WIDE_FRONT_OFFSET = 1314
COURTYARD = (0, 1410, 1132 + WIDE_FRONT_OFFSET, 2784)


def smooth(start, end, value):
    t = np.clip((value - start) / (end - start), 0, 1)
    return t * t * (3 - 2 * t)


def blend(a, b, weight):
    return a + (b - a) * weight[..., None]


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


class ChessRoom:
    def __init__(self):
        with Image.open(STUDIES / "chess-room-a-panorama.webp") as painting:
            if painting.size != (5120, 2048):
                raise ValueError("The chess panorama must keep its registered 5120 × 2048 framing")
            self.art = np.asarray(painting.convert("RGB"), dtype=np.float32)
        self.plaster = self.art[90:355, 4770:5060]
        self.ceiling = self.plaster - self.plaster.mean(axis=(0, 1)) + (142, 119, 90)
        self.cornice = self.art[89:117, 2210:2680]
        self.parquet = self.art[1540:2000, 4110:4430]

    def __call__(self, ray):
        x, y, z = ray
        _, focal, cx, cy = CHESS_PANORAMA
        u, v, depth = project(ray, CHESS_PANORAMA)
        height, width = self.art.shape[:2]

        # Continue the rectangular room outside the painting. At z=1 its corners
        # and cornice meet the back wall in the panorama. Reproject the empty wall
        # bays at their painted heights so the wainscot continues around the viewer.
        wall_x = np.where(x < 0, -.23, .40)
        walls = np.maximum(x / wall_x, np.abs(z))
        down = np.maximum(-y, 0) / .176
        distance = 1 / np.maximum(walls, np.maximum(down, .001))
        px, py, pz = x * distance, y * distance, z * distance
        side = x / wall_x > np.abs(z)
        along = np.where(side, pz, px)
        left = side & (x < 0)
        # The strip on the left comes from the plaster pier between the windows.
        wall_u = np.where(left, 1040 + mirror(along * 2250, 173),
                          4800 + mirror(along * 3200, 314))
        wall_v = cy - py * (wall_u - cx) / np.where(left, -.23, .40)
        wall = sample(self.art, wall_u, wall_v)
        # Above the photographed strip, continue the plaster up to the cornice
        # rather than extruding its last scanline up the taller side walls.
        plaster = grain(self.plaster, along * 1600, py * 1720)
        wall = blend(wall, plaster, 1 - smooth(0, 110, wall_v))
        # Continue each straight painted cornice from the back-wall corners at
        # (2010, 93) and (3472, 93), including where it leaves the top of the image.
        rise = (cy - 93) / focal
        lintel = np.maximum.reduce((
            rise * np.abs(z),
            -.29 * x + (rise + .29 * (2010 - cx) / focal) * z,
            .265 * x + (rise - .265 * (3472 - cx) / focal) * z,
        ))
        trim_v = (lintel - y) * distance * focal
        trim = sample(self.cornice, mirror(along * 2345, self.cornice.shape[1] - 1), trim_v)
        wall = blend(wall, trim, 1 - smooth(19, 27, trim_v))
        ceiling_depth = rise / np.maximum(y, .001)
        top = grain(self.ceiling, (x * 1700 + z * 310) * ceiling_depth, z * 1620 * ceiling_depth)
        floor = grain(self.parquet, px * 8100 - pz * 6200, -pz * 5000)
        shell = np.where((y >= lintel)[..., None], top, wall)
        shell = np.where((down >= walls)[..., None], floor, shell)

        # Every ray inside the approved view samples the panorama directly.
        # Carry edge paint a short way onto the shell beyond the field of view.
        outside = np.maximum.reduce((-u, u - (width - 1), -v, v - (height - 1)))
        extension = np.where(depth > 0, smooth(0, 72, outside), 1)
        # Continue the top moulding along its painted slope through the feather.
        # Simply reflecting the image there would fold the cornice back on itself.
        side_slope = np.where(u < cx, .29, -.265)
        edge_u = u - np.minimum(v, 0) / side_slope
        return blend(sample(self.art, edge_u, np.maximum(v, 0)), shell, extension)


class CourtyardFloor:
    FRONT_CONTACT = 3154
    LEFT_CONTACT = 944
    RIGHT_CONTACT = 929

    def __init__(self, front, left, right, left_x, right_x, rear_z):
        self.front, self.left, self.right = front, left, right
        self.left_x, self.right_x, self.rear_z = left_x, right_x, rear_z
        # Straighten the photographed paving before repeating it on the floor.
        # The paving joints in the left study converge near (510, 690).
        across, away = np.meshgrid(np.arange(960, dtype=np.float32),
                                  np.linspace(0, 1, 224, dtype=np.float32))
        stone_v = 690 + 1 / ((1 - away) / (1085 - 690) + away / (967 - 690))
        stone_u = 510 + (across - 420) * (stone_v - 690) / (1085 - 690)
        paving = sample(left, stone_u, stone_v)
        # Overlap the drawn stone at each edge to avoid a mirrored joint.
        width, depth, overlap = 880, 184, 40
        horizontal = paving[:, :width].copy()
        horizontal[:, :overlap] = blend(
            paving[:, width:width + overlap], horizontal[:, :overlap],
            smooth(0, overlap, np.arange(overlap)),
        )
        self.stone = horizontal[:depth].copy()
        self.stone[:overlap] = blend(
            horizontal[depth:depth + overlap], self.stone[:overlap],
            smooth(0, overlap, np.arange(overlap))[:, None],
        )

    def __call__(self, x, z, left_u, right_u, back_u):
        """Paint the ground at a ray's intersection with the floor plane."""
        _, focal, cx, cy = COURTYARD
        width = self.front.shape[1]
        stone_height, stone_width = self.stone.shape[:2]
        ground = sample(self.stone, ((x - self.left_x) * 560) % stone_width,
                        ((1 - z) * 310) % stone_height)

        # Carry the side studies' paving just beyond their wall contacts so the
        # left doorway rug and the right window light continue onto the ground.
        left_offset = (x - self.left_x) * 250
        right_offset = (self.right_x - x) * 250
        back_offset = (z - self.rear_z) * 250
        ground = blend(ground, sample(self.left, back_u, self.LEFT_CONTACT + back_offset),
                       1 - smooth(8, 90, back_offset))
        ground = blend(ground, sample(self.left, left_u, self.LEFT_CONTACT + left_offset),
                       1 - smooth(16, 108, left_offset))
        ground = blend(ground, sample(self.right, right_u, self.RIGHT_CONTACT + right_offset),
                       1 - smooth(16, 108, right_offset))

        # Viewed from the calibrated eye, the front floor reproduces the
        # painting's thresholds, rugs and figures down to their last pixels.
        depth = np.maximum(z, .01)
        u = cx + focal * x / depth
        v = cy + (self.FRONT_CONTACT - cy) / depth
        within_photo = smooth(0, 120, np.minimum(u, width - 1 - u))
        foreground = within_photo * (1 - smooth(3440, 3720, v))
        return blend(ground, sample(self.front, u, v), foreground)


class CourtyardFurnishing:
    def __init__(self, study, x, z, width, foot_row):
        with Image.open(STUDIES / study) as image:
            # Interpolate premultiplied paint so fine water and muslin keep clean edges.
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
    def __init__(self):
        def study(name, size):
            with Image.open(STUDIES / name) as image:
                if image.size != size:
                    raise ValueError(f"{name} must retain its registered {size} framing")
                return np.asarray(image.convert("RGB"), dtype=np.float32)

        self.front = study("musicians-front-wide.webp", (5016, 3763))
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
        self.left = study("musicians-side-left.webp", (1448, 1086))
        self.right = study("musicians-side-right.webp", (1448, 1086))
        _, focal, cx, _ = COURTYARD
        # Turn on the axes of the two outer columns. Seven front arcade bays
        # span the width; five bays at the same scale run down each side.
        self.left_x = (135 - cx) / focal
        self.right_x = (4875 - cx) / focal
        self.rear_z = -1.4
        self.floor = CourtyardFloor(self.front, self.left, self.right,
                                    self.left_x, self.right_x, self.rear_z)
        self.furnishings = (
            CourtyardFurnishing("musicians-fountain.webp", x=-.46, z=.65, width=.34, foot_row=.93),
            CourtyardFurnishing("musicians-daybed.webp", x=.63, z=.82, width=.64, foot_row=.91),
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
                                  self.back_column(px[floor]))
        color[sky] = daylight_sky(x[sky], y[sky], z[sky])
        for furnishing in self.furnishings:
            furnishing.draw(ray, color)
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
        build(Courtyard(), args.output / "musicians_courtyard_cube.webp", args.size, gutter=16)


if __name__ == "__main__":
    main()
