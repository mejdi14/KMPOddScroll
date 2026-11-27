"""Separate the two upper bodies from the registered, retouched 768 × 1120 plate.

The clean plate and foreground share painting coordinates with the hand and
instrument layers.
"""

import cv2
import numpy as np
from PIL import Image


# Contours in painting coordinates. GrabCut follows the paint along the outer seam.
STANDING = [
    (191,321),(193,299),(201,282),(220,271),(245,258),(262,265),(280,280),
    (283,295),(280,309),(290,331),(290,353),(283,358),(316,362),(340,374),
    (372,384),(391,391),(441,366),(493,337),(511,330),(570,301),(585,291),
    (638,269),(637,284),(639,310),(625,312),(625,286),(575,311),(524,335),
    (516,349),(512,358),(480,373),(461,382),(472,397),(478,413),(472,439),
    (451,449),(448,462),(460,493),(457,508),(446,503),(433,487),(426,491),
    (409,569),(401,600),(375,596),(364,586),(356,608),(364,667),(367,727),
    (164,730),(175,661),(153,652),(132,630),(120,602),(102,600),(92,623),
    (86,638),(85,594),(90,547),(100,501),(108,484),(126,464),(135,437),
    (157,413),(176,396),(197,382),(221,371),(226,358),(214,350),(201,340),
]
KNEELING = [
    (416,605),(421,590),(434,577),(450,576),(450,567),(462,572),(473,576),
    (484,575),(485,582),(503,591),(511,609),(509,627),(500,637),(480,650),
    (474,656),(484,666),(495,679),(501,696),(505,715),(503,735),
    (499,753),(496,770),(502,786),(512,804),(522,822),(528,850),
    (528,874),(329,875),(345,856),(354,847),(368,839),(385,832),
    (403,823),(415,813),(421,800),(427,777),(420,751),(414,737),
    (416,722),(421,706),
    (427,691),(432,679),(423,662),(407,655),(400,646),
    (402,634),(400,627),(405,620),(398,618),(401,611),
]


def silhouette(rgb, contour, fade_at):
    rough = np.zeros(rgb.shape[:2], np.uint8)
    cv2.fillPoly(rough, [np.int32(contour)], 1)
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (15, 15))
    labels = np.where(rough, cv2.GC_PR_FGD, cv2.GC_PR_BGD).astype(np.uint8)
    labels[cv2.erode(rough, kernel) != 0] = cv2.GC_FGD
    labels[cv2.dilate(rough, kernel) == 0] = cv2.GC_BGD
    cv2.setRNGSeed(56)
    cv2.grabCut(rgb, labels, None, None, None, 4, cv2.GC_INIT_WITH_MASK)
    mask = cv2.GaussianBlur((255 * (labels % 2)).astype(np.uint8), (3, 3), .55)
    fade = np.clip((fade_at - np.arange(mask.shape[0])) / 35, 0, 1)
    return np.uint8(np.rint(mask * fade[:, None]))


def separate(original, base):
    rgb = np.asarray(original)
    paint = np.asarray(base)
    alpha = np.maximum(silhouette(rgb, STANDING, 712), silhouette(paint, KNEELING, 867))
    # The dark tuning pegs and the neck share the value of the tiles behind them.
    shaft = np.zeros(alpha.shape, np.uint8)
    neck = [(498,338),(563,303),(570,297),(570,292),(574,294),(575,299),
            (582,296),(585,289),(588,292),(587,294),(613,281),(628,276),
            (635,271),(638,272),(635,278),(630,282),(619,288),(601,297),
            (576,311),(547,328),(509,348)]
    tassel = [(635,279),(636,280),(632,289),(632,294),(634,295),(635,304),
              (637,308),(633,310),(631,307),(629,310),(627,308),(628,300),
              (629,292),(631,290),(631,285)]
    for polygon in (neck, tassel):
        cv2.fillPoly(shaft, [np.int32(polygon)], 255, cv2.LINE_AA)
    alpha = np.maximum(alpha, shaft)
    # Keep the lower folds planted. Only the narrow region uncovered in motion
    # needs reconstruction. The fully hidden middle can keep the original paint.
    opaque = np.uint8(alpha > 8)
    edge = cv2.dilate(opaque, np.ones((3, 3), np.uint8)) - cv2.erode(opaque, np.ones((23, 23), np.uint8))
    restored = paint.copy()
    # Use the nearest background color under the moving contour.
    outside = cv2.dilate(opaque, np.ones((3, 3), np.uint8))
    _, nearest = cv2.distanceTransformWithLabels(outside, cv2.DIST_L2, 5, labelType=cv2.DIST_LABEL_PIXEL)
    palette = paint[outside == 0]
    restored[edge != 0] = palette[nearest[edge != 0] - 1]
    weight = np.minimum(1, alpha.astype(np.float32) / 128)[:, :, None]
    underlay = Image.fromarray(np.uint8(paint * (1 - weight) + restored * weight))
    # Transparent texels at the frame edges carry no hidden full-resolution RGB.
    layer = np.dstack([paint, alpha])
    layer[alpha == 0] = 0
    return underlay, Image.fromarray(layer).crop((80, 248, 648, 868))
