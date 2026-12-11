package zvezdo4et.anyconvert.core;

/** Опции для видео и аудио. maxHeight = 0 → оставить исходное разрешение. */
public record MediaOptions(Quality quality, int maxHeight, int audioKbps) implements ConversionOptions {

    public enum Quality {
        SMALL(30, "veryfast", 5, 1_200_000),
        BALANCED(23, "veryfast", 3, 2_500_000),
        HIGH(18, "medium", 2, 6_000_000);

        public final int crf;            // для H.264 / VP9 (меньше = лучше)
        public final String x264Preset;
        public final int qscale;         // для mpeg4 (меньше = лучше)
        public final int bitrate;        // для wmv2

        Quality(int crf, String preset, int qscale, int bitrate) {
            this.crf = crf; this.x264Preset = preset; this.qscale = qscale; this.bitrate = bitrate;
        }
    }

    public static MediaOptions defaults() {
        return new MediaOptions(Quality.BALANCED, 0, 192);
    }
}
