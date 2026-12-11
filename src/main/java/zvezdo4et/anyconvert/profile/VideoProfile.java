package zvezdo4et.anyconvert.profile;

import zvezdo4et.anyconvert.core.ConversionProfile;
import zvezdo4et.anyconvert.core.FileConverter;
import zvezdo4et.anyconvert.media.FfmpegMediaConverter;
import zvezdo4et.anyconvert.media.MediaFormat;

import java.util.Arrays;
import java.util.List;

public final class VideoProfile implements ConversionProfile {

    private static final List<String> TARGETS = Arrays.stream(MediaFormat.videoFormats())
            .map(f -> f.ext.toUpperCase()).toList();

    private final FfmpegMediaConverter converter = new FfmpegMediaConverter();

    @Override public String title() { return "🎬 Видео"; }
    @Override public List<String> sourceFormats() { return MediaFormat.VIDEO_INPUTS; }
    @Override public List<String> targetFormatsFor(String srcExt) {
        // исключаем «mp4 → mp4», если вход известен
        return srcExt == null ? TARGETS
                : TARGETS.stream().filter(t -> !t.equalsIgnoreCase(srcExt)).toList();
    }
    @Override public String defaultTarget() { return "MP4"; }
    @Override public FileConverter converter() { return converter; }
    @Override public OptionsPanel optionsPanel() { return new MediaOptionsPanel(true); }
}
