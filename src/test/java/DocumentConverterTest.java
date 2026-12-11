import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import zvezdo4et.anyconvert.core.ConversionOptions;
import zvezdo4et.anyconvert.docs.DocumentConverter;
import zvezdo4et.anyconvert.docs.LibreOffice;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DocumentConverterTest {

    @TempDir Path dir;

    private File convert(File in, String outName, String to) throws Exception {
        File out = dir.resolve(outName).toFile();
        new DocumentConverter().convert(in, out, to, ConversionOptions.NONE, p -> {}, () -> false);
        return out;
    }

    private File write(String name, String content) throws Exception {
        Path p = dir.resolve(name);
        Files.writeString(p, content, StandardCharsets.UTF_8);
        return p.toFile();
    }

    private static String read(File f) throws Exception {
        return Files.readString(f.toPath(), StandardCharsets.UTF_8);
    }

    // ───────────── реестр маршрутов ─────────────

    @Test
    void targetsForPdfContainTxt() {
        assertTrue(DocumentConverter.targetsFor("pdf").contains("TXT"));
    }

    @Test
    void targetsForXlsxContainCsv() {
        assertTrue(DocumentConverter.targetsFor("xlsx").contains("CSV"));
    }

    @Test
    void targetsForUnknownExtEmpty() {
        assertTrue(DocumentConverter.targetsFor("xyz987").isEmpty());
    }

    @Test
    void allSourceFormatsContainNativeOnes() {
        var all = DocumentConverter.allSourceFormats();
        assertTrue(all.containsAll(java.util.List.of("PDF", "TXT", "DOCX", "XLSX", "CSV", "MD", "HTML", "RTF")), all.toString());
    }

    @Test
    void unsupportedRouteThrows() throws Exception {
        File pdf = write("a.txt", "текст");
        File pdfFile = convert(pdf, "a.pdf", "pdf");
        File out = dir.resolve("a.xlsx").toFile();
        assertThrows(Exception.class, () ->
                new DocumentConverter().convert(pdfFile, out, "xlsx", ConversionOptions.NONE, p -> {}, () -> false));
    }

    // ───────────── CSV ↔ XLSX ─────────────

    @Test
    void csvRoundTrip() throws Exception {
        File csv = write("a.csv", "name,qty\nапельсин,3\n");
        File xlsx = convert(csv, "a.xlsx", "xlsx");
        File back = convert(xlsx, "b.csv", "csv");
        String text = read(back);
        assertTrue(text.contains("апельсин"), text);
        assertTrue(text.contains("3"), text);
    }

    @Test
    void csvSemicolonDelimiterIsNumbers() throws Exception {
        File csv = write("semi.csv", "name;qty\nапельсин;3\n");
        File xlsx = convert(csv, "semi.xlsx", "xlsx");
        try (Workbook wb = WorkbookFactory.create(xlsx)) {
            Sheet s = wb.getSheetAt(0);
            Row r1 = s.getRow(1);
            assertEquals("апельсин", r1.getCell(0).getStringCellValue());
            assertEquals(3.0, r1.getCell(1).getNumericCellValue(), 0.0001);
        }
    }

    @Test
    void xlsxToCsvComputesFormulas() throws Exception {
        File xlsx = dir.resolve("calc.xlsx").toFile();
        try (Workbook wb = new XSSFWorkbook(); OutputStream os = new FileOutputStream(xlsx)) {
            Sheet s = wb.createSheet("S");
            Row h = s.createRow(0);
            h.createCell(0).setCellValue("Товар");
            h.createCell(1).setCellValue("Цена");
            h.createCell(2).setCellValue("Итого");
            Row r = s.createRow(1);
            r.createCell(0).setCellValue("апельсин");
            r.createCell(1).setCellValue(3);
            r.createCell(2).setCellFormula("B2*2");
            wb.write(os);
        }
        File csv = convert(xlsx, "calc.csv", "csv");
        String text = read(csv);
        assertTrue(text.contains("апельсин"), text);
        assertTrue(text.contains("6"), text);   // формула B2*2 вычислена, а не "=B2*2"
        assertFalse(text.contains("B2*2"), text);
    }

    // ───────────── TXT → PDF → TXT (кириллица!) ─────────────

    @Test
    void txtToPdfThenPdfToTxtCyrillic() throws Exception {
        File txt = write("hello.txt", "Привет мир, это тест кириллицы.\n");
        File pdf = convert(txt, "hello.pdf", "pdf");
        assertTrue(pdf.exists() && pdf.length() > 0);
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertEquals(1, doc.getNumberOfPages());
            String extracted = new PDFTextStripper().getText(doc);
            assertTrue(extracted.contains("Привет"), extracted);
        }
        File back = convert(pdf, "back.txt", "txt");
        assertTrue(read(back).contains("Привет"));
    }

    @Test
    void txtToPdfLongTextWrapsToMultiplePages() throws Exception {
        String longText = "Слово ".repeat(3000);
        File txt = write("long.txt", longText);
        File pdf = convert(txt, "long.pdf", "pdf");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertTrue(doc.getNumberOfPages() >= 2, "pages=" + doc.getNumberOfPages());
        }
    }

    @Test
    void txtWindows1251ToPdf() throws Exception {
        Path p = dir.resolve("cp1251.txt");
        Files.write(p, "Кириллица в cp1251 работает".getBytes("windows-1251"));
        File pdf = convert(p.toFile(), "cp1251.pdf", "pdf");
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            String extracted = new PDFTextStripper().getText(doc);
            assertTrue(extracted.contains("Кириллица"), extracted);
        }
    }

    // ───────────── DOCX ─────────────

    private File makeDocx() throws Exception {
        File docx = dir.resolve("doc.docx").toFile();
        try (XWPFDocument d = new XWPFDocument(); OutputStream os = new FileOutputStream(docx)) {
            d.createParagraph().createRun().setText("Заголовок документа");
            d.createParagraph().createRun().setText("Основной текст документа про апельсины.");
            d.write(os);
        }
        return docx;
    }

    @Test
    void docxToTxtNative() throws Exception {
        File txt = convert(makeDocx(), "doc.txt", "txt");
        String text = read(txt);
        assertTrue(text.contains("Основной текст"), text);
        assertTrue(text.contains("Заголовок"), text);
    }

    @Test
    void docxToHtmlNative() throws Exception {
        File html = convert(makeDocx(), "doc.html", "html");
        String text = read(html);
        assertTrue(text.contains("Основной текст"), text);
        assertTrue(text.contains("<p"), text);
    }

    @Test
    void txtToDocxRoundTrip() throws Exception {
        File txt = write("plain.txt", "Первая строка\nВторая строка про апельсины\n");
        File docx = convert(txt, "plain.docx", "docx");
        File back = convert(docx, "plain2.txt", "txt");
        String text = read(back);
        assertTrue(text.contains("Вторая строка"), text);
    }

    // ───────────── Markdown / HTML / RTF ─────────────

    @Test
    void mdToHtmlNative() throws Exception {
        File md = write("readme.md", "# Заголовок\n\n**Жирный** текст и *курсив*.\n");
        File html = convert(md, "readme.html", "html");
        String text = read(html);
        assertTrue(text.contains("<h1"), text);
        assertTrue(text.contains("<strong>"), text);
        assertTrue(text.contains("Заголовок"), text);
    }

    @Test
    void mdToTxtNative() throws Exception {
        File md = write("readme2.md", "# Заголовок\n\nОбычный текст абзаца.\n");
        File txt = convert(md, "readme2.txt", "txt");
        String text = read(txt);
        assertTrue(text.contains("Заголовок"), text);
        assertTrue(text.contains("Обычный текст"), text);
    }

    @Test
    void htmlToTxtKeepsParagraphBreaks() throws Exception {
        File html = write("page.html",
                "<html><body><h1>Title</h1><p>Первая строка</p><p>Вторая строка</p></body></html>");
        File txt = convert(html, "page.txt", "txt");
        String text = read(txt);
        assertTrue(text.contains("Первая строка"), text);
        assertTrue(text.contains("Вторая строка"), text);
        assertTrue(text.indexOf("Первая строка") < text.indexOf("Вторая строка"), text);
        assertTrue(text.contains("Первая строка\n") || text.contains("Первая строка\n\n")
                || text.contains("Первая строка\r\n"), "нет перевода строки между абзацами: " + text.replace("\n", "\\n"));
    }

    @Test
    void rtfToTxtNative() throws Exception {
        Path p = dir.resolve("doc.rtf");
        Files.writeString(p, "{\\rtf1\\ansi\\deff0 {\\fonttbl{\\f0\\fswiss Arial;}}\\f0\\fs24 HelloRTF world}", StandardCharsets.UTF_8);
        File txt = convert(p.toFile(), "doc.txt", "txt");
        assertTrue(read(txt).contains("HelloRTF"));
    }

    // ───────────── LibreOffice-маршруты (если установлен) ─────────────

    private void assumeLibreOffice() {
        assumeTrue(LibreOffice.isAvailable(),
                "LibreOffice не найден (нужен soffice или -Danyconvert.soffice=<путь>) — LO-маршруты пропускаем");
    }

    @Test
    @Timeout(value = 240, unit = TimeUnit.SECONDS)
    void docxToPdfViaLibreOffice() throws Exception {
        assumeLibreOffice();
        File pdf = convert(makeDocx(), "lo-doc.pdf", "pdf");
        assertTrue(Files.readString(pdf.toPath(), StandardCharsets.ISO_8859_1).startsWith("%PDF"));
    }

    @Test
    @Timeout(value = 240, unit = TimeUnit.SECONDS)
    void xlsxToPdfViaLibreOffice() throws Exception {
        assumeLibreOffice();
        File xlsx = dir.resolve("lo.xlsx").toFile();
        try (Workbook wb = new XSSFWorkbook(); OutputStream os = new FileOutputStream(xlsx)) {
            Sheet s = wb.createSheet("S");
            s.createRow(0).createCell(0).setCellValue("LibreOffice таблица");
            wb.write(os);
        }
        File pdf = convert(xlsx, "lo.xlsx.pdf".replace(".xlsx.pdf", ".pdf"), "pdf");
        assertTrue(Files.readString(pdf.toPath(), StandardCharsets.ISO_8859_1).startsWith("%PDF"));
    }

    // ───────────── Microsoft Office-маршруты (если установлен) ─────────────

    @Test
    void officeSuiteIsAutoDetected() {
        // На машине чаще стоит один из двух офисов — хотя бы один должен находиться.
        assertTrue(LibreOffice.isAvailable() || zvezdo4et.anyconvert.docs.MsOffice.anyAvailable(),
                "Не найден ни LibreOffice, ни Microsoft Office");
    }

    @Test
    void targetsForDocxIncludePdfWhenMsOfficePresent() {
        assumeTrue(zvezdo4et.anyconvert.docs.MsOffice.isAvailable(zvezdo4et.anyconvert.docs.MsOffice.App.WORD));
        assertTrue(DocumentConverter.targetsFor("docx").contains("PDF"));
    }

    @Test
    @Timeout(value = 240, unit = TimeUnit.SECONDS)
    void docxToPdfViaMsOffice() throws Exception {
        assumeTrue(zvezdo4et.anyconvert.docs.MsOffice.isAvailable(zvezdo4et.anyconvert.docs.MsOffice.App.WORD),
                "Microsoft Word не найден — MS-маршруты пропускаем");
        assumeTrue(!LibreOffice.isAvailable(), "LibreOffice в приоритете — тестируем именно MS-путь");
        File pdf = convert(makeDocx(), "ms-doc.pdf", "pdf");
        assertTrue(Files.readString(pdf.toPath(), StandardCharsets.ISO_8859_1).startsWith("%PDF"));
        try (PDDocument doc = Loader.loadPDF(pdf)) {
            assertTrue(new PDFTextStripper().getText(doc).contains("Основной текст"));
        }
    }

    @Test
    @Timeout(value = 240, unit = TimeUnit.SECONDS)
    void xlsxToPdfViaMsOffice() throws Exception {
        assumeTrue(zvezdo4et.anyconvert.docs.MsOffice.isAvailable(zvezdo4et.anyconvert.docs.MsOffice.App.EXCEL),
                "Microsoft Excel не найден — MS-маршруты пропускаем");
        assumeTrue(!LibreOffice.isAvailable(), "LibreOffice в приоритете — тестируем именно MS-путь");
        File xlsx = dir.resolve("ms.xlsx").toFile();
        try (Workbook wb = new XSSFWorkbook(); OutputStream os = new FileOutputStream(xlsx)) {
            Sheet s = wb.createSheet("S");
            s.createRow(0).createCell(0).setCellValue("MS Office таблица");
            wb.write(os);
        }
        File pdf = convert(xlsx, "ms.pdf", "pdf");
        assertTrue(Files.readString(pdf.toPath(), StandardCharsets.ISO_8859_1).startsWith("%PDF"));
    }

    @Test
    @Timeout(value = 240, unit = TimeUnit.SECONDS)
    void pptxToPdfViaMsOffice() throws Exception {
        assumeTrue(zvezdo4et.anyconvert.docs.MsOffice.isAvailable(zvezdo4et.anyconvert.docs.MsOffice.App.POWERPOINT),
                "Microsoft PowerPoint не найден — MS-маршруты пропускаем");
        assumeTrue(!LibreOffice.isAvailable(), "LibreOffice в приоритете — тестируем именно MS-путь");
        File pptx = dir.resolve("ms-slides.pptx").toFile();
        try (XMLSlideShow ppt = new XMLSlideShow(); OutputStream os = new FileOutputStream(pptx)) {
            XSLFSlide slide = ppt.createSlide();
            XSLFTextBox box = slide.createTextBox();
            box.setText("Привет из презентации");
            ppt.write(os);
        }
        File pdf = convert(pptx, "ms-slides.pdf", "pdf");
        assertTrue(Files.readString(pdf.toPath(), StandardCharsets.ISO_8859_1).startsWith("%PDF"));
    }

    @Test
    @Timeout(value = 240, unit = TimeUnit.SECONDS)
    void pptxToPdfViaLibreOffice() throws Exception {
        assumeLibreOffice();
        File pptx = dir.resolve("slides.pptx").toFile();
        try (XMLSlideShow ppt = new XMLSlideShow(); OutputStream os = new FileOutputStream(pptx)) {
            XSLFSlide slide = ppt.createSlide();
            XSLFTextBox box = slide.createTextBox();
            box.setText("Привет из презентации");
            ppt.write(os);
        }
        File pdf = convert(pptx, "slides.pdf", "pdf");
        assertTrue(Files.readString(pdf.toPath(), StandardCharsets.ISO_8859_1).startsWith("%PDF"));
    }
}
