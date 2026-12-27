#!/usr/bin/env python3
"""Build static Monet overlays for MagicOS 11 themed icons & launcher date/recents corners.

Outputs:
  - MagicOSDadaIconColors.apk (target: androidhnext) -> maps magic_appicon_* to @android:color/system_accent*
  - MagicOSDadaLauncherColors.apk (target: com.hihonor.android.launcher) -> maps calendar date + recents corner radius

Environment variables (same contract as build.py):
  ANDROID_SDK, KEYSTORE, KEY_ALIAS, KEYSTORE_PASS, KEY_PASS
Usage:
  python3 monet_md3e/build_icon_overlays.py OUT_DIR
"""
import os
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

TILES = ('bg_start1', 'bg_end1', 'bg_start2', 'bg_end2')
MARKS = ('light_fg_color', 'light2_fg_color')
DAY = {'tile': 'accent1_100', 'marks': (700, 600, 500, 400, 300, 200, 200)}
NIGHT = {'tile': 'accent2_800', 'marks': (200, 300, 400, 500, 500, 600, 600)}
LAUNCHER_SIZES = {
    'magic_corner_radius_xlarge': '25.5dp',
    'magic_corner_radius_xlarge_local': '30dp',
    'hwbottomsheet_drag_view_radius': '30dp',
}
MANIFEST = '''<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.magicos.overlay.dada.{name}"
    android:versionCode="1" android:versionName="1.0">
    <uses-sdk android:minSdkVersion="34" android:targetSdkVersion="37" />
    <application android:hasCode="false" android:extractNativeLibs="false" />
    <overlay android:targetPackage="{target}" android:isStatic="true" android:priority="900" />
</manifest>
'''
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n'


def find_tools():
    sdk = Path(os.environ['ANDROID_SDK'])
    bt = sorted((sdk / 'build-tools').iterdir())[-1]
    plat = sorted((sdk / 'platforms').glob('android-*'))[-1] / 'android.jar'
    return bt, plat


def values(scheme):
    res = {f'magic_appicon_{tile}': scheme['tile'] for tile in TILES}
    for mark in MARKS:
        res |= {f'magic_appicon_{mark}{n}': f'accent1_{step}' for n, step in enumerate(scheme['marks'], 1)}
    return res


def date_values(scheme):
    return {f'magic_cube_light2_fg_color{n}': f'accent1_{step}' for n, step in enumerate(scheme['marks'][:2], 1)}


def colours_xml(mapping):
    rows = '\n'.join(f'    <color name="{k}">@android:color/system_{v}</color>' for k, v in mapping.items())
    return f'{HEAD}<resources>\n{rows}\n</resources>\n'


def dimens_xml(mapping):
    rows = '\n'.join(f'    <dimen name="{k}">{v}</dimen>' for k, v in mapping.items())
    return f'{HEAD}<resources>\n{rows}\n</resources>\n'


def build_one(bt: Path, android_jar: Path, out_dir: Path, apk: str, name: str, target: str, schemes, sizes=()):
    day, night = schemes
    with tempfile.TemporaryDirectory() as tmp:
        b = Path(tmp)
        files = {
            'res/values/colors.xml': colours_xml(day),
            'res/values-night/colors.xml': colours_xml(night),
            'AndroidManifest.xml': MANIFEST.format(name=name, target=target),
        }
        if sizes:
            files['res/values/dimens.xml'] = files['res/values-v36/dimens.xml'] = dimens_xml(sizes)
        for rel, text in files.items():
            p = b / rel
            p.parent.mkdir(parents=True, exist_ok=True)
            p.write_text(text)
        subprocess.run([str(bt / 'aapt2'), 'compile', '--dir', str(b / 'res'), '-o', str(b / 'res.zip')], check=True)
        subprocess.run([
            str(bt / 'aapt2'), 'link', '-o', str(b / 'raw.apk'),
            '--manifest', str(b / 'AndroidManifest.xml'), '-I', str(android_jar),
            '--no-resource-deduping', str(b / 'res.zip'),
        ], check=True)
        subprocess.run([str(bt / 'zipalign'), '-f', '-P', '16', '4', str(b / 'raw.apk'), str(b / 'aligned.apk')], check=True)
        out_apk = out_dir / apk
        subprocess.run([
            str(bt / 'apksigner'), 'sign',
            '--ks', os.environ['KEYSTORE'],
            '--ks-key-alias', os.environ['KEY_ALIAS'],
            '--ks-pass', 'pass:' + os.environ['KEYSTORE_PASS'],
            '--key-pass', 'pass:' + os.environ['KEY_PASS'],
            '--out', str(out_apk), str(b / 'aligned.apk'),
        ], check=True)
        print(apk, out_apk.stat().st_size, 'bytes')


def main():
    out_dir = Path(sys.argv[1]) if len(sys.argv) > 1 else Path('out')
    out_dir.mkdir(parents=True, exist_ok=True)
    bt, android_jar = find_tools()
    build_one(bt, android_jar, out_dir, 'MagicOSDadaIconColors.apk', 'iconcolors', 'androidhnext',
              (values(DAY), values(NIGHT)))
    build_one(bt, android_jar, out_dir, 'MagicOSDadaLauncherColors.apk', 'launchercolors',
              'com.hihonor.android.launcher', (date_values(DAY), date_values(NIGHT)), LAUNCHER_SIZES)


if __name__ == '__main__':
    main()
