#!/usr/bin/env python3
"""Build Emerald.hwt, the ROM's default theme: Honor's Glory look with the dark green orbs instead of its wallpapers and video.

Usage: build_default_theme.py GLORY.hwt ORBS_SQUARE.jpg OUT_DIR

Writes Emerald.hwt, the carousel thumbnail and the carousel picture green_orbs.jpg, cut to the screen. Honor's wallpaper
editor shows such a picture whole (build_editor.py); in others its AI chooses a section.
"""
import io
import sys
import zipfile
from pathlib import Path

from PIL import Image, ImageDraw, ImageEnhance

KEEP = ('com.hihonor.android.launcher', 'com.hihonor.aod', 'icons', 'unlock/theme.xml', 'preview/icon_small.jpg', 'preview/icon_small_1.jpg')
SCREEN = (1200, 2670)
DATE = (2026, 12, 23, 0, 0, 0)
DESCRIPTION = '''<?xml version='1.0' encoding='utf-8'?>
<HwTheme>
    <title>Emerald</title>
    <title-cn>翡翠</title-cn>
    <author>MAGIC UI</author>
    <designer>Honor</designer>
    <screen>FHD</screen>
    <version>11.0.19</version>
    <font>Default</font>
    <font-cn>默认</font-cn>
    <aod-mode-supported>global_and_local_recommend_global</aod-mode-supported>
</HwTheme>'''


def jpeg(image, quality=92):
    data = io.BytesIO()
    image.convert('RGB').save(data, 'JPEG', quality=quality)
    return data.getvalue()


def page(wallpaper, width, height):
    crop = wallpaper.height * width // height
    left = (wallpaper.width - crop) // 2
    return wallpaper.crop((left, 0, left + crop, wallpaper.height)).resize((width, height), Image.LANCZOS)


CLOCK = (240, 330, 1080, 780)


def with_clock(background, original, scale=1.0, strength=1.0):
    """Copy the clock digits of Honor's always-on preview, centred, onto the green background."""
    part = original.convert('L').crop(CLOCK).point(lambda v: max(0, min(255, (v - 105) * 3)))
    part = part.resize((int(part.width * scale), int(part.height * scale)), Image.LANCZOS)
    corner = ((background.width - part.width) // 2, int(CLOCK[1] * scale))
    background.paste(Image.new('RGB', part.size, (232, 244, 236)), corner, part.point(lambda v: int(v * strength)))
    return background


def with_tiles(background, original, boxes, radius, tint=None):
    for box in boxes:
        size = (box[2] - box[0], box[3] - box[1])
        mask = Image.new('L', (size[0] * 4, size[1] * 4))
        ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] * 4 - 1, size[1] * 4 - 1), radius * 4, fill=255)
        mask = mask.resize(size, Image.LANCZOS)
        if tint:
            background.paste(Image.new('RGB', size, tint), box[:2], mask.point(lambda v: v * 110 // 255))
        else:
            background.paste(original.crop(box), box[:2], mask)
    return background


def previews(glory, wallpaper):
    def original(name):
        return Image.open(io.BytesIO(glory.read(f'preview/{name}'))).convert('RGB')
    base = page(wallpaper, 1280, 2800)
    clock = original('preview_aod_0.jpg')
    icons = [(166 + 363 * c, 416 + 436 * r, 382 + 363 * c, 632 + 436 * r) for r in range(5) for c in range(3)]
    tiles = [(82, 246, 607, 770), (674, 246, 1199, 770), (82, 925, 607, 1450)]
    tiles += [(x, y, x + 190, y + 190) for y in (925, 1265) for x in (695, 990)]
    tiles += [(100 + 296 * c, y, 290 + 296 * c, y + 190) for y in (1604, 2487) for c in range(4)]
    cover = wallpaper.resize((2480, 2480), Image.LANCZOS)
    yield 'cover.jpg', with_clock(cover, clock, .85, .85)
    yield 'preview_aod_0.jpg', with_clock(ImageEnhance.Brightness(base).enhance(.35), clock)
    yield 'preview_unlock_0.jpg', with_clock(base.copy(), clock, 1.0, .85)
    yield 'preview_icons_0.jpg', with_tiles(base.copy(), original('preview_icons_0.jpg'), icons, 58)
    yield 'preview_widget_0.jpg', with_tiles(base.copy(), None, tiles, 48, (190, 210, 198))


def main():
    source, square, out = sys.argv[1], sys.argv[2], Path(sys.argv[3])
    wallpaper = Image.open(square).convert('RGB')
    page(wallpaper, *SCREEN).save(out / 'green_orbs.jpg', quality=95, subsampling=0)
    with zipfile.ZipFile(source) as glory, zipfile.ZipFile(out / 'Emerald.hwt', 'w', zipfile.ZIP_DEFLATED) as theme:
        def add(name, data):
            theme.writestr(zipfile.ZipInfo(name, DATE), data, zipfile.ZIP_DEFLATED)
        add('description.xml', DESCRIPTION)
        for name in KEEP:
            add(name, glory.read(name))
        for name, image in previews(glory, wallpaper):
            add(f'preview/{name}', jpeg(image))
        for name in ('home_wallpaper_0.jpg', 'unlock_wallpaper_0.jpg'):
            add(f'wallpaper/{name}', (out / 'green_orbs.jpg').read_bytes())
    page(wallpaper, 360, 720).save(out / 'green_orbs_thumb.jpg', quality=90)


if __name__ == '__main__':
    main()
