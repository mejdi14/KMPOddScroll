"""Prepare the eight generated balcony listener groups for the courtyard rig."""
import argparse
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "shared/src/commonMain/composeResources/drawable/musicians_balcony.webp"
SOURCE_SIZE = (1774, 887)
CELL_SIZE = 448
PADDING = 10
# Each crop follows the gap between the painted groups. Its seed is inside the
# opaque silhouette and keeps stray fragments out of the crop.
GROUPS = (
    ((0, 0, 449, 456), (190, 130)),
    ((449, 0, 882, 456), (700, 125)),
    ((882, 0, 1351, 456), (1060, 172)),
    ((1351, 0, 1774, 456), (1580, 139)),
    ((0, 456, 435, 887), (251, 584)),
    ((435, 456, 906, 887), (676, 651)),
    ((906, 456, 1319, 887), (1096, 585)),
    ((1319, 456, 1774, 887), (1491, 649)),
)
# The petal tips touch the fingers. Trace the edge of the hand and, on the lower
# thrower, the fabric edge beside the falling petals.
PETAL_ERASURES = {
    1: (
        ((796, 286), (815, 287), (822, 287), (828, 285), (835, 286),
         (839, 282), (845, 281), (852, 278), (864, 270), (879, 278),
         (879, 315), (800, 315)),
    ),
    4: (
        ((307, 777), (312, 775), (319, 777), (321, 773), (326, 770),
         (332, 770), (340, 768), (348, 777), (348, 806), (323, 813),
         (309, 805), (300, 799), (305, 791)),
        ((295, 802), (297, 815), (293, 828), (289, 836), (293, 845),
         (302, 852), (310, 863), (323, 880), (328, 886), (408, 886), (408, 801)),
    ),
}


def stencil(size, origin, polygon):
    scale = 4
    mask = Image.new("L", (size[0] * scale, size[1] * scale))
    ImageDraw.Draw(mask).polygon(
        [((x - origin[0]) * scale, (y - origin[1]) * scale) for x, y in polygon],
        fill=255,
    )
    return mask.resize(size, Image.Resampling.LANCZOS)


def isolate(source, index, bounds, seed):
    left, top, _, _ = bounds
    art = source.crop(bounds)
    alpha = art.getchannel("A")
    for polygon in PETAL_ERASURES.get(index, ()):
        alpha = ImageChops.subtract(alpha, stencil(art.size, (left, top), polygon))
    if index == 1:
        mask = stencil(art.size, (left, top), (
            (824, 286), (830, 281), (839, 280), (847, 274), (852, 274),
            (856, 286), (845, 291), (828, 292),
        )).filter(ImageFilter.GaussianBlur(2))
        art.paste(ImageChops.offset(art, 1, 8), mask=mask)
    if index == 4:
        # A pink spot is painted directly over opaque blue fabric. Clone from
        # beside it, keeping the transparency of the traced sleeve edge.
        mask = stencil(art.size, (left, top), (
            (267, 815), (275, 811), (284, 814), (293, 821), (294, 831),
            (286, 836), (277, 833), (268, 829), (262, 822),
        )).filter(ImageFilter.GaussianBlur(2))
        art.paste(ImageChops.offset(art, 27, 0), mask=mask)
        mask = stencil(art.size, (left, top), (
            (318, 753), (323, 751), (327, 756), (327, 763),
            (323, 772), (317, 775), (315, 767),
        )).filter(ImageFilter.GaussianBlur(2))
        art.paste(ImageChops.offset(art, 2, 12), mask=mask)

    connected = alpha.point(lambda opacity: 255 if opacity >= 24 else 0)
    ImageDraw.floodfill(connected, (seed[0] - left, seed[1] - top), 128)
    silhouette = connected.point(lambda value: 255 if value == 128 else 0)
    # Keep the antialiased rim from the original transparent painting.
    alpha = ImageChops.multiply(alpha, silhouette.filter(ImageFilter.MaxFilter(3)))
    art.putalpha(alpha)
    return art.crop(alpha.getbbox())


def build(input_path, output_path):
    with Image.open(input_path) as image:
        if image.size != SOURCE_SIZE or "A" not in image.getbands():
            raise ValueError("Expected the registered 1774 × 887 transparent listener sheet")
        source = image.convert("RGBA")

    sheet = Image.new("RGBA", (4 * CELL_SIZE, 2 * CELL_SIZE))
    for index, (bounds, seed) in enumerate(GROUPS):
        art = isolate(source, index, bounds, seed)
        art.thumbnail((CELL_SIZE - 2 * PADDING, CELL_SIZE - 2 * PADDING),
                      Image.Resampling.LANCZOS)
        x = index % 4 * CELL_SIZE + (CELL_SIZE - art.width) // 2
        y = (index // 4 + 1) * CELL_SIZE - PADDING - art.height
        sheet.paste(art, (x, y))
    sheet.save(output_path, lossless=True, method=6)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("input", nargs="?", type=Path, default=Path(__file__).with_name("balcony-study.webp"),
                        help="Original transparent listener study")
    parser.add_argument("--output", type=Path, default=OUTPUT)
    args = parser.parse_args()
    build(args.input, args.output)
