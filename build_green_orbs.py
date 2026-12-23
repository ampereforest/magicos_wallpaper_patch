#!/usr/bin/env python3
"""Dark green dual-orb wallpaper from Honor's orange one, with the point where the orbs meet in the centre.

Usage: build_green_orbs.py SOURCE.jpg OUT.jpg [ZOOM]     ZOOM 1 = source scale, smaller shows more of the orbs
"""
import sys

import numpy as np
from PIL import Image

SIZE = 2800
ORB_X, ORB_Y = 1644, 1521                # meeting point of the orbs in the source
# Tone curve: source brightness -> green. Highlights stay a pale green instead of white.
STOPS = [0, .06, .16, .32, .52, .74, .9, 1]
COLOURS = [(0, 1, 1), (0, 9, 5), (0, 26, 15), (1, 52, 30), (3, 84, 48), (16, 122, 74), (74, 170, 118), (170, 224, 188)]
CLEAN = 2.5                              # blur that removes the JPEG blocks of the source; edges keep their sharpness
GRAIN = 1.6                              # levels; without grain JPEG turns slow dark gradients into 8x8 blocks


def blur(values, sigma, axes=(0, 1)):
    reach = int(3 * sigma)
    weights = np.exp(-(np.arange(-reach, reach + 1) / sigma) ** 2 / 2)
    weights /= weights.sum()
    for axis in axes:
        size = values.shape[axis]
        values = sum(weight * np.take(values, np.arange(shift, shift + size).clip(0, size - 1), axis)
                     for shift, weight in zip(range(-reach, reach + 1), weights))
    return values


def green(rgb):
    light = (rgb @ [.30, .52, .18]) / 255
    light = .80 * light + .20 * rgb.max(axis=2) / 255       # keep the glow of the deep red parts
    fine = np.linspace(-.2, 1.2, 1401)
    curve = np.stack([np.interp(fine, STOPS, [c[k] for c in COLOURS]) for k in range(3)], axis=1)
    curve = blur(curve, 35, axes=(0,))                      # no kinks, which the eye sees as bands
    return np.stack([np.interp(light, fine, curve[:, k]) for k in range(3)], axis=2)


def without_blocks(image):
    soft = blur(image, CLEAN)
    edge = blur(np.clip((np.abs(image - soft).max(axis=2) - 3) / 6, 0, 1), 2)[..., None]
    return image * edge + soft * (1 - edge)


def columns(rows, x):
    x = x.clip(0, SIZE - 1.001)
    x0 = x.astype(int)
    part = (x - x0)[None, :, None]
    return rows[:, x0] * (1 - part) + rows[:, x0 + 1] * part


def sample(image, zoom):
    """Resample around the meeting point. Mirrored at the sides; the orbs run on and fade out above and below."""
    offset = (np.arange(SIZE) + .5 - SIZE / 2) / zoom
    right = 1 / (1 + np.exp(-(offset - 1000) / 28))        # beyond the right orb edge use the mirrored left side
    y = ORB_Y + offset
    beyond = np.maximum(np.maximum(-y, y - (SIZE - 1)), 0)
    fade = np.exp(-(beyond / 620) ** 1.5)[:, None, None]
    y = y.clip(0, SIZE - 1.001)
    y0 = y.astype(int)
    fy = (y - y0)[:, None, None]
    rows = image[y0] * (1 - fy) + image[y0 + 1] * fy
    right = right[None, :, None]
    return (columns(rows, ORB_X + offset) * (1 - right) + columns(rows, ORB_X - offset) * right) * fade


def main():
    source = np.asarray(Image.open(sys.argv[1]).convert('RGB')).astype(np.float32)
    source = without_blocks(source)
    zoom = float(sys.argv[3]) if len(sys.argv) > 3 else 1.0
    result = green(sample(source, zoom))
    result += np.random.default_rng(69).normal(0, GRAIN, result.shape[:2])[..., None]
    Image.fromarray(result.round().clip(0, 255).astype(np.uint8)).save(sys.argv[2], quality=98, subsampling=0)


if __name__ == '__main__':
    main()
