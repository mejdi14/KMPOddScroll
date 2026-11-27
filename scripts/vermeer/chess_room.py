"""Bake the chess painting and its front and right surroundings into a PSC1 scene."""

from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from build import grid, image8, mesh, sample, save, smooth, texture_batches, xyz
from chess_right_wall import build_right_wall
from chess_tabletop import split_tabletop

HERE = Path(__file__).resolve().parent
ART = HERE / "art"
RES = HERE.parents[1] / "shared/src/commonMain/composeResources"
DRAW = RES / "drawable"

# The original 508 x 604 painting within the wider study. All image-space
# tracings below are on the 1536 x 1024 canvas, from the original viewpoint.
ORIGIN = np.array((514, 210))
# A level, off-axis lens keeps the jambs vertical as we turn. The optical
# center lies 112 pixels below the top of the original, at its painted horizon.
CX, HORIZON, FOCAL = 768, 322, 740
EYE, HEIGHT = 1.53, 2.85
FRONT, RIGHT, END_Z = -2.70, 2.76, 4.0
TABLE_Y, BOARD_Y = .76, .79
# The first two spans are the short walk in the room. The final spans bring
# the eye over the near edge of the table, looking down at the board.
ROUTE = [(0, EYE, 0), (0, EYE, -.09), (.008, EYE, -.22),
         (.04, 1.73, -.77), (.075, 1.91, -1.38)]

# Outline of the group as a whole. Keeping the three intersecting silhouettes
# and tabletop together preserves their original occlusion and brushwork.
GROUP = [(328,854),(365,699),(567,550),(563,523),(570,511),(588,505),
         (590,486),(608,460),(643,437),(638,420),(632,394),(638,372),
         (660,349),(682,341),(700,348),(716,356),(725,377),(724,402),
         (719,424),(730,446),(743,478),(748,509),(753,537),(760,540),
         (760,502),(754,481),(748,402),(753,365),(758,351),(787,338),
         (778,322),(775,307),(778,287),(789,272),(816,265),(838,272),
         (858,293),(861,314),(858,331),(871,338),(882,343),(910,337),
         (943,344),(959,356),(970,379),(972,404),(998,410),(1036,432),
         (1062,456),(1084,484),(1092,529),(1110,516),(1130,502),(1147,501),
         (1154,511),(1146,532),(1131,566),(1121,621),(1112,678),(1126,724),
         (1129,785),(1114,851),(1130,923),(1115,934),(1092,923),(1094,969),
         (1064,975),(1051,969),(1053,938),(957,947),(969,978),(913,1004),
         (844,1007),(832,994),(805,992),(781,992),(774,983),(463,989),
         (414,988),(405,978),(367,980),(337,932)]


def registered_front(study, plate):
    """Match the extension to the sill and falling cloth at the reproduction's edge."""
    y, x = np.mgrid[0:study.height, 0:study.width]
    cloth = np.exp(-((x - 1005) / 129)**2 - ((y - 810) / 104)**2)
    # Continue the straight lines traced on the few visible inches of sash
    # and sill. The outpaint's fore-edge was shallower than the original's.
    along = ORIGIN[0] - x
    desired = [0, 378 + .10*along, 531 + .70*along, 550 + .78*along, 629 + 1.29*along]
    observed = [0, 381 + .10*along, 525 + .36*along, 539 + .40*along, 591 + .62*along]
    sy = y.astype(float)
    for a, b, c, d in zip(desired[:-1], desired[1:], observed[:-1], observed[1:]):
        t = (y - a) / np.maximum(1, b-a)
        sy = np.where((y >= a) & (y < b), c + t*(d-c), sy)
    below_sill = 1 - smooth(desired[-1], desired[-1] + 126, y)
    sy = np.where(y >= desired[-1], y + (observed[-1] - desired[-1]) * below_sill, sy)
    sy = y + (sy-y) * (1-smooth(514, 597, x))
    wide = sample(study, x - 87 * cloth, sy)
    x0, y0 = ORIGIN
    px = np.clip(x - x0, 0, plate.width - 1)
    py = np.clip(y - y0, 0, plate.height - 1)
    inside = np.minimum.reduce((x - x0, y - y0, x0 + plate.width - 1 - x,
                                y0 + plate.height - 1 - y))
    # Carry the photograph's tone out past its edge; this avoids a rectangle
    # of darker paint in the wall and cloth. Only the rubbed rim is feathered.
    patch = image8(wide[y0:y0 + plate.height, x0:x0 + plate.width])
    blur = ImageFilter.GaussianBlur(12)
    difference = np.asarray(plate.filter(blur), dtype=float) - np.asarray(patch.filter(blur))
    wide += difference[py, px] * np.exp(-np.maximum(0, -inside[..., None]) / 40)
    weight = smooth(2, 17, inside)[..., None]
    return image8(wide * (1 - weight) + np.asarray(plate)[py, px] * weight)


def ray(x, y):
    return (x - CX) / FOCAL, (HORIZON - y) / FOCAL, -1.


def at_depth(x, y, depth):
    dx, dy, dz = ray(x, y)
    length = depth / -dz
    return xyz(length * dx, EYE + length * dy, -depth)


def shell_depth(x, y):
    dx, dy, dz = ray(x, y)
    length = np.minimum(FRONT / dz, EYE / np.maximum(.001, -dy))
    length = np.minimum(length, (HEIGHT - EYE) / np.maximum(.001, dy))
    length = np.minimum(length, RIGHT / np.maximum(.001, dx))
    # Window return seen at an oblique angle beside the table. The sill and
    # pane are all projected from one study, so their mullions meet exactly.
    length = np.minimum(length, 1.57 / np.maximum(.001, -(dx + .21 * dz)))
    return length * -dz


def level_depth(y, level):
    return (EYE - level) * FOCAL / np.maximum(y - HORIZON, 1)


def board_depth(x, y):
    return level_depth(y, BOARD_Y)


def foreground_depth(x, y):
    # Recover the horizontal board and table through the painted perspective.
    # Blend into the sitters behind the far edge and the hanging cloth below
    # the near edge. Hold the checker field itself on one uninterrupted plane.
    far = 2.55 - .12 * smooth(848, 1120, x)
    field = board_depth(x, y)
    # A smooth minimum meets the table from above without folding the sleeve
    # back across itself in the high view. The bevel is outside the grid.
    rounding = .09
    join = np.maximum(rounding - np.abs(field - far), 0)
    depth = np.minimum(far, field) - join * join / (4 * rounding)
    near = 1.50 + .11 * smooth(945, 1065, x)
    # Beneath the near edge the cloth hangs vertically.
    depth = np.maximum(depth, near)
    return np.minimum(depth, level_depth(y, 0))


def cup_depth(x, y):
    # The rim stands at the back of the saucer. Use a single inclined patch
    # between their contacts so the porcelain stays continuous from above.
    return 1.65 + .52 * (level_depth(y, TABLE_Y + .075) - 1.65)


def projective_layer(index, bounds, dimensions, shape, nx, ny):
    u, v = grid(nx, ny)
    x0, y0, x1, y1 = bounds
    x, y = x0 + u * (x1 - x0), y0 + v * (y1 - y0)
    texcoords = np.stack((u * dimensions[0], v * dimensions[1]), axis=-1)
    return mesh(index, at_depth(x, y, shape(x, y)), texcoords)


def front_layers(wide, empty):
    matte = Image.new("L", wide.size)
    ImageDraw.Draw(matte).polygon(GROUP, fill=255)
    # Extend the cut a few brushstrokes into the plaster to keep fine hair and
    # chair edges. Fill behind it with the same view of the unoccupied corner.
    matte = matte.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(2))
    hidden = matte.filter(ImageFilter.MaxFilter(9)).filter(ImageFilter.GaussianBlur(3))
    architecture = Image.composite(empty, wide, hidden)
    layers = []
    for index, name, bounds, image, shape, subdivisions in [
        (2, "front", (0,0,*wide.size), architecture, shell_depth, (74, 54)),
        (3, "players", matte.getbbox(), wide, foreground_depth, (58, 49)),
    ]:
        patch = image.crop(bounds)
        if name == "front":
            # Feather only the perimeter into the architectural materials.
            y, x = np.mgrid[:patch.height, :patch.width]
            edge = np.minimum.reduce((x, y, patch.width-1-x, patch.height-1-y))
            # Floorboards continue along their world-space grain on the floor
            # mesh beyond the crop. Allow enough overlap to join their light.
            border = 28 + 145 * smooth(740, 800, y)
            patch.putalpha(image8(255 * smooth(0, border, edge)))
        else:
            patch.putalpha(matte.crop(bounds))
        patch.save(DRAW / f"museum_chess_room_{name}.webp", quality=96, method=6)
        layers.append(projective_layer(index, bounds, patch.size, shape, *subdivisions))
    return architecture, layers


def project(points):
    x, y, z = points.transpose(2, 0, 1)
    depth = np.maximum(.001, -z)
    return CX + FOCAL * x / depth, HORIZON - FOCAL * (y - EYE) / depth, -z


def plaster(study, u, v):
    # A broad piece of uninterrupted plaster above the heads.
    return sample(study, 676 + 415 * u, 12 + 226 * v)


def surroundings(architecture, empty):
    # The peripheral surfaces meet at world-space edges. Project visible
    # paint onto them and continue only material outside the camera negative.
    layers, atlas = [], Image.new("RGB", (1536, 1536))
    regions = [
        ("floor", (0, 0, 768, 768), (-3,0,FRONT), (RIGHT+3,0,0), (0,0,END_Z-FRONT)),
        ("ceiling", (768, 0, 768, 768), (-3,HEIGHT,FRONT), (RIGHT+3,0,0), (0,0,END_Z-FRONT)),
        ("front", (0, 768, 960, 768), (-1.57-.21*FRONT,HEIGHT,FRONT), (RIGHT+1.57+.21*FRONT,0,0), (0,-HEIGHT,0)),
        ("left", (960, 768, 576, 768), (-1.57-.21*END_Z,HEIGHT,END_Z),
         (.21*(END_Z-FRONT),0,FRONT-END_Z), (0,-HEIGHT,0)),
    ]
    for name, (ax, ay, width, height), corner, across, down in regions:
        def points(u, v):
            return np.array(corner) + u[...,None]*across + v[...,None]*down

        u, v = np.meshgrid((np.arange(width)+.5)/width, (np.arange(height)+.5)/height)
        p = points(u, v)
        x, y, depth = project(p)
        if name == "floor":
            # Sample a rectangle on the floor in metres. Reflect each end of
            # the donor so individual planks continue through every repeat.
            def reflect(value, lo, hi):
                t = (value - lo) % (2 * (hi-lo))
                return lo + np.minimum(t, 2 * (hi-lo) - t)

            donor = xyz(reflect(p[...,0], -.38, 1.58), 0, reflect(p[...,2], -2.62, -1.66))
            sx, sy, _ = project(donor)
            paint = sample(empty, sx, sy)
            # Match the unoccupied board beside the door in both studies.
            floor_patch = (1180, 775, 1480, 975)
            occupied_tone = np.mean(architecture.crop(floor_patch), axis=(0,1))
            bare_tone = np.mean(empty.crop(floor_patch), axis=(0,1))
            paint *= occupied_tone / bare_tone
        else:
            paint = plaster(empty, u, v)
            if name == "ceiling":
                paint = paint * .86 + [14, 12, 10]
            else:
                skirt = smooth(.18, .19, HEIGHT * (1-v))[...,None]
                paint = paint * skirt + (paint*.63 + [5,4,3]) * (1-skirt)
        # Outside the photographed field use this material, never a clamped
        # window/door texel stretched along a side of the room.
        edge = np.minimum.reduce((x, y, empty.width-x, empty.height-y))
        opacity = smooth(0, 120 if name == "floor" else 32, edge) * (depth > .05)
        if name == "floor":
            opacity *= smooth(740, 775, y)
        opacity = opacity[..., None]
        paint += (sample(architecture, x, y) - paint) * opacity
        atlas.paste(image8(paint), (ax, ay))
        u, v = grid(32, 28)
        layers.append(mesh(0, points(u, v), np.stack((ax+.5+u*(width-1), ay+.5+v*(height-1)), axis=-1)))
    atlas.save(DRAW / "museum_chess_room_surfaces.webp", quality=91, method=6)
    return layers


def build():
    study = Image.open(ART / "chess-room-front.webp").convert("RGB")
    empty = Image.open(ART / "chess-room-empty.webp").convert("RGB")
    plate = Image.open(DRAW / "museum_chess_plate.webp").convert("RGB")
    wide = registered_front(study, plate)
    field = Image.open(DRAW / "museum_chess_field_detail.webp").convert("RGB")
    clean, cup, cup_bounds = split_tabletop(wide, field, ORIGIN)
    architecture, (walls, people) = front_layers(clean, empty)
    cup.save(DRAW / "museum_chess_room_cup.webp", quality=96, method=6)
    cup_layer = projective_layer(4, cup_bounds, cup.size, cup_depth, 24, 22)
    layers = surroundings(architecture, empty)
    corner_paint = [np.mean(study.crop(box), axis=(0,1))
                    for box in ((1505, 220, 1525, 640), (1505, 699, 1525, 735))]
    right = build_right_wall(Image.open(ART / "chess-room-stove.webp"), (RIGHT,0,FRONT),
                             END_Z, HEIGHT, DRAW / "museum_chess_room_right.webp", corner_paint)
    # Draw the stove after the front wall at their shared corner.
    layers += [walls] + right + [people]
    x, y = np.array([(177,275),(378,275),(177,415),(378,415)]).T + ORIGIN[:,None]
    anchor = dict(kind=2, tex=3, pos=at_depth(x, y, board_depth(x, y)), uv=np.zeros((4,2)),
                  w=np.ones(4), idx=np.empty((0,3), dtype=np.int16))
    camera = dict(hFov=np.degrees(2*np.arctan(254/FOCAL)), tilt=0,
                  yawMax=55, pitchDown=9, pitchUp=10)
    save(RES / "files" / "museum_chess_room.bin", camera, ROUTE, texture_batches(layers) + [anchor, cup_layer])


if __name__ == "__main__":
    build()
