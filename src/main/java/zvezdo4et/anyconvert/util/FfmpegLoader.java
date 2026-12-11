package zvezdo4et.anyconvert.util;

public final class FfmpegLoader {

    private static volatile boolean available = false;
    private static volatile boolean initialized = false;

    private FfmpegLoader() {}

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        try {
            Class.forName("org.bytedeco.ffmpeg.global.avcodec");
            org.bytedeco.javacpp.Loader.load(org.bytedeco.ffmpeg.global.avcodec.class);
            org.bytedeco.javacpp.Loader.load(org.bytedeco.ffmpeg.global.avformat.class);
            org.bytedeco.javacpp.Loader.load(org.bytedeco.ffmpeg.global.avutil.class);
            org.bytedeco.javacpp.Loader.load(org.bytedeco.ffmpeg.global.swscale.class);
            // Без этого ошибки нативного ffmpeg тонут: видны только коды -22 и т.п.
            try {
                org.bytedeco.javacv.FFmpegLogCallback.set();
                org.bytedeco.javacv.FFmpegLogCallback.setLevel(org.bytedeco.ffmpeg.global.avutil.AV_LOG_ERROR);
            } catch (Throwable ignored) {}
            available = true;
        } catch (Throwable t) {
            available = false;
        }
    }

    public static boolean isAvailable() {
        if (!initialized) init();
        return available;
    }
}