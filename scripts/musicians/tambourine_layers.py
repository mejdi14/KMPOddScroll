"""Trace the raised tambourine pose in the painting's 768 × 1120 coordinate space."""

import argparse
from pathlib import Path

import cv2
import numpy as np

from prepare_layers import Portrait, mix, soft_band, to_image, trace


NEAR_ARM = (
    (471,667),(484,666),(496,673),(505,683),(510,697),(507,712),
    (499,725),(488,736),(477,746),(466,755),(454,768),(446,775),
    (431,781),(416,780),(406,777),(396,772),(387,769),(378,763),
    (374,757),(364,755),(359,751),(356,749),(354,742),(352,739),
    (352,730),(349,725),(343,720),(335,716),(329,710),(324,702),
    (320,697),(315,693),(311,690),(308,686),(309,684),(306,682),
    (307,679),(309,679),(308,677),(309,675),(312,677),(314,675),
    (319,677),(326,680),(334,686),(337,688),(335,683),(335,680),
    (337,679),(340,682),(343,687),(347,690),(350,695),(351,701),
    (354,706),(360,710),(364,714),(365,716),(369,718),(371,721),
    (375,722),(379,727),(386,731),(392,737),(397,737),(403,741),
    (409,744),(416,746),(421,745),(427,739),(436,731),(444,719),
    (450,706),(453,693),(461,677),
)
FAR_ARM = (
    (438,672),(449,676),(449,688),(443,705),(432,725),(421,745),
    (413,762),(406,779),(398,788),(391,792),(381,795),(366,798),
    (346,799),(340,803),(338,807),(333,807),(330,802),(324,803),
    (320,799),(319,792),(319,787),(309,784),(298,782),(288,779),
    (282,776),(280,772),(279,768),(282,763),(286,760),(290,760),
    (291,763),(295,760),(299,761),(300,764),(303,762),(307,763),
    (308,767),(308,771),(316,773),(326,773),(335,772),(341,773),
    (355,773),(369,772),(378,770),(383,762),(389,752),(397,738),
    (403,728),(408,714),(418,695),(423,682),(429,675),
)
DRUM_FRAME = (
    (309,641),(326,644),(344,650),(357,661),(366,673),(372,685),
    (375,699),(372,714),(370,723),(367,732),(363,740),(356,750),(350,759),
    (340,766),(329,770),(315,773),(301,773),(286,770),(274,764),
    (263,753),(255,740),(251,728),(249,715),(249,701),(252,688),
    (256,676),(264,664),(275,653),(290,646),
)
DRUM_DISCS = (
    ((290,643),(292,636),(297,631),(304,629),(313,629),(319,632),
     (323,637),(324,644),(323,650),(318,656),(309,660),(301,659),
     (296,655),(292,650)),
    ((265,663),(270,665),(274,671),(274,680),(271,688),(265,694),
     (259,696),(252,696),(247,692),(244,686),(243,679),(245,673),
     (250,668),(257,664)),
    ((365,679),(373,680),(380,684),(382,691),(382,698),(380,703),
     (375,709),(368,710),(362,705),(357,698),(356,692),(358,685)),
    ((254,733),(259,730),(265,730),(274,733),(281,739),(284,746),
     (283,753),(278,759),(272,763),(265,763),(258,760),(254,754),
     (252,747),(252,740)),
    ((334,745),(339,742),(346,743),(352,747),(354,754),(352,764),
     (348,770),(343,773),(336,772),(329,768),(325,763),(325,756),
     (328,749)),
)
GRIP = (
    (279,768),(282,763),(286,760),(289,760),(291,762),(290,765),
    (293,762),(296,760),(299,760),(300,763),(299,766),(302,763),
    (305,762),(307,764),(308,768),(307,774),(304,777),(300,778),
    (294,777),(288,776),(283,773),
)
RIM_POINTS = (
    (311,642),(350,653),(366,674),(372,690),(374,709),
    (361,746),(340,764),(313,771),(266,751),(251,727),
    (249,706),(255,681),(275,657),(294,646),
)


def restore_drum(portrait, near_mask):
    x, y = portrait.x, portrait.y
    # Fit the rim in normalized coordinates so the uninterrupted rim paint
    # can continue around the occluded cuff and fingertips.
    (cx, cy), (width, height), angle = cv2.fitEllipse(np.float32(RIM_POINTS))
    theta = np.radians(angle)
    cosine, sine = np.cos(theta), np.sin(theta)
    dx, dy = x - cx, y - cy
    across = (dx * cosine + dy * sine) / (width / 2)
    along = (dy * cosine - dx * sine) / (height / 2)
    radius = np.hypot(across, along)
    # Continue the tapered right rim between its two visible ends. A fitted
    # ellipse gives the source grain direction, while the traced arc follows
    # the slight asymmetry painted into the actual frame.
    cuff_center = np.interp(y, [713, 719, 725, 731, 738, 744, 749],
                           [368.5, 368, 366.5, 364.1, 360, 355, 351.8])
    cuff_edge = x - cuff_center
    source_phi = -1.34 + (y - 715) * 0.009
    source_radius = 0.911 + cuff_edge * 0.0105
    u = np.cos(source_phi) * source_radius * width / 2
    v = np.sin(source_phi) * source_radius * height / 2
    cuff_rim = portrait.sample(cx + u * cosine - v * sine, cy + u * sine + v * cosine)

    # Inpainting estimates the local illumination around the palm. Restore the
    # drumhead grain with high frequencies sampled from clean paint to its left.
    holes = cv2.dilate(near_mask,
                       cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (11, 11)))
    skin_shadow = trace(((302,673),(335,674),(355,688),(369,712),(368,740),
                         (348,738),(329,723),(316,706),(302,693)))
    holes = np.maximum(holes, np.asarray(skin_shadow))
    clean = cv2.inpaint(np.uint8(portrait.rgb), holes, 6, cv2.INPAINT_TELEA)
    hide_patch = portrait.sample(np.clip(270 + (x - 303) * 0.67, 261, 326),
                                 np.clip(697 + (y - 678) * 0.51, 697, 727))
    hide_grain = hide_patch - cv2.GaussianBlur(hide_patch, (0, 0), 2.2)
    hide = cv2.GaussianBlur(clean.astype(np.float32), (0, 0), 2.2) + hide_grain
    local_color = portrait.sample(269 + (x - 303) * 0.57,
                                   np.clip(704 + (y - 684) * 0.50, 698, 737))
    hide = mix(hide, local_color, soft_band(radius - 0.54, 0.22))
    cuff_weight = soft_band(cuff_edge + 3.0, 1.35)
    replacement = mix(hide, cuff_rim, cuff_weight)
    feather = cv2.GaussianBlur(holes, (7, 7), 1.35)[:, :, None] / 255
    cuff_span = soft_band(y - 716.8, 4.5) * soft_band(744.5 - y, 5.5)
    cuff_core = soft_band(cuff_edge + 4.2, 1.8) * cuff_span
    paint = mix(portrait.rgb, replacement, np.maximum(feather, cuff_core))

    # Fill under the fingers from the adjacent hide and a clean span of the
    # bottom rail. The grip itself is composited back over this repair.
    grip_center = np.interp(x, [274, 281, 289, 299, 307, 316],
                           [761, 764, 767, 769, 770, 770])
    grip_edge = y - grip_center
    grip_hide = portrait.sample(x + 1.3, y - 36.8) + np.array([1, -1, -2])
    grip_rim = portrait.sample(312 + (x - 280) * 0.28, 769.8 + grip_edge)
    grip_repair = mix(grip_hide, grip_rim, soft_band(grip_edge + 2.5, 1.25))
    grip_hole = trace(((278,758),(284,754),(294,753),(308,754),(319,762),
                       (317,773),(307,778),(287,778),(275,771)))
    grip_blend = cv2.GaussianBlur(np.asarray(grip_hole), (7, 7), 1.45)
    return mix(paint, grip_repair, grip_blend[:, :, None] / 255)


def restore_far_sleeve(portrait, near_mask):
    x, y = portrait.x, portrait.y
    # Borrow cloth from the exposed rear forearm and turn its embroidered bands
    # along the section of sleeve hidden by the elbow of the striking arm.
    cloth = portrait.sample(365 + (756 - y) * 0.53,
                            np.clip(783 + (x - 397) * 0.41, 776, 791))
    covered = cv2.dilate(near_mask, np.ones((3, 3), np.uint8))
    covered = cv2.GaussianBlur(covered, (5, 5), 0.8)
    return mix(portrait.rgb, cloth, covered[:, :, None] / 255)


def crop_layer(paint, alpha):
    sprite = to_image(paint).convert("RGBA")
    sprite.putalpha(to_image(alpha))
    rect = sprite.getbbox()
    return rect, sprite.crop(rect)


def build_tambourine_layers(image):
    """Return the far arm, tambourine with gripping fingers, and near arm in draw order."""
    portrait = Portrait(image.convert("RGB"))
    x, y = portrait.x, portrait.y
    near_mask = np.asarray(trace(NEAR_ARM))
    far_mask = np.asarray(trace(FAR_ARM))
    grip = trace(GRIP)
    drum_mask = np.asarray(trace(DRUM_FRAME, *DRUM_DISCS))
    # Feather both shoulder attachments into the torso while keeping the sleeve
    # contours and cuffs opaque at the free ends.
    near_join = np.clip((y - 672 + (483 - x) * 0.31) / 11, 0, 1)
    far_join = np.clip((y - 675 + (436 - x) * 0.35) / 11, 0, 1)
    drum = to_image(restore_drum(portrait, near_mask)).convert("RGBA")
    drum.putalpha(to_image(drum_mask))
    fingers = portrait.image.convert("RGBA")
    fingers.putalpha(grip)
    drum.alpha_composite(fingers)
    drum_rect = drum.getbbox()
    return {
        "tambourine_far_arm": crop_layer(restore_far_sleeve(portrait, near_mask), far_mask * far_join),
        "tambourine_raised": (drum_rect, drum.crop(drum_rect)),
        "tambourine_near_arm": crop_layer(portrait.rgb, near_mask * near_join),
    }


if __name__ == "__main__":
    from PIL import Image

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("painting", type=Path, help="registered 768 × 1120 painting")
    parser.add_argument("output", type=Path, help="Compose drawable resource directory")
    options = parser.parse_args()
    source = Image.open(options.painting)
    if source.size != (768, 1120):
        parser.error("painting must be 768 × 1120")
    for name, (rect, sprite) in build_tambourine_layers(source).items():
        sprite.save(options.output / f"musicians_{name}.webp", lossless=True)
        print(name, rect)
