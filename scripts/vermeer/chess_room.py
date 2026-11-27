"""Bake the enclosed chess room as PSC1 geometry and five Compose textures.

Run python3 scripts/vermeer/chess_room.py with Pillow and NumPy installed.
Tracings for the four room studies use half-size image coordinates.
"""

import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageOps

from atlas import pack_sprites
from build import grid, mesh, texture_batches, xyz
from chess_layers import BOARD, PIECES, homography, transform

HERE = Path(__file__).resolve().parent
ART = HERE / "art"
RES = HERE.parents[1] / "shared/src/commonMain/composeResources"
sys.path.insert(0, str(HERE.parent / "snap-the-whip"))
from scene import save

CX, CY, FOCAL = 362, 271.5, 540
TILT = np.arctan((216 - CY) / FOCAL)
SIN, COS = np.sin(TILT), np.cos(TILT)
EYE = 1.43
LEFT, RIGHT, FRONT, REAR, HEIGHT = -1.19, 3.25, -4.38, 2.13, 3.12
ROUTE = [(0, EYE, 0), (-.035, EYE, -.32), (-.10, EYE, -.68)]
BOARD_Y = .91
BOARD_PIXELS = ((318.5, 292), (408.5, 286.5), (384.5, 321.5), (287.5, 311.5))
BOARD_CROP = (177, 275, 378, 415)
LANCZOS = Image.Resampling.LANCZOS


def texture(name, image):
    image.save(RES / "drawable" / f"museum_chess_room_{name}.webp", quality=92, method=6)


def rgb(values):
    return Image.fromarray(np.uint8(np.clip(values, 0, 255)))


def crop(study, box):
    return study.crop(tuple(round(2 * x) for x in box))


def outline(mask, shapes, scale, origin):
    pen = ImageDraw.Draw(mask)
    ox, oy = origin
    for shape in shapes:
        pen.polygon([(round(scale * (x - ox)), round(scale * (y - oy))) for x, y in shape],
                    fill=255)


def trace(study, box, *shapes):
    sprite = crop(study, box).convert("RGBA")
    alpha = Image.new("L", (sprite.width * 2, sprite.height * 2))
    outline(alpha, shapes, 4, box[:2])
    sprite.putalpha(alpha.resize(sprite.size, LANCZOS).filter(ImageFilter.GaussianBlur(.7)))
    return sprite


def uv(rect, u, v):
    x, y, w, h = rect
    return np.stack((x + .5 + (w - 1) * u, y + .5 + (h - 1) * v), axis=-1)


def panel(tex, rect, corner, across, down, columns=24, rows=24):
    u, v = grid(columns, rows)
    points = np.array(corner) + u[..., None] * across + v[..., None] * down
    return mesh(tex, points, uv(rect, u, v))


def ray(x, y):
    down = (CY - y) / FOCAL
    return (x - CX) / FOCAL, SIN + down * COS, -COS + down * SIN


def at_depth(x, y, depth):
    dx, dy, dz = ray(x, y)
    length = depth / -dz
    return xyz(length * dx, EYE + length * dy, -depth)


def floor_level(x, y, level):
    dx, dy, dz = ray(x, y)
    length = (level - EYE) / dy
    return xyz(length * dx, level, length * dz)


def front_sprite(bounds, rect, distance):
    u, v = grid(26, 28)
    x0, y0, x1, y1 = bounds
    x, y = x0 + u * (x1 - x0), y0 + v * (y1 - y0)
    return mesh(3, at_depth(x, y, distance(x, y)), uv(rect, u, v))


def warp(study, corners, size):
    """Rectify a photographed quadrilateral, supplying study pixels at each corner."""
    width, height = size
    matrix = homography(((0, 0), (width, 0), (width, height), (0, height)),
                        tuple((2 * x, 2 * y) for x, y in corners))
    return study.transform(size, Image.Transform.PERSPECTIVE, tuple(matrix.ravel()[:8]),
                           Image.Resampling.BICUBIC)


def tile(study, size, exposure=1):
    """Mirror the paint across donor edges to continue the same grain."""
    x = np.arange(size[0]) % (2 * study.width)
    y = np.arange(size[1]) % (2 * study.height)
    x = np.minimum(x, 2 * study.width - 1 - x)
    y = np.minimum(y, 2 * study.height - 1 - y)
    values = np.asarray(study)[y[:, None], x[None, :]]
    return rgb(values * exposure)


def painted_wall(study, size, exposure=1):
    width, height = size
    wall = tile(study, size, exposure)
    wainscot = round(height * .055)
    wood = crop(SOURCE["stove"], (380, 424, 549, 444)).resize((430, wainscot), LANCZOS)
    edge = tile(wood, (width, wainscot), exposure)
    wall.paste(edge, (0, height - wainscot))
    return wall


def tone(image, factor, bias=(0, 0, 0)):
    return rgb(np.asarray(image) * factor + bias)


def edge_paste(plate, detail, xy, radius):
    w, h = detail.size
    y, x = np.ogrid[:h, :w]
    edge = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    alpha = np.clip(edge / radius, 0, 1)
    plate.paste(detail, xy, rgb(255 * alpha * alpha * (3 - 2 * alpha)))


def door_study():
    # The main study cuts through the shutting stile. Extend its remaining
    # panels with their own mirrored wood, then put the stile and casing back.
    left = crop(SOURCE["front"], (599, 27, 724, 402))
    door = Image.new("RGB", (332, left.height))
    door.paste(left, (0, 0))
    door.paste(ImageOps.mirror(left.crop((167, 0, 250, left.height))), (250, 0))
    stile = ImageOps.mirror(left.crop((24, 0, 50, left.height)))
    door.paste(stile, (288, 0))
    door.paste(ImageOps.mirror(left.crop((3, 0, 20, left.height))), (314, 0))
    return door


def walls(plaster):
    width, height = 996, 612
    side = painted_wall(plaster, (width, height), .89)
    front = painted_wall(plaster, (width, height), .99)
    rear = painted_wall(plaster, (width, height), .97)
    right = painted_wall(plaster, (width, height), .83)
    # Set the finished door over the skirting instead of letting the trim run
    # across its threshold. Its jamb is confined to the front wall.
    door = door_study().resize((237, 528), LANCZOS)
    edge_paste(front, door, (728, 84), 7)
    front.paste(door.crop((14, door.height - 12, door.width - 15, door.height)),
                (742, height - 12))

    study = SOURCE["window"]
    # The two exposed top panes are clipped by the study's composition. The
    # surface above the curtain continues from the approved frame and glass.
    top = 200
    extended = Image.new("RGB", (study.width, study.height + top))
    extended.paste(ImageOps.flip(study.crop((0, 0, study.width, top))), (0, 0))
    extended.paste(study, (0, top))
    window = warp(extended, ((249, 32), (669, 163), (672, 474), (242, 622)), (1000, 504))
    window_x, window_y = 176, 45
    window = window.resize((655, 419), LANCZOS)
    window_border = Image.new("RGB", (673, 437))
    window_border.paste(tone(tile(plaster, window_border.size), 1.08))
    window_border.paste(window, (9, 7))
    edge_paste(side, window_border, (window_x, window_y), 7)

    atlas = Image.new("RGB", (2048, 1240))
    images = (front, right, rear, side)
    rects = []
    for index, image in enumerate(images):
        x, y = 2 + (index % 2) * 1000, 2 + (index // 2) * 616
        atlas.paste(image, (x, y))
        rects.append((x, y, width, height))
    texture("walls", atlas)
    span, depth = RIGHT - LEFT, REAR - FRONT
    geometry = [
        panel(1, rects[0], (LEFT, HEIGHT, FRONT), (span, 0, 0), (0, -HEIGHT, 0), 34, 27),
        panel(1, rects[1], (RIGHT, HEIGHT, FRONT), (0, 0, depth), (0, -HEIGHT, 0), 40, 27),
        panel(1, rects[2], (RIGHT, HEIGHT, REAR), (-span, 0, 0), (0, -HEIGHT, 0), 34, 27),
    ]
    sill = np.array((9, 23, 375, 395, 408, 420, 425)) + window_y
    jamb = np.array((9, 28, 645, 663)) + window_x
    us = np.unique(np.r_[np.linspace(0, 1, 48), jamb / width])
    vs = np.unique(np.r_[np.linspace(0, 1, 30), sill / height])
    u, v = np.meshgrid(us, vs)
    opening = np.interp(u*width, jamb, (0, 1, 1, 0), left=0, right=0)
    recess = np.interp(v*height, sill, (0, -.13, -.13, .02, .10, .10, 0), left=0, right=0)
    geometry.append(mesh(1, xyz(LEFT + opening * recess, HEIGHT*(1-v), REAR-depth*u),
                         uv(rects[3], u, v)))
    return geometry


def surfaces(plaster):
    width, height = 820, 1020
    floor_source = warp(SOURCE["stove"],
                        ((288, 448), (483, 448), (539, 542), (246, 542)), (390, 246))
    x = LEFT + (np.arange(width)[None, :] + .5) / width * (RIGHT - LEFT)
    z = FRONT + (np.arange(height)[:, None] + .5) / height * (REAR - FRONT)
    planks = tile(floor_source, (width, height))
    # Window wash, grain-tracing seams, and contact shadows are fixed on the
    # floor. They do not move with the cards when the room is turned.
    light = .70 + .30 * np.exp(-((z + 2.63) / 2.2)**2 - ((x+.42)/1.47)**2)
    light += .14 * np.exp(-((z-.07 + .38*x)/.64)**2 - ((x+.66)/1.24)**2)
    light *= 1 - .09 * np.exp(-((x * 5.8) % 1 / .031)**2)
    for cx, cz, rx, rz, strength in [
        (-.20,-2.94,.95,1.12,.45), (.61,-2.43,.24,.43,.21), (-.78,-2.75,.26,.48,.20),
        (-.46,1.82,.77,.38,.31), (.63,1.50,.28,.30,.24), (3.00,-1.98,.40,.40,.29),
    ]:
        light *= 1 - strength * np.exp(-((x-cx)/rx)**2 - ((z-cz)/rz)**2)
    atlas = Image.new("RGB", (2 * width + 8, height + 4))
    atlas.paste(rgb(np.asarray(planks) * light[..., None]), (2, 2))
    ceiling = tile(plaster.rotate(90, expand=True), (width, height))
    overhead = .96 - .16 * np.abs(z + 1.12) / 3 - .10 * (x - LEFT) / (RIGHT - LEFT)
    atlas.paste(rgb(np.asarray(ceiling) * overhead[..., None] + [12, 9, 5]), (width + 6, 2))
    texture("surfaces", atlas)
    return [
        panel(0, (2, 2, width, height), (LEFT, 0, FRONT),
              (RIGHT-LEFT, 0, 0), (0, 0, REAR-FRONT), 30, 46),
        panel(0, (width+6, 2, width, height), (LEFT, HEIGHT, FRONT),
              (RIGHT-LEFT, 0, 0), (0, 0, REAR-FRONT), 30, 46),
    ]


def wall_prop(rect, anchor, size, yaw, relief=.06, feet=None):
    u, v = grid(19, 24)
    yaw = np.radians(yaw)
    across = np.array([np.cos(yaw), 0, np.sin(yaw)])
    ahead = np.array([-np.sin(yaw), 0, np.cos(yaw)])
    padded_depth = relief * np.maximum(0, 1 - (2 * u - 1)**2) * np.sin(np.pi*v)
    position = np.array(anchor) + (((u - .5) * size[0])[..., None] * across
                                   + padded_depth[..., None] * ahead)
    if feet is not None:
        x, bottom = np.array(feet).T
        # The reference was taken obliquely. Recover a level bottom through
        # the foot contacts, keeping the top anchored in the same place.
        v_ground = np.interp(u, x, bottom)
        position[..., 1] += np.maximum(0, 1 - v / v_ground) * size[1]
    else:
        position[..., 1] += (1 - v) * size[1]
    return mesh(2, position, uv(rect, u, v))


def props():
    sideboard, stove = SOURCE["sideboard"], SOURCE["stove"]
    sprites = {
        "sideboard": trace(sideboard, (255, 117, 583, 457),
            ((271,188),(351,177),(351,146),(346,142),(350,136),(370,130),(374,121),
             (380,122),(384,130),(398,133),(412,145),(405,150),(401,177),(444,174),
             (443,159),(454,158),(458,148),(497,148),(523,151),(538,169),(579,179),
             (581,188),(573,193),(570,228),(549,236),(525,239),(506,242),(474,244),
             (388,252),(356,260),(349,271),(334,271),(331,262),(293,256),(273,249),
             (270,206),(265,197)),
            ((332,244),(351,244),(350,266),(352,280),(349,297),(353,312),(353,391),
             (350,414),(350,446),(345,452),(338,452),(335,445),(336,398),(335,341),
             (333,315),(336,281),(333,269)),
            ((556,221),(571,222),(570,249),(573,270),(568,286),(570,312),(568,382),
             (567,411),(563,418),(556,419),(555,409),(556,355),(554,304),(557,275)),
            ((508,232),(524,232),(522,262),(519,292),(519,361),(516,389),(512,394),
             (507,389),(508,337),(506,283)),
            ((286,235),(304,240),(298,265),(297,322),(294,390),(287,404),(283,401),
             (287,327),(286,281))),
        "chair": trace(sideboard, (126, 153, 327, 520),
            ((150,471),(152,448),(168,364),(169,323),(159,274),(134,202),(132,188),
             (137,174),(155,164),(175,161),(207,164),(232,175),(243,192),(243,214),
             (237,307),(254,310),(288,315),(318,324),(321,335),(315,343),(319,499),
             (313,505),(307,497),(301,418),(279,425),(257,433),(239,434),(232,515),
             (225,518),(219,513),(223,432),(201,430),(177,422),(162,474),(151,476)),
            ((169,397),(194,410),(225,415),(252,410),(273,402),(303,392),(300,407),
             (282,415),(245,424),(212,425),(186,420),(166,410))),
        "stove": trace(stove, (90, 0, 202, 461),
            ((122,0),(155,0),(153,245),(165,242),(175,247),(184,258),(179,282),
             (190,285),(194,293),(186,302),(193,395),(183,413),(197,435),(196,445),
             (189,447),(179,438),(170,419),(122,419),(119,457),(105,458),(104,449),
             (113,415),(104,405),(103,394),(104,302),(95,295),(96,285),(118,280))),
        "coat": trace(stove, (555, 63, 684, 365),
            ((621,69),(632,69),(636,76),(628,88),(644,104),(650,120),(662,144),
             (672,178),(677,226),(679,267),(677,303),(681,351),(672,359),
             (648,360),(633,357),(620,347),(608,349),(602,335),(586,334),(586,305),
             (580,287),(581,259),(581,222),(587,183),(596,136),(607,119),(618,88),
             (615,79))),
    }
    # Restore the four open spaces inside the chair instead of carrying wall
    # paint forward into the backrest and legs.
    chair = sprites["chair"]
    holes = Image.new("L", chair.size)
    outline(holes, [
        ((142,195),(143,180),(157,171),(176,167),(200,169),(227,179),(237,192),(236,222),
         (224,214),(208,209),(185,207),(161,214),(151,219)),
        ((156,226),(177,217),(200,215),(222,221),(235,228),(234,263),(215,260),(196,262),
         (176,267),(169,272)),
        ((172,280),(185,271),(205,267),(228,267),(234,272),(231,308),(211,311),(183,321),
         (179,309)),
        ((181,355),(200,358),(225,360),(222,407),(197,402),(175,391)),
        ((239,361),(266,358),(299,346),(302,386),(282,396),(240,409)),
        ((176,418),(200,428),(221,433),(219,478),(185,473),(168,461)),
        ((239,432),(272,427),(305,415),(307,475),(238,479)),
    ], 2, (126, 153))
    alpha = np.asarray(chair.getchannel("A")).astype(float)
    chair.putalpha(rgb(alpha * (1 - np.asarray(holes.filter(ImageFilter.GaussianBlur(.7))) / 255)))
    # The empty chair crossed the back leg in this reference. Continue the
    # same turned oak down to the floor behind the foreground furniture.
    cabinet = sprites["sideboard"]
    leg = tone(crop(sideboard, (334, 274, 354, 447)), .73)
    leg = leg.resize((35, 298), LANCZOS)
    filled = cabinet.convert("RGB")
    filled.paste(leg, (58, 278))
    filled.putalpha(cabinet.getchannel("A"))
    sprites["sideboard"] = filled

    atlas, rect = pack_sprites(sprites)
    texture("props", atlas)
    cabinet_feet = [((x-255)/328, (y-117)/340)
                    for x, y in ((287,404), (343,452), (512,394), (563,419))]
    stove_feet = [((x-90)/112, y/461) for x, y in ((111,457), (192,447))]
    return [
        wall_prop(rect["sideboard"], (-.2,0,REAR-.56), (1.58,1.55), 164, .15, cabinet_feet),
        wall_prop(rect["chair"], (.89,0,REAR-.70), (.64,1.20), 155, .19),
        wall_prop(rect["stove"], (RIGHT-.32,0,-1.98), (.69,HEIGHT), 90, .23, stove_feet),
        wall_prop(rect["coat"], (RIGHT-.05,.36,.42), (.71,1.77), 90, .12),
    ]


def game_cutouts():
    front = SOURCE["front"]
    bounds = {
        "standing": (312, 101, 434, 326),
        "left": (184, 147, 327, 327),
        "right": (337, 149, 573, 531),
        "legs": (139, 431, 448, 536),
        "desktop": (133, 275, 457, 377),
        "cloth": (114, 354, 480, 502),
    }
    silhouettes = {
        "standing": [
            ((319,247),(320,174),(327,156),(350,147),(339,129),(337,116),(344,108),
             (357,106),(373,109),(385,121),(386,139),(397,145),(411,153),(416,170),
             (414,196),(423,223),(421,250),(424,278),(409,284),(395,282),(378,280),
             (365,284),(347,282),(331,272),(329,254)),
            ((340,253),(398,249),(409,263),(413,294),(366,310),(333,314),(331,276)),
        ],
        "left": [
            ((188,306),(185,287),(188,274),(196,263),(215,258),(224,238),(237,221),
             (248,213),(249,203),(244,189),(248,174),(263,156),(275,151),(286,153),
             (298,160),(302,169),(302,188),(298,201),(303,218),(310,237),(311,253),
             (319,276),(322,291),(308,306),(290,318),(190,321)),
        ],
        "right": [
            ((390,181),(393,167),(407,157),(423,151),(439,153),(453,158),(461,170),
             (463,189),(460,196),(476,204),(503,219),(518,238),(525,261),(526,273),
             (539,266),(548,264),(561,265),(569,272),(570,282),(564,294),(555,320),
             (550,356),(553,379),(559,389),(555,412),(549,419),(555,450),(560,477),
             (566,509),(568,516),(559,519),(551,514),(531,447),(505,451),(490,448),
             (480,484),(476,514),(469,522),(454,524),(452,517),(462,478),(466,446),
             (455,445),(449,455),(426,504),(414,513),(405,523),(384,527),(357,524),
             (344,517),(345,510),(355,502),(370,497),(374,465),(374,444),(367,433),
             (401,430),(425,435),(445,446),(461,414),(456,373),(440,354),(414,348),
             (390,342),(388,332),(392,310),(398,286),(409,266),(410,248),(394,239),
             (380,237),(378,229),(384,218),(391,207),(388,201)),
        ],
        "legs": [
            ((140,478),(149,465),(157,464),(157,521),(154,530),(145,529)),
            ((159,470),(180,452),(191,452),(190,494),(183,503),(173,504),
             (175,465),(168,485),(162,489)),
            ((213,446),(266,434),(286,436),(266,475),(263,487),(274,502),(281,511),
             (281,518),(270,522),(252,520),(239,514),(229,502),(230,488),(225,479)),
            ((297,438),(338,438),(345,482),(341,492),(330,491),(320,483),(315,456),
             (311,483),(302,486),(296,474)),
            ((431,462),(447,468),(445,532),(436,536),(429,534)),
        ],
        "desktop": [
            ((136,369),(154,348),(174,321),(183,305),(218,305),(229,318),(235,305),
             (245,298),(259,296),(273,300),(285,309),(301,310),(323,287),(351,280),
             (365,277),(392,283),(411,286),(400,305),(392,321),(400,333),(414,341),
             (437,345),(454,369),(422,374),(310,372),(202,374)),
        ],
        "cloth": [
            ((135,363),(183,369),(265,370),(353,368),(447,364),(456,374),(465,392),
             (477,441),(468,461),(457,479),(444,499),(440,492),(434,477),(420,461),
             (407,449),(392,440),(365,433),(339,434),(309,439),(282,442),(264,438),
             (237,442),(209,452),(183,466),(165,482),(145,500),(139,487),(136,466),
             (130,484),(123,475),(117,450),(115,431),(120,408),(125,387)),
        ],
    }
    sprites = {name: trace(front, box, *silhouettes[name]) for name, box in bounds.items()}

    def remove(name, shapes):
        box, sprite = bounds[name], sprites[name]
        mask = Image.new("L", sprite.size)
        outline(mask, shapes, 2, box[:2])
        holes = np.asarray(mask.filter(ImageFilter.GaussianBlur(.75))) / 255
        sprite.putalpha(rgb(np.asarray(sprite.getchannel("A")) * (1 - holes)))

    remove("right", [
        ((533,288),(551,275),(559,275),(554,294),(542,321),(536,343),(531,359),
         (523,352),(528,324)),
        ((490,433),(503,425),(519,423),(527,425),(531,434),(504,442),(482,442)),
        ((487,451),(507,453),(530,449),(548,510),(480,509)),
    ])
    remove("legs", [
        ((141,481),(146,482),(146,529),(139,531)),
        ((432,482),(437,482),(436,537),(426,538)),
    ])
    # The shirt and the sole can't carry the highlights of the timber below them.
    legs = sprites["legs"]
    a = np.asarray(legs).copy()
    warm = (a[...,0].astype(float) - a[...,2] > 18) & (a[...,0] > 88)
    a[warm,:3] = np.round(a[warm,:3] * .55).astype(np.uint8)
    sprites["legs"] = Image.fromarray(a)
    remove("left", [
        ((190,291),(192,278),(202,272),(210,270),(211,281),(207,297),(195,300)),
    ])
    # Extend the near desktop grain under the interchangeable board. Its
    # unoccupied plane remains visible around the edges once the view moves.
    board_area = (
        (286,309),(322,286),(326,270),(332,268),(335,258),(341,258),(349,276),
        (353,268),(361,268),(370,278),(379,275),(391,279),(409,284),(413,290),
        (388,321),(368,324),(348,327),(316,331),(287,322),
    )
    def patch(name, shapes, donor, factor=1):
        box, sprite = bounds[name], sprites[name]
        mask = Image.new("L", sprite.size)
        outline(mask, shapes, 2, box[:2])
        fill = tone(tile(crop(front, donor), sprite.size), factor)
        result = Image.composite(fill, sprite.convert("RGB"),
                                 mask.filter(ImageFilter.GaussianBlur(1.5)))
        result.putalpha(sprite.getchannel("A"))
        sprites[name] = result

    patch("desktop", [board_area], (169, 332, 233, 363), .82)
    # Continue the observer's jacket under the right player's head, and
    # continue the foreground player's sleeve beneath the interchangeable board.
    patch("standing", [silhouettes["right"][0]], (328, 173, 348, 206))
    patch("standing", [board_area], (340, 255, 383, 270), .82)
    patch("right", [board_area], (422, 262, 460, 299), .95)
    return sprites, bounds


def board():
    original = Image.open(ART / "chess-players-original.jpg").convert("RGB")
    cut = original.crop(BOARD_CROP).convert("RGBA")
    matte = Image.new("L", (cut.width * 2, cut.height * 2))
    # The continuous mask includes the field and the standing height of a
    # chessman at any rank. The traced pieces extend the contour at the far
    # edge where the dark finial overlaps the observer's chair.
    outline(matte, [
        ((193,382),(217,362),(236,344),(248,331),(253,312),(259,307),
         (264,326),(282,323),(289,321),(300,324),(313,329),(327,330),
         (351,342),(365,352),(362,360),(323,412),(309,410),(267,404),
         (220,399),(195,391)),
        *(piece[1] for piece in PIECES.values()),
    ], 2, BOARD_CROP[:2])
    alpha = matte.resize(cut.size, LANCZOS)
    # The cup sits in front of the board on the room's own tabletop.
    cup = Image.new("L", cut.size)
    outline(cup, [((274,403),(280,397),(295,393),(308,392),(326,393),(338,399),
                   (338,414),(270,414))], 1, BOARD_CROP[:2])
    cut.putalpha(rgb(np.asarray(alpha.filter(ImageFilter.GaussianBlur(1.1))) *
                     (1 - np.asarray(cup.filter(ImageFilter.GaussianBlur(1.2))) / 255)))
    texture("board", cut)

    # Preserve the room study's piece of furniture, while registering the
    # photographed puzzle exactly at the four field corners. Smoothing the
    # projection outside the field bounds keeps the pieces inside the room.
    anchors = floor_level(*np.array(BOARD_PIXELS).T, BOARD_Y)
    x0, y0, x1, y1 = BOARD_CROP
    chess = np.asarray(BOARD)
    us = np.unique(np.r_[np.linspace(x0, x1, 38), chess[:, 0]])
    vs = np.unique(np.r_[np.linspace(y0, y1, 27), chess[:, 1]])
    x, y = np.meshgrid(us, vs)
    room = transform(homography(BOARD, BOARD_PIXELS), np.column_stack((x.ravel(), y.ravel())))
    rx, ry = room.reshape(*x.shape, 2).transpose(2, 0, 1)
    _, dy, dz = ray(rx, ry)
    depth = np.clip((BOARD_Y - EYE) * dz / dy, -4.15, -2.46)
    points = at_depth(rx, ry, -depth)
    board_layer = mesh(4, points, uv((0, 0, cut.width, cut.height),
                                    (x-x0)/(x1-x0), (y-y0)/(y1-y0)))
    anchor = dict(kind=2, tex=4, pos=anchors[[0,1,3,2]], uv=np.zeros((4,2)),
                  w=np.ones(4), idx=np.empty((0,3), dtype=np.int16))
    return board_layer, anchor


def people(board_layer):
    sprites, bounds = game_cutouts()
    atlas, rects = pack_sprites(sprites)
    texture("game", atlas)
    layers = [
        front_sprite(bounds["standing"], rects["standing"], lambda x, y: (
            3.89 - .18 * np.exp(-((x-365)/52)**2 - ((y-176)/87)**2))),
        front_sprite(bounds["left"], rects["left"], lambda x, y: (
            3.64 - .35 * np.exp(-((x-274)/47)**2 - ((y-242)/64)**2))),
        front_sprite(bounds["legs"], rects["legs"], lambda x, y: (
            np.minimum(2.9, 1.43 * (-ray(x, y)[2]) / -ray(x, y)[1]))),
    ]

    u, v = grid(33, 27)
    x0, y0, x1, y1 = bounds["desktop"]
    x, y = x0 + (x1-x0)*u, y0 + (y1-y0)*v
    # The lap and the cups are higher than the cloth, while the chessboard
    # occupies its own registered surface above the tabletop.
    level = .865 + .055 * np.exp(-((x-367)/31)**2 - ((y-320)/13)**2)
    level += .049 * np.exp(-((x-251)/28)**2 - ((y-306)/10)**2)
    desktop = floor_level(x, y, level)
    dx, _, dz = ray(x, y)
    left_wall = (LEFT + .015) * (-dz) / np.minimum(dx, -.01)
    desktop = at_depth(x, y, np.minimum(np.minimum(4.0, left_wall), -desktop[...,2]))
    layers.append(mesh(3, desktop, uv(rects["desktop"], u, v)))
    layers.append(board_layer)

    def right_player(x, y):
        # Body and front foot share the chair's 3D placement, with the
        # painted backrest curving away behind the player's shoulder.
        depth = 2.98 + .20 * np.exp(-((x-532)/30)**2 - ((y-317)/116)**2)
        return np.minimum(depth, EYE * -ray(x, y)[2] / np.maximum(.03, -ray(x, y)[1]))

    def cloth(x, y):
        return 2.10 + .16*np.sin(np.pi*np.clip((y-356)/145, 0, 1)) + .07*(x-302)/180

    layers += [
        front_sprite(bounds["right"], rects["right"], right_player),
        front_sprite(bounds["cloth"], rects["cloth"], cloth),
    ]
    return layers


def build():
    SOURCE.update({name: Image.open(ART / f"chess-room-{name}.webp").convert("RGB")
                   for name in ("front", "window", "sideboard", "stove")})
    plaster = crop(SOURCE["front"], (438, 15, 612, 148))
    board_layer, anchor = board()
    layers = surfaces(plaster) + walls(plaster) + props() + people(board_layer)
    camera = dict(hFov=np.degrees(2*np.arctan(CX/FOCAL)), tilt=np.degrees(TILT),
                  yawMax=180, pitchDown=82, pitchUp=78)
    save(RES / "files" / "museum_chess_room.bin", camera, ROUTE, texture_batches(layers) + [anchor])


SOURCE = {}

if __name__ == "__main__":
    build()
