#!/usr/bin/env python3
"""
Перекомпеляция TerminalIME — один файл, один запуск.
Заменяет classes.dex в рабочем APK, ставит свежую подпись, копирует в Download.
"""
import zipfile, os, subprocess, shutil, sys

WORKING_APK = '/storage/emulated/0/Download/TerminalIME_3.apk'  # База, проверенная на этом устройстве
NEW_DEX = 'out-dex/dex-out/classes.dex'
KEYSTORE = os.path.expanduser('~/.android/debug.keystore')
OUTPUT_APK = 'apk-build/TerminalIME_signed.apk'
DEST = '/storage/emulated/0/Download/TerminalIME.apk'

# ─── Проверки ────────────────────────────────────────
if not os.path.exists(NEW_DEX):
    print('❌ Классы не скомпилированы. Запусти ./build.sh сначала.')
    sys.exit(1)
if not os.path.exists(WORKING_APK):
    print(f'❌ Не найден рабочий seed: {WORKING_APK}')
    sys.exit(1)
if not os.path.exists(KEYSTORE):
    print('❌ Keystore не найден. Сначала запусти ./build.sh один раз.')
    sys.exit(1)

# ─── 1. Заменяем DEX в рабочей базе, убиваем старую подпись ───
print('=== Перекомпиляция TerminalIME ===\n')

z_in = zipfile.ZipFile(WORKING_APK, 'r')
entries_raw = list(z_in.infolist())
z_in.close()

print(f'Рабочая база: {os.path.basename(WORKING_APK)} ({len(entries_raw)} файлов)')
for item in entries_raw:
    if item.filename.startswith('META-INF/'):
        print(f'  🗑 Удалить: {item.filename}')

filtered = [(e) for e in entries_raw if not e.filename.startswith('META-INF/')]
print(f'  Останется файлов: {len(filtered)}')

with zipfile.ZipFile(OUTPUT_APK, 'w', compression=zipfile.ZIP_DEFLATED) as z_out:
    with zipfile.ZipFile(WORKING_APK, 'r') as z_seed:
        for item in entries_raw:
            if item.filename.startswith('META-INF/'):
                continue
            
            if item.filename == 'classes.dex':
                dex_data = open(NEW_DEX, 'rb').read()
                print(f'\n  Новый DEX: {len(dex_data):,} bytes (старый: {item.file_size:,})')
                mi = zipfile.ZipInfo('classes.dex', date_time=(2026, 12, 7, 17, 0, 0))
                mi.compress_type = zipfile.ZIP_DEFLATED
                z_out.writestr(mi, dex_data)
                continue
            
            orig_data = z_seed.read(item.filename)
            
            mi = zipfile.ZipInfo(item.filename, date_time=item.date_time)
            mi.comment = item.comment
            mi.extra = item.extra
            mi.create_system = item.create_system
            mi.external_attr = item.external_attr
            mi.compress_type = item.compress_type
            z_out.writestr(mi, orig_data)

size = os.path.getsize(OUTPUT_APK)
print(f'\n✅ APK собран: {size} bytes ({size/1024:.1f} KB)\n')

# ─── 2. Подписываем ───────────────────────────────────
print('[2/2] Подпись...\n')
rv = subprocess.run([
    'apksigner', 'sign',
    '--v1-signing-enabled', 'true',
    '--v2-signing-enabled', 'true',
    '--ks', KEYSTORE,
    '--ks-pass', 'pass:android',
    '--ks-key-alias', 'androiddebugkey',
    '--key-pass', 'pass:android',
    OUTPUT_APK
])

if rv.returncode != 0:
    print('❌ Подпись провалилась!')
    sys.exit(1)

print('  Подпись пройдена\n')

# ─── 3. Копируем в Download ───────────────────────────
shutil.copy(OUTPUT_APK, DEST)
final_size = os.path.getsize(DEST)
print(f'📦 Скопирован в: {DEST}\n')
print(f'💾 Размер: {final_size:,} bytes ({final_size/1024:.1f} KB)')
print('\n✅ Всё готово! Открой файловый менеджер → Downloads → TerminalIME.apk → Install')
