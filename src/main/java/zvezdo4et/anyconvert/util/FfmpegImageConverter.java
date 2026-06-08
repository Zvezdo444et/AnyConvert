package zvezdo4et.anyconvert.util;

import org.bytedeco.ffmpeg.global.avcodec;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.*;
import org.bytedeco.javacv.Frame;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class FfmpegImageConverter {

    public static final Set<String> FFMPEG_PREFERRED_READ = Set.of(
            "avif", "heic", "exr", "mng", "jxl", "hdr"
    );

    public static final Set<String> FFMPEG_PREFERRED_WRITE = Set.of(
            "avif", "heic", "exr", "hdr", "mng"
    );

    private static final Map<String, List<String>> FORMAT_CANDIDATES = Map.of(
            "avif", List.of("", "avif", "mp4"),
            "heic", List.of("", "heif", "image2"),
            "exr",  List.of(""),
            "mng",  List.of(""),
            "jxl",  List.of("")
    );

    private FfmpegImageConverter() {}

    public static BufferedImage read(File file) throws Exception {
        String ext = getExt(file.getName());
        if (ext.equals("hdr") || ext.equals("rgbe") || ext.equals("pic")) {
            return readHdr(file);
        }
        List<String> candidates = FORMAT_CANDIDATES.getOrDefault(ext, List.of(""));
        Exception lastEx = null;
        for (String hint : candidates) {
            try {
                return tryRead(file, hint.isEmpty() ? null : hint);
            } catch (Exception e) {
                lastEx = e;
            }
        }
        throw new IOException("FFmpeg не смог открыть файл: " + file.getName()
                + (lastEx != null ? " (" + lastEx.getMessage() + ")" : ""));
    }

    private static BufferedImage readHdr(File file) throws Exception {
        try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(file)) {
            grabber.start();
            Frame frame = grabber.grabImage();
            if (frame == null) throw new IOException("HDR: кадр не найден");

            int w = frame.imageWidth;
            int h = frame.imageHeight;
            int stride = frame.imageStride;

            java.nio.ByteBuffer buf = (java.nio.ByteBuffer) frame.image[0];

            int pixFmt = grabber.getPixelFormat();

            if (pixFmt == avutil.AV_PIX_FMT_GBRPF32LE) {
                java.nio.FloatBuffer fb = buf.order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
                int floatStride = stride / 4;
                int planeSize = floatStride * h;
                BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        float gf = fb.get(y * floatStride + x);
                        float bf = fb.get(planeSize + y * floatStride + x);
                        float rf = fb.get(planeSize * 2 + y * floatStride + x);
                        int r = Math.min(255, Math.max(0, Math.round(rf * 255f)));
                        int g = Math.min(255, Math.max(0, Math.round(gf * 255f)));
                        int b = Math.min(255, Math.max(0, Math.round(bf * 255f)));
                        result.setRGB(x, y, (r << 16) | (g << 8) | b);
                    }
                }
                return result;
            }

            BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            byte[] row = new byte[Math.abs(stride)];
            int bpp = buf.capacity() / (h * Math.abs(stride) == 0 ? 1 : 1);
            int bytesPerPixel = buf.capacity() / (w * h);
            if (bytesPerPixel < 3) bytesPerPixel = 3;
            for (int y = 0; y < h; y++) {
                buf.position(y * Math.abs(stride));
                int rowBytes = Math.min(Math.abs(stride), buf.remaining());
                buf.get(row, 0, rowBytes);
                for (int x = 0; x < w; x++) {
                    int off = x * bytesPerPixel;
                    if (off + 2 >= rowBytes) break;
                    int b = row[off]     & 0xFF;
                    int g = row[off + 1] & 0xFF;
                    int r = row[off + 2] & 0xFF;
                    result.setRGB(x, y, (r << 16) | (g << 8) | b);
                }
            }
            return result;
        }
    }

    private static BufferedImage tryRead(File file, String formatHint) throws Exception {
        try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(file)) {
            if (formatHint != null) grabber.setFormat(formatHint);
            grabber.setPixelFormat(avutil.AV_PIX_FMT_BGR24);
            grabber.start();
            Frame frame = null;
            for (int i = 0; i < 60 && frame == null; i++) {
                frame = grabber.grabImage();
            }
            if (frame == null) throw new IOException("Кадр не найден (hint=" + formatHint + ")");

            int w = frame.imageWidth;
            int h = frame.imageHeight;
            ByteBuffer buf = (ByteBuffer) frame.image[0];
            int stride = frame.imageStride;

            BufferedImage result = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
            byte[] row = new byte[stride];
            for (int y = 0; y < h; y++) {
                buf.position(y * stride);
                buf.get(row, 0, Math.min(stride, row.length));
                for (int x = 0; x < w; x++) {
                    int off = x * 3;
                    int b = row[off]     & 0xFF;
                    int g = row[off + 1] & 0xFF;
                    int r = row[off + 2] & 0xFF;
                    result.setRGB(x, y, (r << 16) | (g << 8) | b);
                }
            }
            return result;
        }
    }

    public static byte[] encode(BufferedImage img, String fmt) throws Exception {
        String ext = normalizeWriteExt(fmt);
        switch (ext) {
            case "heic": return encodeHeic(img);
            case "mng":  return encodeMng(img);
            case "exr":  return encodeExr(img);
            case "hdr":  return encodeHdr(img);
            case "avif": return encodeAvif(img);
            default:     return encodeGeneric(img, ext);
        }
    }

    private static byte[] encodeAvif(BufferedImage img) throws Exception {
        BufferedImage src = flattenAlpha(img);
        File tmpPng = File.createTempFile("ac_src_", ".png");
        File tmpOut = File.createTempFile("ac_out_", ".avif");
        try {
            javax.imageio.ImageIO.write(src, "png", tmpPng);

            try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(tmpPng)) {
                grabber.start();
                Frame frame = grabber.grabImage();
                if (frame == null) throw new IOException("AVIF: не удалось прочитать PNG");

                int inputPixFmt = grabber.getPixelFormat();

                FFmpegFrameRecorder recorder = new FFmpegFrameRecorder(tmpOut, src.getWidth(), src.getHeight());
                try {
                    recorder.setFormat("avif");
                    recorder.setVideoCodec(avcodec.AV_CODEC_ID_AV1);
                    recorder.setPixelFormat(avutil.AV_PIX_FMT_YUV444P);
                    recorder.setVideoQuality(30);
                    recorder.setFrameRate(1);
                    recorder.setVideoOption("color_range", "pc");
                    recorder.start();
                    recorder.record(frame, inputPixFmt);
                    recorder.stop();
                } catch (Exception e) {
                    safeRelease(recorder);
                    throw e;
                } finally {
                    safeClose(recorder);
                }
            }

            byte[] result = Files.readAllBytes(tmpOut.toPath());
            if (result.length == 0) throw new IOException("AVIF: FFmpeg записал пустой файл");
            return result;
        } finally {
            tmpPng.delete();
            tmpOut.delete();
        }
    }

    private static byte[] encodeHeic(BufferedImage img) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        BufferedImage flat = flattenAlpha(img);
        java.util.Iterator<javax.imageio.ImageWriter> it =
                javax.imageio.ImageIO.getImageWritersByFormatName("jpeg");
        if (!it.hasNext()) throw new IOException("JPEG writer не найден для HEIC fallback");
        javax.imageio.ImageWriter w = it.next();
        try (javax.imageio.stream.MemoryCacheImageOutputStream ios =
                     new javax.imageio.stream.MemoryCacheImageOutputStream(baos)) {
            w.setOutput(ios);
            javax.imageio.ImageWriteParam p = w.getDefaultWriteParam();
            p.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
            p.setCompressionQuality(0.95f);
            w.write(null, new javax.imageio.IIOImage(flat, null, null), p);
        } finally {
            w.dispose();
        }
        return baos.toByteArray();
    }

    private static byte[] encodeMng(BufferedImage img) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        javax.imageio.ImageIO.write(img, "png", baos);
        byte[] pngBytes = baos.toByteArray();

        ByteArrayOutputStream mng = new ByteArrayOutputStream();
        mng.write(new byte[]{(byte)0x8A, 0x4D, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});

        int w = img.getWidth();
        int h = img.getHeight();
        writeMngChunk(mng, "MHDR", new byte[]{
                (byte)(w>>24),(byte)(w>>16),(byte)(w>>8),(byte)w,
                (byte)(h>>24),(byte)(h>>16),(byte)(h>>8),(byte)h,
                0,0,0,0, 0,0,0,0, 0,0,0,0, 0,0,0,1, 0,0,0,0, 0,0,0,0, 0,0,0,0
        });

        int pngStart = 8;
        while (pngStart < pngBytes.length - 12) {
            int len = ((pngBytes[pngStart] & 0xFF) << 24) | ((pngBytes[pngStart+1] & 0xFF) << 16)
                    | ((pngBytes[pngStart+2] & 0xFF) << 8) | (pngBytes[pngStart+3] & 0xFF);
            String type = new String(pngBytes, pngStart+4, 4, java.nio.charset.StandardCharsets.US_ASCII);
            byte[] data = new byte[len];
            System.arraycopy(pngBytes, pngStart+8, data, 0, len);
            writeMngChunk(mng, type, data);
            pngStart += 12 + len;
            if (type.equals("IEND")) break;
        }

        writeMngChunk(mng, "MEND", new byte[0]);
        return mng.toByteArray();
    }

    private static void writeMngChunk(OutputStream out, String type, byte[] data) throws IOException {
        int len = data.length;
        out.write((len >> 24) & 0xFF);
        out.write((len >> 16) & 0xFF);
        out.write((len >> 8)  & 0xFF);
        out.write(len & 0xFF);
        byte[] typeBytes = type.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        out.write(typeBytes);
        out.write(data);
        int crc = 0xFFFFFFFF;
        for (byte b : typeBytes) crc = crcStep(crc, b);
        for (byte b : data)      crc = crcStep(crc, b);
        crc ^= 0xFFFFFFFF;
        out.write((crc >> 24) & 0xFF);
        out.write((crc >> 16) & 0xFF);
        out.write((crc >> 8)  & 0xFF);
        out.write(crc & 0xFF);
    }

    private static int crcStep(int crc, byte b) {
        crc ^= (b & 0xFF);
        for (int i = 0; i < 8; i++) {
            crc = (crc & 1) != 0 ? (crc >>> 1) ^ 0xEDB88320 : (crc >>> 1);
        }
        return crc;
    }

    private static byte[] encodeExr(BufferedImage img) throws Exception {
        File tmpPng = File.createTempFile("ac_src_", ".png");
        File tmpDir = tmpPng.getParentFile();
        File tmpOut = new File(tmpDir, "ac_exr_out_" + System.nanoTime() + ".exr");
        try {
            javax.imageio.ImageIO.write(flattenAlpha(img), "png", tmpPng);

            try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(tmpPng)) {
                grabber.setPixelFormat(avutil.AV_PIX_FMT_GBRPF32LE);
                grabber.start();
                Frame frame = grabber.grabImage();
                if (frame == null) throw new IOException("EXR: не удалось прочитать PNG");

                int inputPixFmt = grabber.getPixelFormat();

                FFmpegFrameRecorder recorder = new FFmpegFrameRecorder(
                        tmpOut.getAbsolutePath(), img.getWidth(), img.getHeight());
                try {
                    recorder.setFormat("image2");
                    recorder.setVideoCodec(avcodec.AV_CODEC_ID_EXR);
                    recorder.setPixelFormat(avutil.AV_PIX_FMT_GBRPF32LE);
                    recorder.setFrameRate(1);
                    recorder.getVideoOptions().put("update", "1");
                    recorder.start();
                    recorder.record(frame, inputPixFmt);
                    recorder.stop();
                } catch (Exception e) {
                    safeRelease(recorder);
                    throw e;
                } finally {
                    safeClose(recorder);
                }
            }

            if (!tmpOut.exists() || tmpOut.length() == 0)
                throw new IOException("EXR: FFmpeg записал пустой файл");
            return Files.readAllBytes(tmpOut.toPath());
        } finally {
            tmpPng.delete();
            tmpOut.delete();
        }
    }

    private static byte[] encodeHdr(BufferedImage img) throws Exception {
        BufferedImage src = flattenAlpha(img);
        int w = src.getWidth();
        int h = src.getHeight();

        File tmpPng = File.createTempFile("ac_src_", ".png");
        File tmpOut = File.createTempFile("ac_hdr_out_", ".hdr");
        try {
            javax.imageio.ImageIO.write(src, "png", tmpPng);

            try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(tmpPng)) {
                grabber.setPixelFormat(avutil.AV_PIX_FMT_BGR24);
                grabber.start();
                Frame frame = grabber.grabImage();
                if (frame == null) throw new IOException("HDR: не удалось прочитать PNG");

                int inputPixFmt = grabber.getPixelFormat();

                FFmpegFrameRecorder recorder = new FFmpegFrameRecorder(
                        tmpOut.getAbsolutePath(), w, h);
                try {
                    recorder.setFormat("image2");
                    recorder.setVideoCodec(avcodec.AV_CODEC_ID_RADIANCE_HDR);
                    recorder.setPixelFormat(avutil.AV_PIX_FMT_GBRPF32LE);
                    recorder.setFrameRate(1);
                    recorder.getVideoOptions().put("update", "1");
                    recorder.start();
                    recorder.record(frame, inputPixFmt);
                    recorder.stop();
                } catch (Exception e) {
                    safeRelease(recorder);
                    throw e;
                } finally {
                    safeClose(recorder);
                }
            }

            if (!tmpOut.exists() || tmpOut.length() == 0)
                throw new IOException("HDR: FFmpeg записал пустой файл");
            return java.nio.file.Files.readAllBytes(tmpOut.toPath());
        } finally {
            tmpPng.delete();
            tmpOut.delete();
        }
    }

    private static byte[] encodeGeneric(BufferedImage img, String ext) throws Exception {
        File tmpPng = File.createTempFile("ac_src_", ".png");
        File tmpDir = tmpPng.getParentFile();
        File tmpOut = new File(tmpDir, "ac_out_" + System.nanoTime() + "." + ext);
        try {
            javax.imageio.ImageIO.write(flattenAlpha(img), "png", tmpPng);

            try (FFmpegFrameGrabber grabber = new FFmpegFrameGrabber(tmpPng)) {
                grabber.start();
                Frame frame = grabber.grabImage();
                if (frame == null) throw new IOException("encodeGeneric: не удалось прочитать PNG для " + ext);

                int inputPixFmt = grabber.getPixelFormat();

                FFmpegFrameRecorder recorder = new FFmpegFrameRecorder(
                        tmpOut.getAbsolutePath(), img.getWidth(), img.getHeight());
                try {
                    recorder.setFormat(ext);
                    recorder.setFrameRate(1);
                    recorder.getVideoOptions().put("update", "1");
                    recorder.start();
                    recorder.record(frame, inputPixFmt);
                    recorder.stop();
                } catch (Exception e) {
                    safeRelease(recorder);
                    throw e;
                } finally {
                    safeClose(recorder);
                }
            }

            if (!tmpOut.exists() || tmpOut.length() == 0)
                throw new IOException("encodeGeneric: FFmpeg записал пустой файл для " + ext);
            return Files.readAllBytes(tmpOut.toPath());
        } finally {
            tmpPng.delete();
            tmpOut.delete();
        }
    }

    private static void safeRelease(FFmpegFrameRecorder recorder) {
        try { recorder.release(); } catch (Exception ignored) {}
    }

    private static void safeClose(FFmpegFrameRecorder recorder) {
        try { recorder.close(); } catch (Exception ignored) {}
    }

    private static String normalizeWriteExt(String fmt) {
        return switch (fmt.toLowerCase()) {
            case "jpeg" -> "jpg";
            default     -> fmt.toLowerCase();
        };
    }

    static String getExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1).toLowerCase() : "";
    }

    private static BufferedImage flattenAlpha(BufferedImage src) {
        if (!src.getColorModel().hasAlpha()) return src;
        BufferedImage dst = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = dst.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, dst.getWidth(), dst.getHeight());
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return dst;
    }
}