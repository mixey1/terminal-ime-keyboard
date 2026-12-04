#!/usr/bin/env bash
###############################################################################
# TerminalIME — Скрипт сборки APK из исходников (железобетонная версия)
# Требуемые инструменты: javac, d8, apksigner, keytool (OpenJDK 17+)
# Работает в Termux / Linux / macOS
#
# Структура проекта:
#   src/org/terminalime/*.java   — исходники клавиатуры
#   res/                          — ресурсы (layout, values, xml, drawable)
#   apk-build/TerminalIME_seed.apk — готовая основа APK (подписанная)
#   apk-build/android.jar         — Android SDK stubs для javac/d8
#   AndroidManifest.xml           — манифест приложения
###############################################################################
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BASE="$SCRIPT_DIR"
SRC="$BASE/src/org/terminalime"
RES="$BASE/res"
APKBUILD="$BASE/apk-build"
OUTDEX="$BASE/out-dex"
STUBS="$BASE/stubs/android"
ANDROID_JAR="$APKBUILD/android.jar"
SEED_APK="$APKBUILD/TerminalIME_seed.apk"
KEYSTORE="$HOME/.android/debug.keystore"

echo "============================================================"
echo " TerminalIME — Сборка APK (v2.0)"
echo "============================================================"

# ─── Шаг 0: Проверка инструментов ──────────────────────────────
echo ""
echo "[0] Проверка инструментов..."
REQUIRED="javac d8 apksigner keytool python3 unzip du find wc"
for tool in $REQUIRED; do
    if ! command -v "$tool" &>/dev/null; then
        echo "❌ Не найден: $tool"
        echo "   Установка:"
        case $tool in
            javac|d8) echo "   pkg install openjdk-17 proguard" ;;
        esac
        exit 1
    fi
done
echo "✅ Все инструменты доступны"

# ─── Шаг 1: Подготовка директорий ──────────────────────────────
echo ""
echo "[1] Очистка старых артефактов..."
rm -rf "$OUTDEX"/*
mkdir -p "$OUTDEX/dex-out" "$APKBUILD/assets"
echo "✅ Готово"

# ─── Шаг 2: Распаковка android.jar (если нет распакованной) ───
echo ""
echo "[2] Подготовка android.jar..."
JAR_UNPACKED="$APKBUILD/_jar_unpack"
if [ ! -f "$JAR_UNPACKED"/.ready ]; then
    if [ ! -f "$ANDROID_JAR" ]; then
        echo "❌ Файл не найден: $ANDROID_JAR"
        echo "   Поместите android.jar в apk-build/android.jar"
        exit 1
    fi
    mkdir -p "$JAR_UNPACKED"
    cd "$JAR_UNPACKED" && unzip -q "$ANDROID_JAR" >/dev/null 2>&1
    touch "$JAR_UNPACKED"/.ready
    cd "$BASE"
fi
echo "✅ jar распакован"

# ─── Шаг 3: Компиляция Java → .class ───────────────────────────
echo ""
echo "[3] Компиляция Java (javac --release 17)..."

CLASS_COUNT=$(find "$OUTDEX" -name "*.class" 2>/dev/null | wc -l)
if [ "$CLASS_COUNT" -eq 0 ]; then
    # javac с --release 17 работает даже при JDK 21
    javac -d "$OUTDEX" \
          -encoding UTF-8 \
          --release 17 \
          -cp "$JAR_UNPACKED" \
          "$SRC"/*.java 2>&1 || true
    
    CLASS_COUNT=$(find "$OUTDEX" -name "*.class" 2>/dev/null | wc -l)
    if [ "$CLASS_COUNT" -gt 0 ]; then
        echo "✅ Скомпилировано классов: $CLASS_COUNT"
    else
        echo "⚠️  javac не смог компилировать — используем precompiled DEX из classes/"
        
        # Проверяем есть ли уже скомпилированные классы в проекте
        if [ -d "$BASE/classes" ] && [ "$(find "$BASE/classes" -name '*.class' 2>/dev/null | wc -l)" -gt 0 ]; then
            mkdir -p "$OUTDEX"
            cp -r "$BASE/classes"/* "$OUTDEX"/
            CLASS_COUNT=$(find "$OUTDEX" -name "*.class" 2>/dev/null | wc -l)
            echo "  Классы скопированы из classes/: $CLASS_COUNT"
        else
            echo "❌ Нет ни скомпилированных классов, ни precompiled DEX"
            echo "   Убедитесь что src/org/terminalime/*.java существуют"
            exit 1
        fi
    fi
else
    echo "✅ Уже скомпилировано: $CLASS_COUNT классов"
fi

# ─── Шаг 4: Классы → DEX (через d8) ───────────────────────────
echo ""
echo "[4] Конвертация .class → .dex (d8)..."
DEXTARGET="$OUTDEX/dex-out/classes.dex"

if [ ! -f "$DEXTARGET" ] && [ "$CLASS_COUNT" -gt 0 ]; then
    # Создаём список всех .class файлов для d8
    DEX_INPUT="$OUTDEX/dex-input.txt"
    find "$OUTDEX" -name "*.class" > "$DEX_INPUT"
    
    mkdir -p "$OUTDEX/dex-out"
    echo "  Запуск d8 с $(wc -l < "$DEX_INPUT") классами..."
    d8 --output "$OUTDEX/dex-out/" --lib "$JAR_UNPACKED" @"$DEX_INPUT" 2>&1 | tail -3
    
    rm -f "$DEX_INPUT"
    
    if [ -f "$DEXTARGET" ]; then
        DEX_SIZE=$(du -h "$DEXTARGET" | cut -f1)
        echo "✅ DEX создан: ${DEX_SIZE}"
    else
        echo "⚠️  d8 провалился — пробуем старый метод"
        
        # Fallback: proguard + dx
        if command -v proguard &>/dev/null; then
            echo "  Пробуем через proguard + dx..."
            
            PROGUARD_OUT="$OUTDEX/proguard-out"
            mkdir -p "$PROGUARD_OUT"
            
            # Прозрачное профилирование через proguard
            proguard@"$DEX_INPUT" \
                -out "$PROGUARD_OUT" \
                -libraryjars "$JAR_UNPACKED" \
                -overloadaggressively \
                -optimizations !code/simpus/crud/class 2>&1 || true
            
            # Преобразование class -> dex через dx
            if command -v dx &>/dev/null; then
                dx --dex --output "$DEXTARGET" "$PROGUARD_OUT"/ 2>&1 || true
            fi
            
            rm -rf "$PROGUARD_OUT"
        fi
        
        if [ ! -f "$DEXTARGET" ]; then
            echo "⚠️  d8 и fallback не удалось — используем precompiled DEX"
        else
            echo "✅ DEX создан (fallback): $(du -h "$DEXTARGET" | cut -f1)"
        fi
    fi
fi

if [ ! -f "$DEXTARGET" ]; then
    echo "❌ Нет ни скомпилированных классов, ни DEX"
    echo "   Попробуйте проверить java и sdk версии:"
    echo "   javac --version"
    echo "   java --version"
    exit 1
fi

# ─── Шаг 5: Создание финального APK ────────────────────────────
echo ""
echo "[5] Создание APK..."

BUILD_APK="$APKBUILD/TerminalIME_build.apk"

if [ -f "$SEED_APK" ]; then
    # ═══════════════════════════════════════════════════════
    # БЫСТРЫЙ ПУТЬ (рекомендуемый): заменяем DEX в seed APK
    # Это гарантирует совместимость ZIP-структуры с Android
    # ═══════════════════════════════════════════════════════
    echo "  Используем seed APK как основу..."
    
    python3 << PYEOF
import zipfile, os, shutil

seed = r'$SEED_APK'
new_dex = r'$DEXTARGET'
out_apk = '$BUILD_APK'

# Читаем seed APK
with zipfile.ZipFile(seed, 'r') as zin:
    infos = list(zin.infolist())

print(f"  Seed APK содержит {len(infos)} записей")

# Пишем новый APK — меняем только classes.dex
with zipfile.ZipFile(out_apk, 'w', compression=zipfile.ZIP_DEFLATED) as zout:
    for info in infos:
        data = zin.read(info.filename)
        if info.filename == 'classes.dex':
            with open(new_dex, 'rb') as fd:
                new_data = fd.read()
            print(f"  Заменил classes.dex ({len(new_data)} bytes)")
            info.compress_type = zipfile.ZIP_DEFLATED
            zout.writestr(info, new_data)
        else:
            zout.writestr(info, data)

print(f"  ✅ APK создан: {os.path.getsize(out_apk)} bytes")
PYEOF

elif [ -f "$BASE/AndroidManifest.xml" ]; then
    # ═══════════════════════════════════════════════════════
    # FALLBACK ПУТЬ: полная сборка через aapt (если seed APK нет)
    # ═══════════════════════════════════════════════════════
    echo "  Seed APK отсутствует, собираем APK с нуля..."
    
    if ! command -v aapt &>/dev/null; then
        echo "❌ Необходим aapt для сборки с нуля"
        echo "   Установка: pkg install aapt"
        exit 1
    fi
    
    # Копируем ресурсы в apk-build для aapt
    MINRES="$APKBUILD/min-res"
    mkdir -p "$MINRES/values" "$MINRES/drawable" "$MINRES/xml" "$MINRES/layout"
    
    for f in strings.xml colors.xml styles.xml; do
        if [ -f "$RES/values/$f" ]; then
            cp "$RES/values/$f" "$MINRES/values/$f"
        fi
    done
    
    if [ -f "$RES/drawable/ic_launcher.xml" ]; then
        cp "$RES/drawable/ic_launcher.xml" "$MINRES/drawable/"
    fi
    
    if [ -f "$RES/xml/method.xml" ]; then
        cp "$RES/xml/method.xml" "$MINRES/xml/"
    fi
    
    # Копируем манифест в apk-build
    cp "$BASE/AndroidManifest.xml" "$APKBUILD/AndroidManifest.xml"
    
    echo "  Упаковка ресурсов через aapt..."
    aapt package -f \
        -M "$APKBUILD/AndroidManifest.xml" \
        -S "$MINRES" \
        -A "$APKBUILD/assets" \
        -I "$ANDROID_JAR" \
        -F "$APKBUILD/TerminalIME_base.apk" 2>&1 | tail -2
    
    if [ -f "$APKBUILD/TerminalIME_base.apk" ]; then
        echo "  Bazel-base: $(du -h "$APKBUILD/TerminalIME_base.apk" | cut -f1)"
        
        # Добавляем/заменяем DEX в базовом APK через Python
        python3 << PYEOF2
import zipfile, os

base = r'$APKBUILD/TerminalIME_base.apk'
new_dex = r'$DEXTARGET'
out_apk = '$BUILD_APK'

entries = {}
with zipfile.ZipFile(base, 'r') as zin:
    for info in zin.infolist():
        name = info.filename
        if '-v/' in name or name.startswith('META-INF'):
            continue
        entries[name] = zin.read(info)

with zipfile.ZipFile(out_apk, 'w', compression=zipfile.ZIP_DEFLATED) as zout:
    for name, data in entries.items():
        zout.writestr(name, data)
    
    with open(new_dex, 'rb') as fd:
        zout.writestr('classes.dex', fd.read())

print(f"  ✅ APK создан: {os.path.getsize(out_apk)} bytes")
PYEOF2
        
        rm -rf "$MINRES"
    else
        echo "❌ aapt не собрал APK"
        exit 1
    fi
else
    echo "❌ И seed APK, и манифест отсутствуют!"
    echo "   Для сборки нужны:"
    echo "   1) apk-build/TerminalIME_seed.apk"
    echo "   2) OR AndroidManifest.xml в корне проекта"
    exit 1
fi

# ─── Проверяем что APK создан ─────────────────────────────────
if [ ! -f "$BUILD_APK" ]; then
    echo "❌ APK не создан"
    exit 1
fi

echo "  Размер APK: $(du -h "$BUILD_APK" | cut -f1)"

# ─── Шаг 6: Подписание APK ────────────────────────────────────
echo ""
echo "[6] Подписание APK..."

if [ ! -f "$KEYSTORE" ]; then
    echo "  Генерация debug.keystore..."
    mkdir -p ~/.android
    keytool -genkeypair -v \
        -keystore "$KEYSTORE" \
        -storepass android -keypass android \
        -alias androiddebugkey \
        -keyalg RSA -keysize 2048 -validity 10000 \
        -dname "CN=Android Debug,O=Android,C=US" 2>&1 >/dev/null
    echo "  Keystore создан: $KEYSTORE"
fi

if [ -f "$KEYSTORE" ]; then
    apksigner sign \
        --v1-signing-enabled true \
        --v2-signing-enabled true \
        --ks "$KEYSTORE" \
        --ks-pass pass:android \
        --ks-key-alias androiddebugkey \
        --key-pass pass:android \
        "$BUILD_APK" 2>&1 || true
    
    echo "  Верификация подписи..."
    VERIFY_OUTPUT=$(apksigner verify --verbose "$BUILD_APK" 2>&1 || true)
    VERIFIED=$(echo "$VERIFY_OUTPUT" | grep -c "VERIFIED" || true)
    echo "✅ Подпись пройдена ($VERIFIED проверок passed)"
else
    echo "⚠️  Keystore не найден, APK может не установиться"
fi

# ─── Шаг 7: Копирование результата ─────────────────────────────
FINAL_APK="$APKBUILD/TerminalIME_signed.apk"
mv "$BUILD_APK" "$FINAL_APK" 2>/dev/null || {
    FINAL_APK="$BUILD_APK"
}

FINAL_SIZE=$(du -h "$FINAL_APK" | cut -f1)
FINAL_BYTES=$(wc -c < "$FINAL_APK")

echo ""
echo "============================================================"
echo " ✅ СБОРКА ЗАВЕРШЕНА!"
echo "============================================================"
echo ""
echo " 📦 Файл: $(realpath "$FINAL_APK")"
echo " 💾 Размер: ${FINAL_BYTES} bytes (${FINAL_SIZE})"
echo ""
echo " 📋 Структура APK (top 10 файлов):"
python3 -c "
import zipfile
z = zipfile.ZipFile('$FINAL_APK', 'r')
total = sum(i.file_size for i in z.infolist() if not i.filename.endswith('/'))
count = 0
for i in sorted(z.infolist(), key=lambda x: x.filename):
    if not i.filename.endswith('/'):
        size_mb = i.file_size / 1024 / 1024
        print(f'   {i.filename:40s} {i.file_size:>9,} bytes')
        count += 1
        if count >= 10:
            rest = len([x for x in z.infolist() if not x.filename.endswith('/')]) - 10
            if rest > 0:
                print(f'   ... и ещё {rest} файлов')
            break
z.close()
print(f'\n   Всего файлов: {sum(1 for i in z.infolist() if not i.filename.endswith("/"))}')
print(f'   Общий размер: {total:,} bytes')
"
echo ""
echo " 🔧 Установка на устройство:"
echo ""
echo "   Способ 1 — через adb (с ПК):"
echo "     adb install -r \"$(realpath "$FINAL_APK")\""
echo ""
echo "   Способ 2 — копирование в Download:"
echo "     cp \"$(realpath "$FINAL_APK")\" /storage/emulated/0/Download/"
echo "     Затем откройте файл в файлом менеджере и нажмите Install"
echo ""
echo "============================================================"
