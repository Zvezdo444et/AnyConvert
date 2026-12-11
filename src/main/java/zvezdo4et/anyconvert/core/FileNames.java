package zvezdo4et.anyconvert.core;

import java.io.File;
import java.util.Locale;

public final class FileNames {
    private FileNames() {}

    public static String extension(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    public static String stripExtension(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? name : name.substring(0, i);
    }

    /** name.ext, name (1).ext, name (2).ext … */
    public static File unique(File dir, String base, String ext) {
        File f = new File(dir, base + "." + ext);
        for (int n = 1; f.exists(); n++) f = new File(dir, base + " (" + n + ")." + ext);
        return f;
    }
}
