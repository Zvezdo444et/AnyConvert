package zvezdo4et.anyconvert.util;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

public class ConversionValidator {

    // Форматы, которые нельзя читать
    public static final Set<String> READ_UNSUPPORTED = Set.of(
            "dwg", "dxf",
            "bpg",
            "heif"
    );

    // Форматы без поддержки альфа-канала
    public static final Set<String> NO_ALPHA_FORMATS = Set.of(
            "jpg", "jpeg", "jpe", "jps", "jfif", "bmp", "pdf",
            "ras", "sun", "rgb", "pcx", "xbm",
            "gif", "pgm", "pbm", "ppm", "pnm", "pam", "pfm",
            "hdr", "mng", "jp2", "dds", "xwd", "tga"
    );

    public static final List<String> ALL_FORMATS = Arrays.asList(
            "AI",
            "AVIF",
            "BMP",
            "BPG",
            "DDS",
            "DWG",
            "DXF",
            "EXR",
            "GIF",
            "HDR",
            "HEIC", "HEIF",
            "ICO",
            "JFIF",
            "JP2", "JPE", "JPEG", "JPG", "JPS",
            "MNG",
            "PAM", "PBM", "PCT", "PDF", "PFM", "PGM",
            "PCX",
            "PICT", "PNTG",
            "PNG", "PNM", "PPM", "PSB", "PSD",
            "RAS", "RGB", "RGBA",
            "SGI", "SUN", "SVG",
            "TGA", "TIFF", "BIGTIFF",
            "WBMP", "WEBP",
            "XBM", "XPM", "XWD"
    );

    // Все форматы, в которые можно конвертировать
    public static final List<String> ACCEPT_FORMATS = Arrays.asList(
            "AI",
            "AVIF",
            "BMP",
            "DDS",
            "EXR",
            "GIF",
            "HDR",
            "HEIC",
            "ICO",
            "JFIF",
            "JP2", "JPE", "JPEG", "JPG", "JPS",
            "MNG",
            "PAM", "PBM", "PCT", "PDF", "PFM", "PGM",
            "PCX",
            "PICT", "PNTG",
            "PNG", "PNM", "PPM", "PSB", "PSD",
            "RAS", "RGB", "RGBA",
            "SGI", "SUN", "SVG",
            "TGA", "TIFF", "BIGTIFF",
            "WBMP", "WEBP",
            "XBM", "XPM", "XWD"
    );

    public static List<String> getSupportedTargets() {
        return ACCEPT_FORMATS;
    }

    public static boolean isCompatible(String source, String target) {
        if (source == null || target == null) return false;
        String s = source.toLowerCase();
        String t = target.toLowerCase();

        if (READ_UNSUPPORTED.contains(s)) return false;

        if (s.equals("pbm") && t.equals("pict")) return false;
        if (s.equals("pbm") && t.equals("tga"))  return false;
        if (s.equals("gif") && t.equals("pam"))  return false;
        if (s.equals("pbm") && t.equals("pct"))  return false;

        return true;
    }
}