package zvezdo4et.anyconvert.media;

import org.bytedeco.ffmpeg.global.avutil;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/** Таблица контейнеров и кодеков видео/аудио. Кодеки заданы именами — они однозначнее числовых ID. */
public enum MediaFormat {

    //            ext     muxer       vCodec         aCodec         sampleFmt                      lossyAudio
    // NB: в сборке JavaCV ffmpeg-platform НЕТ libx264 и libvorbis (проверено avcodec_find_encoder_by_name) —
    // используются нативные энкодеры "h264" и "vorbis", иначе рекордер молча откатывается на кодек по умолчанию.
    MP4 ("mp4",  "mp4",      "h264",         "aac",         avutil.AV_SAMPLE_FMT_FLTP, true),
    MKV ("mkv",  "matroska", "h264",         "aac",         avutil.AV_SAMPLE_FMT_FLTP, true),
    MOV ("mov",  "mov",      "h264",         "aac",         avutil.AV_SAMPLE_FMT_FLTP, true),
    FLV ("flv",  "flv",      "h264",         "aac",         avutil.AV_SAMPLE_FMT_FLTP, true),
    WEBM("webm", "webm",     "libvpx-vp9",   "libopus",     avutil.AV_SAMPLE_FMT_S16,  true),
    AVI ("avi",  "avi",      "mpeg4",        "libmp3lame",  avutil.AV_SAMPLE_FMT_FLTP, true),
    WMV ("wmv",  "asf",      "wmv2",         "wmav2",       avutil.AV_SAMPLE_FMT_FLTP, true),
    GIF ("gif",  "gif",      "gif",          null,          avutil.AV_SAMPLE_FMT_NONE, false),

    MP3 ("mp3",  "mp3",      null,           "libmp3lame",  avutil.AV_SAMPLE_FMT_FLTP, true),
    AAC ("aac",  "adts",     null,           "aac",         avutil.AV_SAMPLE_FMT_FLTP, true),
    M4A ("m4a",  "ipod",     null,           "aac",         avutil.AV_SAMPLE_FMT_FLTP, true),
    OGG ("ogg",  "ogg",      null,           "vorbis",      avutil.AV_SAMPLE_FMT_FLTP, true),
    OPUS("opus", "ogg",      null,           "libopus",     avutil.AV_SAMPLE_FMT_S16,  true),
    FLAC("flac", "flac",     null,           "flac",        avutil.AV_SAMPLE_FMT_S16,  false),
    WAV ("wav",  "wav",      null,           "pcm_s16le",   avutil.AV_SAMPLE_FMT_S16,  false),
    AIFF("aiff", "aiff",     null,           "pcm_s16be",   avutil.AV_SAMPLE_FMT_S16,  false),
    WMA ("wma",  "asf",      null,           "wmav2",       avutil.AV_SAMPLE_FMT_FLTP, true);

    public final String ext, muxer, videoCodec, audioCodec;
    public final int sampleFormat;
    public final boolean lossyAudio;

    MediaFormat(String ext, String muxer, String videoCodec, String audioCodec,
                int sampleFormat, boolean lossyAudio) {
        this.ext = ext; this.muxer = muxer;
        this.videoCodec = videoCodec; this.audioCodec = audioCodec;
        this.sampleFormat = sampleFormat; this.lossyAudio = lossyAudio;
    }

    public boolean isVideo()  { return videoCodec != null; }
    public boolean hasAudio() { return audioCodec != null; }

    public static Optional<MediaFormat> byExt(String ext) {
        return Arrays.stream(values()).filter(f -> f.ext.equalsIgnoreCase(ext)).findFirst();
    }

    public static MediaFormat[] videoFormats() {
        return Arrays.stream(values()).filter(MediaFormat::isVideo).toArray(MediaFormat[]::new);
    }

    public static MediaFormat[] audioFormats() {
        return Arrays.stream(values()).filter(f -> !f.isVideo()).toArray(MediaFormat[]::new);
    }

    /** Что принимаем на вход (FFmpeg читает почти всё). */
    public static final List<String> VIDEO_INPUTS = List.of(
            "MP4", "MKV", "MOV", "AVI", "WEBM", "FLV", "WMV", "MPG", "MPEG", "M4V",
            "3GP", "TS", "MTS", "M2TS", "OGV", "VOB", "GIF");

    public static final List<String> AUDIO_INPUTS = List.of(
            "MP3", "AAC", "M4A", "OGG", "OPUS", "FLAC", "WAV", "AIFF", "WMA", "AMR", "APE", "MKA",
            // видео как источник звука — «вытащить дорожку»
            "MP4", "MKV", "MOV", "AVI", "WEBM", "FLV", "WMV", "M4V", "3GP");
}
