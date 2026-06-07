package zvezdo4et.anyconvert.util;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

public class ConversionValidator {

    private static final Set<String> GROUP_SOURCES = Set.of(
            "dds", "gif", "ico", "pam", "png", "psd", "sgi", "svg", "tga", "tiff"
    );
    private static final Set<String> GROUP_TARGETS = Set.of(
            "pbm", "pfm", "pgm", "pnm", "ppm"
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
            "GIF",
            "ICO",
            "JPEG", "JPG",
            "PAM", "PBM", "PCT", "PFM", "PGM",
            "PCX",
            "PNG", "PNM", "PPM", "PSB", "PSD",
            "PICT",
            "RAS", "RGB", "RGBA",
            "SGI",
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

        if (s.equals("pbm") && t.equals("pict")) return false;
        if (s.equals("pbm") && t.equals("tga"))  return false;
        if (s.equals("gif") && t.equals("pam"))  return false;
        if (s.equals("pbm") && t.equals("pct"))  return false;

        if (GROUP_SOURCES.contains(s) && GROUP_TARGETS.contains(t)) {
            return s.equals("gif") && t.equals("pnm");
        }

        return true;
    }
}