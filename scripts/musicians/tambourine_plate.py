"""Register the tambourine studies and restore the paint behind the moving arms."""

from pathlib import Path

import cv2
import numpy as np
from PIL import Image, ImageFilter

from prepare_layers import DRUM, Portrait, soft_band, to_image, trace


STUDY_BOX = (154, 516, 622, 976)
STUDY_SIZE = (468, 460)
STUDIES = Path(__file__).resolve().parent


def register_study(original, study):
    """Place a generated detail into the original painting's coordinate system."""
    reference = np.asarray(original.crop(STUDY_BOX))
    detail = np.asarray(study.convert("RGB").resize(STUDY_SIZE, Image.Resampling.LANCZOS))
    sift = cv2.SIFT_create(3500, contrastThreshold=.016)
    reference_points, reference_descriptors = sift.detectAndCompute(
        cv2.cvtColor(reference, cv2.COLOR_RGB2GRAY), None,
    )
    detail_points, detail_descriptors = sift.detectAndCompute(
        cv2.cvtColor(detail, cv2.COLOR_RGB2GRAY), None,
    )
    pairs = cv2.BFMatcher().knnMatch(detail_descriptors, reference_descriptors, k=2)
    good = [a for a, b in pairs if a.distance < .76 * b.distance]
    if len(good) < 8:
        raise ValueError("The tambourine study has too few matching points.")
    matrix, inliers = cv2.estimateAffine2D(
        np.float32([detail_points[m.queryIdx].pt for m in good]),
        np.float32([reference_points[m.trainIdx].pt for m in good]),
        ransacReprojThreshold=1.8,
    )
    if matrix is None or inliers.sum() < 8:
        raise ValueError("The tambourine study did not register to the original painting.")
    result = original.copy()
    result.paste(Image.fromarray(cv2.warpAffine(
        detail, matrix, STUDY_SIZE, borderMode=cv2.BORDER_REPLICATE,
    )), STUDY_BOX[:2])
    return result


REST_ARM = (
    (460, 688), (469, 681), (480, 677), (490, 682), (499, 695),
    (504, 713), (500, 734), (494, 752), (485, 775), (479, 793),
    (472, 805), (458, 811), (442, 813), (426, 817), (401, 817),
    (381, 824), (369, 823), (364, 815), (362, 807), (358, 804),
    (354, 800), (350, 797), (345, 795), (340, 793), (336, 794),
    (332, 796), (329, 799), (327, 802), (324, 803), (322, 802),
    (323, 798), (321, 797), (318, 798), (315, 797), (315, 793), (319, 784),
    (326, 779), (334, 777), (342, 778), (354, 782), (359, 777),
    (368, 780), (374, 786), (387, 787), (408, 784), (431, 786),
    (448, 785), (449, 773), (450, 755), (450, 733), (454, 711),
)

# The old contour runs across the player's hand. Continue the upper drum rim
# behind the fingers and follow the original silhouette around the jingles.
REST_DRUM = (
    *DRUM[:13], (322, 780), (323, 786), (331, 788), (339, 791),
    (347, 796), (354, 802), (360, 811), (365, 822), (369, 828),
    *DRUM[26:],
)

# The shoulder overlaps the unchanged collar. The rest of the patch contains
# the old reaching sleeve, shadow, instrument, and the hem hidden by the drum.
TORSO_REPAIR = (
    (471, 657), (498, 659), (523, 674), (539, 699), (546, 746),
    (550, 795), (544, 842), (532, 871), (513, 892), (492, 915),
    (445, 938), (396, 953), (348, 952), (305, 948), (245, 948),
    (228, 925), (227, 829), (261, 789), (282, 767), (321, 766),
    (350, 768), (381, 776), (390, 742), (416, 728), (425, 691),
    (444, 669),
)


def sprite(image, alpha, box):
    cropped = image.convert("RGBA")
    cropped.putalpha(alpha)
    pixels = np.array(cropped.crop(box))
    pixels[pixels[:, :, 3] == 0] = 0
    return box, Image.fromarray(pixels)


def restore_rest_drum(original, arm):
    paint = Portrait(original)
    alpha = trace(REST_DRUM)
    # Sample along the visible rim, following its slopes through the occlusion.
    x, y = paint.x, paint.y
    rim_y = np.interp(x, [305, 313, 322, 331, 339, 347, 354, 361, 369],
                      [785, 784, 785, 788, 791, 796, 802, 813, 829])
    left_rim = 793 - (np.clip(x - 319, 0, 32) * .21)
    right_rim = 812 + (np.clip(x - 350, 0, 19) * .85)
    source_x = np.where(x < 344, 289 + (x - 319) * .27, 361 + (x - 355) * .65)
    source_y = np.where(x < 344, left_rim, right_rim)
    rim = paint.sample(source_x, source_y + y - rim_y)
    membrane = paint.sample(x - 11, y + 29)
    rim_weight = np.clip((7 - (y - rim_y)) / 2, 0, 1)[..., None]
    surface = rim * rim_weight + membrane * (1 - rim_weight)
    jingle_weight = np.clip((323 - x) / 4, 0, 1)[..., None]
    jingle = paint.sample(608 - x, y)
    surface = surface * (1 - jingle_weight) + jingle * jingle_weight
    rim_occlusion = trace(((317, 787), (323, 782), (335, 781), (347, 785),
                           (355, 797), (352, 807), (339, 805), (326, 806),
                           (317, 803)))
    cleanup = np.maximum(np.asarray(arm.filter(ImageFilter.MaxFilter(5))),
                         np.asarray(rim_occlusion.filter(ImageFilter.GaussianBlur(1))))
    restored = original.copy()
    restored.paste(to_image(surface), mask=to_image(cleanup))
    return sprite(restored, alpha, (235, 769, 390, 950))


def build_rest_layers(original):
    hand_and_arm = trace(REST_ARM)
    # Fade the stationary shoulder back into the painted collar.
    fade = np.clip((np.arange(original.height) - 682) / 28, 0, 1)
    # Remove the dark mixed pixels where the fingers meet the painted drum rim.
    y, x = np.indices((original.height, original.width))
    finger_edge = (x < 356) & (y >= 795)
    rim_color = np.clip((np.asarray(original)[:, :, 0].astype(np.float32) - 58) / 36, 0, 1)
    matte = np.where(finger_edge, rim_color, 1)
    arm_alpha = to_image(np.asarray(hand_and_arm) * fade[:, None] * matte)
    return {
        "tambourine_rest_drum": restore_rest_drum(original, hand_and_arm),
        "tambourine_rest_arm": sprite(original, arm_alpha, (313, 676, 505, 827)),
    }


def restore_tambourine_plate(original, retouched, clean, raised):
    # Keep the study's standing robe from entering the opening behind the near
    # sleeve. The original robe is retained everywhere except where an arm or
    # the instrument occupied those pixels.
    original_drum = trace(DRUM)
    original_arm = trace(REST_ARM)
    drum_mask = np.asarray(original_drum.filter(ImageFilter.MaxFilter(9)))
    arm_mask = np.asarray(original_arm.filter(ImageFilter.MaxFilter(9)))
    shoulder_area = trace(TORSO_REPAIR)
    y, x = np.indices((original.height, original.width))
    joint = np.clip((x - 357) / 20, 0, 1) * np.clip((y - 664) / 17, 0, 1)
    joint *= np.clip((933 - y) / 20, 0, 1)
    repair = np.maximum(np.maximum(drum_mask, arm_mask), np.asarray(shoulder_area) * joint)
    mask = to_image(repair).filter(ImageFilter.GaussianBlur(2.3))

    # Use the raised study for the lower hem where it meets the carpet.
    study = np.asarray(clean, dtype=np.float32)
    hem_mix = np.clip((y - 870) / 24, 0, 1)[..., None]
    study += (np.asarray(raised, dtype=np.float32) - study) * hem_mix

    # The standing robe has the same block print above the obscured portion.
    # Continue that original brush texture over the old instrument and fingers,
    # then feather into the reconstructed hem and panel.
    paint = Portrait(original)
    standing = paint.sample(x, y - 115)
    hem = np.interp(x, [220, 277, 308, 336, 363], [867, 866, 870, 876, 879])
    lap_left = np.interp(y, [825, 840, 850, 860, 875], [397, 367, 354, 341, 324])
    robe = soft_band(hem - y - 13, 29) * soft_band(np.minimum(362, lap_left) - x, 9)
    repaired = study + (standing - study) * robe
    plate = retouched.copy()
    plate.paste(to_image(repaired), mask=mask)
    return plate
