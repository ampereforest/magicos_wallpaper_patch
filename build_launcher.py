#!/usr/bin/env python3
"""HnLauncher6.apk: glass behind the icons of "Transparent Light" and "Transparent Dark", and a calendar icon whose date is always visible.

Usage: build_launcher.py STOCK_HnLauncher6.apk OUTPUT.apk
"""
import re
import sys
import zipfile
from pathlib import Path

from build_editor import exchange
from patchlib import ROOT, add, assemble, check_links, compile_java, disassemble, fresh, patch

COLOURS = 'com/hihonor/android/launcher/icons/color/IconColorManager.smali'
GLASS = 'com/hihonor/android/launcher/transparentmode/TransparentModeMgr.smali'


def visible_date(path):
    done = '    return-object v0\n'
    header = '.method public static getCalenderTextColor(Landroid/content/Context;)[I'
    patch(path, header, header + '\n    .registers 3\n', header + '\n    .registers 4\n\n    move-object v2, p0\n')
    patch(path, header, done, '    invoke-static {v2, v0}, Lcom/dada/home/DateColours;->complete(Landroid/content/Context;[I)[I\n\n    move-result-object v0\n\n' + done)


def themed_glass(path):
    """Honor: never glass while themed icons are on."""
    themed = '    invoke-static {}, Lcom/hihonor/android/launcher/ThemedIconUtils;->isThemedIconEnabled()Z\n\n    move-result v0\n\n    if-eqz v0, :cond_8\n'
    patch(path, '.method public final isTransparentIcon()Z', themed, themed + '''
    invoke-static {}, Lhihonor/android/hncube/DadaGlass;->active()Z

    move-result v0

    if-nez v0, :cond_8
''')


def main():
    stock, out = map(Path, sys.argv[1:3])
    build = fresh(ROOT / 'build/launcher')
    with zipfile.ZipFile(stock) as apk:
        trees = {name: build / name.removesuffix('.dex') for name in apk.namelist() if re.fullmatch(r'classes\d*\.dex', name)}
    for name, tree in trees.items():
        disassemble(stock, name, tree)
    home = {path: next(name for name, tree in trees.items() if (tree / path).exists()) for path in (COLOURS, GLASS)}
    visible_date(trees[home[COLOURS]] / COLOURS)
    themed_glass(trees[home[GLASS]] / GLASS)
    added = compile_java(build, ROOT / 'launcher')
    check_links(added, list(trees.values()), build)
    add(added, trees[home[GLASS]], build)
    apk = bytearray(stock.read_bytes())
    for name in sorted(set(home.values())):
        apk = bytearray(exchange(apk, name, assemble(trees[name], build / name)))
    out.write_bytes(apk)
    with zipfile.ZipFile(stock) as old, zipfile.ZipFile(out) as new:
        differing = {i.filename for i in old.infolist() if old.read(i) != new.read(i.filename)}
    if differing != set(home.values()):
        raise RuntimeError(f'Unexpected difference: {differing}')


if __name__ == '__main__':
    main()
