"""Extract the four balcony spectators and their near forearms from the courtyard study."""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter

DRAWABLES = Path(__file__).resolve().parents[2] / "shared/src/commonMain/composeResources/drawable"
# Each 100 × 90 column holds the torso patch, with its registered arm directly below.
# Coordinates are in the original study. The rail height and sample column restore the
# few pixels of wood uncovered when the painted fingers lift off the handrail.
SPECTATORS = [
    ((373, 153), 225, 464, [
        (399, 216), (405, 215), (413, 217), (424, 215), (432, 214),
        (439, 215), (442, 217), (438, 219), (431, 219), (421, 221),
        (415, 224), (410, 225), (404, 223), (398, 222),
    ]),
    ((586, 157), 226, 677, [
        (654, 214), (659, 216), (661, 221), (659, 225), (648, 226),
        (637, 224), (632, 223), (624, 225), (617, 226), (616, 224),
        (622, 220), (632, 216), (641, 217),
    ]),
    ((760, 157), 226, 856, [
        (838, 216), (840, 222), (837, 225), (827, 226), (818, 224),
        (810, 223), (805, 226), (801, 228), (798, 227), (799, 222),
        (802, 218), (807, 216), (817, 217), (824, 218), (831, 216),
    ]),
    ((952, 161), 228, 1050, [
        (1020, 218), (1025, 220), (1025, 224), (1021, 228), (1012, 230),
        (1005, 229), (998, 226), (991, 227), (988, 226), (990, 223),
        (998, 220), (1006, 221), (1013, 219),
    ]),
]


def build():
    source = Image.open(Path(__file__).resolve().parents[1] / "museum/art/musicians_courtyard.jpg").convert("RGB")
    atlas = Image.new("RGBA", (400, 180))
    for index, ((x, y), rail, rail_sample, outline) in enumerate(SPECTATORS):
        box = (x, y, x + 100, y + 90)
        body = source.crop(box)
        mask = Image.new("L", (400, 360))
        ImageDraw.Draw(mask).polygon([((u - x) * 4, (v - y) * 4) for u, v in outline], fill=255)
        mask = mask.resize(body.size, Image.Resampling.LANCZOS)
        arm = body.convert("RGBA")
        arm.putalpha(mask)
        # Continue the sleeve and bodice down behind the arm, and the rail across
        # behind the fingers. At rest the extracted arm covers this reconstruction.
        repair = body.copy()
        cover = mask.filter(ImageFilter.MaxFilter(3))
        for u in range(body.width):
            band = cover.crop((u, 0, u + 1, body.height)).getbbox()
            if band:
                for v in range(band[1], band[3]):
                    color = (body.getpixel((u, max(0, band[1] - 1))) if y + v < rail
                             else source.getpixel((rail_sample + u % 4, y + v)))
                    repair.putpixel((u, v), color)
        # Diffuse the surrounding fabric colours across the narrow repair without
        # bleeding the dark wood into the hem of a sleeve.
        cloth = cover.copy()
        ImageDraw.Draw(cloth).rectangle((0, rail - y, body.width, body.height), fill=0)
        for _ in range(20):
            repair.paste(repair.filter(ImageFilter.SMOOTH_MORE), mask=cloth)
        body.paste(repair, mask=cover)
        atlas.paste(body, (index * 100, 0))
        atlas.paste(arm, (index * 100, 90))
    atlas.save(DRAWABLES / "musicians_balcony.webp", lossless=True, method=6)


if __name__ == "__main__":
    build()
