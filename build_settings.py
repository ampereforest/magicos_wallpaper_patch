#!/usr/bin/env python3
"""HnThemeSetting.apk (Settings > Home screen & style > Icons): the dynamic styles turn themed icons on, other styles turn them
off; their cards and pages show the icons as Home draws them now, in the wallpaper's palette.

Usage: build_settings.py STOCK_HnThemeSetting.apk OUTPUT.apk
"""
import sys
import zipfile
from pathlib import Path

from build_editor import exchange
from patchlib import ROOT, add, assemble, check_links, compile_java, disassemble, fresh, patch

APP = 'com/android/settings/thememanager'
INFO = f'L{APP}/common/DiyDetailInfo;'
DEX = 'classes.dex'


def main():
    stock, out = map(Path, sys.argv[1:3])
    build = fresh(ROOT / 'build/settings')
    tree = build / 'smali'
    disassemble(stock, DEX, tree)
    picture = '    invoke-virtual {p2, p4}, Lcom/hihonor/android/widget/ImageView;->setImageBitmap(Landroid/graphics/Bitmap;)V\n'
    patch(tree / APP / 'adapter/LocalDataAdapter.smali', '.method private setIconPreviewImgs(', picture, picture +
          f'\n    invoke-static {{p2, p4, p1}}, Lcom/dada/icons/IconPreview;->show(Landroid/widget/ImageView;Landroid/graphics/Bitmap;{INFO})V\n')
    view = 'Lcom/hihonor/android/widget/ImageView;'
    pager, header = tree / APP / 'adapter/LocalPagerAdapter.smali', '.method public instantiateItem(Landroid/view/ViewGroup;I)Ljava/lang/Object;'
    # Honor's code reuses p2 for other values, so the style is kept in one more register.
    patch(pager, header, '    .registers 8\n', '    .registers 9\n')
    patch(pager, header, '    :cond_16\n', '    :cond_16\n    move-object v5, p2\n\n')
    patch(pager, header, f'invoke-virtual {{p0, v0, v2}}, L{APP}/adapter/LocalPagerAdapter;->setImageView(Ljava/lang/String;{view})V',
          f'invoke-static {{p0, v0, v2, v5}}, Lcom/dada/icons/IconPreview;->page(L{APP}/adapter/LocalPagerAdapter;Ljava/lang/String;{view}L{APP}/common/ItemInfo;)V')
    off = '    invoke-static {{{}}}, L{}/utils/OtherUtils;->setThemeIconEnabled(Z)V\n'
    applied = '    invoke-static {{{}}}, Lcom/dada/icons/IconPreview;->applied(Ljava/lang/String;)V\n'
    patch(tree / APP / 'apply/ApplyDiyitemTask.smali', '.method private setHwThemeIcon(', off.format('v1', APP),
          f'    iget-object p0, p1, L{APP}/common/ItemInfo;->packagePath:Ljava/lang/String;\n\n' + applied.format('p0'))
    patch(tree / APP / 'apply/ApplyTheme.smali', '.method private applyThemeOper(', off.format('v0', APP), applied.format('p2'))
    stored = ('    invoke-static {v3, v2, v1, v4}, Lcom/hihonor/android/provider/SettingsEx$Secure;->putStringForUser('
              'Landroid/content/ContentResolver;Ljava/lang/String;Ljava/lang/String;I)Z\n')
    patch(tree / APP / 'common/ThemeTool.smali', '.method public static updateThemeInfoToSettings(', stored, stored +
          '\n    invoke-static {v2, v1}, Lcom/dada/icons/IconPreview;->stored(Ljava/lang/String;Ljava/lang/String;)V\n')
    added = compile_java(build, ROOT / 'settings')
    check_links(added, [tree], build)
    add(added, tree, build)
    out.write_bytes(exchange(bytearray(stock.read_bytes()), DEX, assemble(tree, build / DEX)))
    with zipfile.ZipFile(stock) as old, zipfile.ZipFile(out) as new:
        differing = [i.filename for i in old.infolist() if old.read(i) != new.read(i.filename)]
    if differing != [DEX]:
        raise RuntimeError(f'Unexpected difference: {differing}')


if __name__ == '__main__':
    main()
