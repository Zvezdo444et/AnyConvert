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
            "jpg", "jpeg", "bmp", "pdf", "webp",
            "ras", "sun", "rgb", "pcx", "xbm",
            "gif", "pgm", "pbm", "ppm", "pnm", "pam", "pfm",
            "hdr", "mng"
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
            "JP2", "JPE", "JPEG", "JPG", "JPS",
            "MNG",
            "PAM", "PBM", "PCT", "PDF", "PFM", "PGM",
            "PCX",
            "PNG", "PNM", "PPM", "PSB", "PSD", "PNTG", "PICT",
            "RAS", "RGB", "RGBA",
            "SGI", "SUN", "SVG",
            "TGA", "TIFF", "BIGTIFF",
            "WBMP", "WEBP",
            "XBM", "XPM", "XWD"
    );

    public static final List<String> ACCEPT_FORMATS = Arrays.asList(
            "AVIF",
            "BMP",
            "EXR",
            "GIF",
            "HDR",
            "HEIC",
            "ICO",
            "JPEG", "JPG",
            "MNG",
            "PAM", "PBM", "PCT", "PDF", "PFM", "PGM",
            "PCX",
            "PNG", "PNM", "PPM", "PSB", "PSD",
            "PICT",
            "RAS", "RGB", "RGBA",
            "SGI", "SUN",
            "SVG",
            "TGA", "TIFF", "BIGTIFF",
            "WEBP",
            "XBM", "XPM"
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