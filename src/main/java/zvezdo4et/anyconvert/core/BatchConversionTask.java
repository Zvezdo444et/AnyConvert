package zvezdo4et.anyconvert.core;

import javafx.application.Platform;
import javafx.concurrent.Task;
import zvezdo4et.anyconvert.model.FileTask;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Общая пакетная задача: папка / ZIP, отмена, прогресс по файлам и внутри файла.
 * Результат не держится в памяти — конвертер всегда пишет в файл
 * (для ZIP — во временный файл, который потом заливается в архив).
 */
public class BatchConversionTask extends Task<Void> {

    private final List<FileTask> files;
    private final String target;
    private final File destination;
    private final boolean zip;
    private final ConversionOptions options;
    private final FileConverter converter;

    public BatchConversionTask(List<FileTask> files, String target, File destination,
                               boolean zip, ConversionOptions options, FileConverter converter) {
        this.files = List.copyOf(files);          // копия: список в UI могут менять
        this.target = target.toLowerCase(Locale.ROOT);
        this.destination = destination;
        this.zip = zip;
        this.options = options == null ? ConversionOptions.NONE : options;
        this.converter = converter;
    }

    @Override
    protected Void call() throws Exception {
        int total = files.size(), ok = 0, failed = 0;
        Set<String> zipNames = new HashSet<>();

        ZipOutputStream zos = zip
                ? new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(destination)))
                : null;
        try {
            for (int i = 0; i < total && !isCancelled(); i++) {
                FileTask ft = files.get(i);
                File src = new File(ft.getPath());
                String base = FileNames.stripExtension(src.getName());
                String label = "[" + (i + 1) + "/" + total + "] " + src.getName();
                final int idx = i;

                setStatus(ft, "Converting...");
                File out = zos != null
                        ? Files.createTempFile("anyconvert-", "." + target).toFile()
                        : FileNames.unique(destination, base, target);
                try {
                    converter.convert(src, out, target, options,
                            f -> updateProgress(idx + f, total), this::isCancelled);

                    if (isCancelled()) {
                        Files.deleteIfExists(out.toPath());
                        setStatus(ft, "Cancelled");
                        break;
                    }
                    if (zos != null) {
                        String entry = uniqueEntry(zipNames, base + "." + target);
                        zos.putNextEntry(new ZipEntry(entry));
                        Files.copy(out.toPath(), zos);
                        zos.closeEntry();
                        Files.deleteIfExists(out.toPath());
                    }
                    ok++;
                    setStatus(ft, "Done");
                    updateMessage(label + "  ✓");
                } catch (Exception e) {
                    failed++;
                    Files.deleteIfExists(out.toPath());      // не оставляем битые огрызки
                    setStatus(ft, "Error");
                    updateMessage(label + "  ✗ " + rootMessage(e));
                } finally {
                    updateProgress(i + 1, total);
                }
            }
        } finally {
            if (zos != null) zos.close();
        }

        updateMessage(isCancelled()
                ? "─── Отменено ───"
                : String.format("─── Готово! Успешно: %d, Ошибок: %d (Всего: %d) ───", ok, failed, total));
        return null;
    }

    /** FileTask.status привязан к TableView, менять его можно только из FX-потока. */
    private static void setStatus(FileTask ft, String s) {
        Platform.runLater(() -> ft.setStatus(s));
    }

    private static String uniqueEntry(Set<String> used, String name) {
        String candidate = name;
        String base = FileNames.stripExtension(name), ext = FileNames.extension(name);
        for (int n = 1; !used.add(candidate); n++) candidate = base + " (" + n + ")." + ext;
        return candidate;
    }

    private static String rootMessage(Throwable t) {
        Throwable c = t;
        while (c.getCause() != null) c = c.getCause();
        String m = c.getMessage();
        return c.getClass().getSimpleName() + (m == null ? "" : ": " + m);
    }
}
