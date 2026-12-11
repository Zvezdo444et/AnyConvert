import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;
import zvezdo4et.anyconvert.core.ConversionOptions;
import zvezdo4et.anyconvert.core.MediaOptions;
import zvezdo4et.anyconvert.media.FfmpegMediaConverter;
import zvezdo4et.anyconvert.profile.AudioProfile;
import zvezdo4et.anyconvert.profile.VideoProfile;
import zvezdo4et.anyconvert.util.FfmpegLoader;

import java.io.File;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Фикстуры лежат в src/test/resources/test-media/:
 * clip.mp4 (2 c, 320x240, h264+aac), silent.mp4 (без звука),
 * tone51.wav (5.1, 880 Гц), tone.mp3 (стерео, 660 Гц).
 * Генерируются внешним ffmpeg одной командой (см. README/историю) —
 * конвертер же тестируется через родной JavaCV.
 */
@Timeout(value = 240, unit = TimeUnit.SECONDS)
class MediaConverterTest {

    @TempDir Path dir;

    @BeforeAll
    static void checkFfmpeg() {
        assumeTrue(FfmpegLoader.isAvailable(), "FFmpeg (JavaCV) недоступен — медиа-тесты пропускаем");
    }

    private static File fixture(String name) throws Exception {
        URI uri = MediaConverterTest.class.getResource("/test-media/" + name).toURI();
        return Path.of(uri).toFile();
    }

    private File convert(File in, String outName, String to) throws Exception {
        return convert(in, outName, to, MediaOptions.defaults());
    }

    private File convert(File in, String outName, String to, ConversionOptions opts) throws Exception {
        File out = dir.resolve(outName).toFile();
        new FfmpegMediaConverter().convert(in, out, to, opts, p -> {}, () -> false);
        assertTrue(out.exists() && out.length() > 0, "выход не создан: " + outName);
        return out;
    }

    private record Probe(int w, int h, int channels, int sampleRate, long lengthInTime) {}

    private static Probe probe(File f) throws Exception {
        try (FFmpegFrameGrabber g = new FFmpegFrameGrabber(f)) {
            g.start();
            return new Probe(g.getImageWidth(), g.getImageHeight(),
                    g.getAudioChannels(), g.getSampleRate(), g.getLengthInTime());
        }
    }

    // ───────────── видео-форматы ─────────────

    private void assertVideoOut(String ext) throws Exception {
        File out = convert(fixture("clip.mp4"), "out." + ext, ext);
        Probe p = probe(out);
        assertEquals(320, p.w(), ext + " width");
        assertEquals(240, p.h(), ext + " height");
        if (!ext.equals("gif")) assertTrue(p.channels() > 0, ext + " без звука");
    }

    @Test void mp4ToMkv() throws Exception { assertVideoOut("mkv"); }
    @Test void mp4ToMov() throws Exception { assertVideoOut("mov"); }
    @Test void mp4ToWebm() throws Exception { assertVideoOut("webm"); }
    @Test void mp4ToAvi() throws Exception { assertVideoOut("avi"); }
    @Test void mp4ToFlv() throws Exception { assertVideoOut("flv"); }
    @Test void mp4ToWmv() throws Exception { assertVideoOut("wmv"); }
    @Test void mp4ToGif() throws Exception { assertVideoOut("gif"); }

    @Test
    void mp4ToMp4RescaledToMaxHeight() throws Exception {
        File out = convert(fixture("clip.mp4"), "small.mp4", "mp4",
                new MediaOptions(MediaOptions.Quality.BALANCED, 120, 192));
        Probe p = probe(out);
        assertEquals(120, p.h());
        assertEquals(160, p.w());
    }

    @Test
    void mp4ToMp4KeepsOriginalSizeByDefault() throws Exception {
        File out = convert(fixture("clip.mp4"), "same.mp4", "mp4");
        Probe p = probe(out);
        assertEquals(320, p.w());
        assertEquals(240, p.h());
    }

    @Test
    void silentMp4ToGifWorksWithoutAudio() throws Exception {
        File out = convert(fixture("silent.mp4"), "silent.gif", "gif");
        Probe p = probe(out);
        assertTrue(p.w() > 0 && p.h() > 0);
    }

    // ───────────── аудио: вытащить дорожку из видео ─────────────

    @Test
    void extractAudioMp4ToMp3() throws Exception {
        File out = convert(fixture("clip.mp4"), "from-mp4.mp3", "mp3");
        Probe p = probe(out);
        assertTrue(p.channels() > 0, "нет аудиоканалов");
        assertTrue(p.sampleRate() > 0);
        assertTrue(p.lengthInTime() > 0, "нулевая длительность");
    }

    @Test void extractAudioMp4ToWav() throws Exception {
        File out = convert(fixture("clip.mp4"), "from-mp4.wav", "wav");
        assertTrue(probe(out).channels() > 0);
    }

    @Test void extractAudioMp4ToFlac() throws Exception {
        File out = convert(fixture("clip.mp4"), "from-mp4.flac", "flac");
        assertTrue(probe(out).channels() > 0);
    }

    // ───────────── аудио-форматы (5.1 → даунмикс в стерео) ─────────────

    @Test
    void wav51ToMp3DownmixToStereo() throws Exception {
        File out = convert(fixture("tone51.wav"), "tone51.mp3", "mp3");
        assertEquals(2, probe(out).channels());
    }

    @Test
    void wav51ToOgg() throws Exception {
        File out = convert(fixture("tone51.wav"), "tone51.ogg", "ogg");
        assertTrue(probe(out).channels() > 0);
    }

    @Test
    void wav51ToOpusUses48k() throws Exception {
        File out = convert(fixture("tone51.wav"), "tone51.opus", "opus");
        assertEquals(48000, probe(out).sampleRate());
    }

    @Test
    void wav51ToFlac() throws Exception {
        File out = convert(fixture("tone51.wav"), "tone51.flac", "flac");
        assertEquals(2, probe(out).channels());
    }

    @Test
    void wav51ToAacAndM4a() throws Exception {
        assertTrue(probe(convert(fixture("tone51.wav"), "tone51.aac", "aac")).channels() > 0);
        assertTrue(probe(convert(fixture("tone51.wav"), "tone51.m4a", "m4a")).channels() > 0);
    }

    @Test
    void mp3ToWav() throws Exception {
        File out = convert(fixture("tone.mp3"), "tone.wav", "wav");
        Probe p = probe(out);
        assertEquals(2, p.channels());
        assertTrue(p.lengthInTime() > 500_000, "длина в мкс: " + p.lengthInTime());
    }

    // ───────────── ошибки и отмена ─────────────

    @Test
    void silentVideoToAudioThrows() throws Exception {
        File out = dir.resolve("should-not-exist.mp3").toFile();
        assertThrows(IllegalArgumentException.class, () ->
                new FfmpegMediaConverter().convert(fixture("silent.mp4"), out, "mp3",
                        MediaOptions.defaults(), p -> {}, () -> false));
        assertFalse(out.exists(), "полуфайл не должен остаться");
    }

    @Test
    void audioToVideoThrows() throws Exception {
        File out = dir.resolve("should-not-exist.mp4").toFile();
        assertThrows(IllegalArgumentException.class, () ->
                new FfmpegMediaConverter().convert(fixture("tone51.wav"), out, "mp4",
                        MediaOptions.defaults(), p -> {}, () -> false));
        assertFalse(out.exists());
    }

    @Test
    void unknownTargetFormatThrows() throws Exception {
        File out = dir.resolve("x.unknownext").toFile();
        assertThrows(IllegalArgumentException.class, () ->
                new FfmpegMediaConverter().convert(fixture("clip.mp4"), out, "unknownext",
                        MediaOptions.defaults(), p -> {}, () -> false));
    }

    @Test
    void cancelledConversionLeavesNoFile() throws Exception {
        File out = dir.resolve("cancelled.mp4").toFile();
        new FfmpegMediaConverter().convert(fixture("clip.mp4"), out, "mp4",
                MediaOptions.defaults(), p -> {}, () -> true);
        assertFalse(Files.exists(out.toPath()), "при отмене выходной файл должен удаляться");
    }

    // ───────────── профили ─────────────

    @Test
    void videoProfileExcludesSelfTarget() {
        var p = new VideoProfile();
        assertFalse(p.targetFormatsFor("mp4").contains("MP4"));
        assertTrue(p.targetFormatsFor("mp4").contains("MKV"));
        assertTrue(p.targetFormatsFor(null).contains("MP4"));
        assertEquals("MP4", p.defaultTarget());
    }

    @Test
    void audioProfileAcceptsVideoAsSource() {
        var p = new AudioProfile();
        assertTrue(p.sourceFormats().contains("MP4"), "видео — источник звука");
        assertTrue(p.sourceFormats().contains("WAV"));
        assertEquals("MP3", p.defaultTarget());
    }
}
