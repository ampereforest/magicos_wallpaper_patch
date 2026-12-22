#!/usr/bin/env python3
"""Build HnThemeManager.apk with the offline "Stock" and "Taro's Pick" rows.

Usage: build.py STOCK_HnThemeManager.apk OUTPUT.apk
"""
from pathlib import Path
import sys

from patchlib import ROOT, assemble, check_links, compile_java, disassemble, fresh, method, replace_once, repack_and_sign

APP = 'com/hihonor/android/thememanager'
HOOK = f'L{APP}/offline/OfflineWallpapers;'


def patch(path, edit):
    path.write_text(edit(path.read_text()))


def add_rows(code):
    """After the page's top spacer is inserted at index 0 (v3 = page id)."""
    start, end = method(code, f'.method static i0(L{APP}/core/recommend/base/BaseRecommendModel;IILlh;')
    anchor = '    invoke-interface {v10, v1, v12}, Ljava/util/List;->add(ILjava/lang/Object;)V\n'
    body = replace_once(code[start:end], anchor, anchor + f'\n    invoke-static {{v10, v3}}, {HOOK}->addRows(Ljava/util/List;I)V\n')
    return code[:start] + body + code[end:]


def open_local_cards(code):
    for name in 'bc':
        start, end = method(code, f'.method public static {name}(L{APP}/logic/recommend/ui/provider/t;')
        body = replace_once(code[start:end], '.registers 4\n', '.registers 6\n')
        anchor = 'NBSActionInstrumentation;->onClickEventEnter(Landroid/view/View;)V\n'
        body = replace_once(body, anchor, anchor + f'''
    invoke-virtual {{p2}}, Landroidx/recyclerview/widget/RecyclerView$a0;->getLayoutPosition()I
    move-result v0
    invoke-virtual {{p1, v0}}, Lcom/chad/library/adapter/base/BaseQuickAdapter;->getItem(I)Ljava/lang/Object;
    move-result-object v0
    invoke-static {{p3, v0}}, {HOOK}->open(Landroid/view/View;Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :online_card
    invoke-static {{}}, Lcom/networkbench/agent/impl/instrumentation/NBSActionInstrumentation;->onClickEventExit()V
    return-void
    :online_card
''')
        code = code[:start] + body + code[end:]
    return code


def attach_in_activity(code):
    start, end = method(code, '.method protected final onCreate(Landroid/os/Bundle;)V')
    anchor = '    invoke-static {}, Lcom/networkbench/agent/impl/instrumentation/NBSAppInstrumentation;->activityCreateEndIns()V\n'
    body = replace_once(code[start:end], anchor, f'''    invoke-virtual {{p0}}, Landroid/app/Activity;->getWindow()Landroid/view/Window;
    move-result-object v0
    invoke-virtual {{v0}}, Landroid/view/Window;->getDecorView()Landroid/view/View;
    move-result-object v0
    iget v1, p0, L{APP}/SystemSettingThemeActivity;->g:I
    invoke-static {{p0, v0, v1}}, {HOOK}->attach(Landroid/app/Activity;Landroid/view/View;I)V
''' + anchor)
    return code[:start] + body + code[end:]


def attach_in_fragment(code):
    name = f'L{APP}/settingspersonalization/fragments/NewWallpaperRecommendMultiTabFragment;'
    start, end = method(code, '.method protected final J()V')
    anchor = f'    invoke-virtual {{p0}}, {name}->a0()I\n'
    at = code.index(anchor, start, end)
    hook = f'''    invoke-virtual {{p0}}, Landroidx/fragment/app/Fragment;->requireActivity()Landroidx/fragment/app/FragmentActivity;
    move-result-object v0
    invoke-virtual {{p0}}, L{APP}/core/recommend/base/BaseFragment;->H()Lzw1;
    move-result-object v1
    invoke-interface {{v1}}, Lzw1;->getRoot()Landroid/view/View;
    move-result-object v1
    invoke-virtual {{p0}}, {name}->a0()I
    move-result v2
    invoke-static {{v0, v1, v2}}, {HOOK}->attach(Landroid/app/Activity;Landroid/view/View;I)V

'''
    return code[:at] + hook + code[at:]


def list_in_customize(code):
    """bo0.a() returns the wallpapers of the theme packages; the local ones join that list."""
    start, end = method(code, '.method public subscribe(Lb11;)V')
    at = code.index('Lbo0;->a(Ljava/util/ArrayList;)Ljava/util/ArrayList;', start, end)
    anchor = '    move-result-object v2\n'
    at = code.index(anchor, at, end) + len(anchor)
    return code[:at] + f'\n    invoke-static {{v2}}, {HOOK}->addToCustomize(Ljava/util/List;)V\n' + code[at:]


def open_from_customize(code):
    """Customize opens a card as part of its theme package; the local image files go to the apply screen instead."""
    start, end = method(code, '.method public final onItemClick(Lcom/chad/library/adapter/base/BaseQuickAdapter;Landroid/view/View;I)V')
    anchor = f'    check-cast p2, L{APP}/common/WallPaperInfo;\n'
    body = replace_once(code[start:end], anchor, anchor + f'''
    iget-object p3, p0, Lcom/chad/library/adapter/base/BaseQuickAdapter;->mContext:Landroid/content/Context;
    invoke-static {{p3, p2}}, {HOOK}->openFromCustomize(Landroid/content/Context;L{APP}/common/WallPaperInfo;)Z
    move-result p3
    if-eqz p3, :theme_package
    return-void
    :theme_package
''')
    return code[:start] + body + code[end:]


def main():
    build, original = fresh(ROOT / 'build'), Path(sys.argv[1])
    tree = build / 'smali'
    disassemble(original, 'classes.dex', tree)
    patch(tree / APP / 'core/recommend/base/BaseRecommendModel.smali', add_rows)
    patch(tree / APP / 'logic/recommend/ui/provider/t$a.smali', open_local_cards)
    patch(tree / APP / 'SystemSettingThemeActivity.smali', attach_in_activity)
    patch(tree / APP / 'settingspersonalization/fragments/NewWallpaperRecommendMultiTabFragment.smali', attach_in_fragment)
    patch(tree / 'jf.smali', list_in_customize)
    patch(tree / APP / 'diyresource/ui/DiyListAdapter.smali', open_from_customize)
    added = compile_java(build)
    second = build / 'smali2'
    disassemble(original, 'classes2.dex', second)
    check_links(added, (tree, second), build)
    repack_and_sign(original, {'classes3.dex': added,
                               'classes.dex': assemble(tree, build / 'classes.dex')}, Path(sys.argv[2]), build)


if __name__ == '__main__':
    main()
