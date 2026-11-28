"""Build the chess room and musician courtyard cubemaps from the room studies.

Requires Pillow and NumPy. The camera looks along +Z with +Y up. The six
square tiles are front, right, back, left, up and down in row-major order.
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image


STUDIES = Path(__file__).resolve().parent / "art"
DRAWABLES = Path(__file__).resolve().parents[2] / "shared/src/commonMain/composeResources/drawable"
CHESS_FRONT = (0, 820, 784, 380)
CHESS_RIGHT = (62, 630, 690, 462)
CHESS_LEFT = (-57, 665, 922, 525)
COURTYARD = (0, 445, 613, 1055)
GALLERY_LEDGE = 315
GALLERY_RISE = .80
GALLERY_OVERHANG = .65


def load(name):
    with Image.open(STUDIES / name) as image:
        return np.asarray(image.convert("RGB"), dtype=np.float32)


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


def project_courtyard(ray):
    # The lower wall stands upright. Above its ledge, the gallery bends
    # forward so the arches and spectators retain height viewed from below.
    x, y, z = ray
    u, v, depth = project(ray, COURTYARD)
    _, focal, cx, cy = COURTYARD
    ledge_height = (cy - GALLERY_LEDGE) / focal
    rise = (y - ledge_height * z) / (GALLERY_RISE + GALLERY_OVERHANG * ledge_height)
    gallery_depth = z + GALLERY_OVERHANG * rise
    visible = (rise > 0) & (gallery_depth > 0)
    safe_depth = np.maximum(gallery_depth, .0001)
    return (np.where(visible, cx + focal * x / safe_depth, u),
            np.where(visible, GALLERY_LEDGE - focal * rise / safe_depth, v),
            np.where(visible, gallery_depth, depth))


def mirror(value, span):
    return span - np.abs(value % (2 * span) - span)


def grain(image, x, y):
    return sample(image, mirror(x, image.shape[1] - 1), mirror(y, image.shape[0] - 1))


def view_weight(image, u, v, depth, feather_x, feather_top, feather_bottom=None):
    feather_bottom = feather_top if feather_bottom is None else feather_bottom
    return (
        smooth(0, feather_x, np.minimum(u, image.shape[1] - 1 - u)) *
        smooth(0, feather_top, v) * smooth(0, feather_bottom, image.shape[0] - 1 - v) *
        (depth > 0)
    )


class ChessRoom:
    def __init__(self):
        self.front = load("museum_chess_room_front.webp")
        self.right = load("museum_chess_room_right.webp")
        self.left = load("museum_chess_room_left.webp")
        self.plaster = self.right[12:193, 906:1466]
        self.wood = self.right[759:1023, 780:1515]
        self.panel = self.right[401:680, 1392:1526]
        self.moulding = self.right[385:408, 1371:1526]

    def surround(self, ray):
        # Supplement the painted views with plaster, panelling and parquet on
        # a room shell. Dim the parts behind the camera away from the windows.
        x, y, z = ray
        walls = np.maximum(np.abs(x) / 1.62, np.abs(z) / 1.78)
        ceiling = np.maximum(y, 0) / 1.04
        floor = np.maximum(-y, 0) / .92
        distance = 1 / np.maximum(np.maximum(walls, ceiling), floor)
        px, py, pz = x * distance, y * distance, z * distance
        side = np.abs(x) / 1.62 > np.abs(z) / 1.78
        window_light = 1.04 - .10 * smooth(-1.6, 1.5, px) - .09 * smooth(.1, -1.7, pz)
        along = np.where(side, pz, px)
        wall = grain(self.plaster, 220 * along, 190 * py)
        panel = grain(self.panel, 146 * along, 306 * (py + .88))
        wall = np.where((py < -.14)[..., None], panel, wall)
        trim_top = sample(self.moulding, mirror(along * 160, 154), (1.04 - py) * 375)
        wall = blend(wall, trim_top * .78, 1 - smooth(.042, .061, 1.04 - py))
        trim_base = sample(self.moulding, mirror(along * 160, 154), (-.12 - py) * 375)
        wall = blend(wall, trim_base, smooth(-.20, -.175, py) * (1 - smooth(-.125, -.11, py)))

        top = grain(self.plaster, 220 * px, 200 * pz)
        top = blend(top, np.array([160, 143, 120], dtype=np.float32), np.full(px.shape, .29))
        gap = np.minimum(1.62 - np.abs(px), 1.78 - np.abs(pz))
        top *= (.83 + .12 * smooth(.015, .18, gap))[..., None]
        top = blend(top, trim_top * .77, 1 - smooth(.018, .053, gap))
        ground = grain(self.wood, px * 365 + pz * 55, pz * 230 - px * 62)
        ground *= (.85 + .12 * smooth(-.8, 1.6, pz))[..., None]
        room = np.where((ceiling >= np.maximum(walls, floor))[..., None], top, wall)
        room = np.where((floor >= np.maximum(walls, ceiling))[..., None], ground, room)
        return room * window_light[..., None]

    def __call__(self, ray):
        room = self.surround(ray)
        x, y, z = ray
        azimuth = np.degrees(np.arctan2(x, z))
        for art, camera, start, end, sign in (
                (self.left, CHESS_LEFT, 37, 45, -1),
                (self.right, CHESS_RIGHT, 38, 45, 1)):
            u, v, depth = project(ray, camera)
            # Start at the outside of the familiar chair/table to keep a
            # single copy of the furnishings across the study boundaries.
            direction = azimuth * sign
            weight = (smooth(start, end, direction) * (1 - smooth(107, 132, direction))
                      * view_weight(art, u, v, depth, 28, 35 if sign > 0 else 85, 110))
            room = blend(room, sample(art, u, v), weight)

        u, v, depth = project(ray, CHESS_FRONT)
        front = sample(self.front, u, v)
        weight = view_weight(self.front, u, v, depth, 55, 105)
        return blend(room, front, weight)


class Courtyard:
    def __init__(self):
        self.art = load("musicians_courtyard.jpg")
        self.sky = self.art[1:25, 210:1060]
        self.floor = self.art[1244:1320, 90:1100]
        self.left_tiles = self.art[346:791, 9:145]
        self.right_tiles = self.art[384:975, 1101:1179]

    def __call__(self, ray):
        x, y, z = ray
        u, v, depth = project_courtyard(ray)
        azimuth = np.degrees(np.arctan2(x, z))
        elevation = np.degrees(np.arctan2(y, np.hypot(x, z)))
        width = self.art.shape[1]
        height = self.art.shape[0]

        # Preserve the artwork's exact pinhole registration wherever visible.
        # Beyond its sides, continue the tiled returns and the golden floor.
        inward = np.where(x < 0, -u, u - (width - 1))
        extended_v = v + np.clip(inward, 0, 380) * .28
        side_v = np.clip(extended_v, 0, height - 1)
        left_side = sample(self.art, mirror(inward, 155) * .38, side_v)
        right_side = sample(self.art, width - 1 - mirror(inward, 94) * .38, side_v)
        side = np.where((x < 0)[..., None], left_side, right_side)
        side_grain = np.where(
            (x < 0)[..., None], grain(self.left_tiles, inward * .43, side_v - 346),
            grain(self.right_tiles, inward * .43, side_v - 384))
        far = smooth(25, 230, inward)
        tiled = smooth(265, 348, side_v) * (1 - smooth(1040, 1130, side_v))
        side = blend(side, side_grain, far * tiled * .85)

        ray_length = np.sqrt(x * x + y * y + z * z)
        sky_x, sky_z = x / ray_length, z / ray_length
        # Use a zenith-safe mapping. Azimuth alone would pull every cloud
        # streak toward a single point directly above the viewer.
        broad_cloud = (
            np.sin(8 * sky_x + 10 * sky_z + np.sin(5 * sky_z - 7 * sky_x)) +
            .45 * np.sin(19 * sky_x - 20 * sky_z)
        ) / 1.45
        sky_color = np.stack((108 + 11 * broad_cloud,
                              154 + 9 * broad_cloud,
                              204 + 4 * broad_cloud), axis=-1)
        sky_grain = grain(self.sky, 210 * sky_x + 80 * sky_z + 380, 34 * sky_z + 12)
        cloud = .78 * sky_color + .22 * sky_grain

        parquet = grain(self.floor, 305 * sky_x + 570, 200 * sky_z + 35)
        beneath = sample(self.art, u, height - 1 - mirror(v - height, 85) * .6)
        parquet = blend(beneath, parquet, smooth(height + 25, height + 250, v))
        sky_weight = 1 - smooth(-45, 2, extended_v)
        ground_weight = smooth(height - 1, height + 105, v)
        ahead = depth > 0
        surround = blend(side, cloud, np.where(ahead, sky_weight, smooth(12, 62, elevation)))
        surround = blend(surround, parquet, np.where(ahead, ground_weight, smooth(1, -36, elevation)))
        # At the middle of the opening, continue the sky and floor directly
        # from the matching edge pixel. The side strips are only for returns.
        in_front = ahead & (inward <= 0)
        # Extend the two sloping roof returns up to their projected edges.
        # Restrict the feather to a few pixels so the sky cannot stretch
        # the darker roof pixels into vertical streaks.
        roof_edge = np.minimum(0, .52 * np.minimum(u - 122, width - 1 - u - 67))
        roof_pixel = sample(self.art, u, np.maximum(v, 0))
        upper_seam = blend(roof_pixel, cloud, 1 - smooth(roof_edge - 12, roof_edge + 4, v))
        surround = np.where((in_front & (v <= 18))[..., None], upper_seam, surround)
        surround = np.where((in_front & (v >= height - 14))[..., None], parquet, surround)

        # For the unseen rear, carry the courtyard's colored tile, sky, and
        # flooring around the canvas without reflecting the painted people.
        rear = blend(side_grain * .78, parquet, smooth(5, -33, elevation))
        rear = blend(rear, cloud, smooth(19, 62, elevation))
        surround = blend(surround, rear, smooth(71, 90, np.abs(azimuth)))
        frame_weight = view_weight(self.art, u, v, depth, 20, 18, 13)
        return blend(surround, sample(self.art, u, v), frame_weight)


def faces(size):
    ramp = (2 * (np.arange(size, dtype=np.float32) + .5) / size) - 1
    a, b = np.meshgrid(ramp, ramp)
    one = np.ones_like(a)
    return ((a, -b, one), (one, -b, -a), (-a, -b, -one),
            (-one, -b, a), (a, one, b), (a, -one, -b))


def build(scene, filename, size):
    atlas = Image.new("RGB", (size * 3, size * 2))
    for index, ray in enumerate(faces(size)):
        pixels = np.uint8(np.clip(np.rint(scene(ray)), 0, 255))
        atlas.paste(Image.fromarray(pixels), (index % 3 * size, index // 3 * size))
    atlas.save(filename, quality=92, method=6)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--size", type=int, default=1024, help="Width of each cube face")
    parser.add_argument("--output", type=Path, default=DRAWABLES)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    build(ChessRoom(), args.output / "museum_chess_room_cube.webp", args.size)
    build(Courtyard(), args.output / "musicians_courtyard_cube.webp", args.size)


if __name__ == "__main__":
    main()
