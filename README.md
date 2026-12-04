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

### Сборка из исходников (для разработчиков)

В репозитории есть **всё необходимое** для сборки — просто скачайте и запустите одну команду.

### Требования (Termux)

```bash
pkg install openjdk-17 proguard aapt python3
```

> **OpenJDK 21 тоже подойдёт.** Директива `--release 17` внутри javac обеспечивает совместимость.  
> **d8/proguard** устанавливаются автоматически вместе с proguard пакетом.

> **macOS / Linux:** убедитесь что в PATH есть `javac`, `d8`, `apksigner`, `keytool`, `python3`.

---

### Быстрый старт (одна команда)

```bash
git clone https://github.com/mixey1/terminal-ime-keyboard.git
cd terminal-ime-keyboard
chmod +x build.sh && ./build.sh
```

Через минуту появится подписанный APK:
```
📦 Файл: /data/data/com.termux/files/home/ime-project/apk-build/TerminalIME_signed.apk
💾 Размер: ~60 KB
✅ Подпись пройдена
```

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
├── apk-build/                    # ← Артефакты сборки (автогенерируемые)
│   ├── android.jar               #     Android SDK stubs для javac/d8
│   └── TerminalIME_seed.apk      #     Базовая упаковка APK (шаблон структуры)
├── stubs/android/                #     Java-stubs (альтернативный путь)
├── build.sh                      # ← АВТОМАТИЧЕСКАЯ СБОРКА (v2.0)
├── build_clean.py                #     Вспомогательная замена DEX
├── .gitignore                    #     Фильтр артефактов сборки
└── README.md                     #     Документация (вы читаете!)
```

---

### 📋 Что делает build.sh (пошагово)

| Шаг | Действие | Инструменты | Результат |
|-----|----------|-------------|-----------|
| **[0]** | Проверяет наличие всех инструментов | bash | Остановка если чего-то нет |
| **[1]** | Очищает старые артефакты | rm/mkdir | Чистые директории |
| **[2]** | Распаковывает `android.jar` | unzip | `_jar_unpack/.ready` |
| **[3]** | Компилирует `.java` → `.class` | `javac --release 17` | `out-dex/*.class` |
| **[4]** | Конвертирует `.class` → `.dex` | `d8 --lib` | `out-dex/dex-out/classes.dex` |
| **[5]** | Заменяет DEX в seed APK | Python zipfile | `apk-build/TerminalIME_build.apk` |
| **[6]** | Подписывает APK | `apksigner` (v1+v2) | `apk-build/TerminalIME_signed.apk` |
| **[7]** | Показывает структуру APK | Python zipfile | Вывод на экран |

#### 💡 Три пути компиляции DEX (автоматический fallback):

1. **Основной** → `javac` → `d8` (рекомендуемый, ~1 минута)
2. **Precompiled** → если javac упал, копируем классы из `classes/` в проекте
3. **Fallback** → если d8 упал → `proguard` → `dx`

---

### 🎯 Почему seed APK?

Мы **не собираем** APK через `aapt package` (это требует полного Android SDK).
Вместо этого:

1. Берём **один раз собранный** `TerminalIME_seed.apk` — это готовый рабочий APK 
   с идеальной ZIP-структурой, проверенной Android
2. Просто **заменяем** `classes.dex` внутри на свежескомпилированный
3. **Подписываем** новой отладочной ключью

**Результат:** 100% совместимость формата ZIP с Android, никаких ошибок «Пакет повреждён».

---

### 🐛 Troubleshooting: «Сборка упала»

| Проблема | Решение |
|----------|---------|
| `❌ Не найден: javac` | `pkg install openjdk-17 proguard` |
| `❌ Не найден: d8` | `pkg install proguard` (d8 входит в состав) |
| `⚠️ javac не смог компилировать` | Проверьте синтаксис Java в `src/org/terminalime/` |
| `⚠️ d8 провалился` | Попробуйте вручную: `d8 --output out-dex/ --lib apk-build/android.jar out-dex/*.class` |
| `Seed APK отсутствует` | Убедитесь что скачали весь репозиторий целиком (`android.jar` + `seed.apk`) |
| `Пакет недействительный` при установке | Пересоберите APK, убедитесь что джутовый файл не обрезан |

---

### 🔄 Как собрать заново

```bash
# Полная пересборка (очистка + компиляция)
rm -rf out-dex/* classes/ && ./build.sh

# Только recompiling Java (если меняли код)
rm -rf out-dex/* && ./build.sh
```

---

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
