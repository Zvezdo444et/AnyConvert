# AnyConvert

[English](README.md) | **Русский**

![Java](https://img.shields.io/badge/Java-23-orange?style=flat-square) ![JavaFX](https://img.shields.io/badge/JavaFX-17.0.6-blue?style=flat-square) ![Windows](https://img.shields.io/badge/Platform-Windows-blue?style=flat-square) ![License](https://img.shields.io/github/license/Zvezdo444et/AnyConvert?style=flat-square)

Десктопный конвертер файлов для Windows: изображения (40+ форматов), документы, видео и аудио — в одном окне, с пакетной обработкой, drag-and-drop и сохранением в ZIP.

## Возможности

Приложение разделено на вкладки по типам файлов:

- **Картинки** — конвертация между 40+ форматами изображений, многостраничный PDF → файл на каждую страницу, вставка из буфера обмена (Ctrl+V)
- **Документы** — PDF/TXT/DOCX/HTML/MD/RTF/XLSX/CSV нативно; при установленном LibreOffice или Microsoft Office — DOC/DOCX/ODT/XLS/XLSX/ODS/PPT/PPTX/ODP и др.
- **Видео** — MP4, MKV, MOV, WEBM, AVI, WMV, FLV, GIF; настройки качества, разрешения (до 2160p) и битрейта звука
- **Аудио** — MP3, AAC, M4A, OGG, OPUS, FLAC, WAV, AIFF, WMA; можно извлечь звуковую дорожку из видео

Общее для всех вкладок:

- Пакетная обработка множества файлов за один раз
- Drag-and-drop файлов и папок прямо в окно приложения
- Сохранение результата в папку или ZIP-архив
- Фильтрация файлов по исходному формату
- История недавних папок
- Лог процесса конвертации с прогресс-баром и отменой

## Поддерживаемые форматы

### Изображения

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

### Документы

- **Нативно (без офиса):** PDF ↔ TXT, DOCX → TXT/HTML, TXT → DOCX/PDF, MD → HTML/TXT, HTML/RTF → TXT, XLSX ↔ CSV
- **Через LibreOffice / Microsoft Office** (если установлены): DOC, DOCX, ODT, RTF, TXT, HTML → PDF/DOCX/ODT/RTF/TXT/HTML; XLS, XLSX, ODS, CSV → PDF/XLSX/ODS/CSV/HTML; PPT, PPTX, ODP → PDF/PPTX/ODP

### Видео и аудио

- **Видео:** MP4, MKV, MOV, FLV, WEBM, AVI, WMV (выход); на входе также MPG, MPEG, M4V, 3GP, TS, MTS, M2TS, OGV, VOB, GIF
- **Аудио:** MP3, AAC, M4A, OGG, OPUS, FLAC, WAV, AIFF, WMA; на входе также AMR, APE, MKA и видеофайлы (извлечение звука)

## Требования

- **Windows 10/11 (64-bit)** для установщика — Java уже входит в поставку, отдельно ничего ставить не нужно
- Для запуска из исходников / JAR: **Java 23** (OpenJDK или аналог)
- Минимум **512 MB RAM** (рекомендуется 2 GB для больших файлов)

## Установка и запуск

### Установщик Windows (рекомендуется)

Скачайте `AnyConvert_Setup.exe` со страницы [Releases](https://github.com/Zvezdo444et/AnyConvert/releases) и запустите — приложение установится вместе со встроенной средой выполнения (JRE), Java отдельно не требуется.

### Из готового JAR

```bash
java -jar anyconvert-1.10.jar
```

### Сборка из исходников

```bash
git clone https://github.com/Zvezdo444et/AnyConvert.git
cd AnyConvert
mvn package -DskipTests
java -jar target/anyconvert-1.10.jar
```

### Сборка установщика (Windows, для maintainer'а)

```powershell
.\scripts\build-installer.ps1
```

Скрипт собирает JAR только с windows-x86_64 нативками (`-Prelease`), оборачивает его launch4j в один exe и собирает Inno Setup установщик с подписанным exe и встроенным JRE.

## Использование

1. Откройте вкладку нужного типа: **Картинки**, **Документы**, **Видео** или **Аудио**
2. Выберите целевой формат (поле «В формат»); при необходимости — фильтр исходного формата и параметры качества/разрешения/битрейта
3. Добавьте файлы одним из способов:
   - Кнопка **«Выбрать файлы...»**
   - Перетащите файлы или папки в окно приложения
   - **Ctrl+V** для вставки изображения из буфера обмена (вкладка «Картинки»)
4. Выберите, куда сохранять: **папка** или **ZIP-архив**
5. Нажмите **CONVERT**

Прогресс и статус каждого файла отображаются в таблице и лог-области.

## Зависимости

| Библиотека | Версия | Назначение |
|------------|--------|------------|
| JavaFX | 17.0.6 | UI |
| TwelveMonkeys ImageIO | 3.12.0 | Расширенная поддержка форматов изображений |
| Apache PDFBox | 3.0.3 | Чтение и запись PDF |
| Apache Batik | 1.18 | Чтение SVG |
| JavaCV / FFmpeg | 1.5.14 / 8.1.2 | Видео, аудио, AVIF, EXR, HDR, MNG и др. |
| webp-imageio | 0.2.1 | WEBP |
| jai-imageio-jpeg2000 | 1.4.0 | JP2 |
| Apache POI | 5.4.1 | XLSX/DOCX |
| commons-csv / Mammoth / CommonMark / Jsoup | 1.11 / 1.11 / 0.22 / 1.23 | CSV, DOCX→HTML, MD→HTML, HTML→текст |
| JUnit Jupiter | 5.10.2 | Тесты |

## Архитектура

```text
src/main/java/zvezdo4et/anyconvert/
├── AnyConvertApplication.java   — точка входа JavaFX, создаёт вкладки
├── Main.java                    — launcher
├── controller/
│   ├── MainController.java      — главное окно, вкладки, меню
│   └── ConverterPaneController.java — общий UI одной вкладки конвертации
├── core/
│   ├── FileConverter.java       — интерфейс конвертера файла
│   ├── ConversionProfile.java   — вкладка-профиль (форматы, панель настроек)
│   ├── BatchConversionTask.java — пакетная задача с прогрессом и отменой
│   └── ConversionOptions.java / MediaOptions.java / FileNames.java
├── docs/                        — документы: DocumentConverter, Handlers, LibreOffice, MsOffice
├── media/                       — видео/аудио: FfmpegMediaConverter, MediaFormat
├── profile/                     — профили вкладок: Image/Document/Video/Audio + панель медиа-настроек
├── model/                       — FileTask: модель файла в очереди
├── service/                     — ConversionService (ядро), StatsService (статистика)
├── strategy/                    — ConversionStrategy, ImageConversionStrategy
└── util/                        — ConversionValidator, FfmpegLoader, ImageIOUtils и др.
```

## Тесты

```bash
mvn test
```

Покрытие включает:

- Конвертацию из PNG во все поддерживаемые форматы изображений и проверку сигнатур выходных файлов (JPEG, PNG, ICO, PDF)
- Маршруты документов (`DocumentConverterTest`): PDF/TXT/DOCX/XLSX/CSV/MD/HTML
- Видео и аудио (`MediaConverterTest`): контейнеры, извлечение звука, валидность выходных файлов
- Модель `FileTask` и `StatsService` — счётчики конвертаций и ZIP

## Известные ограничения

- **HEIC** — запись не поддерживается на Windows (нет лицензированного H.265 энкодера в ffmpeg-platform)
- **BigTIFF** — если плагин не найден, используется обычный TIFF
- **AI** — читается как PDF; записывается как PDF с PS-заголовком
- **DWG / DXF / BPG** — только чтение
- Расширенные маршруты документов требуют установленный LibreOffice или Microsoft Office

## Лицензия

MIT License © 2026 Zvezdo4et
