"""Pack the eight painted balcony listener groups into the courtyard atlas."""
import argparse
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "shared/src/commonMain/composeResources/drawable/musicians_balcony.webp"
COLUMNS = 4
ROWS = 2
CELL_SIZE = 448
PADDING = 10


def build(input_path, output_path):
    with Image.open(input_path) as image:
        source_cell = image.width // COLUMNS
        expected_size = (COLUMNS * source_cell, ROWS * source_cell)
        if image.size != expected_size or "A" not in image.getbands():
            raise ValueError("Expected a transparent 4 × 2 study with square cells")
        source = image.convert("RGBA")

    atlas = Image.new("RGBA", (COLUMNS * CELL_SIZE, ROWS * CELL_SIZE))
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
            x = column * CELL_SIZE + (CELL_SIZE - art.width) // 2
            y = (row + 1) * CELL_SIZE - PADDING - art.height
            atlas.paste(art, (x, y))
    atlas.save(output_path, lossless=True, method=6)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", nargs="?", type=Path, default=Path(__file__).with_name("balcony-study.webp"),
                        help="Transparent listener study in atlas order")
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()
    build(args.input, args.output)
