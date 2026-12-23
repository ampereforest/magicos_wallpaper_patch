#!/usr/bin/env python3
"""Honor's wallpaper editor: screen-shaped pictures are shown whole, and wallpapers are stored without JPEG blocks.

The editor asks an AI for the section to show, also for 1200x2670 pictures, and enlarged them off centre. Other pictures
still go through the AI. Honor's signing block is kept: Android reads the certificate of apps on the system partition
without checking the contents again.

Usage: build_editor.py STOCK_HnWallpaperEditor.apk OUTPUT.apk
"""
import re
import shutil
import struct
import sys
import zipfile
import zlib
from pathlib import Path

from patchlib import ROOT, assemble, check_links, compile_java, disassemble, fresh, method, replace_once

DEX = 'classes.dex'
ANSWER = 'y7/c'          # Receives the answer of AiCompositionService
STORES = ('com/hihonor/gallery/wallpaper', 'com/hihonor/theme', 'z2')     # Packages that write wallpaper files
STORE_CALLS = 8
COMPRESS = 'Landroid/graphics/Bitmap;->compress(Landroid/graphics/Bitmap$CompressFormat;ILjava/io/OutputStream;)Z'


def correct_section(code):
    start, end = method(code, '.method public final accept(')
    first = f'    iget v0, p0, L{ANSWER};->a:I\n'
    return code[:start] + replace_once(code[start:end], first, f'''    iget-object v0, p0, L{ANSWER};->c:Lz7/d;

    invoke-static {{p1, v0}}, Lcom/dada/wallpaper/Section;->correct(Ljava/lang/Object;Lz7/d;)V

''' + first) + code[end:]


def store_smooth(tree):
    count = 0
    for path in (path for package in STORES for path in (tree / package).rglob('*.smali')):
        code, found = re.subn(r'invoke-virtual(/range)? (\{[^}]*\}), ' + re.escape(COMPRESS),
                              lambda call: f'invoke-static{call[1] or ""} {call[2]}, Lcom/dada/wallpaper/Quality;->compress('
                                           'Landroid/graphics/Bitmap;Landroid/graphics/Bitmap$CompressFormat;ILjava/io/OutputStream;)Z',
                              path.read_text())
        if found:
            path.write_text(code)
            count += found
    if count != STORE_CALLS:
        raise RuntimeError(f'{count} store calls, expected {STORE_CALLS}')


def patched_dex(stock, build):
    tree, added = build / 'smali', build / 'added.zip'
    disassemble(stock, DEX, tree)
    target = tree / f'{ANSWER}.smali'
    target.write_text(correct_section(target.read_text()))
    store_smooth(tree)
    dex = compile_java(build, ROOT / 'editor')
    check_links(dex, [tree], build)
    with zipfile.ZipFile(added, 'w') as package:
        package.writestr(DEX, dex)
    disassemble(added, DEX, build / 'new')
    shutil.copytree(build / 'new', tree, dirs_exist_ok=True)
    return assemble(tree, build / DEX)


def exchange(apk, name, content):
    """Put new stored content after the last entry, in front of the signing block, and blank the old one."""
    end = apk.rindex(b'PK\x05\x06')
    directory_size, directory = struct.unpack_from('<II', apk, end + 12)
    if apk[directory - 16:directory] != b'APK Sig Block 42':
        raise RuntimeError('No signing block')
    block = directory - struct.unpack_from('<Q', apk, directory - 24)[0] - 8
    records = bytearray(apk[directory:directory + directory_size])
    record = records.index(name.encode()) - 46
    old_size, name_length = struct.unpack_from('<I', records, record + 20)[0], struct.unpack_from('<H', records, record + 28)[0]
    old = struct.unpack_from('<I', records, record + 42)[0]
    old_data = old + 30 + sum(struct.unpack_from('<HH', apk, old + 26))
    apk[old_data:old_data + old_size] = bytes(old_size)
    padding = -(block + 30 + name_length) % 4
    sums = struct.pack('<III', zlib.crc32(content), len(content), len(content))
    flags = struct.unpack_from('<H', apk, old + 6)[0] & ~0x8
    entry = apk[old:old + 6] + struct.pack('<H', flags) + apk[old + 8:old + 14] + sums
    entry += struct.pack('<HH', name_length, padding) + name.encode() + bytes(padding) + content
    records[record + 8:record + 10] = struct.pack('<H', flags)
    records[record + 16:record + 28] = sums
    records[record + 42:record + 46] = struct.pack('<I', block)
    tail = bytearray(apk[end:])
    tail[16:20] = struct.pack('<I', directory + len(entry))
    return apk[:block] + entry + apk[block:directory] + records + tail


def main():
    stock, out = map(Path, sys.argv[1:3])
    out.write_bytes(exchange(bytearray(stock.read_bytes()), DEX, patched_dex(stock, fresh(ROOT / 'build'))))
    with zipfile.ZipFile(stock) as old, zipfile.ZipFile(out) as new:
        differing = [i.filename for i in old.infolist() if old.read(i) != new.read(i.filename)]
    if differing != [DEX]:
        raise RuntimeError(f'Unexpected difference: {differing}')


if __name__ == '__main__':
    main()
