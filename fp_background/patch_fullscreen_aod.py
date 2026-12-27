#!/usr/bin/env python3
"""Keep the lock-screen fingerprint glyph pure white on Full-Screen AoD (zero wallpaper color tint).

Patches com/hihonor/keyguard/fingerprint/KeyguardFingerPrintView.smali inside SystemUI.apk classes2.dex
while preserving Honor's APK Signing Block.

Usage:
  export BAKSMALI=baksmali.jar SMALI=smali.jar
  python3 fp_background/patch_fullscreen_aod.py STOCK_SystemUI.apk OUT_SystemUI.apk
"""
import sys
import tempfile
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build_editor
import patchlib

VIEW = 'com/hihonor/keyguard/fingerprint/KeyguardFingerPrintView.smali'


def main():
    if len(sys.argv) != 3:
        raise SystemExit('Usage: patch_fullscreen_aod.py STOCK_SystemUI.apk OUT_SystemUI.apk')
    src, dst = Path(sys.argv[1]), Path(sys.argv[2])
    with tempfile.TemporaryDirectory() as tmp:
        build = Path(tmp)
        tree = build / 'classes2'
        patchlib.disassemble(src, 'classes2.dex', tree)
        path = tree / VIEW
        code = path.read_text()
        marker = '->hasShownFullScreenAodColor()Z'
        if code.count(marker) != 1:
            raise ValueError('Unexpected full-screen AOD branch count')
        start = code.index(marker)
        end = code.index('    new-instance v2, Landroid/graphics/PorterDuffColorFilter;', start)
        alpha = code.index('    invoke-static {v6, v8}, Lcom/hihonor/keyguard/support/ViewBlur;->changeColorAlpha(IF)I', start)
        if code[alpha:end].strip().splitlines()[-1].strip() != 'move-result v6':
            raise ValueError('Unexpected full-screen tint computation')
        path.write_text(code[:alpha] + '    const/4 v6, -0x1\n\n' + code[end:])
        dex = patchlib.assemble(tree, build / 'classes2.dex')
        dst.write_bytes(build_editor.exchange(bytearray(src.read_bytes()), 'classes2.dex', dex))
    with zipfile.ZipFile(src) as old, zipfile.ZipFile(dst) as new:
        changed = [n for n in new.namelist() if old.read(n) != new.read(n)]
        assert changed == ['classes2.dex'], f'Unexpected changes: {changed}'
    print(dst.name, dst.stat().st_size, 'bytes (only classes2.dex changed)')


if __name__ == '__main__':
    main()
