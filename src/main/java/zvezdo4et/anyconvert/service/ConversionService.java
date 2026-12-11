package zvezdo4et.anyconvert.service;

import javafx.application.Platform;
import javafx.concurrent.Task;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import zvezdo4et.anyconvert.model.FileTask;
import zvezdo4et.anyconvert.util.ConversionValidator;
import zvezdo4et.anyconvert.util.FfmpegImageConverter;
import zvezdo4et.anyconvert.util.FfmpegLoader;

import javax.imageio.*;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageReaderSpi;
import javax.imageio.spi.ImageWriterSpi;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.util.*;
import java.util.List;
import java.util.ServiceLoader;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class ConversionService {

    public ConversionService() {
        IIORegistry registry = IIORegistry.getDefaultInstance();
        ServiceLoader.load(ImageReaderSpi.class).forEach(registry::registerServiceProvider);
        ServiceLoader.load(ImageWriterSpi.class).forEach(registry::registerServiceProvider);
        FfmpegLoader.init();
    }

    private static volatile boolean pluginsRegistered = false;

    private static synchronized void ensurePluginsRegistered() {
        if (pluginsRegistered) return;
        ImageIO.scanForPlugins();
        pluginsRegistered = true;
    }

    public byte[] convertToBytes(File file, String targetFormat) throws Exception {
        ensurePluginsRegistered();
        if (targetFormat == null || targetFormat.isEmpty()) {
            return Files.readAllBytes(file.toPath());
        }
        return convertFile(file, targetFormat.toLowerCase(Locale.ROOT), 0);
    }

    public Task<Void> createConversionTask(
            List<FileTask> fileList,
            String targetFormat,
            File destination,
            boolean isZip,
            Object ignored
    ) {
        return new Task<>() {
            @Override
            protected Void call() throws Exception {
                ensurePluginsRegistered();

                List<PdfEntry> expanded = expandTasks(fileList, targetFormat.toLowerCase(Locale.ROOT));
                int total        = expanded.size();
                int successCount = 0;
                int errorCount   = 0;

                if (isZip) {
                    try (ZipOutputStream zos = new ZipOutputStream(
                            new BufferedOutputStream(new FileOutputStream(destination)))) {
                        for (int i = 0; i < total; i++) {
                            if (processEntry(expanded.get(i), targetFormat.toLowerCase(Locale.ROOT),
                                    i, total, zos, null)) {
                                successCount++;
                            } else {
                                errorCount++;
                            }
                        }
                    }
                } else {
                    for (int i = 0; i < total; i++) {
                        if (processEntry(expanded.get(i), targetFormat.toLowerCase(Locale.ROOT),
                                i, total, null, destination)) {
                            successCount++;
                        } else {
                            errorCount++;
                        }
                    }
                }

                updateMessage(String.format(
                        "─── Готово! Успешно: %d, Пропущено: %d (Всего: %d) ───",
                        successCount, errorCount, total));
                return null;
            }

            private List<PdfEntry> expandTasks(List<FileTask> tasks, String fmt) {
                List<PdfEntry> out = new ArrayList<>();
                for (FileTask ft : tasks) {
                    File src  = new File(ft.getPath());
                    String nm = src.getName().toLowerCase(Locale.ROOT);
                    if (nm.endsWith(".pdf") && !fmt.equals("pdf")) {
                        try (PDDocument doc = Loader.loadPDF(src)) {
                            int pages = doc.getNumberOfPages();
                            for (int p = 0; p < pages; p++) {
                                out.add(new PdfEntry(ft, src, p, pages));
                            }
                        } catch (Exception e) {
                            out.add(new PdfEntry(ft, src, 0, 1));
                        }
                    } else {
                        out.add(new PdfEntry(ft, src, 0, 1));
                    }
                }
                return out;
            }

            private boolean processEntry(PdfEntry entry, String fmt,
                                         int idx, int total,
                                         ZipOutputStream zos, File outDir) {
                FileTask ft     = entry.task;
                File     source = entry.file;
                String baseName = stripExtension(source.getName());
                String ext      = (fmt == null || fmt.isEmpty())
                        ? getExtension(source.getName()) : fmt;

                String outName = entry.totalPages > 1
                        ? baseName + "_p" + (entry.pageIndex + 1) + "." + ext
                        : baseName + "." + ext;

                String prefix = "[" + (idx + 1) + "/" + total + "] "
                        + source.getName()
                        + (entry.totalPages > 1 ? " (стр. " + (entry.pageIndex + 1) + ")" : "")
                        + " → " + outName;

                setStatusLater(ft, "Converting...");

                try {
                    byte[] bytes = convertFile(source, fmt, entry.pageIndex);

                    if (zos != null) {
                        zos.putNextEntry(new ZipEntry(outName));
                        zos.write(bytes);
                        zos.closeEntry();
                    } else {
                        File outFile = getUniqueFile(outDir, stripExtension(outName), ext);
                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                            fos.write(bytes);
                        }
                    }

                    setStatusLater(ft, "Done");
                    updateMessage(prefix + "  ✓ " + formatSize(bytes.length));
                    return true;
                } catch (Exception e) {
                    setStatusLater(ft, "Error");
                    updateMessage(prefix + "  ✗ " + buildErrorMessage(e));
                    return false;
                } finally {
                    updateProgress(idx + 1, total);
                }
            }

            /** FileTask.status привязан к TableView — менять только из FX-потока. */
            private void setStatusLater(FileTask ft, String s) {
                if (Platform.isFxApplicationThread()) ft.setStatus(s);
                else Platform.runLater(() -> ft.setStatus(s));
            }

            private String buildErrorMessage(Throwable t) {
                StringBuilder sb = new StringBuilder();
                Throwable cur = t;
                int depth = 0;
                while (cur != null && depth < 5) {
                    String msg = cur.getMessage();
                    if (msg != null && !msg.isBlank()) {
                        if (sb.length() > 0) sb.append(" → ");
                        sb.append(cur.getClass().getSimpleName()).append(": ").append(msg.trim());
                    }
                    cur = cur.getCause();
                    depth++;
                }
                return sb.length() > 0 ? sb.toString()
                        : t.getClass().getSimpleName() + " (без сообщения)";
            }
        };
    }

    private byte[] convertFile(File source, String fmt, int pageIndex) throws Exception {
        BufferedImage img = loadFile(source, pageIndex);
        img = prepareForFormat(img, fmt);
        return encodeToFormat(img, fmt);
    }

    private BufferedImage loadFile(File file, int pageIndex) throws Exception {
        String name = file.getName().toLowerCase(Locale.ROOT);
        String ext  = getExtension(name).toLowerCase(Locale.ROOT);

        if (ConversionValidator.READ_UNSUPPORTED.contains(ext)) {
            throw new IOException("Формат " + ext.toUpperCase()
                    + " не поддерживается: нет доступного декодера");
        }

        if (name.endsWith(".pdf")) return loadPdf(file, pageIndex);
        if (name.endsWith(".svg")) return loadSvg(file);
        if (name.endsWith(".ai"))  return loadAi(file);

        if (FfmpegImageConverter.FFMPEG_PREFERRED_READ.contains(ext)) {
            return FfmpegImageConverter.read(file);
        }

        if (name.endsWith(".ras") || name.endsWith(".sun"))  return loadRas(file);
        if (name.endsWith(".rgb") || name.endsWith(".rgba")) return loadRgbRgba(file);
        if (name.endsWith(".xbm")) return loadXbm(file);
        if (name.endsWith(".xpm")) return loadXpm(file);

        BufferedImage img = ImageIO.read(file);
        if (img == null) {
            if (FfmpegLoader.isAvailable()) {
                try {
                    return FfmpegImageConverter.read(file);
                } catch (Exception ffEx) {
                    throw new IOException(
                            "Невозможно прочитать файл ни через ImageIO, ни через FFmpeg: "
                                    + file.getName() + " (" + ffEx.getMessage() + ")", ffEx);
                }
            }
            throw new IOException("Невозможно прочитать файл: формат не поддерживается — " + file.getName());
        }
        return img;
    }

    private BufferedImage loadPdf(File file, int pageIndex) throws Exception {
        try (PDDocument document = Loader.loadPDF(file)) {
            PDFRenderer renderer = new PDFRenderer(document);
            return renderer.renderImageWithDPI(pageIndex, 300);
        }
    }

    private BufferedImage loadSvg(File file) throws Exception {
        String svgUri = file.toURI().toURL().toString();
        PNGTranscoder t = new PNGTranscoder();
        TranscoderInput input = new TranscoderInput(svgUri);
        ByteArrayOutputStream ostream = new ByteArrayOutputStream();
        t.transcode(input, new TranscoderOutput(ostream));
        ostream.flush();
        return ImageIO.read(new ByteArrayInputStream(ostream.toByteArray()));
    }

    private BufferedImage loadAi(File file) throws Exception {
        try {
            return loadSvg(file);
        } catch (Exception svgEx) {
            try {
                return loadPdf(file, 0);
            } catch (Exception pdfEx) {
                throw new IOException(
                        "Не удалось загрузить AI файл ни как SVG, ни как PDF: " + file.getName());
            }
        }
    }

    private BufferedImage loadRas(File file) throws Exception {
        BufferedImage img = ImageIO.read(file);
        if (img != null) return img;

        try (DataInputStream dis = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            int magic = dis.readInt();
            if (magic != 0x59a66a95) throw new IOException("Неверная сигнатура Sun Raster файла.");
            int width    = dis.readInt();
            int height   = dis.readInt();
            int depth    = dis.readInt();
            dis.readInt(); dis.readInt(); dis.readInt();
            int maplength = dis.readInt();
            if (maplength > 0) dis.skipBytes(maplength);

            boolean hasAlpha = (depth == 32);
            BufferedImage result = new BufferedImage(width, height,
                    hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
            int bytesPerPixel = depth / 8;
            int rowBytes = ((width * bytesPerPixel + 1) / 2) * 2;
            byte[] row = new byte[rowBytes];

            for (int y = 0; y < height; y++) {
                dis.readFully(row);
                for (int x = 0; x < width; x++) {
                    int off = x * bytesPerPixel;
                    int pixel;
                    if (depth == 8) {
                        pixel = (row[off] & 0xFF) * 0x010101;
                    } else if (depth == 24) {
                        pixel = ((row[off+2] & 0xFF) << 16) | ((row[off+1] & 0xFF) << 8) | (row[off] & 0xFF);
                    } else if (depth == 32) {
                        pixel = ((row[off+3] & 0xFF) << 24) | ((row[off+2] & 0xFF) << 16)
                                | ((row[off+1] & 0xFF) << 8) | (row[off] & 0xFF);
                    } else {
                        pixel = 0;
                    }
                    result.setRGB(x, y, pixel);
                }
            }
            return result;
        }
    }

    private BufferedImage loadRgbRgba(File file) throws Exception {
        BufferedImage via = ImageIO.read(file);
        if (via != null) return via;

        byte[] raw = Files.readAllBytes(file.toPath());
        ByteBuffer buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN);

        if (raw.length >= 2 && buf.getShort(0) == 0x01DA) {
            return loadSgiFromBytes(file, raw, buf);
        }
        return loadRawRgb(file, raw);
    }

    private BufferedImage loadSgiFromBytes(File file, byte[] raw, ByteBuffer buf) throws Exception {
        int storage = buf.get(2) & 0xFF;
        int bpc     = buf.get(3) & 0xFF;
        int xsize   = buf.getShort(6)  & 0xFFFF;
        int ysize   = buf.getShort(8)  & 0xFFFF;
        int zsize   = buf.getShort(10) & 0xFFFF;

        if (xsize <= 0 || ysize <= 0) throw new IOException("SGI: недопустимые размеры.");
        if (bpc != 1 && bpc != 2)     throw new IOException("SGI: неподдерживаемый bpc=" + bpc);

        boolean hasAlpha = zsize >= 4;
        BufferedImage result = new BufferedImage(xsize, ysize,
                hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);

        int channels = Math.min(zsize, 4);
        int[][] channelData = new int[channels][xsize * ysize];

        if      (storage == 0) decodeSgiVerbatim(raw, buf, xsize, ysize, channels, bpc, channelData);
        else if (storage == 1) decodeSgiRle(raw, buf, xsize, ysize, channels, bpc, channelData);
        else throw new IOException("SGI: неизвестный тип хранения storage=" + storage);

        for (int y = 0; y < ysize; y++) {
            int srcY = ysize - 1 - y;
            for (int x = 0; x < xsize; x++) {
                int idx = srcY * xsize + x;
                int r = channels > 0 ? channelData[0][idx] : 0;
                int g = channels > 1 ? channelData[1][idx] : r;
                int b = channels > 2 ? channelData[2][idx] : r;
                int a = channels > 3 ? channelData[3][idx] : 255;
                if (zsize == 1) { g = r; b = r; }
                result.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | b);
            }
        }
        return result;
    }

    private BufferedImage loadRawRgb(File file, byte[] raw) throws IOException {
        boolean hasAlpha = file.getName().toLowerCase(Locale.ROOT).endsWith(".rgba");
        int channels = hasAlpha ? 4 : 3;
        if (raw.length == 0 || raw.length % channels != 0)
            throw new IOException("Raw RGB: размер файла не кратен " + channels);

        int totalPx = raw.length / channels;
        int side = (int) Math.round(Math.sqrt(totalPx));
        int width = side, height = side;

        if ((long) width * height * channels != raw.length) {
            boolean found = false;
            for (int w = side; w >= 1; w--) {
                if (raw.length % (w * channels) == 0) {
                    int h = raw.length / (w * channels);
                    if (h >= 1) { width = w; height = h; found = true; break; }
                }
            }
            if (!found) throw new IOException("Raw RGB: не удалось определить размеры.");
        }

        BufferedImage result = new BufferedImage(width, height,
                hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int off = (y * width + x) * channels;
                int r = raw[off] & 0xFF;
                int g = raw[off+1] & 0xFF;
                int b = raw[off+2] & 0xFF;
                int a = hasAlpha ? (raw[off+3] & 0xFF) : 255;
                result.setRGB(x, y, (a << 24) | (r << 16) | (g << 8) | b);
            }
        }
        return result;
    }

    private BufferedImage loadXbm(File file) throws Exception {
        List<String> lines = new ArrayList<>();
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) lines.add(line);
        }
        int width = -1, height = -1;
        List<Integer> hexBytes = new ArrayList<>();
        boolean inArray = false;

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.startsWith("#define")) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 3) {
                    String key = parts[1].toLowerCase(Locale.ROOT);
                    try {
                        int val = Integer.parseInt(parts[2]);
                        if (key.endsWith("_width"))  width  = val;
                        if (key.endsWith("_height")) height = val;
                    } catch (NumberFormatException ignored) {}
                }
                continue;
            }
            if (line.contains("{")) { inArray = true; line = line.substring(line.indexOf('{') + 1); }
            if (!inArray) continue;
            boolean end = line.contains("}");
            if (end) line = line.substring(0, line.indexOf('}'));
            for (String tok : line.split("[,\\s]+")) {
                tok = tok.trim();
                if (tok.isEmpty()) continue;
                try { hexBytes.add(Integer.decode(tok)); } catch (NumberFormatException ignored) {}
            }
            if (end) break;
        }

        if (width <= 0 || height <= 0) throw new IOException("XBM: не удалось определить размер.");
        if (hexBytes.isEmpty()) throw new IOException("XBM: данные пикселей не найдены.");

        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int bytesPerRow = (width + 7) / 8;
        for (int y = 0; y < height; y++) {
            for (int b = 0; b < bytesPerRow; b++) {
                int tokenIdx = y * bytesPerRow + b;
                if (tokenIdx >= hexBytes.size()) break;
                int byteVal = hexBytes.get(tokenIdx);
                for (int bit = 0; bit < 8; bit++) {
                    int x = b * 8 + bit;
                    if (x >= width) break;
                    img.setRGB(x, y, ((byteVal >> bit) & 1) == 1 ? 0xFF000000 : 0xFFFFFFFF);
                }
            }
        }
        return img;
    }

    private BufferedImage loadXpm(File file) throws Exception {
        List<String> lines = new ArrayList<>();
        try (java.io.BufferedReader br = new java.io.BufferedReader(new java.io.FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) lines.add(line);
        }
        List<String> data = new ArrayList<>();
        for (String line : lines) {
            int q1 = line.indexOf('"'), q2 = line.lastIndexOf('"');
            if (q1 >= 0 && q2 > q1) data.add(line.substring(q1 + 1, q2));
        }
        if (data.isEmpty()) throw new IOException("XPM: данные не найдены.");

        String[] header = data.get(0).trim().split("\\s+");
        int width   = Integer.parseInt(header[0]);
        int height  = Integer.parseInt(header[1]);
        int ncolors = Integer.parseInt(header[2]);
        int cpp     = Integer.parseInt(header[3]);

        Map<String, Integer> colorMap = new LinkedHashMap<>();
        for (int i = 1; i <= ncolors && i < data.size(); i++) {
            String entry = data.get(i);
            String key   = entry.substring(0, cpp);
            int ci = -1;
            for (String marker : new String[]{" c ", "\tc ", " c\t", "\tc\t"}) {
                int idx = entry.indexOf(marker);
                if (idx >= 0) { ci = idx + marker.length() - 1; break; }
            }
            if (ci < 0) { colorMap.put(key, 0xFF000000); continue; }
            String colorStr = entry.substring(ci).trim().split("\\s+")[0];
            int argb;
            if (colorStr.startsWith("#")) {
                argb = parseXpmColor(colorStr);
            } else if (colorStr.equalsIgnoreCase("None") || colorStr.equalsIgnoreCase("transparent")) {
                argb = 0x00000000;
            } else {
                argb = namedColor(colorStr);
            }
            colorMap.put(key, argb);
        }

        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            String row = data.get(1 + ncolors + y);
            for (int x = 0; x < width; x++) {
                String key = row.substring(x * cpp, (x + 1) * cpp);
                img.setRGB(x, y, colorMap.getOrDefault(key, 0xFF000000));
            }
        }
        return img;
    }

    private byte[] encodeToFormat(BufferedImage img, String fmt) throws Exception {
        if (FfmpegImageConverter.FFMPEG_PREFERRED_WRITE.contains(fmt)) {
            if (FfmpegLoader.isAvailable()) {
                return FfmpegImageConverter.encode(img, fmt);
            }
            throw new IOException("FFmpeg недоступен для кодирования формата: " + fmt.toUpperCase());
        }

        return switch (fmt) {
            case "jpg", "jpeg", "jpe", "jps" -> encodeJpeg(img, 0.92f);
            case "heic"             -> encodeHeicFallback(img);
            case "webp"             -> encodeWebp(img);
            case "tiff"             -> encodeTiff(img);
            case "bigtiff"          -> encodeBigTiff(img);
            case "ico"              -> encodeIco(img);
            case "pdf"              -> encodePdf(img);
            case "pcx"              -> encodeViaImageIO(img, "pcx");
            case "ras", "sun"       -> encodeRas(img);
            case "rgb"              -> encodeSgiRgb(img, false);
            case "rgba"             -> encodeSgiRgb(img, true);
            case "sgi"              -> encodeViaImageIO(img, "sgi");
            case "xbm"              -> encodeXbm(img);
            case "xpm"              -> encodeXpm(toARGB(img));
            case "svg"              -> encodeSvg(img);
            case "jp2"              -> encodeJp2(img);
            case "tga"              -> encodeViaImageIOOrFfmpeg(img, "tga");
            case "psd", "psb"       -> encodeViaImageIOOrFfmpeg(img, "psd");
            case "dds"              -> encodeDds(img);
            case "xwd"              -> encodeViaImageIOOrFfmpeg(img, "xwd");
            case "pict", "pct", "pntg" -> encodeViaImageIOOrFfmpeg(img, "pict");
            case "gif"              -> encodeViaImageIO(img, "gif");
            case "bmp"              -> encodeViaImageIO(img, "bmp");
            case "png"              -> encodeViaImageIO(img, "png");
            case "pnm", "ppm", "pgm", "pam", "pfm"
                    -> encodeViaImageIOOrFfmpeg(img, fmt);
            case "pbm"              -> encodePbm(img);
            case "jfif"             -> encodeJpeg(img, 0.92f);
            case "ai"               -> encodeAi(img);
            case "wbmp"             -> encodeViaImageIO(img, "wbmp");
            default                 -> encodeStandard(img, fmt);
        };
    }

    private BufferedImage prepareForFormat(BufferedImage src, String fmt) {
        int type = src.getType();
        if (type == BufferedImage.TYPE_CUSTOM || type == 0) {
            src = src.getColorModel().hasAlpha() ? toARGB(src) : toRGB(src);
        }
        if (ConversionValidator.NO_ALPHA_FORMATS.contains(fmt)) {
            return src.getColorModel().hasAlpha() ? flattenAlpha(src, java.awt.Color.WHITE) : toRGB(src);
        }
        return switch (fmt) {
            case "rgba" -> toARGB(src);
            case "ico"  -> scaleToIcoSize(src);
            case "xpm"  -> toARGB(src);
            default     -> src;
        };
    }

    private byte[] encodeBigTiff(BufferedImage img) throws IOException {
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("bigtiff");
        if (!it.hasNext()) it = ImageIO.getImageWritersByFormatName("BigTIFF");
        if (it.hasNext()) {
            ImageWriter w = it.next();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
                w.setOutput(ios);
                w.write(img);
            } finally { w.dispose(); }
            if (baos.size() > 0) return baos.toByteArray();
        }
        return encodeTiff(img);
    }

    private byte[] encodePbm(BufferedImage img) throws IOException {
        int w = img.getWidth(), h = img.getHeight();
        BufferedImage gray = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = gray.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();
        StringBuilder sb = new StringBuilder();
        sb.append("P1\n").append(w).append(" ").append(h).append("\n");
        java.awt.image.Raster raster = gray.getRaster();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (x > 0) sb.append(' ');
                sb.append(raster.getSample(x, y, 0) < 128 ? '1' : '0');
            }
            sb.append('\n');
        }
        return sb.toString().getBytes("UTF-8");
    }

    private byte[] encodeAi(BufferedImage img) throws IOException {
        ByteArrayOutputStream pngBuf = new ByteArrayOutputStream();
        ImageIO.write(img, "png", pngBuf);
        String b64 = Base64.getEncoder().encodeToString(pngBuf.toByteArray());
        int w = img.getWidth(), h = img.getHeight();
        String content = String.format(Locale.US,
                "q\n%.4f 0 0 %.4f 0 0 cm\n/Im0 Do\nQ\n", (float) w, (float) h);
        byte[] contentBytes = content.getBytes("ISO-8859-1");
        String imageStream = String.format(Locale.US,
                "%%%%BeginProlog\n%%%%EndProlog\n%%%%Page: 1 1\n",
                w, h);
        ByteArrayOutputStream buf = new ByteArrayOutputStream(pngBuf.size() + 4096);
        String header = String.format(Locale.US,
                "%%!PS-Adobe-3.0\n%%%%Creator: AnyConvert\n%%%%BoundingBox: 0 0 %d %d\n%%%%EndComments\n",
                w, h);
        buf.write(header.getBytes("ISO-8859-1"));
        writePdf(buf, "%PDF-1.3\n%\u00e2\u00e3\u00cf\u00d3\n");
        int off1 = buf.size(); writePdf(buf, "1 0 obj\n<</Type /Catalog /Pages 2 0 R>>\nendobj\n");
        int off2 = buf.size(); writePdf(buf, "2 0 obj\n<</Type /Pages /Kids [3 0 R] /Count 1>>\nendobj\n");
        int off3 = buf.size(); writePdf(buf, String.format(Locale.US,
                "3 0 obj\n<</Type /Page /Parent 2 0 R /MediaBox [0 0 %d %d]"
                        + " /Contents 4 0 R /Resources <</XObject <</Im0 5 0 R>>>>>>\nendobj\n", w, h));
        int off4 = buf.size();
        writePdf(buf, "4 0 obj\n<</Length " + contentBytes.length + ">>\nstream\n");
        buf.write(contentBytes);
        writePdf(buf, "\nendstream\nendobj\n");
        byte[] jpegBytes = encodeJpeg(flattenAlpha(img, Color.WHITE), 0.92f);
        int off5 = buf.size();
        writePdf(buf, String.format(Locale.US,
                "5 0 obj\n<</Type /XObject /Subtype /Image /Width %d /Height %d"
                        + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length %d>>\nstream\n",
                w, h, jpegBytes.length));
        buf.write(jpegBytes);
        writePdf(buf, "\nendstream\nendobj\n");
        int xrefOffset = buf.size();
        writePdf(buf, "xref\n0 6\n");
        writePdf(buf, "0000000000 65535 f \n");
        writePdf(buf, String.format("%010d 00000 n \n", off1));
        writePdf(buf, String.format("%010d 00000 n \n", off2));
        writePdf(buf, String.format("%010d 00000 n \n", off3));
        writePdf(buf, String.format("%010d 00000 n \n", off4));
        writePdf(buf, String.format("%010d 00000 n \n", off5));
        writePdf(buf, "trailer\n<</Size 6 /Root 1 0 R>>\nstartxref\n" + xrefOffset + "\n%%EOF\n");
        return buf.toByteArray();
    }

    private byte[] encodeHeicFallback(BufferedImage img) throws Exception {
        if (FfmpegLoader.isAvailable()) {
            try {
                return FfmpegImageConverter.encode(img, "heic");
            } catch (Exception ignored) {}
        }
        return encodeJpeg(img, 0.95f);
    }

    private byte[] encodeStandard(BufferedImage img, String fmt) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        if (!ImageIO.write(img, fmt, baos)) {
            if (FfmpegLoader.isAvailable()) {
                try {
                    return FfmpegImageConverter.encode(img, fmt);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            throw new IOException("ImageIO не поддерживает запись формата: " + fmt);
        }
        return baos.toByteArray();
    }

    private byte[] encodeViaImageIO(BufferedImage img, String fmt) throws IOException {
        return encodeStandard(img, fmt);
    }

    private byte[] encodeViaImageIOOrFfmpeg(BufferedImage img, String fmt) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        if (ImageIO.write(img, fmt, baos) && baos.size() > 0) {
            return baos.toByteArray();
        }
        if (FfmpegLoader.isAvailable()) {
            return FfmpegImageConverter.encode(img, fmt);
        }
        throw new IOException("Нет доступного кодировщика для формата: " + fmt);
    }

    private byte[] encodeJp2(BufferedImage img) throws Exception {
        BufferedImage src = flattenAlpha(img, Color.WHITE);
        if (src.getType() != BufferedImage.TYPE_3BYTE_BGR) {
            BufferedImage bgr = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_3BYTE_BGR);
            Graphics2D g = bgr.createGraphics();
            g.drawImage(src, 0, 0, null);
            g.dispose();
            src = bgr;
        }

        String[] candidates = {"JPEG2000", "jpeg2000", "jpeg 2000", "jp2"};
        for (String name : candidates) {
            Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName(name);
            if (it.hasNext()) {
                ImageWriter w = it.next();
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
                    w.setOutput(ios);
                    w.write(src);
                } catch (Exception ex) {
                    continue;
                } finally {
                    w.dispose();
                }
                if (baos.size() > 0) return baos.toByteArray();
            }
        }
        if (FfmpegLoader.isAvailable()) {
            return encodeJp2ViaFfmpeg(img);
        }
        throw new IOException("Нет доступного кодировщика для JP2");
    }

    private byte[] encodeJp2ViaFfmpeg(BufferedImage img) throws Exception {
        File tmpPng = File.createTempFile("ac_src_", ".png");
        File tmpDir = tmpPng.getParentFile();
        File tmpOut = new File(tmpDir, "ac_jp2_" + System.nanoTime() + ".jp2");
        try {
            javax.imageio.ImageIO.write(flattenAlpha(img, Color.WHITE), "png", tmpPng);
            try (org.bytedeco.javacv.FFmpegFrameGrabber grabber =
                         new org.bytedeco.javacv.FFmpegFrameGrabber(tmpPng)) {
                grabber.start();
                org.bytedeco.javacv.Frame frame = grabber.grabImage();
                if (frame == null) throw new IOException("JP2/FFmpeg: не удалось прочитать PNG");
                int inputPixFmt = grabber.getPixelFormat();

                org.bytedeco.javacv.FFmpegFrameRecorder recorder =
                        new org.bytedeco.javacv.FFmpegFrameRecorder(
                                tmpOut.getAbsolutePath(), img.getWidth(), img.getHeight());
                try {
                    recorder.setFormat("image2");
                    recorder.setVideoCodec(org.bytedeco.ffmpeg.global.avcodec.AV_CODEC_ID_JPEG2000);
                    recorder.setPixelFormat(org.bytedeco.ffmpeg.global.avutil.AV_PIX_FMT_RGB24);
                    recorder.setFrameRate(1);
                    recorder.getVideoOptions().put("update", "1");
                    recorder.start();
                    recorder.record(frame, inputPixFmt);
                    recorder.stop();
                } catch (Exception e) {
                    try { recorder.release(); } catch (Exception ignored) {}
                    throw e;
                } finally {
                    try { recorder.close(); } catch (Exception ignored) {}
                }
            }
            if (!tmpOut.exists() || tmpOut.length() == 0)
                throw new IOException("JP2/FFmpeg: пустой результат");
            return Files.readAllBytes(tmpOut.toPath());
        } finally {
            tmpPng.delete();
            tmpOut.delete();
        }
    }

    private byte[] encodeDds(BufferedImage img) throws Exception {
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("dds");
        if (it.hasNext()) {
            ImageWriter w = it.next();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
                w.setOutput(ios);
                w.write(img);
            } catch (Exception ex) {
            } finally {
                w.dispose();
            }
            if (baos.size() > 0) return baos.toByteArray();
        }

        return encodeDdsNative(img);
    }

    private byte[] encodeDdsNative(BufferedImage img) throws Exception {
        BufferedImage argb = toARGB(img);
        int w = argb.getWidth();
        int h = argb.getHeight();

        ByteArrayOutputStream buf = new ByteArrayOutputStream(w * h * 4 + 128);

        writeLEInt(buf, 0x20534444);
        writeLEInt(buf, 124);
        writeLEInt(buf, 0x0002100F);
        writeLEInt(buf, h);
        writeLEInt(buf, w);
        writeLEInt(buf, w * 4);
        writeLEInt(buf, 0);
        writeLEInt(buf, 1);
        for (int i = 0; i < 11; i++) writeLEInt(buf, 0);

        writeLEInt(buf, 32);
        writeLEInt(buf, 0x41);
        writeLEInt(buf, 0);
        writeLEInt(buf, 32);
        writeLEInt(buf, 0x00FF0000);
        writeLEInt(buf, 0x0000FF00);
        writeLEInt(buf, 0x000000FF);
        writeLEInt(buf, 0xFF000000);

        writeLEInt(buf, 0x1000);
        writeLEInt(buf, 0);
        writeLEInt(buf, 0);
        writeLEInt(buf, 0);
        writeLEInt(buf, 0);

        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argbPx = argb.getRGB(x, y);
                int a = (argbPx >>> 24) & 0xFF;
                int r = (argbPx >> 16)  & 0xFF;
                int g = (argbPx >> 8)   & 0xFF;
                int b =  argbPx         & 0xFF;
                buf.write(b);
                buf.write(g);
                buf.write(r);
                buf.write(a);
            }
        }
        return buf.toByteArray();
    }

    private void writeLEInt(OutputStream out, int v) throws IOException {
        out.write(v         & 0xFF);
        out.write((v >> 8)  & 0xFF);
        out.write((v >> 16) & 0xFF);
        out.write((v >> 24) & 0xFF);
    }

    private byte[] encodeJpeg(BufferedImage img, float quality) throws IOException {
        if (img.getColorModel().hasAlpha()) {
            img = flattenAlpha(img, Color.WHITE);
        }
        if (img.getType() != BufferedImage.TYPE_INT_RGB &&
                img.getType() != BufferedImage.TYPE_3BYTE_BGR) {
            img = toRGB(img);
        }
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("jpeg");
        if (!it.hasNext()) throw new IOException("JPEG writer не найден");
        ImageWriter w = it.next();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
            w.setOutput(ios);
            ImageWriteParam p = w.getDefaultWriteParam();
            p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(quality);
            w.write(null, new IIOImage(img, null, null), p);
        } finally { w.dispose(); }
        return baos.toByteArray();
    }

    private byte[] encodeWebp(BufferedImage img) throws IOException {
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("webp");
        if (!it.hasNext()) {
            if (FfmpegLoader.isAvailable()) {
                try {
                    return FfmpegImageConverter.encode(img, "webp");
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
            throw new IOException("WEBP writer не найден");
        }
        ImageWriter w = it.next();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
            w.setOutput(ios);
            ImageWriteParam p = w.getDefaultWriteParam();
            if (p.canWriteCompressed()) {
                p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                p.setCompressionType("Lossy");
                p.setCompressionQuality(0.85f);
            }
            w.write(null, new IIOImage(img, null, null), p);
        } finally { w.dispose(); }
        return baos.toByteArray();
    }

    private byte[] encodeTiff(BufferedImage img) throws IOException {
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("tiff");
        if (!it.hasNext()) throw new IOException("TIFF writer не найден");
        ImageWriter w = it.next();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
            w.setOutput(ios);
            ImageWriteParam p = w.getDefaultWriteParam();
            if (p.canWriteCompressed()) {
                p.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                p.setCompressionType("LZW");
                p.setCompressionQuality(1.0f);
            }
            w.write(null, new IIOImage(img, null, null), p);
        } finally { w.dispose(); }
        return baos.toByteArray();
    }

    private byte[] encodeIco(BufferedImage img) throws IOException {
        ByteArrayOutputStream pngBuf = new ByteArrayOutputStream();
        ImageIO.write(img, "png", pngBuf);
        byte[] pngData = pngBuf.toByteArray();
        int w = img.getWidth(), h = img.getHeight();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeU16LE(out, 0); writeU16LE(out, 1); writeU16LE(out, 1);
        out.write(w >= 256 ? 0 : w);
        out.write(h >= 256 ? 0 : h);
        out.write(0); out.write(0);
        writeU16LE(out, 1); writeU16LE(out, 32);
        writeU32LE(out, pngData.length);
        writeU32LE(out, 22);
        out.write(pngData);
        return out.toByteArray();
    }

    private byte[] encodePdf(BufferedImage img) throws IOException {
        BufferedImage rgbImg = flattenAlpha(img, Color.WHITE);
        if (rgbImg.getType() != BufferedImage.TYPE_INT_RGB) {
            rgbImg = toRGB(rgbImg);
        }

        float pageW = rgbImg.getWidth();
        float pageH = rgbImg.getHeight();

        byte[] jpegBytes = encodeJpeg(rgbImg, 0.92f);
        int imgW = rgbImg.getWidth(), imgH = rgbImg.getHeight();

        byte[] content = String.format(Locale.US,
                "q\n%.4f 0 0 %.4f 0 0 cm\n/Im0 Do\nQ\n",
                pageW, pageH).getBytes("ISO-8859-1");

        ByteArrayOutputStream buf = new ByteArrayOutputStream(jpegBytes.length + 2048);
        writePdf(buf, "%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");
        int off1 = buf.size(); writePdf(buf, "1 0 obj\n<</Type /Catalog /Pages 2 0 R>>\nendobj\n");
        int off2 = buf.size(); writePdf(buf, "2 0 obj\n<</Type /Pages /Kids [3 0 R] /Count 1>>\nendobj\n");
        int off3 = buf.size(); writePdf(buf, String.format(Locale.US,
                "3 0 obj\n<</Type /Page /Parent 2 0 R /MediaBox [0 0 %.4f %.4f]"
                        + " /Contents 4 0 R /Resources <</XObject <</Im0 5 0 R>>>>>>\nendobj\n", pageW, pageH));
        int off4 = buf.size();
        writePdf(buf, "4 0 obj\n<</Length " + content.length + ">>\nstream\n");
        buf.write(content);
        writePdf(buf, "\nendstream\nendobj\n");
        int off5 = buf.size();
        writePdf(buf, String.format(Locale.US,
                "5 0 obj\n<</Type /XObject /Subtype /Image /Width %d /Height %d"
                        + " /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length %d>>\nstream\n",
                imgW, imgH, jpegBytes.length));
        buf.write(jpegBytes);
        writePdf(buf, "\nendstream\nendobj\n");

        int xrefOffset = buf.size();
        writePdf(buf, "xref\n0 6\n");
        writePdf(buf, "0000000000 65535 f \n");
        writePdf(buf, String.format("%010d 00000 n \n", off1));
        writePdf(buf, String.format("%010d 00000 n \n", off2));
        writePdf(buf, String.format("%010d 00000 n \n", off3));
        writePdf(buf, String.format("%010d 00000 n \n", off4));
        writePdf(buf, String.format("%010d 00000 n \n", off5));
        writePdf(buf, "trailer\n<</Size 6 /Root 1 0 R>>\nstartxref\n" + xrefOffset + "\n%%EOF\n");
        return buf.toByteArray();
    }

    private byte[] encodeRas(BufferedImage img) throws IOException {
        int width = img.getWidth(), height = img.getHeight();
        int rowBytes = ((width * 3 + 1) / 2) * 2;
        int imageLength = rowBytes * height;

        ByteArrayOutputStream baos = new ByteArrayOutputStream(imageLength + 32);
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeInt(0x59a66a95);
        dos.writeInt(width); dos.writeInt(height); dos.writeInt(24);
        dos.writeInt(imageLength); dos.writeInt(1); dos.writeInt(0); dos.writeInt(0);

        byte[] row = new byte[rowBytes];
        for (int y = 0; y < height; y++) {
            Arrays.fill(row, (byte) 0);
            for (int x = 0; x < width; x++) {
                int rgb = img.getRGB(x, y);
                int off = x * 3;
                row[off]   = (byte) (rgb         & 0xFF);
                row[off+1] = (byte) ((rgb >>  8)  & 0xFF);
                row[off+2] = (byte) ((rgb >> 16)  & 0xFF);
            }
            dos.write(row);
        }
        dos.flush();
        return baos.toByteArray();
    }

    private byte[] encodeSgiRgb(BufferedImage img, boolean withAlpha) throws IOException {
        Iterator<ImageWriter> it = ImageIO.getImageWritersByFormatName("sgi");
        if (it.hasNext()) {
            ImageWriter w = it.next();
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(baos)) {
                w.setOutput(ios);
                w.write(img);
            } finally { w.dispose(); }
            return baos.toByteArray();
        }
        return encodeStandard(withAlpha ? toARGB(img) : toRGB(img), "png");
    }

    private byte[] encodeXbm(BufferedImage img) throws IOException {
        int width = img.getWidth(), height = img.getHeight();
        BufferedImage gray = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = gray.createGraphics();
        g.drawImage(img, 0, 0, null);
        g.dispose();

        StringBuilder sb = new StringBuilder();
        sb.append("#define image_width ").append(width).append("\n");
        sb.append("#define image_height ").append(height).append("\n");
        sb.append("static unsigned char image_bits[] = {\n");

        int bytesPerRow = (width + 7) / 8;
        boolean first = true;
        for (int y = 0; y < height; y++) {
            for (int b = 0; b < bytesPerRow; b++) {
                int byteVal = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int x = b * 8 + bit;
                    if (x < width && (gray.getRGB(x, y) & 0xFF) < 128) byteVal |= (1 << bit);
                }
                if (!first) sb.append(", ");
                sb.append(String.format("0x%02x", byteVal));
                first = false;
            }
            sb.append("\n");
        }
        sb.append("};\n");
        return sb.toString().getBytes("UTF-8");
    }

    private byte[] encodeXpm(BufferedImage img) throws IOException {
        if (img.getType() != BufferedImage.TYPE_INT_ARGB) {
            img = toARGB(img);
        }

        int width = img.getWidth(), height = img.getHeight();
        boolean hasRealAlpha = img.getColorModel().hasAlpha();

        Map<Integer, String> colorIndex = new LinkedHashMap<>();
        int colorCount = 0;
        int[][] pixels = new int[height][width];

        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int argb = img.getRGB(x, y);
                if (!hasRealAlpha || ((argb >>> 24) == 0 && !isTransparentImage(img))) {
                    argb = argb | 0xFF000000;
                }
                pixels[y][x] = argb;
                colorIndex.putIfAbsent(argb, null);
            }
        }

        int numColors = colorIndex.size();
        int cpp = numColors > 92 ? 2 : 1;

        colorIndex.clear();
        colorCount = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int c = pixels[y][x];
                if (!colorIndex.containsKey(c)) {
                    colorIndex.put(c, encodeXpmCharN(colorCount++, cpp));
                }
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append("/* XPM */\n");
        sb.append("static char *image[] = {\n");
        sb.append("\"").append(width).append(" ").append(height).append(" ")
                .append(colorIndex.size()).append(" ").append(cpp).append("\",\n");

        for (Map.Entry<Integer, String> e : colorIndex.entrySet()) {
            int argb = e.getKey();
            int a = (argb >>> 24) & 0xFF;
            if (a == 0) {
                sb.append("\"").append(e.getValue()).append("\tc None\",\n");
            } else {
                sb.append("\"").append(e.getValue()).append("\tc #")
                        .append(String.format("%02X%02X%02X",
                                (argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF))
                        .append("\",\n");
            }
        }

        for (int y = 0; y < height; y++) {
            sb.append("\"");
            for (int x = 0; x < width; x++) sb.append(colorIndex.get(pixels[y][x]));
            sb.append("\"");
            if (y < height - 1) sb.append(",");
            sb.append("\n");
        }
        sb.append("};\n");
        return sb.toString().getBytes("UTF-8");
    }

    private boolean isTransparentImage(BufferedImage img) {
        if (!img.getColorModel().hasAlpha()) return false;
        int w = Math.min(img.getWidth(), 256);
        int h = Math.min(img.getHeight(), 256);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (((img.getRGB(x, y) >>> 24) & 0xFF) < 255) return true;
            }
        }
        return false;
    }

    private byte[] encodeSvg(BufferedImage img) throws IOException {
        ByteArrayOutputStream pngBuf = new ByteArrayOutputStream();
        ImageIO.write(img, "png", pngBuf);
        String b64 = Base64.getEncoder().encodeToString(pngBuf.toByteArray());
        String svg = String.format(Locale.US,
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                        + "<svg xmlns=\"http://www.w3.org/2000/svg\""
                        + " xmlns:xlink=\"http://www.w3.org/1999/xlink\""
                        + " width=\"%d\" height=\"%d\">\n"
                        + "  <image width=\"%d\" height=\"%d\""
                        + " xlink:href=\"data:image/png;base64,%s\"/>\n"
                        + "</svg>\n",
                img.getWidth(), img.getHeight(),
                img.getWidth(), img.getHeight(), b64);
        return svg.getBytes("UTF-8");
    }

    private void decodeSgiVerbatim(byte[] raw, ByteBuffer buf, int xsize, int ysize,
                                   int channels, int bpc, int[][] out) throws IOException {
        int offset = 512;
        for (int ch = 0; ch < channels; ch++) {
            for (int y = 0; y < ysize; y++) {
                int rowIdx = y * xsize;
                for (int x = 0; x < xsize; x++) {
                    int pos = offset + ((ch * ysize + y) * xsize + x) * bpc;
                    if (pos + bpc > raw.length) throw new IOException("SGI: неожиданный конец файла.");
                    out[ch][rowIdx + x] = bpc == 1 ? (raw[pos] & 0xFF)
                            : ((buf.getShort(pos) & 0xFFFF) >> 8);
                }
            }
        }
    }

    private void decodeSgiRle(byte[] raw, ByteBuffer buf, int xsize, int ysize,
                              int channels, int bpc, int[][] out) throws IOException {
        int numRows = ysize * channels;
        int[] startTab = new int[numRows];
        int[] lenTab   = new int[numRows];
        for (int i = 0; i < numRows; i++) startTab[i] = buf.getInt(512 + i * 4);
        for (int i = 0; i < numRows; i++) lenTab[i]   = buf.getInt(512 + numRows * 4 + i * 4);

        for (int ch = 0; ch < channels; ch++) {
            for (int y = 0; y < ysize; y++) {
                int tableIdx = ch * ysize + y;
                int start = startTab[tableIdx];
                int len   = lenTab[tableIdx];
                if (start < 0 || start + len > raw.length)
                    throw new IOException("SGI RLE: указатель строки вне файла.");
                int[] row = decodeSgiRleRow(raw, start, len, xsize, bpc);
                System.arraycopy(row, 0, out[ch], y * xsize, xsize);
            }
        }
    }

    private int[] decodeSgiRleRow(byte[] raw, int start, int len, int xsize, int bpc)
            throws IOException {
        int[] out = new int[xsize];
        int pos = start, end = start + len, x = 0;
        while (pos < end && x < xsize) {
            int pixel = bpc == 1 ? (raw[pos++] & 0xFF)
                    : ((ByteBuffer.wrap(raw, pos, 2).order(ByteOrder.BIG_ENDIAN).getShort() & 0xFFFF) >> 8);
            if (bpc == 2) pos += 2;
            int count = pixel & 0x7F;
            if (count == 0) break;
            if ((pixel & 0x80) != 0) {
                for (int i = 0; i < count && x < xsize; i++) {
                    int val = bpc == 1 ? (raw[pos++] & 0xFF)
                            : ((ByteBuffer.wrap(raw, pos, 2).order(ByteOrder.BIG_ENDIAN).getShort() & 0xFFFF) >> 8);
                    if (bpc == 2) pos += 2;
                    out[x++] = val;
                }
            } else {
                int val = bpc == 1 ? (raw[pos++] & 0xFF)
                        : ((ByteBuffer.wrap(raw, pos, 2).order(ByteOrder.BIG_ENDIAN).getShort() & 0xFFFF) >> 8);
                if (bpc == 2) pos += 2;
                for (int i = 0; i < count && x < xsize; i++) out[x++] = val;
            }
        }
        return out;
    }

    private int parseXpmColor(String hex) {
        try {
            if (hex.length() == 7) return 0xFF000000 | Integer.parseInt(hex.substring(1), 16);
            if (hex.length() == 9) return (int) Long.parseLong(hex.substring(1), 16);
        } catch (NumberFormatException ignored) {}
        return 0xFF000000;
    }

    private int namedColor(String name) {
        return switch (name.toLowerCase(Locale.ROOT)) {
            case "white"        -> 0xFFFFFFFF;
            case "black"        -> 0xFF000000;
            case "red"          -> 0xFFFF0000;
            case "green"        -> 0xFF00FF00;
            case "blue"         -> 0xFF0000FF;
            case "yellow"       -> 0xFFFFFF00;
            case "cyan"         -> 0xFF00FFFF;
            case "magenta"      -> 0xFFFF00FF;
            case "gray", "grey" -> 0xFF808080;
            default             -> 0xFF000000;
        };
    }

    private String encodeXpmCharN(int idx, int cpp) {
        String chars = ".+@#$%&*=-;>',<!/~^()_:{}[]|abcdefghijklmnopqrstuvwxyz0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        if (cpp == 1) return String.valueOf(chars.charAt(idx % chars.length()));
        int len = chars.length();
        return String.valueOf(chars.charAt(idx / len % len)) + chars.charAt(idx % len);
    }

    private BufferedImage flattenAlpha(BufferedImage src, Color bg) {
        if (!src.getColorModel().hasAlpha()) {
            if (src.getType() == BufferedImage.TYPE_INT_RGB) return src;
            return toRGB(src);
        }
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setColor(bg);
        g.fillRect(0, 0, dst.getWidth(), dst.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }

    private BufferedImage toRGB(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) return src;
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, dst.getWidth(), dst.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }

    private BufferedImage toARGB(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_ARGB) return src;
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        if (!src.getColorModel().hasAlpha()) {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, dst.getWidth(), dst.getHeight());
        }
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }

    private BufferedImage scaleToIcoSize(BufferedImage src) {
        int size = nearestIcoSize(Math.min(src.getWidth(), src.getHeight()));
        if (src.getWidth() == size && src.getHeight() == size
                && src.getType() == BufferedImage.TYPE_INT_ARGB) return src;
        BufferedImage dst = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = dst.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING,     RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,  RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, 0, 0, size, size, null);
        g.dispose();
        return dst;
    }

    private int nearestIcoSize(int px) {
        for (int s : new int[]{256, 128, 64, 48, 32, 16}) if (px >= s) return s;
        return 16;
    }

    private void writeU16LE(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF); out.write((v >> 8) & 0xFF);
    }

    private void writeU32LE(OutputStream out, int v) throws IOException {
        out.write(v & 0xFF); out.write((v >> 8) & 0xFF);
        out.write((v >> 16) & 0xFF); out.write((v >> 24) & 0xFF);
    }

    private void writePdf(OutputStream out, String s) throws IOException {
        out.write(s.getBytes("ISO-8859-1"));
    }

    private String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private String getExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(dot + 1) : "";
    }

    private File getUniqueFile(File outDir, String baseName, String ext) {
        File f = new File(outDir, baseName + "." + ext);
        if (!f.exists()) return f;
        int i = 1;
        while (f.exists()) { f = new File(outDir, baseName + i + "." + ext); i++; }
        return f;
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        char pre = "KMGTPE".charAt(exp - 1);
        return String.format("%.1f %sB", bytes / Math.pow(1024, exp), pre);
    }

    private static final class PdfEntry {
        final FileTask task;
        final File     file;
        final int      pageIndex;
        final int      totalPages;

        PdfEntry(FileTask task, File file, int pageIndex, int totalPages) {
            this.task       = task;
            this.file       = file;
            this.pageIndex  = pageIndex;
            this.totalPages = totalPages;
        }
    }
}