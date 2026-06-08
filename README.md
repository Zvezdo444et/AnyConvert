# AnyConvert

Десктопная утилита для конвертации изображений между форматами. Поддерживает 40+ форматов, пакетную обработку, drag-and-drop, сохранение в ZIP и вставку из буфера обмена.

![Java](https://img.shields.io/badge/Java-23-orange) ![JavaFX](https://img.shields.io/badge/JavaFX-17.0.6-blue) ![License](https://img.shields.io/badge/License-MIT-green)

---

## Возможности

- Конвертация между 40+ форматами изображений
- Пакетная обработка множества файлов за один раз
- Сохранение результата в папку или ZIP-архив
- Drag-and-drop файлов и папок прямо в окно приложения
- Вставка изображения из буфера обмена (Ctrl+V)
- Многостраничные PDF → отдельный файл на каждую страницу
- Фильтрация файлов по исходному формату
- История недавних папок
- Лог процесса конвертации с прогресс-баром

---

## Поддерживаемые форматы

| Категория | Форматы |
|-----------|---------|
| JPEG-семейство | JPG, JPEG, JPE, JPS, JFIF |
| PNG / прозрачность | PNG, APNG |
| Веб | WEBP, AVIF, GIF |
| HDR / научные | EXR, HDR, PFM |
| Adobe | PSD, PSB, AI, PDF, SVG |
| TIFF | TIFF, BIGTIFF |
| Растровые | BMP, PCX, TGA, ICO |
| Netpbm | PBM, PGM, PPM, PNM, PAM |
| Устаревшие / специальные | RAS, SUN, RGB, RGBA, SGI, XBM, XPM, XWD, DDS, MNG, JP2, PICT, PCT, PNTG, HEIC, WBMP |
| Только чтение | BPG, DWG, DXF, HEIF |

> **Примечание:** BPG, DWG, DXF и HEIF поддерживаются только для чтения — запись в эти форматы технически недоступна без проприетарных инструментов.

---

## Требования

- **Java 23** (OpenJDK или аналог)
- **Windows / Linux / macOS** (64-bit)
- Минимум **512 MB RAM** (рекомендуется 2 GB для больших файлов)

---

## Установка и запуск

### Из готового JAR

```bash
java -jar anyconvert-1.9.jar
```

### Сборка из исходников

```bash
git clone https://github.com/Zvezdo444et/AnyConvert.git
cd AnyConvert
mvn package -DskipTests
java -jar target/anyconvert-1.9.jar
```

---

## Использование

1. Выберите исходный формат в поле **«Из формата»** (или оставьте пустым для всех форматов)
2. Выберите целевой формат в поле **«В формат»**
3. Добавьте файлы одним из способов:
    - Кнопка **«Выбрать файлы...»**
    - Перетащите файлы или папки в окно приложения
    - **Ctrl+V** для вставки из буфера обмена
4. Выберите куда сохранять: **папка** или **ZIP-архив**
5. Нажмите **CONVERT**

Прогресс и статус каждого файла отображаются в таблице и лог-области.

---

## Зависимости

| Библиотека | Версия | Назначение |
|------------|--------|------------|
| JavaFX | 17.0.6 | UI |
| TwelveMonkeys ImageIO | 3.12.0 | Расширенная поддержка форматов |
| Apache PDFBox | 3.0.3 | Чтение и запись PDF |
| Apache Batik | 1.18 | Чтение SVG |
| JavaCV / FFmpeg | 1.5.10 / 6.1.1 | AVIF, EXR, HDR, MNG и др. |
| webp-imageio | 0.2.1 | WEBP |
| jai-imageio-jpeg2000 | 1.4.0 | JP2 |
| JUnit Jupiter | 5.10.2 | Тесты |

---

## Архитектура

```
src/main/java/zvezdo4et/anyconvert/
├── AnyConvertApplication.java   — точка входа JavaFX
├── Main.java                    — launcher
├── controller/
│   └── AnyConvertController.java — UI-логика
├── model/
│   └── FileTask.java            — модель файла в очереди
├── service/
│   ├── ConversionService.java   — ядро конвертации
│   └── StatsService.java        — статистика операций
├── strategy/
│   ├── ConversionStrategy.java
│   └── ImageConversionStrategy.java
└── util/
    ├── ConversionValidator.java  — совместимость форматов
    ├── FfmpegImageConverter.java — FFmpeg-кодеки
    ├── FfmpegLoader.java         — инициализация FFmpeg
    └── ImageIOUtils.java         — утилиты ImageIO
```

---

## Тесты

```bash
mvn test
```

Покрытие включает:
- Конвертацию из PNG во все поддерживаемые форматы
- Проверку сигнатур выходных файлов (JPEG, PNG, ICO, PDF)
- Модель `FileTask` и все её свойства
- `StatsService` — счётчики конвертаций и ZIP

---

## Известные ограничения

- **HEIC** — запись не поддерживается на Windows (нет лицензированного H.265 энкодера в ffmpeg-platform)
- **BigTIFF** — если плагин не найден, используется обычный TIFF
- **AI** — читается как PDF; записывается как PDF с PS-заголовком
- **DWG / DXF / BPG** — только чтение

---

## Лицензия

MIT License © 2026 Zvezdo4et