"""Separate the nearer player's watch arm and the cloth and knee beneath it."""

import numpy as np
from PIL import Image, ImageDraw, ImageFilter


# Native Lavery coordinates, shared with ChessReplyHand. Leave space around the
# contour so texture filtering samples transparency on all sides of the mesh.
CROP = (1378, 578, 1558, 1074)
OUTLINE = (
    (1395, 608), (1405, 598), (1417, 592), (1431, 589), (1440, 591),
    (1450, 600), (1458, 614), (1465, 633), (1473, 651), (1484, 671),
    (1490, 685), (1500, 700), (1506, 714), (1515, 729), (1519, 741),
    (1525, 756), (1531, 773), (1536, 790), (1538, 808), (1538, 832),
    (1540, 850), (1542, 880), (1543, 907), (1544, 929), (1547, 946),
    (1545, 959), (1546, 975), (1544, 988), (1541, 1001), (1534, 1019),
    (1532, 1034), (1529, 1046), (1525, 1051), (1522, 1048), (1521, 1038),
    (1522, 1022), (1522, 1016), (1518, 1027), (1514, 1041), (1513, 1054),
    (1510, 1059), (1504, 1060), (1501, 1055), (1500, 1044), (1502, 1029),
    (1505, 1013), (1501, 1019), (1497, 1034), (1496, 1048), (1497, 1058),
    (1493, 1062), (1488, 1060), (1484, 1054), (1482, 1040), (1483, 1024),
    (1487, 1007), (1484, 1009), (1478, 1022), (1474, 1036), (1474, 1048),
    (1476, 1055), (1471, 1059), (1465, 1056), (1462, 1047), (1461, 1033),
    (1462, 1018), (1466, 1002), (1474, 983), (1478, 979), (1468, 978),
    (1467, 972), (1471, 967), (1480, 962), (1493, 955), (1498, 951),
    (1496, 940), (1496, 927), (1494, 907), (1491, 888), (1487, 866),
    (1484, 847), (1480, 827), (1478, 807), (1476, 785), (1473, 774),
    (1466, 762), (1458, 750), (1448, 737), (1436, 719), (1426, 701),
    (1417, 689), (1406, 678), (1398, 668), (1391, 654), (1388, 640),
    (1388, 630), (1390, 621),
)


def arm_atlas(source):
    scale = np.asarray(source.size) / (1920, 1228)
    left, top, right, bottom = np.rint(np.asarray(CROP) * np.tile(scale, 2)).astype(int)
    width, height = right - left, bottom - top
    mask = Image.new("L", (width * 4, height * 4))
    polygon = (np.asarray(OUTLINE) * scale - (left, top)) * 4
    ImageDraw.Draw(mask).polygon([tuple(p) for p in polygon], fill=255)
    mask = mask.resize((width, height), Image.Resampling.LANCZOS)
    arm = source.crop((left, top, right, bottom)).convert("RGBA")
    arm.putalpha(mask)

    # Reflect neighbouring brushwork inward from both banks of each scanline.
    # This continues the hem and the leg at their original heights beneath the
    # moving wrist. The patch is only composited while the arm is away.
    margin = max(2, round(4 * scale.min()))
    cover = mask.filter(ImageFilter.MaxFilter(2 * margin + 1))
    pigment = np.asarray(source)
    under = np.asarray(arm.convert("RGB")).copy()
    for y, row in enumerate(np.asarray(cover)):
        indices = np.flatnonzero(row > 8)
        if not indices.size:
            continue
        lo, hi = indices[0] - 1, indices[-1] + 1
        x = np.arange(lo + 1, hi)
        t = ((x - lo) / (hi - lo))[:, None]
        weight = t * t * (3 - 2 * t)
        row = pigment[top + y]
        under[y, x] = np.rint(row[left + 2 * lo - x] * (1 - weight) +
                              row[left + 2 * hi - x] * weight)
    patch = Image.fromarray(under).convert("RGBA")
    patch.putalpha(cover.filter(ImageFilter.GaussianBlur(.75 * scale.min())))
    atlas = Image.new("RGBA", (width * 2, height))
    atlas.paste(arm, (0, 0))
    atlas.paste(patch, (width, 0))
    return atlas
