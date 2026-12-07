# 🌟 TerminalIME — Экранная клавиатура для Android-терминалов

![License](https://img.shields.io/badge/license-MIT-blue.svg)
![Platform](Android)
![Language](Java)
![API](21+)

**TerminalIME** — лёгкая, полностью локальная экранная клавиатура для Android, 
специально разработанная для работы в Termux и эмуляторах терминалов. 

## ✨ Возможности

| Функция | Описание |
|---------|----------|
| **EN/RU переключение** | Мгновенное переключение раскладок |
| **SYM Mode** | Специальные символы: `~ ! @ # $ % ^ & * ()` |
| **Shift / CapsLock** | Тап = Shift, долгое удержание = CapsLock |
| **Буфер обмена** | История, swipe навигация, двойной тап = очистка |
| **Голосовой ввод** | Кнопка микрофона → распознавание речи Android |
| **Управляющие клавиши** | Esc, Tab, стрелки с автоповтором, умный Enter |
| **Кастомные раскладки** | JSON-файлы через SettingsActivity |
| **Настройки** | Высота/размер шрифта/зазор/вибрация (SeekBar) |

## 📥 Скачать готовый APK

### Готовая версия (не нужно собирать)

[**⬇️ Скачать TerminalIME_v1.apk (64 KB)**](https://github.com/mixey1/terminal-ime-keyboard/releases/download/v1.0/TerminalIME_v1.apk)

> Работает на любом Android 5.0+ (API 21+). Универсальная архитектура — без нативных библиотек.

---

### Сборка APK из исходников

Рекомендуемый способ — `build_from_source.sh`. Он создаёт APK из исходного
Java-кода, манифеста и ресурсов репозитория.

**Для этого способа не нужны** `TerminalIME_3.apk`, установленное приложение
или `apk-build/TerminalIME_seed.apk`.

#### Требования (Termux)

```bash
pkg install openjdk-17 proguard aapt python
```

Скрипту нужны команды `javac`, `d8`, `aapt`, `apksigner`, `keytool` и `python3`.
Проверьте их наличие:

```bash
for tool in javac d8 aapt apksigner keytool python3; do
    command -v "$tool" || echo "Не найдена команда: $tool"
done
```

OpenJDK 21 также подходит: Java-код компилируется с `--release 17`. Android API
для компиляции берётся из включённого в репозиторий `apk-build/android.jar`.

#### Быстрый старт

```bash
git clone https://github.com/mixey1/terminal-ime-keyboard.git
cd terminal-ime-keyboard
bash build_from_source.sh
```

На телефоне команда также может запускаться из текущей папки репозитория:

```bash
cd /data/data/com.termux/files/home/ime-project
bash build_from_source.sh
```

Результат: `apk-build/source-build/TerminalIME_from_source.apk`. Если Termux
имеет доступ к общей памяти, скрипт автоматически копирует APK в
`/storage/emulated/0/Download/TerminalIME_from_source.apk`.

**Не запускайте старую последовательность `build.sh` + `recompile.py` для этой
сборки.**

---

### 🔍 Структура проекта

```
terminal-ime-keyboard/
├── src/org/terminalime/          # ← Исходники Java (IDE/редактирование)
│   ├── TerminalIME.java          #     Сервис ввода (~2000 строк)
│   └── SettingsActivity.java     #     Экран настроек
├── res/                          # ← Ресурсы клавиатуры
│   ├── values/strings.xml        #     Локализация
│   ├── values/colors.xml         #     Цвета (Dracula-тема)
│   ├── values/styles.xml         #     Тема приложения
│   ├── drawable/ic_launcher.xml  #     Иконка
│   └── xml/method.xml            #     Descriptor IME
├── AndroidManifest.xml           # ← Манифест приложения
├── apk-build/
│   ├── android.jar               # Android API для javac/d8
│   └── TerminalIME_seed.apk      # Не требуется новой сборке; оставлен старому способу
├── build_from_source.sh          # Рекомендуемая сборка без APK-шаблона
├── BUILD_FROM_SOURCE.md          # Подробная инструкция по новой сборке
├── build.sh                      # Старый вариант сборки с seed APK
├── recompile.py                  # Старый вариант; использует TerminalIME_3.apk
└── .gitignore                    # Исключает артефакты сборки
```

---

### 📋 Что делает build_from_source.sh

| Шаг | Действие | Инструменты | Результат |
|-----|----------|-------------|-----------|
| **[1]** | Компилирует Java-код | `javac --release 17` | `.class` файлы во временной папке |
| **[2]** | Создаёт DEX | `d8` | `classes.dex` |
| **[3]** | Упаковывает манифест и ресурсы | `aapt` | Базовый APK |
| **[4]** | Добавляет DEX и подписывает APK | Python, `apksigner` | Готовый APK |
| **[5]** | Проверяет подпись и копирует результат | `apksigner`, `cp` | `Download/TerminalIME_from_source.apk` |

---

### Старый способ сборки с seed APK

`build.sh` и `recompile.py` оставлены без изменений для прежнего процесса.
`build.sh` использует `apk-build/TerminalIME_seed.apk`, а `recompile.py`
дополнительно ожидает файл `TerminalIME_3.apk` в папке Download. Эти файлы
**не нужны** команде `bash build_from_source.sh`.

---

### 🐛 Если сборка или установка не удалась

| Проблема | Решение |
|----------|---------|
| Не найдена команда | Установите недостающий инструмент и повторите проверку через `command -v`. |
| Ошибка `javac` | Проверьте Java-код в `src/org/terminalime/` и наличие `apk-build/android.jar`. |
| Ошибка `aapt` или ресурсов | Сохраните вывод ошибки; сборщик работает с временной копией `res/`. |
| APK не скопирован в `Download` | Проверьте разрешение Termux на общую память или скопируйте APK из `apk-build/source-build/` вручную. |
| Android не устанавливает обновление | Сохраняйте `~/.android/debug.keystore`, чтобы подпись совпадала. Если Android сообщает о downgrade, увеличьте `versionCode` в `build_from_source.sh`. |

---

### 🔄 Как собрать заново после изменений в коде

```bash
cd /data/data/com.termux/files/home/ime-project
bash build_from_source.sh
```

---

## 📱 Установка на устройство

### Способ 1: Вручную (рекомендуется)
После сборки откройте **Файловый менеджер → Downloads** и выберите
`TerminalIME_from_source.apk`. Если система попросит разрешение «Установить
неизвестные приложения», разрешите установку для файлового менеджера.

### Способ 2: Через ADB (с ПК или WSL)
```bash
adb devices                    # проверить подключение
adb install -r /storage/emulated/0/Download/TerminalIME_from_source.apk
```

### После установки

1. Откройте **Settings → Language & Input → Virtual Keyboard**
2. Включите **TerminalIME**
3. Перейдите в настройки через кнопку ⚙️ на самой клавиатуре
4. Выберите раскладку, размер шрифта, высоту клавиш

## 🔧 Расширение

### Custom Layout

Откройте Settings → выберите JSON-файл. Формат:

```json
{
  "en_rows": [["q","w","e"],["a","s","d"]],
  "ru_rows": [["й","ц","у"],["ф","в","а"]],
  "sym_rows": [["~","!"]]
}
```

**Спецтокены:** `@shift`, `@space`, `@enter`, `@back`, `@mic`, `@emoji`, `@lang`, `@sym`, `@copy`, `@paste`, `@cut`, `Ctrl`

### Изменение темы

Все цвета в Dracula-стиле хранятся прямо в коде. Поменяйте HEX-значения:

```java
// TerminalIME.java
Color.parseColor("#1e1e2e")  // Фон
Color.parseColor("#45475a")  // Клавиши
Color.parseColor("#89b4fa")  // Активные
Color.parseColor("#cdd6f4")  // Текст
Color.parseColor("#f9e2af")  // Микрофон активен
```

## 🛡 Безопасность

- Нет интернет-доступа (нет `INTERNET` permission)
- Все данные хранятся локально в SharedPreferences
- Голосовой ввод использует стандартный Speech Recognizer Android (без отправки на сервер)

## 📄 Лицензия

MIT License — свободно используйте, модифицируйте, распространяйте.

---

**Разработано с ❤️ для любителей терминалов.**
