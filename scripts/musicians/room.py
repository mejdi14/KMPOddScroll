"""Register the wide room study to the original painting and prepare the demo art.

Requires Pillow, NumPy and OpenCV. The portrait is always 768 by 1120 pixels,
with its top left at (727, 39) in the 2224 by 1254 room. To rebuild the art,
run room.py with the Commons reproduction and room-study.webp. Keep the
tambourine studies next to the script.
Run render_duet.py to rebuild the score and audio.

The built-in ImageGen edit used a 2048 × 1152 guide with the reproduction
at (670, 36), sized 708 × 1032. The generation prompt follows.

Outpaint this exact layout guide into a seamless landscape oil painting.
The guide's central rectangle is Osman Hamdi Bey's Two Musician Girls.
Preserve it exactly, pixel-registered, identical scale, position, faces,
clothes, instruments, screen, tiles and rug. Replace ONLY the flat neutral
grey margins with the rest of this same Ottoman interior, seen straight
ahead from the same point. Continue the carved woodwork and carpeted steps
to the left, the blue-and-white Iznik tiled wall to the right, and the warm
gold stone floor and rug in perspective into the foreground. Daylight,
pigments, fine natural grain and late Ottoman academic brushwork match the
original. Keep added details quiet, no additional people, shoes, instruments,
furniture in front of the figures, frames, text or border. Fill the entire
wide canvas. Keep exactly this 16:9 composition with the original portrait
occupying the central 34.6% of width and 89.6% of height.

The tambourine edits used a detail of the reproduction spanning (154, 516)
to (622, 976) in portrait coordinates, enlarged to 936 × 920. The two
ImageGen prompts were:

Make a precisely registered action keyframe of this exact crop of Osman Hamdi
Bey’s oil painting. Keep original image framing, unchanged camera, identical
faces, head, torso, seated knees, garment patterns, carpet, architecture,
standing figure and tanbur. Change ONLY the kneeling woman's two arms and her
tambourine. She has lifted the SAME black-rimmed tambourine clear off the floor
and is actively playing it at CHEST HEIGHT. Place its center to the LEFT OF her
chest, approximately 38 percent across the canvas and 41 percent down, upper
rim near her chin, lower rim near waist; entire tambourine held aloft with clear
open space down to the rug. Show its familiar pale matte gray skin face turned
towards us, dark wooden oval rim and five brass jingle pairs at the edges;
preserve the original size. Her far LEFT hand supports the LOWER edge firmly
from below, thumb and fingers wrapped around the wooden frame. Her near RIGHT
arm in its turquoise-gold sleeve bends naturally at the elbow and brings an
open right hand diagonally across the drum face, fingers together and gently
arched, poised to slap the upper right quarter of the membrane, wrist well
clear of the frame. BOTH forearms and both distinct hands must be visible and
anatomically plausible. Her face still looks upward to the other musician.
Paint the newly uncovered brocade hem, blue skirt folds and carpet where the
instrument used to sit. Match the aged, fine, precise brushwork, the original
complexion, and the original subdued indoor light. Preserve image edges, scale
and original composition precisely. Single completed painting, same square crop,
no border, lettering or panels.

An animation clean plate for this EXACT square crop. Remove the complete
tambourine, rim, jingles, both musician's hands, and BOTH outstretched sleeved
arms. Reconstruct what was BEHIND those elements: original gold brocade on the
standing musician's skirt, cream paneled stone and niche, and front of seated
woman's fitted Ottoman turquoise and gold bodice from shoulder to waist. The
seated woman has her arms fully hidden behind her back; show just the silhouette
of her shoulder, her blue vest and ornaments in this part of the clean plate.
No hands or fingers, forearms or drum are visible anywhere on the seated woman.
Preserve all original painted faces, hair, clothes, lighting, position, knee,
carpet, stone, head angle, standing musician. Keep EXACT crop, scale, pose of
body and perspective. Perfect match to source painting style, colours and grain.
This will be visible only in narrow gaps between animated limbs so keep the
underlying patterns continuous.
"""

import argparse
from pathlib import Path

import cv2
import numpy as np
from PIL import Image

from figures import separate
from prepare_layers import build_layers
from tambourine_layers import build_tambourine_layers
from tambourine_plate import STUDIES, build_rest_layers, register_study, restore_tambourine_plate


PORTRAIT_SIZE = (768, 1120)
ROOM_SIZE = (2224, 1254)
PORTRAIT_ORIGIN = (727, 39)
DRAWABLES = Path(__file__).resolve().parents[2] / "shared/src/commonMain/composeResources/drawable"


def register(portrait, outpaint):
    sift = cv2.SIFT_create(nfeatures=10000, contrastThreshold=.02)
    portrait_points, portrait_descriptors = sift.detectAndCompute(
        cv2.cvtColor(portrait, cv2.COLOR_RGB2GRAY), None,
    )
    study_points, study_descriptors = sift.detectAndCompute(
        cv2.cvtColor(outpaint, cv2.COLOR_RGB2GRAY), None,
    )
    pairs = cv2.BFMatcher().knnMatch(portrait_descriptors, study_descriptors, k=2)
    good = [a for a, b in pairs if a.distance < .75 * b.distance]
    matrix, inliers = cv2.estimateAffinePartial2D(
        np.float32([portrait_points[m.queryIdx].pt for m in good]),
        np.float32([study_points[m.trainIdx].pt for m in good]),
        method=cv2.RANSAC, ransacReprojThreshold=2,
    )
    if matrix is None or inliers.sum() < 40:
        raise ValueError("The room study did not register to the original painting.")
    matrix[:, 2] -= matrix[:, :2] @ PORTRAIT_ORIGIN
    return cv2.warpAffine(
        outpaint, matrix, ROOM_SIZE, flags=cv2.WARP_INVERSE_MAP | cv2.INTER_CUBIC,
        borderMode=cv2.BORDER_REFLECT_101,
    )


def smoothstep(t):
    t = np.clip(t, 0, 1)
    return t * t * (3 - 2 * t)


def join(room, original, interior):
    left, top = PORTRAIT_ORIGIN
    width, height = PORTRAIT_SIZE
    right, bottom = left + width, top + height
    region = room[top:bottom, left:right]
    # Continue the original's broad tones into the extension at its edges.
    # Learn this correction from the intact portrait even when the scene uses
    # a cleaned portrait, so the backdrop color stays independent of sprites.
    difference = original.astype(np.float32) - region.astype(np.float32)
    tone = cv2.GaussianBlur(difference, (0, 0), 18)
    y, x = np.ogrid[:ROOM_SIZE[1], :ROOM_SIZE[0]]
    outside = np.maximum(np.maximum(left - x, x - right + 1),
                         np.maximum(top - y, y - bottom + 1))
    corrected = room + (1 - smoothstep(outside[..., None] / 115)) * tone[
        np.clip(y - top, 0, height - 1), np.clip(x - left, 0, width - 1)
    ]
    y, x = np.ogrid[:height, :width]
    edge = np.minimum(np.minimum(x, width - 1 - x), np.minimum(y, height - 1 - y))
    alpha = smoothstep(edge[..., None] / 42)
    patch = corrected[top:bottom, left:right]
    patch += (interior - patch) * alpha
    return Image.fromarray(np.uint8(np.clip(np.rint(corrected), 0, 255)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("original", type=Path, help="Full-resolution source painting")
    parser.add_argument("outpaint", type=Path, help="Generated wide illustration")
    parser.add_argument("--output", type=Path, default=DRAWABLES)
    args = parser.parse_args()

    original = Image.open(args.original).convert("RGB").resize(PORTRAIT_SIZE, Image.Resampling.LANCZOS)
    retouched, hands = build_layers(original)
    raised = register_study(original, Image.open(STUDIES / "tambourine-study.webp"))
    clean = register_study(original, Image.open(STUDIES / "tambourine-clean-study.webp"))
    plate = restore_tambourine_plate(original, retouched, clean, raised)
    interior, figures = separate(original, plate)
    outpaint = Image.open(args.outpaint).convert("RGB")
    room = join(register(np.asarray(original), np.asarray(outpaint)), np.asarray(original), np.asarray(interior))

    args.output.mkdir(parents=True, exist_ok=True)
    original.save(args.output / "musicians_portrait.webp", quality=94, method=6)
    figures.save(args.output / "musicians_figures.webp", quality=96, method=6)
    for name, (_, sprite) in (hands | build_rest_layers(original)).items():
        sprite.save(args.output / f"musicians_{name}.png", optimize=True)
    for name, (_, sprite) in build_tambourine_layers(raised).items():
        sprite.save(args.output / f"musicians_{name}.webp", lossless=True)
    room.save(args.output / "musicians_room.webp", quality=94, method=6)


if __name__ == "__main__":
    main()
