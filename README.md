# AnyConvert

**English** | [Русский](README.ru.md)

![Java](https://img.shields.io/badge/Java-23-orange?style=flat-square) ![JavaFX](https://img.shields.io/badge/JavaFX-17.0.6-blue?style=flat-square) ![Windows](https://img.shields.io/badge/Platform-Windows-blue?style=flat-square) ![License](https://img.shields.io/github/license/Zvezdo444et/AnyConvert?style=flat-square)

Desktop file converter for Windows: images (40+ formats), documents, video and audio — all in one window, with batch processing, drag-and-drop and ZIP output.

## Features

The app is split into tabs by file type:

- **Images** — conversion between 40+ image formats, multi-page PDF → one file per page, paste from clipboard (Ctrl+V)
- **Documents** — PDF/TXT/DOCX/HTML/MD/RTF/XLSX/CSV natively; with LibreOffice or Microsoft Office installed — also DOC/DOCX/ODT/XLS/XLSX/ODS/PPT/PPTX/ODP and more
- **Video** — MP4, MKV, MOV, WEBM, AVI, WMV, FLV, GIF; quality, resolution (up to 2160p) and audio bitrate settings
- **Audio** — MP3, AAC, M4A, OGG, OPUS, FLAC, WAV, AIFF, WMA; you can also extract the audio track from a video file

Common to all tabs:

- Batch processing of many files at once
- Drag-and-drop of files and folders straight into the app window
- Save results to a folder or a ZIP archive
- Filter files by source format
- Recent folders history
- Conversion log with progress bar and cancellation

## Supported formats

### Images

| Category | Formats |
|----------|---------|
| JPEG family | JPG, JPEG, JPE, JPS, JFIF |
| PNG / transparency | PNG, APNG |
| Web | WEBP, AVIF, GIF |
| HDR / scientific | EXR, HDR, PFM |
| Adobe | PSD, PSB, AI, PDF, SVG |
| TIFF | TIFF, BIGTIFF |
| Bitmap | BMP, PCX, TGA, ICO |
| Netpbm | PBM, PGM, PPM, PNM, PAM |
| Legacy / special | RAS, SUN, RGB, RGBA, SGI, XBM, XPM, XWD, DDS, MNG, JP2, PICT, PCT, PNTG, HEIC, WBMP |
| Read-only | BPG, DWG, DXF, HEIF |

> **Note:** BPG, DWG, DXF and HEIF are read-only — writing to these formats is technically unavailable without proprietary tools.

### Documents

- **Native (no office suite required):** PDF ↔ TXT, DOCX → TXT/HTML, TXT → DOCX/PDF, MD → HTML/TXT, HTML/RTF → TXT, XLSX ↔ CSV
- **Via LibreOffice / Microsoft Office** (if installed): DOC, DOCX, ODT, RTF, TXT, HTML → PDF/DOCX/ODT/RTF/TXT/HTML; XLS, XLSX, ODS, CSV → PDF/XLSX/ODS/CSV/HTML; PPT, PPTX, ODP → PDF/PPTX/ODP

### Video and audio

- **Video:** MP4, MKV, MOV, FLV, WEBM, AVI, WMV (output); input also accepts MPG, MPEG, M4V, 3GP, TS, MTS, M2TS, OGV, VOB, GIF
- **Audio:** MP3, AAC, M4A, OGG, OPUS, FLAC, WAV, AIFF, WMA; input also accepts AMR, APE, MKA and video files (audio extraction)

## Requirements

- **Windows 10/11 (64-bit)** for the installer — the Java runtime is bundled, nothing else to install
- To run from source / JAR: **Java 23** (OpenJDK or equivalent)
- Minimum **512 MB RAM** (2 GB recommended for large files)

## Installation and running

### Windows installer (recommended)

Download `AnyConvert_Setup.exe` from the [Releases](https://github.com/Zvezdo444et/AnyConvert/releases) page and run it — the app installs together with a bundled runtime (JRE), no separate Java installation needed.

### From the ready-made JAR

```bash
java -jar anyconvert-1.10.jar
```

### Building from source

```bash
git clone https://github.com/Zvezdo444et/AnyConvert.git
cd AnyConvert
mvn package -DskipTests
java -jar target/anyconvert-1.10.jar
```

### Building the installer (Windows, for maintainers)

```powershell
.\scripts\build-installer.ps1
```

The script builds a JAR with windows-x86_64 natives only (`-Prelease`), wraps it with launch4j into a single exe and produces a signed Inno Setup installer with a bundled JRE.

## Usage

1. Open the tab for the file type you need: **Images**, **Documents**, **Video** or **Audio**
2. Pick the target format ("To format" field); if needed, set a source-format filter and quality/resolution/bitrate options
3. Add files in one of these ways:
   - **"Select files..."** button
   - Drag files or folders into the app window
   - **Ctrl+V** to paste an image from the clipboard (Images tab)
4. Choose where to save: a **folder** or a **ZIP archive**
5. Press **CONVERT**

Progress and the status of each file are shown in the table and the log area.

## Dependencies

| Library | Version | Purpose |
|---------|---------|---------|
| JavaFX | 17.0.6 | UI |
| TwelveMonkeys ImageIO | 3.12.0 | Extended image format support |
| Apache PDFBox | 3.0.3 | Reading and writing PDF |
| Apache Batik | 1.18 | Reading SVG |
| JavaCV / FFmpeg | 1.5.14 / 8.1.2 | Video, audio, AVIF, EXR, HDR, MNG and more |
| webp-imageio | 0.2.1 | WEBP |
| jai-imageio-jpeg2000 | 1.4.0 | JP2 |
| Apache POI | 5.4.1 | XLSX/DOCX |
| commons-csv / Mammoth / CommonMark / Jsoup | 1.11 / 1.11 / 0.22 / 1.23 | CSV, DOCX→HTML, MD→HTML, HTML→text |
| JUnit Jupiter | 5.10.2 | Tests |

## Architecture

```text
src/main/java/zvezdo4et/anyconvert/
├── AnyConvertApplication.java   — JavaFX entry point, creates tabs
├── Main.java                    — launcher
├── controller/
│   ├── MainController.java      — main window, tabs, menu
│   └── ConverterPaneController.java — shared UI of a single conversion tab
├── core/
│   ├── FileConverter.java       — file converter interface
│   ├── ConversionProfile.java   — tab profile (formats, options panel)
│   ├── BatchConversionTask.java — batch task with progress and cancellation
│   └── ConversionOptions.java / MediaOptions.java / FileNames.java
├── docs/                        — documents: DocumentConverter, Handlers, LibreOffice, MsOffice
├── media/                       — video/audio: FfmpegMediaConverter, MediaFormat
├── profile/                     — tab profiles: Image/Document/Video/Audio + media options panel
├── model/                       — FileTask: queued file model
├── service/                     — ConversionService (core), StatsService (statistics)
├── strategy/                    — ConversionStrategy, ImageConversionStrategy
└── util/                        — ConversionValidator, FfmpegLoader, ImageIOUtils and more
```

## Tests

```bash
mvn test
```

Coverage includes:

- Converting from PNG to all supported image formats and verifying output file signatures (JPEG, PNG, ICO, PDF)
- Document routes (`DocumentConverterTest`): PDF/TXT/DOCX/XLSX/CSV/MD/HTML
- Video and audio (`MediaConverterTest`): containers, audio extraction, output file validity
- The `FileTask` model and `StatsService` — conversion and ZIP counters

## Known limitations

- **HEIC** — writing is not supported on Windows (no licensed H.265 encoder in ffmpeg-platform)
- **BigTIFF** — falls back to plain TIFF if the plugin isn't found
- **AI** — read as PDF; written as PDF with a PS header
- **DWG / DXF / BPG** — read-only
- Extended document routes require LibreOffice or Microsoft Office to be installed

## License

MIT License © 2026 Zvezdo4et
