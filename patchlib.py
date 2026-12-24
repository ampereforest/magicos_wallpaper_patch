"""Shared build steps: compile Java against stubs, patch smali, repack and sign.

Configure with environment variables:
  ANDROID_SDK   SDK folder with build-tools/ and platforms/
  BAKSMALI, SMALI   paths of the two jars
  KEYSTORE, KEY_ALIAS, KEYSTORE_PASS, KEY_PASS   your own signing key
"""
import os
from pathlib import Path
import re
import shutil
import subprocess
import zipfile

ROOT = Path(__file__).resolve().parent
SDK = Path(os.environ['ANDROID_SDK'])
BUILD_TOOLS = sorted((SDK / 'build-tools').iterdir())[-1]
ANDROID_JAR = sorted((SDK / 'platforms').glob('android-*/android.jar'))[-1]
IN_FRAMEWORK = ('Lcom/hihonor/android/graphics/material/', 'Lcom/hihonor/android/widget/ImageView;')   # In framework-magic.jar, not in the apps.
ROOT_CLASSES = ('Ljava/lang/Object;', 'Ljava/lang/Enum;')
INHERITED = ('<init>', 'clone', 'equals', 'getClass', 'hashCode', 'toString', 'name', 'ordinal', 'valueOf')
SIGNATURE = re.compile(r'META-INF/(MANIFEST\.MF|[^/]+\.(RSA|SF|DSA|EC))|assets/dexopt/.*')


def run(*args):
    subprocess.run([str(value) for value in args], check=True)


def fresh(path):
    if path.exists():
        shutil.rmtree(path)
    path.mkdir(parents=True)
    return path


def compile_java(build, module=ROOT):
    """Compile src/ against stubs/; return the dex bytes."""
    stubs, classes, dex = (fresh(build / name) for name in ('stubs', 'classes', 'dex'))
    run('javac', '-nowarn', '--release', '17', '-cp', ANDROID_JAR, '-d', stubs, *sorted((module / 'stubs').rglob('*.java')))
    run('javac', '--release', '17', '-cp', f'{ANDROID_JAR}:{stubs}', '-d', classes, *sorted((module / 'src').rglob('*.java')))
    run('java', '-cp', BUILD_TOOLS / 'lib/d8.jar', 'com.android.tools.r8.D8', '--release', '--min-api', '35',
        '--lib', ANDROID_JAR, '--classpath', stubs, '--output', dex, *sorted(classes.rglob('*.class')))
    return (dex / 'classes.dex').read_bytes()


def disassemble(apk, dex, tree):
    fresh(tree)
    run('java', '-jar', os.environ['BAKSMALI'], 'disassemble', '--api', '36', f'{apk}/{dex}', '-o', tree)


def assemble(tree, dex):
    run('java', '-jar', os.environ['SMALI'], 'assemble', '--api', '36', tree, '-o', dex)
    return dex.read_bytes()


def method(code, header):
    """Return (start, end) of the one method whose .method line starts with header."""
    starts = [m.start() for m in re.finditer(re.escape(header), code)]
    if len(starts) != 1:
        raise RuntimeError(f'{len(starts)} methods match {header}')
    return starts[0], code.index('.end method', starts[0]) + len('.end method')


def replace_once(code, old, new):
    if code.count(old) != 1:
        raise RuntimeError(f'Anchor found {code.count(old)} times: {old[:80]!r}')
    return code.replace(old, new)


def patch(path, header, old, new):
    """Replace one piece of one method in a smali file."""
    code = path.read_text()
    start, end = method(code, header)
    path.write_text(code[:start] + replace_once(code[start:end], old, new) + code[end:])


def add(dex, tree, build):
    """Put new classes into the disassembled dex of an app."""
    with zipfile.ZipFile(build / 'new.zip', 'w') as package:
        package.writestr('classes.dex', dex)
    disassemble(build / 'new.zip', 'classes.dex', build / 'new')
    shutil.copytree(build / 'new', tree, dirs_exist_ok=True)


def repack_and_sign(original, replacements, output, build):
    unsigned, aligned = build / 'unsigned.apk', build / 'aligned.apk'
    pending = dict(replacements)
    with zipfile.ZipFile(original) as source, zipfile.ZipFile(unsigned, 'w') as target:
        for info in source.infolist():
            if SIGNATURE.fullmatch(info.filename):
                continue   # The old signature, and a baseline profile that describes the old dex.
            data = pending.pop(info.filename, None)
            target.writestr(info, source.read(info) if data is None else data)
        for extra, data in pending.items():
            target.writestr(zipfile.ZipInfo(extra, (2008, 1, 1, 0, 0, 0)), data, zipfile.ZIP_STORED)
    run(BUILD_TOOLS / 'zipalign', '-P', '16', '-f', '4', unsigned, aligned)
    run('java', '-jar', BUILD_TOOLS / 'lib/apksigner.jar', 'sign', '--ks', os.environ['KEYSTORE'],
        '--ks-key-alias', os.environ['KEY_ALIAS'], '--ks-pass', 'env:KEYSTORE_PASS', '--key-pass', 'env:KEY_PASS',
        '--v1-signing-enabled', 'false', '--v2-signing-enabled', 'true', '--v3-signing-enabled', 'true',
        '--out', output, aligned)
    print(f'{output}: {output.stat().st_size:,} B')


def check_links(dex, trees, build):
    """Fail when the added code names a class, field or method that the app does not have."""
    added = build / 'added'
    (build / 'added.dex').write_bytes(dex)
    fresh(added)
    run('java', '-jar', os.environ['BAKSMALI'], 'disassemble', '--api', '36', build / 'added.dex', '-o', added)
    files = [path for tree in (added, *trees) for path in tree.rglob('*.smali')]
    classes = {}
    for path in files:
        text = path.read_text()
        name = re.match(r'\.class .*?(L[^;]+;)', text).group(1)
        parents = re.findall(r'^\.(?:super|implements) (L[^;]+;)', text, re.M)
        members = {line.split(' = ')[0].split()[-1] for line in re.findall(r'^\.(?:field|method) .*', text, re.M)}
        classes[name] = parents, members

    def has(name, member):
        if name not in classes:
            # Every class inherits these two; other Android classes are not checked.
            return name not in ROOT_CLASSES or member.split('(')[0] in INHERITED
        parents, members = classes[name]
        return member in members or any(has(parent, member) for parent in parents)

    code = '\n'.join(path.read_text() for path in added.rglob('*.smali'))
    missing = sorted(f'{name}->{member}' for name, member in set(re.findall(r'(L[\w/$-]+;)->(\S+)', code)) if not has(name, member))
    missing += sorted(name for name in set(re.findall(r'L[\w/$-]+;', code))
                      if name.startswith('Lcom/hihonor/') and not name.startswith(IN_FRAMEWORK) and name not in classes)
    if missing:
        raise RuntimeError('Not in the app: ' + ', '.join(missing))
