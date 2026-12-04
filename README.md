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

## ⚡ Сборка APK из коробки

В репозитории есть всё необходимое для сборки одного командой.

### Требования (Termux)

```bash
pkg install openjdk-17 proguard aapt zipalign python3
```

> Если OpenJDK 21 уже установлен — он тоже подойдёт. Директивы `--release 17` внутри javac обеспечат совместимость.

### Быстрый старт (одна команда)

```bash
git clone https://github.com/mixey1/terminal-ime-keyboard.git
cd terminal-ime-keyboard
chmod +x build.sh
./build.sh
```

Через минуту появится готовый подписанный APK. Установка через adb:

```bash
adb install -r $(ls -t *build*.apk 2>/dev/null | head -1 || ls *-signed.apk)
```

Или скопируйте вручную:

```bash
cp $(ls -t *-signed.apk 2>/dev/null || ls *.apk) /storage/emulated/0/Download/
```

### Структура проекта

```
terminal-ime-keyboard/
├── src/org/terminalime/          # Исходники Java
│   ├── TerminalIME.java          # IME сервис (~2000 строк)
│   └── SettingsActivity.java     # Настройки
├── res/                          # Ресурсы
│   ├── values/strings.xml        # Строки
│   ├── values/colors.xml         # Цвета
│   ├── values/styles.xml         # Темы
│   ├── drawable/ic_launcher.xml  # Иконка
│   └── xml/method.xml            # Descriptor IME
├── AndroidManifest.xml           # Манифест приложения
├── apk-build/
│   ├── android.jar               # Android SDK stubs (JAR)
│   └── TerminalIME_seed.apk      # Базовая упаковка APK
├── stubs/android/                # Java-stub для javc
├── build.sh                      # Автоматическая сборка
└── build_clean.py                # Замена DEX + подпись
```

### Что делает build.sh

| Шаг | Действие |
|-----|----------|
| [0] | Проверяет наличие javac, d8, apksigner, keytool |
| [1] | Очищает старые классы и DEX |
| [2] | Распаковывает `android.jar` если нужно |
| [3] | Компилирует `.java` → `.class` через `javac --release 17` |
| [4] | Конвертирует `.class` → `classes.dex` через `d8 --lib` |
| [5] | Берёт `TerminalIME_seed.apk` как основу, заменяет только DEX |
| [6] | Подписывает через `apksigner v1+v2` |
| [7] | Выводит структуру финального APK |

### Почему seed APK?

Мы не собираем APK через `aapt package` — это требует полного SDK и приводит к дубликатам XML-версий.
Вместо этого берём **один раз собранный** `TerminalIME_seed.apk` (идеальная структура, проверенная Android)
и просто меняем в нём `classes.dex`. Это гарантирует 100% совместимость формата.

## 📱 Установка на устройство

После сборки один из двух путей:

### Через ADB (с ПК или WSL)

```bash
adb devices                    # проверить подключение
adb install -r TerminalIME_final.apk
```

### Вручную

Скопируйте APK в `Downloads` и нажмите на файл для установки.
Если появляется «Пакет повреждён» — убедитесь что файл не обрезан при копировании.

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

**Спецтокены:** `@shift`, `@space`, `@enter`, `@back`, `@mic`, `@lang`, `@sym`, `Ctrl`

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
