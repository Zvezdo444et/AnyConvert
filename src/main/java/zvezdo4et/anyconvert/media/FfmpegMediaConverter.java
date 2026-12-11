package zvezdo4et.anyconvert.media;

import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.FFmpegFrameRecorder;
import org.bytedeco.javacv.Frame;
import zvezdo4et.anyconvert.core.ConversionOptions;
import zvezdo4et.anyconvert.core.FileConverter;
import zvezdo4et.anyconvert.core.MediaOptions;
import zvezdo4et.anyconvert.util.FfmpegLoader;

import java.io.File;
import java.nio.file.Files;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

/**
 * Видео и аудио через FFmpeg (JavaCV). Один класс на обе задачи:
 * решение, что делаем, принимается по целевому формату.
 *
 * Работа идёт в две фазы: сначала короткий «probe»-проход по исходнику,
 * чтобы узнать размер/каналы/fps, затем параметры выставляются грабберу
 * ДО start() (JavaCV применяет их при открытии потока, масштабирует сам swscale).
 */
public final class FfmpegMediaConverter implements FileConverter {

    @Override
    public void convert(File in, File out, String targetExt, ConversionOptions options,
                        DoubleConsumer progress, BooleanSupplier cancelled) throws Exception {

        if (!FfmpegLoader.isAvailable()) {
            throw new IllegalStateException("FFmpeg недоступен (не загрузились нативные библиотеки)");
        }
        MediaFormat fmt = MediaFormat.byExt(targetExt)
                .orElseThrow(() -> new IllegalArgumentException("Неизвестный формат: " + targetExt));
        MediaOptions opt = options instanceof MediaOptions m ? m : MediaOptions.defaults();

        boolean ok = false;
        try {
            if (fmt.isVideo()) convertVideo(in, out, fmt, opt, progress, cancelled);
            else               convertAudio(in, out, fmt, opt, progress, cancelled);
            ok = true;
        } finally {
            // отмена или ошибка — не оставляем полуфайл
            if (!ok || cancelled.getAsBoolean()) Files.deleteIfExists(out.toPath());
        }
    }

    /** Снимок параметров исходника, нужный до запуска основного граббера. */
    private record Probe(int width, int height, int audioChannels, int sampleRate,
                         double frameRate, long lengthInTime) {}

    private static Probe probe(File in) throws Exception {
        try (FFmpegFrameGrabber g = new FFmpegFrameGrabber(in)) {
            g.setOption("autorotate", "1");      // телефонное видео «на боку» → правильные стороны
            g.start();
            return new Probe(g.getImageWidth(), g.getImageHeight(), g.getAudioChannels(),
                    g.getSampleRate(), g.getVideoFrameRate(), g.getLengthInTime());
        }
    }

    // ─────────────────────────── ВИДЕО ───────────────────────────

    private void convertVideo(File in, File out, MediaFormat fmt, MediaOptions opt,
                              DoubleConsumer progress, BooleanSupplier cancelled) throws Exception {

        Probe p = probe(in);
        if (p.width() <= 0 || p.height() <= 0) {
            throw new IllegalArgumentException("В файле нет видеодорожки: " + in.getName());
        }

        int maxH = fmt == MediaFormat.GIF && opt.maxHeight() == 0 ? 480 : opt.maxHeight();
        int w = p.width(), h = p.height();
        if (maxH > 0 && p.height() > maxH) {
            h = maxH;
            w = (int) Math.round(p.width() * (maxH / (double) p.height()));
        }
        w &= ~1;  h &= ~1;                       // yuv420p требует чётных сторон

        boolean withAudio = fmt.hasAudio() && p.audioChannels() > 0;
        int ch = withAudio ? Math.min(2, p.audioChannels()) : 0;

        try (FFmpegFrameGrabber g = new FFmpegFrameGrabber(in)) {
            g.setOption("autorotate", "1");
            if (w != p.width() || h != p.height()) {   // масштабирование делает сам grabber (swscale)
                g.setImageWidth(w);
                g.setImageHeight(h);
            }
            if (withAudio) g.setAudioChannels(ch);     // даунмикс 5.1 → стерео
            int sampleRate = p.sampleRate() > 0 ? p.sampleRate() : 44100;
            if (fmt == MediaFormat.WEBM) sampleRate = 48000;   // libopus: только 8/12/16/24/48 кГц
            if (withAudio && sampleRate != p.sampleRate()) g.setSampleRate(sampleRate);
            g.start();

            try (FFmpegFrameRecorder r = new FFmpegFrameRecorder(out, w, h, ch)) {
                r.setFormat(fmt.muxer);
                r.setVideoCodecName(fmt.videoCodec);

                double fps = p.frameRate();
                if (fps <= 0 || Double.isNaN(fps) || fps > 120) fps = 25;
                if (fmt == MediaFormat.GIF) fps = Math.min(fps, 15);
                r.setFrameRate(fps);

                configureVideoCodec(r, fmt, opt);

                if (withAudio) {
                    r.setAudioCodecName(fmt.audioCodec);
                    r.setSampleRate(sampleRate);
                    r.setSampleFormat(fmt.sampleFormat);
                    if (fmt.lossyAudio) r.setAudioBitrate(opt.audioKbps() * 1000);
                }

                r.start();
                pump(g, r, withAudio, false, p.lengthInTime(), fmt == MediaFormat.GIF ? fps : 0, progress, cancelled);
                r.stop();
            }
        }
    }

    private void configureVideoCodec(FFmpegFrameRecorder r, MediaFormat fmt, MediaOptions opt) {
        var q = opt.quality();
        switch (fmt) {
            case MP4, MKV, MOV, FLV -> {
                r.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);       // иначе плеер на телефоне не откроет
                // Нативный h264 (libx264 в сборке нет): crf/preset не поддерживаются, качество — qscale.
                r.setVideoQuality(q.qscale);
                if (fmt == MediaFormat.MP4 || fmt == MediaFormat.MOV) {
                    r.setOption("movflags", "faststart");           // moov-атом в начало → стрим/превью
                }
            }
            case WEBM -> {
                r.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);
                r.setVideoOption("crf", String.valueOf(q.crf + 8)); // шкала VP9 «мягче», чем у x264
                r.setVideoOption("b", "0");                         // «constant quality» режим VP9
                r.setVideoOption("row-mt", "1");
                r.setVideoOption("deadline", "good");
                r.setVideoOption("cpu-used", "4");
            }
            case AVI -> {
                r.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);
                r.setVideoQuality(q.qscale);                        // qscale для mpeg4: 2 (лучше) … 31
            }
            case WMV -> {
                r.setPixelFormat(avutil.AV_PIX_FMT_YUV420P);
                r.setVideoBitrate(q.bitrate);
            }
            case GIF -> r.setPixelFormat(avutil.AV_PIX_FMT_RGB8);
            default -> throw new IllegalStateException("Не видео-формат: " + fmt);
        }
    }

    // ─────────────────────────── АУДИО ───────────────────────────

    private void convertAudio(File in, File out, MediaFormat fmt, MediaOptions opt,
                              DoubleConsumer progress, BooleanSupplier cancelled) throws Exception {

        Probe p = probe(in);
        if (p.audioChannels() <= 0) {
            throw new IllegalArgumentException("В файле нет звуковой дорожки: " + in.getName());
        }
        int ch = Math.min(2, p.audioChannels());
        int sampleRate = p.sampleRate() > 0 ? p.sampleRate() : 44100;
        if (fmt == MediaFormat.OPUS) sampleRate = 48000;   // libopus: только 8/12/16/24/48 кГц

        try (FFmpegFrameGrabber g = new FFmpegFrameGrabber(in)) {
            g.setOption("autorotate", "1");
            g.setAudioChannels(ch);                          // даунмикс 5.1 → стерео
            g.setSampleRate(sampleRate);                     // ресемпл при декодировании (важно для Opus)
            g.start();

            // конструктор (File, int channels) — «только аудио», без видеопотока
            try (FFmpegFrameRecorder r = new FFmpegFrameRecorder(out, ch)) {
                r.setFormat(fmt.muxer);
                r.setAudioCodecName(fmt.audioCodec);
                r.setSampleRate(sampleRate);
                r.setSampleFormat(fmt.sampleFormat);
                if (fmt.lossyAudio) r.setAudioBitrate(opt.audioKbps() * 1000);

                r.start();
                pump(g, r, true, true, p.lengthInTime(), 0, progress, cancelled);
                r.stop();
            }
        }
    }

    // ─────────────────────────── ОБЩИЙ ЦИКЛ ───────────────────────────

    private void pump(FFmpegFrameGrabber g, FFmpegFrameRecorder r, boolean withAudio,
                      boolean audioOnly, long total, double targetFps,
                      DoubleConsumer progress, BooleanSupplier cancelled)
            throws Exception {

        double lastReported = -1;
        long lastSlot = -1;
        Frame f;
        // grabSamples() декодирует ТОЛЬКО звук — видеопоток при извлечении аудио не трогается
        while ((f = audioOnly ? g.grabSamples() : g.grab()) != null) {
            if (cancelled.getAsBoolean()) return;

            if (f.image != null) {
                if (targetFps > 0) {
                    // GIF с пониженным fps: кадры исходника, попадающие в один слот целевого fps,
                    // пропускаем — иначе дублирующиеся DTS («non monotonically increasing dts»).
                    long slot = (long) (f.timestamp * targetFps / 1_000_000.0);
                    if (slot > lastSlot) {
                        lastSlot = slot;
                        r.setTimestamp(Math.round(slot * 1_000_000.0 / targetFps));
                        r.record(f);
                    }
                } else {
                    r.setTimestamp(f.timestamp);
                    r.record(f);
                }
            } else if (f.samples != null && withAudio) {
                r.record(f);
            }
            // иначе: кадр со звуком, а у выхода звука нет (GIF) — пропускаем

            if (total > 0) {
                double p = Math.min(1.0, g.getTimestamp() / (double) total);
                if (p - lastReported >= 0.005) { lastReported = p; progress.accept(p); }
            }
        }
        progress.accept(1.0);
    }
}
