#!/usr/bin/env python3
"""Build the offline wallpaper assets: dark green stock variant, picks, card thumbnails, index.

Usage: build_assets.py --themes DIR_WITH_HWT --picks DIR --out DIR
"""
import argparse
from concurrent.futures import ProcessPoolExecutor
import io
from pathlib import Path
import re
import zipfile

import numpy as np
from PIL import Image, ImageFile

ImageFile.MAXBLOCK = 64 << 20   # optimised 4:4:4 JPEGs exceed the default encoder buffer
Image.MAX_IMAGE_PIXELS = None
CARD = (360, 720)
MAX_HEIGHT = 4096          # the wallpaper editor decodes this size without subsampling
GREEN_HUE = np.deg2rad(162)
ORDER = ('Glory', 'Dawn', 'ColorfulAndAdorable', 'SweetCookies', 'EmojisParty', 'DreamyMelody')
DEVICE = '/product_h/etc/wallpaper'
GREEN = '/product_h/wallpaper/wallpaper1.jpg'   # also added to Themes > Me > Customize by the app patch


def srgb_to_oklab(rgb):
    c = np.where(rgb <= .04045, rgb / 12.92, ((rgb + .055) / 1.055) ** 2.4)
    lms = c @ np.array([[.4122214708, .2119034982, .0883024619], [.5363325363, .6806995451, .2817188376],
                        [.0514459929, .1073969566, .6299787005]], np.float32)
    lms = np.cbrt(lms)
    return lms @ np.array([[.2104542553, 1.9779984951, .0259040371], [.7936177850, -2.4285922050, .7827717662],
                           [-.0040720468, .4505937099, -.8086757660]], np.float32)


def oklab_to_srgb(lab):
    lms = lab @ np.array([[1, 1, 1], [.3963377774, -.1055613458, -.0894841775],
                          [.2158037573, -.0638541728, -1.2914855480]], np.float32)
    c = lms ** 3 @ np.array([[4.0767416621, -1.2684380046, -.0041960863], [-3.3077115913, 2.6097574011, -.7034186147],
                             [.2309699292, -.3413193965, 1.7076147010]], np.float32)
    c = np.clip(c, 0, 1)
    return np.where(c <= .0031308, c * 12.92, 1.055 * c ** (1 / 2.4) - .055)


def dark_green(image):
    """Move the blue-grey light to green. Lightness structure, grain and the warm rim light stay."""
    rgb = np.asarray(image.convert('RGB'), np.float32) / 255
    out = np.empty_like(rgb)
    for top in range(0, rgb.shape[0], 400):
        lab = srgb_to_oklab(rgb[top:top + 400])
        light, warm = lab[..., 0], np.clip(lab[..., 2] / .03, 0, 1)
        deeper = light * (.78 + .12 * light ** 2)                        # deepen mid-tones, keep highlights
        # Zero at black and white; the second limit keeps shadows inside the sRGB gamut.
        chroma = np.minimum(.074 * np.sin(np.pi * np.clip(light, 0, 1)) ** .7, .17 * deeper)
        a = chroma * np.cos(GREEN_HUE) * (1 - warm) + lab[..., 1] * warm
        b = chroma * np.sin(GREEN_HUE) * (1 - warm) + lab[..., 2] * warm
        out[top:top + 400] = oklab_to_srgb(np.stack([deeper * (1 - warm) + light * warm, a, b], -1))
    return Image.fromarray((out * 255 + .5).astype(np.uint8))


def thumbnail(image, path):
    width, height = image.size
    scale = max(CARD[0] / width, CARD[1] / height)
    image = image.convert('RGB').resize((round(width * scale), round(height * scale)), Image.LANCZOS)
    left, top = (image.width - CARD[0]) // 2, (image.height - CARD[1]) // 2
    image.crop((left, top, left + CARD[0], top + CARD[1])).save(path, quality=88, optimize=True)


def build_pick(job):
    source, out = job
    image = Image.open(source).convert('RGB')
    if image.height > MAX_HEIGHT:
        image = image.resize((round(image.width * MAX_HEIGHT / image.height), MAX_HEIGHT), Image.LANCZOS)
    image.save(out / 'picks' / f'{source.stem}.jpg', quality=93, subsampling=0, optimize=True)
    thumbnail(image, out / 'thumbs' / f'pick_{source.stem}.jpg')
    return f'pick\t{DEVICE}/picks/{source.stem}.jpg\t\t{DEVICE}/thumbs/pick_{source.stem}.jpg'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ('themes', 'picks', 'out'):
        parser.add_argument('--' + name, type=Path, required=True)
    args = parser.parse_args()
    for folder in ('picks', 'thumbs'):
        (args.out / folder).mkdir(parents=True, exist_ok=True)
    index = []
    for theme in ORDER:
        archive = args.themes / f'{theme}.hwt'
        with zipfile.ZipFile(archive) as package:
            names = sorted(n for n in package.namelist() if re.fullmatch(r'wallpaper/(home|unlock)_wallpaper_\d+\.jpg', n))
            for name in names:
                image = Image.open(io.BytesIO(package.read(name)))
                thumb = f'{theme}_{Path(name).stem}.jpg'
                thumbnail(image, args.out / 'thumbs' / thumb)
                index.append(f'stock\t/product_h/region_comm/china/themes/{theme}.hwt\t{name}\t{DEVICE}/thumbs/{thumb}')
                if len(index) == 1:   # the default wallpaper, followed by its green variant
                    green = dark_green(image)
                    green.save(args.out / 'wallpaper1.jpg', quality=95, subsampling=0, optimize=True)
                    thumbnail(green, args.out / 'thumbs/dark_green.jpg')
                    index.append(f'stock\t{GREEN}\t\t{DEVICE}/thumbs/dark_green.jpg')
    sources = sorted((p for p in args.picks.iterdir() if p.suffix.lower() in ('.png', '.jpg', '.jpeg', '.webp')), key=lambda p: p.name.lower())
    with ProcessPoolExecutor(4) as pool:
        index += pool.map(build_pick, [(p, args.out) for p in sources])
    (args.out / 'offline_index.tsv').write_text('\n'.join(index) + '\n')
    print(len(index), 'entries,', sum(p.stat().st_size for p in args.out.rglob('*') if p.is_file()) // 1024, 'KiB')


if __name__ == '__main__':
    main()
