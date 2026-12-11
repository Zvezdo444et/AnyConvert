package zvezdo4et.anyconvert.docs;

import zvezdo4et.anyconvert.core.ConversionOptions;
import zvezdo4et.anyconvert.core.FileConverter;
import zvezdo4et.anyconvert.core.FileNames;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

/**
 * Реестр маршрутов конвертации документов.
 * Сначала ищем нативный маршрут (чистая Java), если его нет — офисный бэкенд:
 * LibreOffice (soffice), а если его нет — Microsoft Office (Word/Excel/PowerPoint).
 * Какой из офисов установлен, определяется автоматически (см. MsOffice).
 */
public final class DocumentConverter implements FileConverter {

    @FunctionalInterface
    public interface Handler { void convert(File in, File out) throws Exception; }

    private record Route(String from, String to) {}

    private static final Map<Route, Handler> NATIVE = new LinkedHashMap<>();

    /** Что умеет LibreOffice: вход → допустимые выходы. */
    private static final Map<String, Set<String>> LO = new LinkedHashMap<>();

    static {
        // ── нативные ──
        reg("pdf",  "txt",  Handlers::pdfToTxt);
        reg("txt",  "pdf",  Handlers::txtToPdf);
        reg("docx", "txt",  Handlers::docxToTxt);
        reg("docx", "html", Handlers::docxToHtml);
        reg("txt",  "docx", Handlers::txtToDocx);
        reg("md",   "html", Handlers::mdToHtml);
        reg("md",   "txt",  Handlers::mdToTxt);
        reg("html", "txt",  Handlers::htmlToTxt);
        reg("htm",  "txt",  Handlers::htmlToTxt);
        reg("rtf",  "txt",  Handlers::rtfToTxt);
        reg("xlsx", "csv",  Handlers::xlsxToCsv);
        reg("csv",  "xlsx", Handlers::csvToXlsx);

        // ── LibreOffice ──
        Set<String> text   = Set.of("pdf", "docx", "odt", "rtf", "txt", "html");
        Set<String> sheet  = Set.of("pdf", "xlsx", "ods", "csv", "html");
        Set<String> slides = Set.of("pdf", "pptx", "odp");
        for (String e : List.of("doc", "docx", "odt", "rtf", "txt", "html", "htm", "md")) LO.put(e, text);
        for (String e : List.of("xls", "xlsx", "ods", "csv"))                              LO.put(e, sheet);
        for (String e : List.of("ppt", "pptx", "odp"))                                     LO.put(e, slides);
    }

    private static void reg(String from, String to, Handler h) { NATIVE.put(new Route(from, to), h); }

    // ───────── публичное API ─────────

    public static List<String> allSourceFormats() {
        Set<String> s = new TreeSet<>();
        NATIVE.keySet().forEach(r -> s.add(r.from().toUpperCase(Locale.ROOT)));
        if (LibreOffice.isAvailable()) LO.keySet().forEach(e -> s.add(e.toUpperCase(Locale.ROOT)));
        for (var en : MsOffice.INPUTS.entrySet()) {
            if (MsOffice.isAvailable(en.getKey())) en.getValue().forEach(e -> s.add(e.toUpperCase(Locale.ROOT)));
        }
        return new ArrayList<>(s);
    }

    /** srcExt == null → все возможные выходные форматы. */
    public static List<String> targetsFor(String srcExt) {
        Set<String> out = new TreeSet<>();
        for (Route r : NATIVE.keySet()) {
            if (srcExt == null || r.from().equalsIgnoreCase(srcExt)) out.add(r.to().toUpperCase(Locale.ROOT));
        }
        if (LibreOffice.isAvailable()) {
            if (srcExt == null) LO.values().forEach(v -> v.forEach(t -> out.add(t.toUpperCase(Locale.ROOT))));
            else {
                Set<String> t = LO.get(srcExt.toLowerCase(Locale.ROOT));
                if (t != null) t.forEach(x -> out.add(x.toUpperCase(Locale.ROOT)));
                out.remove(srcExt.toUpperCase(Locale.ROOT));        // docx → docx не нужен
            }
        }
        // Microsoft Office (если установлен): выходы по приложению файла
        if (srcExt == null) {
            for (var en : MsOffice.OUTPUTS.entrySet()) {
                if (MsOffice.isAvailable(en.getKey())) {
                    en.getValue().forEach(t -> out.add(t.toUpperCase(Locale.ROOT)));
                }
            }
        } else {
            MsOffice.App app = MsOffice.appFor(srcExt);
            if (app != null && MsOffice.isAvailable(app)) {
                MsOffice.OUTPUTS.get(app).forEach(t -> out.add(t.toUpperCase(Locale.ROOT)));
                out.remove(srcExt.toUpperCase(Locale.ROOT));        // docx → docx не нужен
            }
        }
        return new ArrayList<>(out);
    }

    @Override
    public void convert(File in, File out, String targetExt, ConversionOptions options,
                        DoubleConsumer progress, BooleanSupplier cancelled) throws Exception {
        String from = FileNames.extension(in.getName());
        String to = targetExt.toLowerCase(Locale.ROOT);

        Handler h = NATIVE.get(new Route(from, to));
        if (h != null) {
            h.convert(in, out);
        } else if (LibreOffice.isAvailable() && LO.getOrDefault(from, Set.of()).contains(to)) {
            LibreOffice.convert(in, out, to, cancelled);
        } else if (MsOffice.appFor(from) != null && MsOffice.isAvailable(MsOffice.appFor(from))
                && MsOffice.OUTPUTS.get(MsOffice.appFor(from)).contains(to)) {
            MsOffice.convert(in, out, to, cancelled);
        } else {
            boolean anyOffice = LibreOffice.isAvailable() || MsOffice.anyAvailable();
            throw new UnsupportedOperationException(
                    "Нет маршрута " + from.toUpperCase() + " → " + to.toUpperCase()
                            + (anyOffice ? "" : " (установи LibreOffice или Microsoft Office для расширенных форматов)"));
        }
        progress.accept(1.0);
    }
}
