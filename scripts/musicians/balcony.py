"""Pack the painted balcony listener groups into the courtyard atlas."""
import argparse
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "shared/src/commonMain/composeResources/drawable/musicians_balcony.webp"
COLUMNS = 4
ROWS = 2
CELL_SIZE = 448
CELL_HEIGHT = 512
PADDING = 10
LEDGE_ROW = 416
# The painted rail contact in each group under the original bottom alignment.
CONTACT_ROWS = (397, 350, 402, 373, 362, 412, 366, 380)
WAVES = Path(__file__).with_name("balcony-waves.webp")
# Atlas slot, sheet crop, rail contact in sheet pixels, and original silhouette width.
WAVE_GROUPS = (
    (0, (0, 0, 586, 700), 567, 406),      # Family
    (2, (586, 0, 1173, 700), 565, 426),   # Friends
    (7, (579, 700, 1173, 1341), 1198, 426),  # Couple
)
# Polygons in registered cell pixels. Each ends a few pixels inside the cuff.
# The last value is the start of the overlap retained underneath the sprite.
FOREARMS = (
    (((363, 222), (426, 222), (429, 283), (414, 305), (420, 334), (418, 351),
      (412, 363), (403, 368), (393, 364), (383, 354), (379, 337), (384, 318),
      (381, 300), (366, 288), (363, 269)), 357),
    (((319, 105), (414, 105), (414, 173), (397, 202), (394, 212), (397, 225),
      (397, 235), (386, 240), (375, 238), (362, 232), (353, 223), (349, 213),
      (347, 200), (331, 190), (318, 176)), 230),
    (((355, 191), (420, 191), (421, 250), (400, 263), (396, 276), (404, 296),
      (410, 311), (413, 324), (408, 337), (398, 347), (391, 349), (383, 340),
      (380, 329), (380, 314), (379, 298), (377, 284), (373, 274), (370, 265),
      (365, 258), (361, 248), (353, 230)), 339),
)
SPRITE_GUTTER = 3


def ledge_shadow(art, x, y):
    shadow_alpha = Image.new("L", (CELL_SIZE, CELL_HEIGHT))
    shadow_alpha.paste(art.getchannel("A"), (x + 3, y + 4))
    shadow_alpha = shadow_alpha.filter(ImageFilter.GaussianBlur(2))

    taper = Image.new("L", (1, CELL_HEIGHT))
    taper.putdata([
        round(52 * max(0, 1 - (row - LEDGE_ROW) / 48))
        if row >= LEDGE_ROW else 0
        for row in range(CELL_HEIGHT)
    ])
    shadow = Image.new("RGBA", shadow_alpha.size, (53, 41, 32))
    shadow.putalpha(ImageChops.multiply(shadow_alpha, taper.resize(shadow_alpha.size)))
    return shadow


def wave_groups(input_path):
    with Image.open(input_path) as image:
        if image.size != (1173, 1341) or "A" not in image.getbands():
            raise ValueError("Expected the transparent four-group wave study")
        source = image.convert("RGBA")

    groups = {}
    # Ignore stray low-alpha sheet pixels, including the fringe along the split
    # between the Trio and Couple. Keep the same rail registration after resizing.
    visible_alpha = [0 if alpha <= 16 else alpha for alpha in range(256)]
    for slot, crop, rail, width in WAVE_GROUPS:
        art = source.crop(crop)
        alpha = art.getchannel("A").point(visible_alpha)
        bounds = alpha.getbbox()
        if bounds is None:
            raise ValueError(f"Empty waving group in atlas slot {slot}")
        art.putalpha(alpha)
        art = art.crop(bounds)
        height = round(art.height * width / art.width)
        contact = round((rail - crop[1] - bounds[1]) * height / art.height)
        groups[slot] = (art.resize((width, height), Image.Resampling.LANCZOS), LEDGE_ROW - contact)
    return groups


def split_forearm(cell, outline, overlap_row):
    supersample = 4
    mask = Image.new("L", (CELL_SIZE * supersample, CELL_HEIGHT * supersample))
    ImageDraw.Draw(mask).polygon(
        [(x * supersample, y * supersample) for x, y in outline], fill=255,
    )
    mask = mask.resize(cell.size, Image.Resampling.BOX)
    original_alpha = cell.getchannel("A")
    arm_alpha = ImageChops.multiply(original_alpha, mask)
    bounds = arm_alpha.getbbox()
    arm = cell.crop(bounds)
    arm.putalpha(arm_alpha.crop(bounds))

    # Solve for the backing alpha so the two layers reproduce the source
    # coverage at rest. Keep opaque cuff pixels underneath the base of the arm.
    body_alpha = original_alpha.load()
    foreground_alpha = arm_alpha.load()
    left, top, right, bottom = bounds
    for y in range(top, bottom):
        for x in range(left, right):
            coverage = body_alpha[x, y]
            if y >= overlap_row and coverage == 255:
                continue
            foreground = foreground_alpha[x, y]
            body_alpha[x, y] = (
                round(255 * (coverage - foreground) / (255 - foreground))
                if foreground < 255 else 0
            )
    cell.putalpha(original_alpha)
    return arm


def flower_groups():
    # The raised hand crosses the other woman's fingertips in x, but not in y.
    with Image.open(Path(__file__).with_name("balcony-flowers.webp")) as image:
        sheet = image.convert("RGBA")
    rose = sheet.crop((0, 0, 960, 787))
    rose.paste((0, 0, 0, 0), (840, 450, 960, 787))
    blue = sheet.crop((870, 0, 1920, 787))
    blue.paste((0, 0, 0, 0), (0, 0, 100, 450))
    groups = {}
    for slot, art in ((1, rose), (4, blue)):
        art.putalpha(art.getchannel("A").point(lambda a: a if a > 16 else 0))
        art = art.crop(art.getbbox())
        art.thumbnail((CELL_SIZE - 2 * PADDING, LEDGE_ROW), Image.Resampling.LANCZOS)
        groups[slot] = (art, LEDGE_ROW - art.height)
    return groups


def pickup_parts(rose):
    # Separate the raised forearm at the cuff. Retain a short overlap at the
    # sleeve opening so the turning arm can pass in front of the dress.
    mask = Image.new("L", rose.size)
    ImageDraw.Draw(mask).polygon([
        (288, 144), (446, 144), (446, 247), (340, 247), (331, 267),
        (311, 299), (304, 282), (301, 255), (304, 237), (288, 230),
    ], fill=255)
    raised = rose.copy()
    raised.putalpha(ImageChops.multiply(rose.getchannel("A"), mask))
    mask.paste(0, (0, 258, CELL_SIZE, CELL_HEIGHT))
    rose.putalpha(ImageChops.subtract(rose.getchannel("A"), mask))

    with Image.open(Path(__file__).with_name("balcony-pickup.webp")) as image:
        sheet = image.convert("RGBA")
    sheet.putalpha(sheet.getchannel("A").point(lambda a: a if a > 24 else 0))

    def part(box, size):
        return sheet.crop(box).resize(size, Image.Resampling.LANCZOS)

    # Four registered arm views in the unused central bay's atlas cell.
    views = Image.new("RGBA", rose.size)
    views.paste(part((47, 191, 626, 444), (196, 86)), (4, 4))
    views.paste(part((686, 78, 1204, 496), (164, 132)), (228, 4))
    # Blend the ends into the skin retained inside the cuff as the palm turns.
    def soften_base(arm, start, end):
        fade = Image.new("L", (1, arm.height))
        fade.putdata([round(255 * min(1, max(0, (end - y) / (end - start))))
                      for y in range(arm.height)])
        arm.putalpha(ImageChops.multiply(arm.getchannel("A"), fade.resize(arm.size)))
        return arm

    front = part((192, 566, 441, 1123), (60, 134))
    views.paste(soften_base(front, 109, 125), (4, 260))
    views.paste(soften_base(raised.crop((292, 144, 448, 302)), 122, 151), (228, 260))
    basket = part((739, 708, 1148, 996), (104, 73))
    return views, basket


def build(input_path, output_path, waves_path=WAVES):
    with Image.open(input_path) as image:
        source_cell = image.width // COLUMNS
        expected_size = (COLUMNS * source_cell, ROWS * source_cell)
        if image.size != expected_size or "A" not in image.getbands():
            raise ValueError("Expected a transparent 4 × 2 study with square cells")
        source = image.convert("RGBA")

    waves = wave_groups(waves_path)
    flowers = flower_groups()
    bodies = Image.new("RGBA", (COLUMNS * CELL_SIZE, ROWS * CELL_HEIGHT))
    arms = []
    art_size = CELL_SIZE - 2 * PADDING
    for row in range(ROWS):
        for column in range(COLUMNS):
            slot = row * COLUMNS + column
            if slot == 5:  # Leave the central bay above the musicians open.
                continue
            if slot in waves:
                art, y = waves[slot]
            elif slot in flowers:
                art, y = flowers[slot]
            else:
                left, top = column * source_cell, row * source_cell
                art = source.crop((left, top, left + source_cell, top + source_cell))
                bounds = art.getchannel("A").getbbox()
                if bounds is None:
                    raise ValueError(f"Empty listener group in row {row + 1}, column {column + 1}")
                art = art.crop(bounds)
                art.thumbnail((art_size, art_size), Image.Resampling.LANCZOS)
                y = CELL_SIZE - PADDING - art.height + LEDGE_ROW - CONTACT_ROWS[slot]
            x = (CELL_SIZE - art.width) // 2
            cell = Image.new("RGBA", (CELL_SIZE, CELL_HEIGHT))
            cell.paste(art, (x, y))
            if slot == 1:
                views, basket = pickup_parts(cell)
            if slot in waves:
                arms.append(split_forearm(cell, *FOREARMS[len(arms)]))
            shadow = ledge_shadow(cell, 0, 0)
            shadow.alpha_composite(cell)
            bodies.paste(shadow, (column * CELL_SIZE, row * CELL_HEIGHT))

    strip_height = max(arm.height for arm in arms) + 2 * SPRITE_GUTTER
    atlas = Image.new("RGBA", (bodies.width, bodies.height + strip_height))
    atlas.paste(bodies)
    atlas.paste(views, (CELL_SIZE, CELL_HEIGHT))
    atlas.paste(basket, (3 * CELL_SIZE + SPRITE_GUTTER, bodies.height + SPRITE_GUTTER))
    for column, arm in enumerate(arms):
        atlas.paste(arm, (column * CELL_SIZE + SPRITE_GUTTER, bodies.height + SPRITE_GUTTER))
    atlas.save(output_path, lossless=True, method=6)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", nargs="?", type=Path, default=Path(__file__).with_name("balcony-study.webp"),
                        help="Transparent listener study in atlas order")
    parser.add_argument("--waves", type=Path, default=WAVES, help="Transparent four-group wave study")
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()
    build(args.input, args.output, args.waves)
