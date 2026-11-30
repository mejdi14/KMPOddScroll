"""Separate the left chess player's reaching arm, seated torso and the rug beneath."""

import numpy as np
from PIL import Image, ImageDraw, ImageFilter


# Three panels in native Lavery coordinates, shared with ChessReplyHand.
CROP = (180, 228, 766, 924)
# Follow the sleeve from the top of the shoulder to the cuff, then trace the
# thumb and the two visible fingertips separately along the red carpet.
SLEEVE = (
    (430, 423), (441, 420), (452, 425), (462, 437), (469, 452),
    (472, 470), (474, 492), (472, 519), (470, 538), (464, 559),
    (461, 582), (454, 609), (449, 634), (444, 655), (437, 675),
    (433, 694), (430, 714), (427, 733), (423, 749), (414, 759),
    (411, 778), (407, 796), (401, 811), (396, 824), (385, 846),
    (377, 860), (369, 867), (366, 878), (361, 886), (359, 895),
    (350, 899), (335, 901), (314, 902), (298, 904), (279, 909),
    (269, 910), (265, 907), (268, 900), (276, 892), (266, 895),
    (252, 902), (235, 906), (216, 910), (209, 909), (209, 906),
    (215, 902), (225, 896), (215, 900), (204, 904), (197, 904),
    (195, 901), (201, 896), (216, 886), (228, 871), (235, 865),
    (246, 864), (272, 865), (295, 866), (318, 865), (322, 862),
    (326, 852), (329, 849), (322, 848), (317, 841), (319, 830),
    (325, 818), (329, 802), (333, 782), (340, 764), (344, 742),
    (347, 714), (350, 684), (352, 652), (355, 624), (359, 595),
    (361, 564), (363, 536), (365, 508), (371, 484), (381, 463),
    (395, 447), (413, 434),
)
# The bottom edge crosses the skirt below the waist, where the mesh is fixed.
# The traced back underneath the sleeve meets the visible back at the armpit.
BODICE = (
    (438, 421), (441, 410), (444, 398), (437, 394), (430, 387),
    (423, 377), (420, 365), (420, 348), (423, 337), (432, 327), (440, 307), (450, 280), (465, 258),
    (484, 247), (502, 241), (523, 240), (543, 242), (559, 250),
    (573, 264), (584, 283), (591, 305), (595, 333), (594, 357),
    (599, 377), (596, 388), (582, 391), (582, 409), (588, 429),
    (593, 451), (596, 473), (605, 497), (617, 516), (629, 537),
    (636, 556), (642, 578), (650, 596), (659, 613), (669, 631),
    (670, 641), (663, 650), (652, 656), (666, 659), (690, 661),
    (702, 665), (706, 675), (717, 675), (725, 688), (743, 693),
    (758, 696), (758, 788), (522, 788), (512, 774), (500, 760),
    (484, 745), (470, 730), (457, 714), (445, 691), (435, 675),
    (426, 651), (417, 618), (407, 575), (401, 530), (402, 480),
    (411, 445), (426, 427),
)


def floor_patch(source, box, scale, sleeve, bodice, shadow):
    left, top, right, bottom = box
    y, x = np.mgrid[top:bottom, left:right] / scale[::-1, None, None]
    original = np.asarray(source)[top:bottom, left:right]

    margin = max(1, round(5 * scale.min()))

    def expand(mask):
        return np.asarray(mask.filter(ImageFilter.MaxFilter(2 * margin + 1)))

    # The bottom of the skirt stays on the carpet. Feather the restoration into
    # that fixed cloth along the same diagonal waist folds as the body mesh.
    waist = y + .36 * (x - 568)
    arm_edge, body_edge, shadow_edge = map(expand, (sleeve, bodice, shadow))
    cover = np.maximum.reduce((arm_edge, shadow_edge, body_edge * np.clip((773 - waist) / 28, 0, 1)))
    known = (np.maximum.reduce((arm_edge, body_edge, shadow_edge)) == 0)
    known &= ~((y >= 680) & (x > 433 + .45 * (y - 680)))

    # Estimate the colours of the exposed floor along the bands of carpet.
    # Then quilt actual neighbouring brushstrokes across that colour guide.
    # Compare overlapping patches against both the guide and the paint at
    # the boundary, so the pattern continues across the old silhouette.
    guide = original.copy()
    for row, valid in zip(guide, known):
        bank, missing = np.flatnonzero(valid), np.flatnonzero(~valid)
        if bank.size and missing.size:
            for channel in range(3):
                row[missing, channel] = np.interp(missing, bank, row[bank, channel])
    guide = np.asarray(Image.fromarray(guide).filter(ImageFilter.GaussianBlur(5 * scale.min())))
    radius = max(4, round(19 * scale.min()))
    stride = max(1, radius // 5)
    dy, dx = np.mgrid[-radius:radius + 1:stride, -radius:radius + 1:stride]
    donors = known & ~((x < 251) & (y > 507) & (y < 744))
    donors = Image.fromarray(np.uint8(donors) * 255).filter(ImageFilter.MinFilter(2 * radius + 1))
    cy, cx = np.nonzero(np.asarray(donors)[radius:-radius:stride, radius:-radius:stride])
    cy, cx = cy * stride + radius, cx * stride + radius
    samples = original[cy[:, None, None] + dy, cx[:, None, None] + dx].astype(np.float32)

    def patterned_rug(sx, sy):
        return ((sx > 158 + 1.64 * (435 - sy)) & (sx < 598 + .93 * (435 - sy)) &
                (sy < 429))

    donor_pattern = patterned_rug((left + cx) / scale[0], (top + cy) / scale[1])
    sample_mean = samples.mean(axis=(1, 2))
    sample_contrast = samples.std(axis=(1, 2)).mean(axis=1)
    axis = abs(np.arange(-radius, radius + 1))
    feather = np.clip((radius - np.maximum(axis[:, None], axis)) / (radius * .48), 0, 1)
    # Pad the working crop so the same brush can cover its boundary.
    painted = np.pad(np.where(known[:, :, None], original, guide).astype(float),
                     ((radius, radius), (radius, radius), (0, 0)), mode="edge")
    needed = np.pad(cover > 0, radius, mode="edge")
    for py in range(radius, painted.shape[0], radius):
        for px in range(radius, painted.shape[1], radius):
            window = np.s_[py-radius:py+radius+1, px-radius:px+radius+1]
            target = painted[window]
            h, w = target.shape[:2]
            if not needed[window].any():
                continue
            # Stay in the same horizontal band of floor whenever possible.
            native_y = (top + py - radius) / scale[1]
            native_x = (left + px - radius) / scale[0]
            distance_y = abs(cy - (py - radius)) / scale[1]
            band = distance_y <= (8 if 426 < native_y < 739 else 70)
            on_pattern = patterned_rug(native_x, native_y)
            same_rug = donor_pattern == on_pattern
            local = band & same_rug
            if on_pattern:
                motif = same_rug & (sample_contrast > 15)
                if motif.any():
                    local = motif & (distance_y <= distance_y[motif].min() + 65)
            if not local.any():
                local = distance_y <= distance_y.min() + 12
            wanted = target[::stride, ::stride].astype(np.float32)
            colour = np.mean((sample_mean[local] - wanted.mean(axis=(0, 1))) ** 2, axis=1)
            detail = np.mean((samples[local, :wanted.shape[0], :wanted.shape[1]] - wanted) ** 2, axis=(1, 2, 3))
            choice = np.flatnonzero(local)[np.argmin(colour + .28 * detail + .02 * distance_y[local] ** 2)]
            sy, sx = cy[choice] - radius, cx[choice] - radius
            target += (original[sy:sy+h, sx:sx+w] - target) * feather[:h, :w, None]

    patch = Image.fromarray(np.uint8(np.rint(painted[radius:-radius, radius:-radius])))
    patch.putalpha(Image.fromarray(np.uint8(cover)).filter(ImageFilter.GaussianBlur(2 * scale.min())))
    return patch


def arm_atlas(source):
    scale = np.asarray(source.size) / (1920, 1228)
    left, top, right, bottom = np.rint(np.asarray(CROP) * np.tile(scale, 2)).astype(int)
    size = (right - left, bottom - top)
    original = source.crop((left, top, right, bottom))

    def trace(outline):
        mask = Image.new("L", (size[0] * 4, size[1] * 4))
        points = (np.asarray(outline) * scale - (left, top)) * 4
        ImageDraw.Draw(mask).polygon([tuple(point) for point in points], fill=255)
        return mask.resize(size, Image.Resampling.LANCZOS)

    sleeve, bodice = trace(SLEEVE), trace(BODICE)
    arm = original.convert("RGBA")
    arm.putalpha(sleeve)

    # At the seam the dress and the sleeve share the same painted fabric.
    body = original.convert("RGBA")
    body.putalpha(bodice)
    shadow = trace(((195, 904), (322, 872), (359, 880), (366, 890), (410, 893),
                    (454, 899), (405, 904), (350, 907), (282, 915), (215, 915)))
    patch = floor_patch(source, (left, top, right, bottom), scale, sleeve, bodice, shadow)
    atlas = Image.new("RGBA", (size[0] * 3, size[1]))
    for i, layer in enumerate((patch, body, arm)):
        atlas.paste(layer, (size[0] * i, 0))
    return atlas
