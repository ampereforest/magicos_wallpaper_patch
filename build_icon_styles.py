#!/usr/bin/env python3
"""The icon styles "Transparent Light" (light symbols on a dark tint) and "Transparent Dark" (dark symbols on a light tint).
-> OUTPUT_FOLDER/ac_transparency_light.hwt, ad_transparency_dark.hwt

Styles of their own, made from Honor's "Transparent Icon", whose file stays as it is. Their transparent_config.xml also says
dynamic: only then the framework draws the wallpaper's palette on glass (DadaGlass, DadaPalette). The preview pictures have
empty glass, which the pages for icon styles fill with live icons (DadaIconStyle).
Usage: build_icon_styles.py aa_transparency.hwt OUTPUT_FOLDER
"""
import io
import sys
import zipfile
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw

CONFIG = 'transparent_config.xml'
GLASS = (125, 125, 125, 45)
CARD_TILES, CARD_SIZE = (83, 370), 200          # icon_thumbnail.png, 654 px
SMALL_TILES, SMALL_TOP, SMALL_SIZE = (7, 161), 7, 126     # icon_trans_thumbnail.png, 294 x 140 px
EDGE = 24                                        # Honor's bright edge; the pictures start further inside.
PAGE_LEFT, PAGE_COLUMN, PAGE_TOP, PAGE_ROW, PAGE_TILE = 167, 364, 417, 437, 218     # preview_icons_0.jpg, 1280 px wide
PAGE_EDGE, PAGE_ROUNDING = 9, 62
# file: English and Chinese name, Chinese description, extra marks, brightness of the still pictures
STYLES = {'ac_transparency_light.hwt': ('Transparent Light', '通透图标 (浅色)', '浅色图形，随壁纸变色', '\n  <light>true</light>', 1.35),
          'ad_transparency_dark.hwt': ('Transparent Dark', '通透图标 (深色)', '深色图形，随壁纸变色', '', 0.5)}
HIGHLIGHT = '  <highlight>true</highlight>'


def replace_all(text, changes):
    for old, new in changes.items():
        if text.count(old) != 1:
            raise RuntimeError(f'{old} found {text.count(old)} times')
        text = text.replace(old, new)
    return text


def empty_tile(card):
    """Honor's tile with the phone, without the phone."""
    start = CARD_TILES[0]
    tile = np.array(card.crop((start, start, start + CARD_SIZE, start + CARD_SIZE)))
    tile[EDGE:-EDGE, EDGE:-EDGE] = GLASS
    return Image.fromarray(tile)


def png(size, tile, places):
    picture = Image.new('RGBA', size)
    for place in places:
        picture.paste(tile, place)
    data = io.BytesIO()
    picture.save(data, 'PNG')
    return data.getvalue()


def toned(data, brightness):
    """Honor's small pictures for the Themes app: no colours, symbols lighter or darker."""
    picture = Image.open(io.BytesIO(data)).convert('L').point(lambda value: min(255, round(value * brightness))).convert('RGB')
    result = io.BytesIO()
    picture.save(result, 'JPEG', quality=92)
    return result.getvalue()


def smooth(tile, inside):
    """Heat flow from the edge inwards, first in a small picture, then finer."""
    fill = None
    for step, rounds in ((8, 400), (4, 200), (2, 100), (1, 60)):
        size = (tile.shape[1] // step, tile.shape[0] // step)
        known = np.dstack([np.array(Image.fromarray(tile[..., c]).resize(size, Image.NEAREST)) for c in range(3)])
        free = np.array(Image.fromarray(inside).resize(size, Image.NEAREST))
        free[[0, -1]] = free[:, [0, -1]] = False
        guess = np.full_like(known, tile[0, 80:-80].mean(0)) if fill is None else np.dstack(
            [np.array(Image.fromarray(fill[..., c]).resize(size, Image.BILINEAR)) for c in range(3)])
        fill = np.where(free[..., None], guess, known)
        for _ in range(rounds):
            around = (np.roll(fill, 1, 0) + np.roll(fill, -1, 0) + np.roll(fill, 1, 1) + np.roll(fill, -1, 1)) / 4
            fill = np.where(free[..., None], around, fill)
    return fill


def empty_page(data):
    """The full-screen picture with empty glass: inside the bright edge the colours go smoothly from one side to the other."""
    page = np.array(Image.open(io.BytesIO(data)).convert('RGB')).astype(np.float32)
    size = PAGE_TILE - 2 * PAGE_EDGE
    corner = Image.new('L', (size, size), 0)
    ImageDraw.Draw(corner).rounded_rectangle((0, 0, size - 1, size - 1), PAGE_ROUNDING - PAGE_EDGE, fill=255)
    inside = np.array(corner) > 0
    for row in range(5):
        for column in range(3):
            left, top = PAGE_LEFT + column * PAGE_COLUMN + PAGE_EDGE, PAGE_TOP + row * PAGE_ROW + PAGE_EDGE
            tile = page[top:top + size, left:left + size]
            fill = smooth(tile, inside)
            page[top:top + size, left:left + size] = fill
    # Honor's contacts icon reaches the edge of its glass. Its place gets the glass of the weather icon next to it.
    around = PAGE_TILE + 48
    top = PAGE_TOP + 4 * PAGE_ROW - 24
    contacts, weather = ((slice(top, top + around), slice(left, left + around)) for left in (PAGE_LEFT - 24, PAGE_LEFT + PAGE_COLUMN - 24))
    everything = np.ones((around, around), bool)
    page[contacts] = smooth(page[contacts], everything) + page[weather] - smooth(page[weather], everything)
    result = io.BytesIO()
    Image.fromarray(np.clip(page + np.random.default_rng(1).uniform(0, 1, page.shape), 0, 255).astype(np.uint8)).save(result, 'JPEG', quality=95)
    return result.getvalue()


def rewrite(archive, changes):
    data = io.BytesIO()
    with zipfile.ZipFile(archive) as old, zipfile.ZipFile(data, 'w') as new:
        for item in old.infolist():
            new.writestr(item, changes[item.filename](old.read(item)) if item.filename in changes else old.read(item))
    return data.getvalue()


def build(source, output, name, page):
    english, chinese, description, marks, brightness = STYLES[name]
    with zipfile.ZipFile(source) as style:
        card = Image.open(io.BytesIO(style.read('preview/icon_thumbnail.png'))).convert('RGBA')
        small = Image.open(io.BytesIO(style.read('preview/icon_trans_thumbnail.png'))).size
    tile = empty_tile(card)
    names = {'<title>Transparent Icon</title>': f'<title>{english}</title>', '<title-cn>通透图标</title-cn>': f'<title-cn>{chinese}</title-cn>',
             '<version>6.0.9</version>': '<version>6.1.0</version>', '<briefInfo>简约通透感图标</briefInfo>': f'<briefInfo>{description}</briefInfo>'}
    config = lambda data: replace_all(data.decode(), {HIGHLIGHT: HIGHLIGHT + '\n  <dynamic>true</dynamic>' + marks}).encode()
    changes = {
        'icons': lambda data: rewrite(io.BytesIO(data), {CONFIG: config}),
        'description.xml': lambda data: replace_all(data.decode(), names).encode(),
        'preview/icon_thumbnail.png': lambda _: png(card.size, tile, [(x, y) for y in CARD_TILES for x in CARD_TILES]),
        'preview/icon_trans_thumbnail.png': lambda _: png(small, tile.resize((SMALL_SIZE, SMALL_SIZE), Image.LANCZOS), [(x, SMALL_TOP) for x in SMALL_TILES]),
        'preview/preview_icons_0.jpg': lambda _: page,
        **{f'preview/{picture}': lambda data: toned(data, brightness) for picture in ('icon_small.jpg', 'icon_small_1.jpg')},
    }
    target = output / name
    target.write_bytes(rewrite(source, changes))
    with zipfile.ZipFile(source) as old, zipfile.ZipFile(target) as new:
        changed = {item for item in old.namelist() if old.read(item) != new.read(item)}
        if changed != set(changes) or old.namelist() != new.namelist() or new.testzip():
            raise RuntimeError(f'Unexpected result {changed}')
    print(name, target.stat().st_size, english)


def main(source, output):
    with zipfile.ZipFile(source) as style:
        page = empty_page(style.read('preview/preview_icons_0.jpg'))
    for name in STYLES:
        build(source, output, name, page)


if __name__ == '__main__':
    main(sys.argv[1], Path(sys.argv[2]))
