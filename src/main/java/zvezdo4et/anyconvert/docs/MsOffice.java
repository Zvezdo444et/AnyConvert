package zvezdo4et.anyconvert.docs;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * «Тяжёлые» конвертации через Microsoft Office (Word / Excel / PowerPoint),
 * если он установлен, а LibreOffice нет. Автоматизация — через cscript + JScript
 * (ActiveXObject): без новых Java-зависимостей и без COM из Java.
 *
 * Наличие офиса определяется автоматически: по exe-файлам известных установок
 * (Click-to-Run и MSI) и, как запасной вариант, по реестру.
 */
public final class MsOffice {
    private MsOffice() {}

    public enum App { WORD, EXCEL, POWERPOINT }

    private static volatile boolean searched;
    private static volatile java.util.EnumSet<App> found = java.util.EnumSet.noneOf(App.class);

    /** Входные расширения, которые открывает каждое приложение. */
    public static final Map<App, Set<String>> INPUTS = Map.of(
            App.WORD, Set.of("doc", "docx", "odt", "rtf", "txt", "html", "htm"),
            App.EXCEL, Set.of("xls", "xlsx", "ods", "csv"),
            App.POWERPOINT, Set.of("ppt", "pptx", "odp"));

    /** Выходные расширения, в которые каждое приложение умеет сохранять. */
    public static final Map<App, Set<String>> OUTPUTS = Map.of(
            App.WORD, Set.of("pdf", "docx", "odt", "rtf", "txt", "html"),
            App.EXCEL, Set.of("pdf", "xlsx", "csv", "html"),
            App.POWERPOINT, Set.of("pdf", "pptx"));

    // Коды форматов SaveAs. Excel-процесс для PDF идёт не SaveAs, а ExportAsFixedFormat — там pdf обрабатывается отдельно.
    private static final Map<String, Integer> WORD_FORMATS = Map.of(
            "pdf", 17, "docx", 16, "odt", 14, "rtf", 6, "txt", 7, "html", 8);
    private static final Map<String, Integer> EXCEL_FORMATS = Map.of(
            "xlsx", 51, "csv", 6, "html", 44);
    private static final Map<String, Integer> PPT_FORMATS = Map.of(
            "pdf", 32, "pptx", 24);

    private static final Map<App, String[]> EXE_CANDIDATES = Map.of(
            App.WORD, new String[]{
                    "C:\\Program Files\\Microsoft Office\\root\\Office16\\WINWORD.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office16\\WINWORD.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office15\\WINWORD.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office14\\WINWORD.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\root\\Office16\\WINWORD.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\Office16\\WINWORD.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\Office15\\WINWORD.EXE"},
            App.EXCEL, new String[]{
                    "C:\\Program Files\\Microsoft Office\\root\\Office16\\EXCEL.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office16\\EXCEL.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office15\\EXCEL.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office14\\EXCEL.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\root\\Office16\\EXCEL.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\Office16\\EXCEL.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\Office15\\EXCEL.EXE"},
            App.POWERPOINT, new String[]{
                    "C:\\Program Files\\Microsoft Office\\root\\Office16\\POWERPNT.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office16\\POWERPNT.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office15\\POWERPNT.EXE",
                    "C:\\Program Files\\Microsoft Office\\Office14\\POWERPNT.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\root\\Office16\\POWERPNT.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\Office16\\POWERPNT.EXE",
                    "C:\\Program Files (x86)\\Microsoft Office\\Office15\\POWERPNT.EXE"});

    public static synchronized boolean isAvailable(App app) {
        if (!searched) { found = locate(); searched = true; }
        return found.contains(app);
    }

    public static boolean anyAvailable() {
        return isAvailable(App.WORD) || isAvailable(App.EXCEL) || isAvailable(App.POWERPOINT);
    }

    /** Приложение, открывающее файл с таким расширением (или null). */
    public static App appFor(String ext) {
        String e = ext.toLowerCase(Locale.ROOT);
        for (var en : INPUTS.entrySet()) if (en.getValue().contains(e)) return en.getKey();
        return null;
    }

    private static java.util.EnumSet<App> locate() {
        var result = java.util.EnumSet.noneOf(App.class);
        // 1) явный каталог офиса: -Danyconvert.msoffice="C:\...\Office16"
        String custom = System.getProperty("anyconvert.msoffice");
        if (custom != null) {
            Path dir = Path.of(custom);
            if (Files.isExecutable(dir.resolve("WINWORD.EXE"))) result.add(App.WORD);
            if (Files.isExecutable(dir.resolve("EXCEL.EXE"))) result.add(App.EXCEL);
            if (Files.isExecutable(dir.resolve("POWERPNT.EXE"))) result.add(App.POWERPOINT);
            if (!result.isEmpty()) return result;
        }
        // 2) известные пути установок
        for (var en : EXE_CANDIDATES.entrySet()) {
            for (String c : en.getValue()) {
                if (Files.isExecutable(Path.of(c))) { result.add(en.getKey()); break; }
            }
        }
        // 3) реестр: HKLM\SOFTWARE\Microsoft\Office\<ver>\Word\InstallPath и т.п.
        if (result.isEmpty() || result.size() < 3) {
            for (String ver : new String[]{"16.0", "15.0", "14.0"}) {
                if (!result.contains(App.WORD) && registryExeExists(ver, "Word", "WINWORD.EXE")) result.add(App.WORD);
                if (!result.contains(App.EXCEL) && registryExeExists(ver, "Excel", "EXCEL.EXE")) result.add(App.EXCEL);
                if (!result.contains(App.POWERPOINT) && registryExeExists(ver, "PowerPoint", "POWERPNT.EXE")) result.add(App.POWERPOINT);
            }
        }
        return result;
    }

    private static boolean registryExeExists(String ver, String appKey, String exe) {
        try {
            var pb = new ProcessBuilder("reg", "query",
                    "HKLM\\SOFTWARE\\Microsoft\\Office\\" + ver + "\\" + appKey + "\\InstallPath");
            pb.redirectErrorStream(true);
            Process p = pb.start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!p.waitFor(10, TimeUnit.SECONDS) || p.exitValue() != 0) return false;
            for (String line : out.split("\\R")) {
                line = line.trim();
                if (line.startsWith("(Default)") || line.toLowerCase(Locale.ROOT).startsWith("path")) {
                    String path = line.substring(line.indexOf("REG_SZ") + 6).trim();
                    if (Files.isExecutable(Path.of(path, exe))) return true;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {}
        return false;
    }

    // ───────── cscript/JScript-шаблоны (пути приходят аргументами WScript.Arguments) ─────────

    private static final String WORD_JS = """
            var inP = WScript.Arguments(0), outP = WScript.Arguments(1);
            var fmt = parseInt(WScript.Arguments(2), 10);
            var w = new ActiveXObject("Word.Application");
            w.Visible = false; w.DisplayAlerts = 0;
            try {
              var d = w.Documents.Open(inP, false, false);
              d.SaveAs2(outP, fmt);
              d.Close(false);
            } finally { try { w.Quit(); } catch (e) {} }
            """;

    private static final String EXCEL_JS = """
            var inP = WScript.Arguments(0), outP = WScript.Arguments(1);
            var fmt = parseInt(WScript.Arguments(2), 10);
            var mode = WScript.Arguments(3);
            var x = new ActiveXObject("Excel.Application");
            x.Visible = false; x.DisplayAlerts = false;
            try {
              var wb = x.Workbooks.Open(inP);
              if (mode == "pdf") wb.ExportAsFixedFormat(0, outP);
              else wb.SaveAs(outP, fmt);
              wb.Close(false);
            } finally { try { x.Quit(); } catch (e) {} }
            """;

    private static final String PPT_JS = """
            var inP = WScript.Arguments(0), outP = WScript.Arguments(1);
            var fmt = parseInt(WScript.Arguments(2), 10);
            var p = new ActiveXObject("PowerPoint.Application");
            try {
              var pr = p.Presentations.Open(inP, false, true, false);
              pr.SaveAs(outP, fmt);
              pr.Close();
            } finally { try { p.Quit(); } catch (e) {} }
            """;

    /** in → out через соответствующее приложение MS Office. Блокирующий вызов, таймаут 3 минуты. */
    public static void convert(File in, File out, String targetExt, BooleanSupplier cancelled)
            throws IOException, InterruptedException {

        String from = in.getName().replaceFirst("^.*\\.", "").toLowerCase(Locale.ROOT);
        String to = targetExt.toLowerCase(Locale.ROOT);
        App app = appFor(from);
        if (app == null) throw new IOException("MS Office: приложение для ." + from + " не определено");
        if (!isAvailable(app)) throw new IOException("MS Office (" + app + ") не найден");

        String script;
        String mode = "saveas";
        int code;
        switch (app) {
            case WORD -> {
                Integer c = WORD_FORMATS.get(to);
                if (c == null) throw new IOException("MS Office Word: формат ." + to + " не поддерживается");
                code = c; script = WORD_JS;
            }
            case EXCEL -> {
                if (to.equals("pdf")) { code = 0; mode = "pdf"; }
                else {
                    Integer c = EXCEL_FORMATS.get(to);
                    if (c == null) throw new IOException("MS Office Excel: формат ." + to + " не поддерживается");
                    code = c;
                }
                script = EXCEL_JS;
            }
            case POWERPOINT -> {
                Integer c = PPT_FORMATS.get(to);
                if (c == null) throw new IOException("MS Office PowerPoint: формат ." + to + " не поддерживается");
                code = c; script = PPT_JS;
            }
            default -> throw new IllegalStateException("app=" + app);
        }

        Path scriptFile = Files.createTempFile("anyconvert-office-", ".js");
        Path logFile = Files.createTempFile("anyconvert-office-", ".log");
        try {
            Files.writeString(scriptFile, script, StandardCharsets.UTF_8);
            ProcessBuilder pb = new ProcessBuilder(
                    "cscript", "//Nologo", scriptFile.toString(),
                    in.getAbsolutePath(), out.getAbsolutePath(),
                    Integer.toString(code), mode);
            pb.redirectErrorStream(true);
            pb.redirectOutput(logFile.toFile());

            Process p = pb.start();
            long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(3);
            while (!p.waitFor(300, TimeUnit.MILLISECONDS)) {
                if (cancelled.getAsBoolean() || System.nanoTime() > deadline) {
                    killTree(p);
                    throw new IOException(cancelled.getAsBoolean() ? "Отменено" : "MS Office: превышено время ожидания");
                }
            }
            if (p.exitValue() != 0) {
                throw new IOException("MS Office (" + app + ") завершился с кодом " + p.exitValue() + ": " + tail(logFile));
            }
            if (!Files.isRegularFile(out.toPath()) || Files.size(out.toPath()) == 0) {
                throw new IOException("MS Office (" + app + ") не создал выходной файл: " + tail(logFile));
            }
        } finally {
            Files.deleteIfExists(scriptFile);
            Files.deleteIfExists(logFile);
        }
    }

    private static void killTree(Process p) {
        try { p.descendants().forEach(h -> h.destroyForcibly()); } catch (Exception ignored) {}
        p.destroyForcibly();
    }

    private static String tail(Path log) {
        try {
            String s = Files.readString(log, StandardCharsets.UTF_8).strip();
            return s.length() > 300 ? s.substring(s.length() - 300) : s;
        } catch (Exception e) {
            return "(нет лога)";
        }
    }
}
