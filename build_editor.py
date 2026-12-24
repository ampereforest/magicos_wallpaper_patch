#!/usr/bin/env python3
"""Honor's wallpaper editor: screen-shaped pictures are shown whole, wallpapers are stored without JPEG blocks, and the icon
styles in the wallpaper's colours are shown as they really look.

The editor asks an AI for the section to show, also for 1200x2670 pictures, and enlarged them off centre. Other pictures
still go through the AI. Honor's signing block is kept: Android reads the certificate of apps on the system partition
without checking the contents again.

Usage: build_editor.py STOCK_HnWallpaperEditor.apk OUTPUT.apk
"""
import re
import struct
import sys
import zipfile
import zlib
from pathlib import Path

from patchlib import ROOT, add, assemble, check_links, compile_java, disassemble, fresh, method, patch, replace_once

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


def live_icons(tree):
    """The two icon styles with themed icons: selected, applied and shown as what they are (LiveIcons)."""
    live = 'Lcom/dada/wallpaper/LiveIcons;'
    context, title = 'Landroid/content/Context;', 'Ljava/lang/String;'
    patch(tree / 'jc/d.smali', f'.method public static c({context})I', '    if-nez p0, :cond_18\n\n    return v0\n\n    :cond_18\n    return v1\n', f"""    if-nez p0, :cond_18

    return v0

    :cond_18
    invoke-static {{v2, v1}}, {live}->colourType({context}I)I

    move-result v1

    return v1
""")
    # v2 is free from here on: keep the context for the call above.
    patch(tree / 'jc/d.smali', f'.method public static c({context})I', f'    invoke-static {{p0}}, Lcom/facebook/imagepipeline/nativecode/b;->N({context})Z\n',
          f'    move-object v2, p0\n\n    invoke-static {{p0}}, Lcom/facebook/imagepipeline/nativecode/b;->N({context})Z\n')
    # Honor's icons of "Color" also come when the page opens, and after every change of colours.
    header, loaded = '.method public final c(Ljava/lang/Object;)Ljava/lang/Object;', 'Lhd/c;->%s(IZ)Ljava/util/LinkedHashMap;\n\n    move-result-object %s\n'
    glass = f'    invoke-static {{%s, v3}}, {live}->glass(Ljava/util/LinkedHashMap;{context})Ljava/util/LinkedHashMap;\n\n    move-result-object %s\n'
    patch(tree / 'fd/j.smali', header, loaded % ('h', 'v2'), loaded % ('h', 'v2') + f'\n    iget-object v3, p0, Lfd/j;->d:{context}\n\n' + glass % ('v2', 'v2'))
    patch(tree / 'fd/j.smali', header, loaded % ('i', 'p0'), loaded % ('i', 'p0') + '\n' + glass % ('p0', 'p0'))
    switch = f'    const-string v0, "setThemedIconEnabled enable is "\n'
    patch(tree / 'com/facebook/imagepipeline/nativecode/b.smali', f'.method public static U({context}Z)V', switch,
          f'    invoke-static {{p0, p1}}, {live}->themed({context}Z)Z\n\n    move-result p1\n\n' + switch)
    first = '    :cond_4\n    invoke-static {}, Li7/e;->v()Li7/e;\n'
    patch(tree / 'com/hihonor/theme/feature/home/fragment/HomeEditViewModel.smali', f'.method public final v({context}', first,
          first.replace('    invoke-static {}', f'    invoke-static {{p1}}, {live}->apply({context})V\n\n    invoke-static {{}}'))
    icons = 'Ljava/util/LinkedHashMap;'
    for header, call in ((f'.method public final declared-synchronized j(Ljava/io/File;I{title}Z){icons}',
                          f'    invoke-virtual {{v0, p1, p2, p3, p4}}, Lhd/k;->e(Ljava/io/File;I{title}Z){icons}\n\n    move-result-object p1\n'),
                         (f'.method public final declared-synchronized k(Ljava/io/File;I{title}Z){icons}',
                          f'    invoke-virtual {{p4, p1, p2, p3}}, Lhd/k;->f(Ljava/io/File;I{title}){icons}\n\n    move-result-object p1\n')):
        patch(tree / 'hd/c.smali', header, call, call + f"""
    iget-object p2, p0, Lhd/c;->a:{context}

    invoke-static {{p1, p2}}, {live}->replace({icons}{context}){icons}

    move-result-object p1
""")
    patch(tree / 'hd/c.smali', f'.method public static g(Ljava/io/File;Z){title}', 'invoke-virtual {p0}, Ljava/io/File;->lastModified()J',
          f'invoke-static {{p0}}, {live}->stamp(Ljava/io/File;)J')
    bitmap = 'Landroid/graphics/Bitmap;'
    patch(tree / 'bd/c.smali', '.method public final k(', f'invoke-static {{v0}}, Landroid/graphics/BitmapFactory;->decodeFile({title}){bitmap}',
          f'invoke-static {{v0, p2}}, {live}->tile({title}Lpb/a;){bitmap}')
    # Honor's list of glass styles decides which tiles come first and which are drawn on glass.
    for name in ('ae/c', 'com/hihonor/gallery/wallpaper/b2', 'com/hihonor/theme/feature/dataManager/theme/b'):
        path = tree / f'{name}.smali'
        found = re.findall(r'(    const v\d+, 0x7f03004b\n\n    invoke-virtual \{[^}]*\}, Landroid/content/res/Resources;->getStringArray'
                           r'\(I\)\[Ljava/lang/String;\n\n    move-result-object (\w+)\n)', path.read_text())
        if len(found) != 1:
            raise RuntimeError(f'{name}: {len(found)} lists of glass styles')
        code, target = found[0]
        path.write_text(replace_once(path.read_text(), code, code + f'''
    invoke-static {{{target}}}, {live}->glassStyles([Ljava/lang/String;)[Ljava/lang/String;

    move-result-object {target}
'''))


def patched_dex(stock, build):
    tree, second = build / 'smali', build / 'smali2'
    disassemble(stock, DEX, tree)
    target = tree / f'{ANSWER}.smali'
    target.write_text(correct_section(target.read_text()))
    store_smooth(tree)
    live_icons(tree)
    disassemble(stock, 'classes2.dex', second)
    dex = compile_java(build, ROOT / 'editor')
    check_links(dex, [tree, second], build)
    add(dex, tree, build)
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
