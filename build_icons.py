#!/usr/bin/env python3
"""Themed icons for every app: patch framework-magic.jar and the Kids mode drawing in CubeRes.hnp.

Usage: build_icons.py STOCK_framework-magic.jar STOCK_CubeRes.hnp OUTPUT_FOLDER

CubeResourcesAdapter.handleOriginDrawable() asks DadaForcedIcon first. The boot image has to be compiled again for the
new framework-magic.jar, otherwise every app starts with uncompiled framework code.
"""
import re
import struct
import sys
import zipfile
from pathlib import Path

from patchlib import BUILD_TOOLS, ROOT, assemble, compile_java, disassemble, fresh, replace_once, run

DEX = 'classes2.dex'
ADAPTER = 'hihonor/android/hncube/CubeResourcesAdapter'
ARGUMENTS = '(Landroid/content/res/Resources;Landroid/graphics/drawable/Drawable;Landroid/graphics/Bitmap;I)Landroid/graphics/Bitmap;'
HOOK = f'''
    invoke-static {{p0, p1, p2, p3}}, Lhihonor/android/hncube/DadaForcedIcon;->create{ARGUMENTS}

    move-result-object v0

    if-eqz v0, :dada_original

    invoke-static {{p0, v0, p3}}, L{ADAPTER};->handleRoundCorner(Landroid/content/res/Resources;Landroid/graphics/Bitmap;I)Landroid/graphics/Bitmap;

    move-result-object v0

    if-eqz v0, :dada_original

    return-object v0

    :dada_original
'''
KIDS = 'res/drawable/com_hihonor_parentcontrol.xml'
WRONG_PLATE, PLATE = 0x020502ac, 0x020502a9   # light2_fg_color4 -> bg_start2, as in the drawings with the same marks


def hook(tree):
    path = tree / f'{ADAPTER}.smali'
    code = path.read_text()
    start = next(m.start() for m in re.finditer(r'^\.method.*$', code, re.M) if f' handleOriginDrawable{ARGUMENTS}' in m.group())
    end = code.index('.end method', start)
    first = f'    invoke-static {{p0, p3}}, L{ADAPTER};->initMaskAndBg('
    path.write_text(code[:start] + replace_once(code[start:end], first, HOOK + first) + code[end:])


def exchange(source, name, content, target):
    """Copy the archive with one new entry, uncompressed files aligned to 4 bytes as ART needs them."""
    raw = target.with_suffix('.raw')
    with zipfile.ZipFile(source) as old, zipfile.ZipFile(raw, 'w') as new:
        for item in old.infolist():
            new.writestr(item, content if item.filename == name else old.read(item))
    run(BUILD_TOOLS / 'zipalign', '-f', '4', raw, target)
    raw.unlink()
    print(f'{target}: {target.stat().st_size:,} B')


def patched_dex(jar):
    build = fresh(ROOT / 'build/icons')
    tree, added = build / 'smali', build / 'added.zip'
    disassemble(jar, DEX, tree)
    with zipfile.ZipFile(added, 'w') as package:
        package.writestr('classes.dex', compile_java(build, ROOT / 'icons'))
    disassemble(added, 'classes.dex', build / 'added')
    for path in (build / 'added').rglob('*.smali'):
        target = tree / path.relative_to(build / 'added')
        if target.exists():
            raise RuntimeError(f'{target} exists already')
        target.write_bytes(path.read_bytes())
    hook(tree)
    return assemble(tree, build / DEX)


def main():
    jar, drawings, output = map(Path, sys.argv[1:])
    output.mkdir(parents=True, exist_ok=True)
    exchange(jar, DEX, patched_dex(jar), output / 'framework-magic.jar')
    with zipfile.ZipFile(drawings) as archive:
        kids = archive.read(KIDS)
    old, new = struct.pack('<I', WRONG_PLATE), struct.pack('<I', PLATE)
    exchange(drawings, KIDS, replace_once(kids, old, new), output / 'CubeRes.hnp')


if __name__ == '__main__':
    main()
