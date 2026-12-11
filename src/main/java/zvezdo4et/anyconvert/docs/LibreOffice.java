package zvezdo4et.anyconvert.docs;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;

/**
 * «Тяжёлая» конвертация через внешний LibreOffice (soffice): качество почти как в Word/Excel.
 * Если LibreOffice не установлен — маршруты через него просто не предлагаются.
 */
public final class LibreOffice {
    private LibreOffice() {}

    private static volatile Path cached;
    private static volatile boolean searched;

    public static synchronized boolean isAvailable() {
        if (!searched) { cached = locate(); searched = true; }
        return cached != null;
    }

    private static Path locate() {
        // 1) пользователь может задать явно:  -Danyconvert.soffice="C:\...\soffice.exe"
        String custom = System.getProperty("anyconvert.soffice");
        if (custom != null && Files.isExecutable(Path.of(custom))) return Path.of(custom);

        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        List<String> candidates;
        if (os.contains("win")) {
            candidates = List.of(
                    "C:\\Program Files\\LibreOffice\\program\\soffice.exe",
                    "C:\\Program Files (x86)\\LibreOffice\\program\\soffice.exe");
        } else if (os.contains("mac")) {
            candidates = List.of("/Applications/LibreOffice.app/Contents/MacOS/soffice");
        } else {
            candidates = List.of("/usr/bin/soffice", "/usr/local/bin/soffice",
                    "/snap/bin/libreoffice", "/opt/libreoffice/program/soffice");
        }
        for (String c : candidates) if (Files.isExecutable(Path.of(c))) return Path.of(c);
        return null;
    }

    /** in → out (формат по targetExt). Блокирующий вызов, таймаут 3 минуты. */
    public static void convert(File in, File out, String targetExt, BooleanSupplier cancelled)
            throws IOException, InterruptedException {

        if (!isAvailable()) throw new IOException("LibreOffice не найден");

        Path workDir = Files.createTempDirectory("anyconvert-lo-");
        Path profile = Files.createTempDirectory("anyconvert-lo-profile-");
        try {
            // отдельный профиль на каждый запуск: нет конфликтов с открытым LibreOffice
            // и можно запускать несколько конвертаций параллельно
            ProcessBuilder pb = new ProcessBuilder(
                    cached.toString(),
                    "-env:UserInstallation=" + profile.toUri(),
                    "--headless", "--norestore", "--nolockcheck",
                    "--convert-to", targetExt,
                    "--outdir", workDir.toString(),
                    in.getAbsolutePath());
            pb.redirectErrorStream(true);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);

            Process p = pb.start();
            long deadline = System.nanoTime() + TimeUnit.MINUTES.toNanos(3);
            while (!p.waitFor(300, TimeUnit.MILLISECONDS)) {
                if (cancelled.getAsBoolean() || System.nanoTime() > deadline) {
                    p.destroyForcibly();
                    throw new IOException(cancelled.getAsBoolean() ? "Отменено" : "LibreOffice: превышено время ожидания");
                }
            }
            if (p.exitValue() != 0) throw new IOException("LibreOffice завершился с кодом " + p.exitValue());

            String base = in.getName().replaceFirst("\\.[^.]+$", "");
            Path produced = workDir.resolve(base + "." + targetExt);
            if (!Files.exists(produced)) throw new IOException("LibreOffice не создал файл " + produced.getFileName());

            Files.move(produced, out.toPath(), StandardCopyOption.REPLACE_EXISTING);
        } finally {
            deleteQuietly(workDir);
            deleteQuietly(profile);
        }
    }

    private static void deleteQuietly(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {}
    }
}
