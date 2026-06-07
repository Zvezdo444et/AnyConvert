package zvezdo4et.anyconvert.util;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Set;

public class ImageIOUtils {

    private static final Set<String> UNSUPPORTED_VECTOR = Set.of("dwg", "dxf", "ai", "svg");
    private static final Set<String> UNSUPPORTED_NATIVE = Set.of("heic", "heif", "avif");

    public static BufferedImage readImage(File file) throws IOException {
        String extension = getFileExtension(file).toLowerCase();

        if (UNSUPPORTED_VECTOR.contains(extension)) {
            throw new UnsupportedOperationException("Векторный формат " + extension.toUpperCase() + " требует специализированных библиотек (CAD/Batik).");
        }

        if (UNSUPPORTED_NATIVE.contains(extension)) {
            throw new UnsupportedOperationException("Формат " + extension.toUpperCase() + " не поддерживается текущими плагинами Java.");
        }

        BufferedImage image = ImageIO.read(file);

        if (image == null) {
            throw new IllegalArgumentException("Плагин ImageIO не смог прочитать файл (формат не поддерживается или файл поврежден): " + file.getName());
        }

        return image;
    }

    public static String getFileExtension(File file) {
        String name = file.getName();
        int lastIndexOf = name.lastIndexOf(".");
        if (lastIndexOf == -1) return "";
        return name.substring(lastIndexOf + 1);
    }
}