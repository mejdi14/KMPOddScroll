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
# Native pixels of the approved front. MusiciansPerformance uses one third of these units.
COURTYARD = (0, 1410, 1132, 2784)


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


class Courtyard:
    def __init__(self):
        def study(name, size):
            with Image.open(STUDIES / name) as image:
                if image.size != size:
                    raise ValueError(f"{name} must retain its registered {size} framing")
                return np.asarray(image.convert("RGB"), dtype=np.float32)

        self.front = study("musicians-balcony-listeners.webp", (2388, 3763))
        self.left = study("musicians-side-left.webp", (1448, 1086))
        self.right = study("musicians-side-right.webp", (1448, 1086))
        self.paving = self.left[969:1085, 120:1220]

    def __call__(self, ray):
        x, y, z = ray
        _, focal, cx, cy = COURTYARD
        # The front is at z=1. Its registered outer edges set the side wall
        # positions. The side paintings already include a sliver of the front
        # around each corner; use only the part that belongs to the side plane.
        left_x = -cx / focal
        right_x = (self.front.shape[1] - 1 - cx) / focal
        rear_z = -2.25
        side_depth = np.maximum(x / left_x, x / right_x)
        end_depth = np.maximum(z, z / rear_z)
        distance = 1 / np.maximum(np.maximum(side_depth, end_depth), .0001)
        px, py, pz = x * distance, y * distance, z * distance
        side = side_depth > end_depth
        front = ~side & (z > 0)
        front_v = cy - py * focal
        # Register the cornice, handrail, slab and pavement at shared heights.
        # This removes the perspective returns present in the two concept views.
        levels = [0, 940, 1225, 3335, 3762]
        left_v = np.interp(front_v, levels, [0, 322, 422, 945, 1085])
        right_v = np.interp(front_v, levels, [0, 318, 420, 930, 1085])
        along = (1 - pz) * 365
        left_u = 1268 - along
        right_u = 185 + along
        # Complete the unseen rear with a quiet bay from the green wall.
        back_u = 1215 - (px - left_x) / (right_x - left_x) * 466
        wall = np.where((side & (x > 0))[..., None],
                        sample(self.right, right_u, right_v),
                        sample(self.left, np.where(side, left_u, back_u), left_v))
        wall = np.where(front[..., None], sample(self.front, cx + focal * px, front_v), wall)

        # Sample the continuation of the floor on a single horizontal plane
        # around the eye, keeping the painted rugs and thresholds at the walls.
        floor_distance = (3335 - cy) / (focal * np.maximum(-y, .0001))
        paving = grain(self.paving, (x * floor_distance + 1) * 670,
                       (z * floor_distance + 1) * 290)
        floor_blend = np.where(front, smooth(3570, 3762, front_v),
                               smooth(3380, 3700, front_v))
        wall = blend(wall, paving, floor_blend)

        # Daylight above the open arcade. Use direction cosines for continuity
        # across cube edges and at the zenith.
        elevation = y / np.sqrt(x * x + y * y + z * z)
        sky = blend(np.array([217, 225, 222]), np.array([153, 189, 207]),
                    smooth(.72, 1., elevation))
        return np.where((front_v < 0)[..., None], sky, wall)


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
