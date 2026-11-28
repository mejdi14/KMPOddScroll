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
# Pinhole calibration of the 5120 × 2048 approved panorama, also used by ChessInterior.
CHESS_PANORAMA = (0, 2345, 2530, 558)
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
        with Image.open(STUDIES.parent / "studies/chess-room-a-panorama.webp") as painting:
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
    parser.add_argument("--scene", choices=("chess", "courtyard", "both"), default="both")
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    if args.scene in ("chess", "both"):
        build(ChessRoom(), args.output / "museum_chess_room_cube.webp", args.size)
    if args.scene in ("courtyard", "both"):
        build(Courtyard(), args.output / "musicians_courtyard_cube.webp", args.size)


if __name__ == "__main__":
    main()
