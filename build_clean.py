#!/usr/bin/env python3
"""
Простая сборка APK по аналогии с TerminalIME_1.apk.
1. aapt package → всё кроме DEX (манифест + ресурсы как RAW XML)
2. Заменяем DEX на свежий
3. Подписываем
4. Копируем в Download (ТОЛЬКО конечный файл!)
"""
import zipfile, os, shutil, subprocess

BASE = '/data/data/com.termux/files/home/ime-project'
APKBUILD = f'{BASE}/apk-build'
KEYSTORE = '/data/data/com.termux/files/home/.android/debug.keystore'
DEST = '/storage/emulated/0/Download/TerminalIME_2.apk'

# 1. Проверяем и компилируем DEX если нужно
dex_src = f'{BASE}/out-dex/dex-out/classes.dex'
if not os.path.exists(dex_src):
    print('[1/5] Нет DEX — компилируем Java...')
    subprocess.run(['javac', '-d', f'{BASE}/out-dex', '-encoding', 'UTF-8',
                    '-cp', f'{BASE}/tmp-android-jar',
                    f'{BASE}/src/org/terminalime/TerminalIME.java',
                    f'{BASE}/src/org/terminalime/SettingsActivity.java'],
                   capture_output=True)
    
    class_path = '/data/data/com.termux/files/home/dex-list-final.txt'
    find_out = subprocess.run(['find', f'{BASE}/out-dex', '-name', '*.class'],
                               capture_output=True, text=True)
    with open(class_path, 'w') as f:
        f.write(find_out.stdout)
    
    os.makedirs(f'{BASE}/out-dex/dex-out', exist_ok=True)
    result = subprocess.run(['d8', '--output', f'{BASE}/out-dex/dex-out/',
                             '--lib', f'{BASE}/tmp-android-jar',
                             '@' + class_path],
                            capture_output=True, text=True)
    if result.returncode != 0 or not os.path.exists(dex_src):
        print(f'ERROR: {result.stderr[:200]}')
        exit(1)

print(f'[2/5] DEX готов: {os.path.getsize(dex_src)} bytes')

# 2. Создаём APK-основу через aapt
print('[3/5] aapt package...')
# Копируем манифест в apk-build
shutil.copy(f'{BASE}/AndroidManifest_v2.xml', f'{APKBUILD}/AndroidManifest.xml')

result = subprocess.run([
    'aapt', 'package', '-f',
    '-M', f'{APKBUILD}/AndroidManifest.xml',
    '-S', f'{APKBUILD}/res',       # используем уже подготовленную res/ папку
    '-A', f'{APKBUILD}/assets',
    '-I', f'{APKBUILD}/android.jar',
    '-F', f'{APKBUILD}/TerminalIME_base.apk'
], capture_output=True, text=True)

if result.returncode != 0:
    print(f'aapt error:\n{result.stderr}')
    exit(1)

base_apk = f'{APKBUILD}/TerminalIME_base.apk'
if not os.path.exists(base_apk):
    print('Base APK not created')
    exit(1)

print(f'    Base: {os.path.getsize(base_apk)} bytes')

# 3. Читаем базу и заменяем DEX — убираем дубликаты версий
print('[4/5] Замена DEX + добавление raw ресурсов...')

# Бинарные файлы от aapt (ТОЛЬКО манифест + arsc)
binary_entries = {}
with zipfile.ZipFile(base_apk, 'r') as zin:
    for info in zin.infolist():
        name = info.filename
        if name == 'classes.dex':
            continue
        if '-v' in name or name.startswith('META-INF'):
            continue
        # Только бинарные файлы
        if name not in ('AndroidManifest.xml', 'resources.arsc'):
            continue
        binary_entries[name] = zin.read(name)

# Создаём APK: бинарные ресурсы от aapt + RAW values + DEX
with zipfile.ZipFile(f'{APKBUILD}/TerminalIME_unsigned.apk', 'w', compression=zipfile.ZIP_DEFLATED) as zout:
    # Бинарные файлы от aapt (манифест + arsc)
    for name, data in binary_entries.items():
        mi = zipfile.ZipInfo(name)
        zout.writestr(mi, data)
    
    # BINARY ресурсы от aapt (drawable, xml) — как в TerminalIME_1
    raw_binaries = ['res/drawable/ic_launcher.xml', 'res/xml/method.xml']
    with zipfile.ZipFile(base_apk, 'r') as zin:
        for info in zin.infolist():
            if info.filename in raw_binaries:
                zout.writestr(info, zin.read(info))
    
    # RAW текстовые ресурсы values/ — как в TerminalIME_1
    for src, arc in [
        (f'{BASE}/res/values/strings.xml', 'res/values/strings.xml'),
        (f'{BASE}/res/values/colors.xml', 'res/values/colors.xml'),
        (f'{BASE}/res/values/styles.xml', 'res/values/styles.xml'),
    ]:
        zout.write(src, arc)
    
    # DEX
    zout.write(dex_src, 'classes.dex')

unsig_size = os.path.getsize(f'{APKBUILD}/TerminalIME_unsigned.apk')
print(f'    Незаподписанный: {unsig_size} bytes')

# Проверка структуры
print('\n📦 До подписания:')
with zipfile.ZipFile(f'{APKBUILD}/TerminalIME_unsigned.apk', 'r') as z:
    for i in sorted(z.infolist(), key=lambda x: x.filename):
        if not i.filename.endswith('/'):
            print(f'   {i.filename:35s} {i.file_size:>7} B')

# 4. Подписываем
print(f'\n[5/5] Подписание apksigner...')
cmd = [
    'apksigner', 'sign', '--v1-signing-enabled', 'true',
    '--v2-signing-enabled', 'true',
    '--ks', KEYSTORE, '--ks-pass', 'pass:android',
    '--ks-key-alias', 'androiddebugkey', '--key-pass', 'pass:android',
    f'{APKBUILD}/TerminalIME_unsigned.apk'
]
result = subprocess.run(cmd, capture_output=True, text=True)

if result.returncode == 0:
    final_apk = f'{APKBUILD}/TerminalIME_unsigned.apk'
    final_size = os.path.getsize(final_apk)
    
    # КОПИРУЕМ ТОЛЬКО КОНЕЧНЫЙ ФАЙЛ
    shutil.copy2(final_apk, DEST)
    print(f'\n✅ Готово! Скопирован в: {DEST}')
    print(f'   Размер: {final_size} bytes')
    
    # Верификация подписи
    verif = subprocess.run(['apksigner', 'verify', '--verbose', final_apk],
                           capture_output=True, text=True)
    for line in verif.stdout.split('\n'):
        if 'Verified using v' in line:
            print(f'   {line}')
else:
    print(f'❌ Ошибка:\n{result.stderr[:500]}')
