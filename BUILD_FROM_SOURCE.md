# Сборка APK из исходников без готового APK

Для отдельной сборки используйте `build_from_source.sh`. Это новый путь сборки:
он не меняет привычные `build.sh` и `recompile.py`.

**`TerminalIME_3.apk` не нужен.** Скрипт также не использует установленный APK
или `apk-build/TerminalIME_seed.apk`. APK создаётся из исходников проекта.

## Что понадобится

В Termux должны быть доступны команды:

```text
javac, d8, aapt, apksigner, keytool, python3
```

Для Java и D8 в Termux обычно используют:

```bash
pkg install openjdk-17 proguard aapt python
```

Перед сборкой можно проверить доступность инструментов:

```bash
for tool in javac d8 aapt apksigner keytool python3; do
    command -v "$tool" || echo "Не найдена команда: $tool"
done
```

Android API для компилятора берётся из файла `apk-build/android.jar`, который
уже находится в репозитории. Полный Android Studio или SDK устанавливать не
требуется.

## Запуск

Перейдите в папку репозитория и запустите отдельный скрипт:

```bash
cd /data/data/com.termux/files/home/ime-project
bash build_from_source.sh
```

Запускайте именно `build_from_source.sh`. `chmod` и предварительное выполнение
`build.sh` не нужны: скрипт сам компилирует Java-код и собирает новый APK.

## Что происходит во время сборки

1. `javac` компилирует `src/org/terminalime/*.java` с API из
   `apk-build/android.jar`.
2. `d8` преобразует полученные `.class` файлы в `classes.dex`.
3. `aapt` упаковывает `AndroidManifest.xml`, папки `res/` и `assets/`.
4. Скрипт добавляет DEX в APK.
5. APK подписывается отладочным ключом `~/.android/debug.keystore`.
   Если ключа ещё нет, он создаётся автоматически.
6. `apksigner` проверяет подпись; при доступе к общей памяти Termux копирует
   APK в папку Download.

Чтобы избежать конфликта ресурсов, скрипт готовит временные копии манифеста и
ресурсов. В этих копиях он объединяет повторные объявления `AppTheme`, задаёт
тему `android:Theme`, добавляет ярлык для `SettingsActivity`, разрешение
`VIBRATE` и параметры Android API. Текущая версия сборки — `1.5` (код версии
`6`, min API `21`, target API `34`). Исходные манифест и ресурсы проекта при
этом не редактируются.

## Где найти результат

Основной файл:

```text
apk-build/source-build/TerminalIME_from_source.apk
```

Если Termux имеет доступ к общей памяти, копия также появится здесь:

```text
/storage/emulated/0/Download/TerminalIME_from_source.apk
```

Если автоматическое копирование не сработало, скопируйте APK вручную:

```bash
cp apk-build/source-build/TerminalIME_from_source.apk \
  /storage/emulated/0/Download/TerminalIME_from_source.apk
```

Затем откройте APK через файловый менеджер и установите его. Для обновления
установленной версии используется та же подпись, пока сохранён локальный
`~/.android/debug.keystore`.
