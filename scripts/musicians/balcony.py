"""Pack the eight painted balcony listener groups into the courtyard atlas."""
import argparse
from pathlib import Path

from PIL import Image, ImageChops, ImageFilter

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


def build(input_path, output_path):
    with Image.open(input_path) as image:
        source_cell = image.width // COLUMNS
        expected_size = (COLUMNS * source_cell, ROWS * source_cell)
        if image.size != expected_size or "A" not in image.getbands():
            raise ValueError("Expected a transparent 4 × 2 study with square cells")
        source = image.convert("RGBA")

    atlas = Image.new("RGBA", (COLUMNS * CELL_SIZE, ROWS * CELL_HEIGHT))
    art_size = CELL_SIZE - 2 * PADDING
    for row in range(ROWS):
        for column in range(COLUMNS):
            left, top = column * source_cell, row * source_cell
            art = source.crop((left, top, left + source_cell, top + source_cell))
            bounds = art.getchannel("A").getbbox()
            if bounds is None:
                raise ValueError(f"Empty listener group in row {row + 1}, column {column + 1}")
            art = art.crop(bounds)
            art.thumbnail((art_size, art_size), Image.Resampling.LANCZOS)
            x = (CELL_SIZE - art.width) // 2
            contact = CONTACT_ROWS[row * COLUMNS + column]
            y = CELL_SIZE - PADDING - art.height + LEDGE_ROW - contact
            cell = ledge_shadow(art, x, y)
            cell.alpha_composite(art, (x, y))
            atlas.paste(cell, (column * CELL_SIZE, row * CELL_HEIGHT))
    atlas.save(output_path, lossless=True, method=6)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", nargs="?", type=Path, default=Path(__file__).with_name("balcony-study.webp"),
                        help="Transparent listener study in atlas order")
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()
    build(args.input, args.output)
