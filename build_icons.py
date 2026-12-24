#!/usr/bin/env python3
"""Themed icons for every app and for the glass styles: patch framework-magic.jar and the Kids mode drawing in CubeRes.hnp.

Usage: build_icons.py STOCK_framework-magic.jar STOCK_CubeRes.hnp OUTPUT_FOLDER

CubeResourcesAdapter.handleOriginDrawable() asks DadaForcedIcon first. The boot image has to be compiled again for the
new framework-magic.jar, otherwise every app starts with uncompiled framework code.
"""
import re
import struct
import sys
import zipfile
from pathlib import Path

from patchlib import BUILD_TOOLS, ROOT, assemble, compile_java, disassemble, fresh, method, replace_once, run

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


def palette(path):
    """Colours and drawings of the glass styles come from DadaPalette. dadaBuild() is getCubeResources() without its cache."""
    size = 'static blacklist sStandardBgSize:I'
    code = replace_once(path.read_text(), f'.field private {size}', f'.field {size}')
    resources, hook = 'Landroid/content/res/Resources;', 'Lhihonor/android/hncube/DadaPalette;'
    start, end = method(code, f'.method private static blacklist getCubeResources({resources}){resources}')
    body, field = code[start:end], f'Lhihonor/android/hncube/CubeResources;->mResources:{resources}'
    build = replace_once(body, 'private static blacklist getCubeResources(', 'static blacklist dadaBuild(')
    for old, new in ((f'sget-object v0, {field}\n\n    if-eqz', 'const/4 v0, 0x0\n\n    if-eqz'), (f'    sput-object v1, {field}\n', ''),
                     (f'sget-object v2, {field}', 'move-object v2, v1')):
        build = replace_once(build, old, new)
    first = '    :cond_4\n'
    if body.count(first) != 1:
        raise RuntimeError('getCubeResources starts differently')
    body = body.replace(first, first + f"""
    invoke-static {{}}, {hook}->drawings(){resources}

    move-result-object v0

    if-eqz v0, :dada_normal

    return-object v0

    :dada_normal
""")
    code = code[:start] + body + '\n\n' + build + code[end:]
    start, end = method(code, f'.method public static blacklist getAdaptResource({resources}Ljava/lang/String;){resources}')
    code = code[:start] + replace_once(code[start:end], '    return-object v0\n', f"""    invoke-static {{v0}}, {hook}->colours({resources}){resources}

    move-result-object v0

    return-object v0
""") + code[end:]
    start, end = method(code, '.method public static blacklist clearCache()V')
    path.write_text(code[:start] + replace_once(code[start:end], '    return-void\n', f'    invoke-static {{}}, {hook}->clear()V\n\n    return-void\n') + code[end:])


def glass(tree):
    """Icon styles "Transparent Light" and "Transparent Dark": every themed drawing passes DadaGlass, which acts only in a transparent style."""
    path = tree / 'hihonor/android/hncube/CubeResourcesAdapter.smali'
    code = path.read_text()
    resized = 'Lhihonor/android/hncube/CubeResources;->resizeVectorDrawable(Landroid/graphics/drawable/Drawable;)V\n'
    code = replace_once(code, resized, resized + """
    invoke-static {p0, v1}, Lhihonor/android/hncube/DadaGlass;->drawing(Landroid/content/res/Resources;Landroid/graphics/drawable/Drawable;)Landroid/graphics/drawable/Drawable;

    move-result-object v1
""")
    layered = '-><init>(Landroid/graphics/drawable/Drawable;Landroid/graphics/drawable/Drawable;)V\n'
    code = replace_once(code, layered, layered + """
    invoke-static {p1, v5, v2, v3, p4}, Lhihonor/android/hncube/DadaGlass;->layer(Landroid/content/res/Resources;Landroid/graphics/drawable/Drawable;Landroid/graphics/drawable/Drawable;[II)Landroid/graphics/drawable/Drawable;

    move-result-object v5
""")
    path.write_text(code)
    palette(tree / 'hihonor/android/hncube/CubeResources.smali')
    path = tree / 'hihonor/android/resources/HnResourcesCacheUtils.smali'
    reader = 'static blacklist getConfigBoolean(Ljava/lang/String;)Z'
    path.write_text(replace_once(path.read_text(), f'.method private {reader}', f'.method public {reader}'))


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
    glass(tree)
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
