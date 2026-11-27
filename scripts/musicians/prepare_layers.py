"""Trace the three articulated details and restore the paint underneath them."""

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

SIZE = (768, 1120)
PICK = (
    (114, 529), (116, 521), (120, 513), (125, 508), (133, 509),
    (142, 508), (153, 505), (163, 507), (169, 509), (168, 502),
    (166, 497), (168, 498), (172, 506), (173, 510), (177, 513),
    (176, 518), (184, 518), (189, 520), (186, 523), (174, 526),
    (184, 525), (188, 527), (185, 530), (175, 532), (171, 533),
    (177, 536), (179, 540), (174, 541), (161, 539), (150, 535),
    (139, 532), (135, 536), (129, 541), (126, 549), (121, 549),
    (118, 544), (116, 537),
)
FRET = (
    (437, 380), (445, 376), (455, 373), (466, 367), (474, 362),
    (484, 356), (490, 353), (491, 349), (487, 348), (486, 345),
    (488, 342), (493, 342), (500, 346), (502, 349), (503, 346),
    (499, 342), (499, 338), (503, 337), (509, 341), (508, 335),
    (509, 331), (512, 331), (515, 337), (516, 344), (511, 352),
    (509, 356), (505, 357), (504, 360), (500, 362), (497, 362),
    (497, 365), (493, 369), (483, 371), (473, 373), (468, 377),
    (465, 381), (466, 385), (469, 389), (468, 392), (471, 397),
    (470, 401), (475, 404), (473, 406), (478, 410), (475, 412),
    (471, 411), (474, 417), (472, 421), (471, 426), (468, 429),
    (465, 427), (463, 432), (462, 437), (458, 439), (450, 439),
    (445, 432), (443, 420), (441, 408), (439, 398), (435, 389),
)
THUMB = (
    (472, 352), (479, 344), (488, 339), (497, 337), (499, 339),
    (495, 341), (490, 342), (482, 347), (477, 351),
)
DRUM = (
    (237, 838), (239, 831), (243, 826), (253, 822), (260, 820),
    (267, 811), (280, 799), (290, 792), (293, 782), (298, 775),
    (305, 771), (313, 772), (320, 775), (324, 781), (330, 778),
    (340, 777), (352, 780), (357, 777), (361, 779), (365, 786),
    (371, 786), (375, 786), (375, 797), (373, 807), (373, 816),
    (375, 825), (380, 831), (384, 837), (387, 845), (387, 853),
    (383, 860), (378, 865), (372, 869), (369, 881), (364, 898),
    (356, 913), (352, 921), (355, 929), (353, 938), (349, 943),
    (342, 946), (334, 947), (325, 945), (319, 942), (305, 944),
    (292, 943), (280, 940), (269, 933), (261, 933), (253, 929),
    (246, 921), (243, 913), (243, 905), (246, 899), (246, 889),
    (245, 875), (245, 862), (246, 853), (240, 848),
)


def trace(*contours):
    """Rasterize the outline at four times size, then antialias the edge."""
    scale = 4
    mask = Image.new("L", (SIZE[0] * scale, SIZE[1] * scale))
    draw = ImageDraw.Draw(mask)
    for points in contours:
        draw.polygon([(x * scale, y * scale) for x, y in points], fill=255)
    return mask.resize(SIZE, Image.Resampling.LANCZOS)


def to_image(values):
    return Image.fromarray(np.uint8(np.clip(np.round(values), 0, 255)))


def soft_band(value, width=1.0):
    """Ramp across a seam, yielding a broadcastable compositing weight."""
    return np.clip(value / width + 0.5, 0.0, 1.0)[..., None]


def mix(a, b, weight):
    return a + (b - a) * weight


class Portrait:
    def __init__(self, image):
        self.image = image
        self.rgb = np.asarray(image, dtype=np.float32)
        self.x, self.y = np.meshgrid(np.arange(SIZE[0]), np.arange(SIZE[1]))

    def sample(self, x, y):
        """Bilinear sample of an existing painted surface."""
        x = np.clip(x, 0, SIZE[0] - 2)
        y = np.clip(y, 0, SIZE[1] - 2)
        left, top = np.floor(x).astype(int), np.floor(y).astype(int)
        dx, dy = (x - left)[..., None], (y - top)[..., None]
        above = mix(self.rgb[top, left], self.rgb[top, left + 1], dx)
        below = mix(self.rgb[top + 1, left], self.rgb[top + 1, left + 1], dx)
        return mix(above, below, dy)

    def restore_pick(self):
        x, y = self.x, self.y
        north = self.sample(x + 55, y - 43)
        wood = north + np.array([-1, -2, -1])
        # Continue the three strings across the portion of board hidden by the pick.
        strings = y - (511.9 - (x - 170) * 0.48)
        for offset in (-0.8, 0.45, 1.7):
            wood -= (5.0 * np.exp(-((strings - offset) / 0.56) ** 2))[..., None]
        # Reconnect the left rim of the soundboard across the wrist.
        left_rim = 130.1 + 0.0145 * (y - 510) ** 2 + 0.003 * (y - 510)
        lower_rim = 558.1 - 0.0102 * (x - 192) ** 2
        edge = np.minimum(x - left_rim, lower_rim - y)
        sleeve = self.sample(x - 18, y + 28)
        dark_rim = mix(sleeve, [62, 37, 29], soft_band(edge + 2.0, 2.3))
        return mix(dark_rim, wood, soft_band(edge - 0.3, 1.5))

    def restore_fret(self):
        x, y = self.x, self.y
        background = self.sample(x + 56, y + 50)
        # Follow the existing neck axis to sample its shaded width and fret bands.
        ahead = self.sample(x + 48, y - 26.12)
        behind = self.sample(x - 56, y + 30.46)
        neck = mix(behind, ahead, soft_band(x - 480, 14))
        axis = 612 - 0.544 * x
        neck_weight = soft_band(5.4 - np.abs(y - axis), 1.4)
        # The robe edge under the forearm keeps the folds attached to the shoulder.
        sleeve = self.sample(x - 22, y + 7)
        sleeve_edge = np.interp(y.flatten(), [374, 387, 413, 440], [439, 443, 447, 455])
        under_neck = mix(background, sleeve, soft_band(sleeve_edge.reshape(SIZE[::-1]) - x, 5))
        return mix(under_neck, neck, neck_weight)

    def restore_drum(self):
        x, y = self.x, self.y
        # Draw fabric from the existing folds on each side of the instrument.
        # Squeeze the sample interval towards the center to preserve the surface
        # under each exposed edge during rotation.
        left_limit = np.interp(y.flatten(),
                               [770, 790, 807, 829, 840, 853, 878, 909, 924, 940],
                               [292, 279, 271, 238, 235, 239, 243, 242, 251, 276])
        right_limit = np.interp(y.flatten(),
                                [770, 784, 815, 844, 863, 878, 911, 936, 947],
                                [358, 376, 375, 390, 384, 373, 364, 356, 351])
        left_limit = left_limit.reshape(SIZE[::-1])
        right_limit = right_limit.reshape(SIZE[::-1])
        left = self.sample(left_limit - 1.5 - np.abs(x - left_limit) * 0.57, y - 2)
        right = self.sample(right_limit + 1.5 + np.abs(x - right_limit) * 0.67, y)
        # The motion can expose narrow strips of the robe, blue skirt, and rug.
        dress_seam = 367 - (y - 781) * 0.48
        fabrics = mix(left, right, soft_band(x - dress_seam, 5.5))
        rug = self.sample(378 + (x - 275) * 0.72, np.clip(949 + (y - 930) * 0.34, 949, 956))
        hem = 915.6 + np.clip(x - 241, 0, 85) * 0.36
        return mix(fabrics, rug, soft_band(y - hem, 6))


def build_layers(image):
    portrait = Portrait(image)
    base = image.copy()
    sprites = {}
    for name, contour, restore in (
        ("pick", (PICK,), portrait.restore_pick),
        ("fret", (FRET, THUMB), portrait.restore_fret),
        ("drum", (DRUM,), portrait.restore_drum),
    ):
        mask = trace(*contour)
        # Taper onto the stationary arm or sleeve at each attachment.
        if name == "pick":
            fade = (portrait.x - 115) / 9
        elif name == "fret":
            fade = np.minimum((portrait.x - 436) / 10, (423 - portrait.y) / 21)
        else:
            fade = np.maximum((375 - portrait.x) / 7, (portrait.y - 813) / 10)
        fade = np.clip(fade, 0, 1)
        # Restore the matte pixels immediately outside each moving silhouette.
        removal = np.asarray(mask.filter(ImageFilter.MaxFilter(3)), dtype=np.float32)
        base.paste(to_image(restore()), mask=to_image(removal * fade))
        alpha = np.asarray(mask, dtype=np.float32) * fade
        patch = image.convert("RGBA")
        patch.putalpha(to_image(alpha))
        rect = patch.getbbox()
        sprites[name] = (rect, patch.crop(rect))
    return base, sprites
