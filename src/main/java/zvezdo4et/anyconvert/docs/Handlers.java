package zvezdo4et.anyconvert.docs;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.apache.commons.io.input.BOMInputStream;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;
import org.commonmark.renderer.html.HtmlRenderer;
import org.jsoup.Jsoup;
import org.zwobble.mammoth.DocumentConverter;

import javax.swing.text.rtf.RTFEditorKit;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

final class Handlers {
    private Handlers() {}

    /**
     * Текст из файла: сначала строгий UTF-8, если не вышло — windows-1251
     * (русские .txt/.md часто лежат именно в ней).
     */
    static String readText(File in) throws IOException {
        byte[] bytes = Files.readAllBytes(in.toPath());
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
        } catch (java.nio.charset.CharacterCodingException e) {
            return new String(bytes, "windows-1251");
        }
    }

    // ───────────── PDF → TXT ─────────────
    static void pdfToTxt(File in, File out) throws Exception {
        try (PDDocument doc = Loader.loadPDF(in)) {
            PDFTextStripper s = new PDFTextStripper();
            s.setSortByPosition(true);                          // читаемый порядок для колонок/таблиц
            Files.writeString(out.toPath(), s.getText(doc), StandardCharsets.UTF_8);
        }
    }

    // ───────────── TXT → PDF (чистый PDFBox 3, с переносом строк и страницами) ─────────────
    static void txtToPdf(File in, File out) throws Exception {
        String text = readText(in);

        final float fontSize = 11f, leading = 14f, margin = 56f;
        PDRectangle size = PDRectangle.A4;
        float maxWidth = size.getWidth() - 2 * margin;

        try (PDDocument doc = new PDDocument()) {
            // ВАЖНО: встроенные шрифты PDF (Helvetica и т.д.) НЕ содержат кириллицу.
            // Нужен Unicode-TTF; subset=true — в PDF попадут только использованные глифы.
            PDFont font;
            try (InputStream fontStream = openUnicodeFont()) {
                font = PDType0Font.load(doc, fontStream, true);
            }

            List<String> lines = wrap(text, font, fontSize, maxWidth);
            int perPage = (int) ((size.getHeight() - 2 * margin) / leading);
            for (int start = 0; start < Math.max(lines.size(), 1); start += perPage) {
                PDPage page = new PDPage(size);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(font, fontSize);
                    cs.setLeading(leading);
                    cs.newLineAtOffset(margin, size.getHeight() - margin);
                    for (int i = start; i < Math.min(start + perPage, lines.size()); i++) {
                        cs.showText(lines.get(i));
                        cs.newLine();
                    }
                    cs.endText();
                }
            }
            doc.save(out);
        }
    }

    /** Встроенный DejaVuSans — основной; системные шрифты с кириллицей — запасной вариант. */
    private static InputStream openUnicodeFont() throws IOException {
        InputStream bundled = Handlers.class.getResourceAsStream(
                "/zvezdo4et/anyconvert/fonts/DejaVuSans.ttf");
        if (bundled != null) return bundled;

        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        List<String> candidates;
        if (os.contains("win")) {
            candidates = List.of("C:\\Windows\\Fonts\\arial.ttf", "C:\\Windows\\Fonts\\calibri.ttf");
        } else if (os.contains("mac")) {
            candidates = List.of("/System/Library/Fonts/Supplemental/Arial.ttf", "/Library/Fonts/Arial.ttf");
        } else {
            candidates = List.of("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
                    "/usr/share/fonts/TTF/DejaVuSans.ttf", "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf");
        }
        for (String c : candidates) {
            java.nio.file.Path p = java.nio.file.Path.of(c);
            if (Files.isRegularFile(p)) return Files.newInputStream(p);
        }
        throw new FileNotFoundException("Нужен Unicode-шрифт с кириллицей: положи DejaVuSans.ttf в "
                + "resources/zvezdo4et/anyconvert/fonts/");
    }

    /** Перенос по ширине в пунктах; символы, которых нет в шрифте, заменяются на '?'. */
    private static List<String> wrap(String text, PDFont font, float size, float maxWidth) throws IOException {
        List<String> out = new ArrayList<>();
        for (String raw : text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
            String para = sanitize(raw, font);
            if (para.isEmpty()) { out.add(""); continue; }

            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ", -1)) {
                String candidate = line.length() == 0 ? word : line + " " + word;
                if (width(candidate, font, size) <= maxWidth) {
                    line.setLength(0); line.append(candidate);
                } else {
                    if (line.length() > 0) { out.add(line.toString()); line.setLength(0); }
                    // слово длиннее строки — режем по символам
                    String w = word;
                    while (width(w, font, size) > maxWidth) {
                        int cut = w.length();
                        while (cut > 1 && width(w.substring(0, cut), font, size) > maxWidth) cut--;
                        out.add(w.substring(0, cut));
                        w = w.substring(cut);
                    }
                    line.append(w);
                }
            }
            out.add(line.toString());
        }
        return out;
    }

    private static float width(String s, PDFont font, float size) throws IOException {
        return font.getStringWidth(s) / 1000f * size;
    }

    private static String sanitize(String s, PDFont font) {
        StringBuilder sb = new StringBuilder(s.length());
        s.codePoints().forEach(cp -> {
            if (cp == '\t') { sb.append("    "); return; }
            if (cp < 32) return;
            try { font.encode(new String(Character.toChars(cp))); sb.appendCodePoint(cp); }
            catch (Exception e) { sb.append('?'); }             // глифа нет в шрифте
        });
        return sb.toString();
    }

    // ───────────── DOCX ─────────────
    static void docxToTxt(File in, File out) throws Exception {
        try (XWPFDocument d = new XWPFDocument(new FileInputStream(in));
             XWPFWordExtractor ex = new XWPFWordExtractor(d)) {
            Files.writeString(out.toPath(), ex.getText(), StandardCharsets.UTF_8);
        }
    }

    /** Mammoth даёт чистую семантическую HTML-разметку (заголовки, списки, таблицы, жирный/курсив). */
    static void docxToHtml(File in, File out) throws Exception {
        var result = new DocumentConverter().convertToHtml(in);
        String html = "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"></head><body>"
                + result.getValue() + "</body></html>";
        Files.writeString(out.toPath(), html, StandardCharsets.UTF_8);
    }

    static void txtToDocx(File in, File out) throws Exception {
        String text = readText(in);
        try (XWPFDocument d = new XWPFDocument(); OutputStream os = new FileOutputStream(out)) {
            for (String line : text.replace("\r\n", "\n").split("\n", -1)) {
                d.createParagraph().createRun().setText(line);
            }
            d.write(os);
        }
    }

    // ───────────── Markdown / HTML / RTF ─────────────
    static void mdToHtml(File in, File out) throws Exception {
        Node doc = Parser.builder().build().parse(readText(in));
        String body = HtmlRenderer.builder().build().render(doc);
        Files.writeString(out.toPath(),
                "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"></head><body>" + body + "</body></html>",
                StandardCharsets.UTF_8);
    }

    static void mdToTxt(File in, File out) throws Exception {
        File tmp = File.createTempFile("md-", ".html");
        try {
            mdToHtml(in, tmp);
            htmlToTxt(tmp, out);
        } finally { Files.deleteIfExists(tmp.toPath()); }
    }

    static void htmlToTxt(File in, File out) throws Exception {
        var doc = Jsoup.parse(in, null);                        // кодировку определит из <meta>/BOM
        // сохраняем переводы строк: <br> и концы блочных элементов
        doc.select("br").forEach(e -> e.after(new org.jsoup.nodes.TextNode("\n")));
        doc.select("p, div, li, h1, h2, h3, h4, h5, h6, tr").forEach(e -> e.appendText("\n"));
        String text = doc.body().wholeText()
                .replaceAll("[ \\t]+\\n", "\n")
                .replaceAll("\\n{3,}", "\n\n");
        Files.writeString(out.toPath(), text.strip() + "\n", StandardCharsets.UTF_8);
    }

    static void rtfToTxt(File in, File out) throws Exception {
        RTFEditorKit kit = new RTFEditorKit();                  // есть в JDK (модуль java.desktop)
        javax.swing.text.Document doc = kit.createDefaultDocument();
        try (InputStream is = new BufferedInputStream(new FileInputStream(in))) {
            kit.read(is, doc, 0);
        }
        Files.writeString(out.toPath(), doc.getText(0, doc.getLength()), StandardCharsets.UTF_8);
    }

    // ───────────── XLSX ↔ CSV ─────────────
    /** Первый лист; значения «как в Excel» (форматы дат/чисел), формулы вычисляются. */
    static void xlsxToCsv(File in, File out) throws Exception {
        try (Workbook wb = WorkbookFactory.create(in);
             Writer w = new OutputStreamWriter(new FileOutputStream(out), StandardCharsets.UTF_8);
             CSVPrinter p = new CSVPrinter(w, CSVFormat.DEFAULT)) {

            w.write((char) 0xFEFF);                             // BOM: Excel в Windows правильно откроет UTF-8
            Sheet sheet = wb.getSheetAt(0);
            DataFormatter fmt = new DataFormatter();
            FormulaEvaluator ev = wb.getCreationHelper().createFormulaEvaluator();

            for (Row row : sheet) {
                int last = Math.max(row.getLastCellNum(), 0);
                for (int c = 0; c < last; c++) {
                    Cell cell = row.getCell(c, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);
                    p.print(cell == null ? "" : fmt.formatCellValue(cell, ev));
                }
                p.println();
            }
        }
    }

    static void csvToXlsx(File in, File out) throws Exception {
        String head = readFirstLine(in);
        char delimiter = count(head, ';') > count(head, ',') ? ';' : ',';
        CSVFormat format = CSVFormat.DEFAULT.builder().setDelimiter(delimiter).build();

        try (InputStream is = new BOMInputStream(new BufferedInputStream(new FileInputStream(in)));
             Reader r = new InputStreamReader(is, StandardCharsets.UTF_8);
             CSVParser parser = format.parse(r);
             Workbook wb = new XSSFWorkbook();
             OutputStream os = new FileOutputStream(out)) {

            Sheet sheet = wb.createSheet("Sheet1");
            int rowIdx = 0;
            for (CSVRecord rec : parser) {
                Row row = sheet.createRow(rowIdx++);
                for (int c = 0; c < rec.size(); c++) {
                    String v = rec.get(c);
                    Cell cell = row.createCell(c);
                    if (isNumber(v)) cell.setCellValue(Double.parseDouble(v.replace(',', '.')));
                    else cell.setCellValue(v);
                }
            }
            wb.write(os);
        }
    }

    private static String readFirstLine(File in) throws IOException {
        try (InputStream is = new BOMInputStream(new BufferedInputStream(new FileInputStream(in)));
             Reader r = new InputStreamReader(is, StandardCharsets.UTF_8)) {
            StringBuilder sb = new StringBuilder();
            int ch;
            while ((ch = r.read()) >= 0 && ch != '\n') sb.append((char) ch);
            return sb.toString();
        }
    }

    private static long count(String s, char c) {
        return s.chars().filter(x -> x == c).count();
    }

    private static boolean isNumber(String s) {
        if (s == null || s.isBlank() || s.length() > 15) return false;     // длинные коды/номера оставляем текстом
        if (s.startsWith("0") && s.length() > 1 && Character.isDigit(s.charAt(1))) return false; // «007» — текст
        try { Double.parseDouble(s.replace(',', '.')); return true; } catch (NumberFormatException e) { return false; }
    }
}
