import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import zvezdo4et.anyconvert.service.ConversionService;
import zvezdo4et.anyconvert.util.ConversionValidator;
import javax.imageio.ImageIO;
import javax.imageio.spi.IIORegistry;
import javax.imageio.spi.ImageReaderSpi;
import javax.imageio.spi.ImageWriterSpi;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.ServiceLoader;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;

class ConversionServiceTest {

    private final ConversionService service = new ConversionService();
    private static final List<String> EXCLUDED_FORMATS = List.of("wbmp");

    @BeforeAll
    static void registerPlugins() {
        IIORegistry registry = IIORegistry.getDefaultInstance();
        ServiceLoader.load(ImageReaderSpi.class).forEach(registry::registerServiceProvider);
        ServiceLoader.load(ImageWriterSpi.class).forEach(registry::registerServiceProvider);
    }

    private static Stream<String> provideSupportedFormats() {
        return ConversionValidator.getSupportedTargets().stream()
                .filter(fmt -> !EXCLUDED_FORMATS.contains(fmt.toLowerCase()))
                .filter(fmt -> ImageIO.getImageWritersByFormatName(fmt).hasNext());
    }

    private File createTestPng(Path dir, int width, int height, boolean withAlpha) throws IOException {
        int type = withAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
        BufferedImage img = new BufferedImage(width, height, type);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, width / 2, height);
        g.setColor(Color.BLUE);
        g.fillRect(width / 2, 0, width / 2, height);
        if (withAlpha) {
            g.setColor(new Color(0, 255, 0, 128));
            g.fillOval(10, 10, width - 20, height - 20);
        }
        g.dispose();
        File out = dir.resolve("test_" + type + ".png").toFile();
        ImageIO.write(img, "png", out);
        return out;
    }

    @ParameterizedTest
    @MethodSource("provideSupportedFormats")
    void convert_allFormats_producesOutput(String fmt, @TempDir Path tmp) throws IOException {
        File src = createTestPng(tmp, 64, 64, false);
        try {
            byte[] result = service.convertToBytes(src, fmt);
            assertNotNull(result);
            assertTrue(result.length > 0);
        } catch (Exception e) {
            fail("Conversion failed: " + e.getMessage());
        }
    }

    @Test
    void convert_pngToJpg_signature(@TempDir Path tmp) throws IOException {
        File src = createTestPng(tmp, 64, 64, false);
        try {
            byte[] result = service.convertToBytes(src, "JPG");
            assertEquals((byte) 0xFF, result[0]);
            assertEquals((byte) 0xD8, result[1]);
        } catch (Exception e) {
            fail(e);
        }
    }

    @Test
    void convert_pngToPng_signature(@TempDir Path tmp) throws IOException {
        File src = createTestPng(tmp, 64, 64, true);
        try {
            byte[] result = service.convertToBytes(src, "PNG");
            assertEquals((byte) 0x89, result[0]);
            assertEquals((byte) 0x50, result[1]);
            assertEquals((byte) 0x4E, result[2]);
            assertEquals((byte) 0x47, result[3]);
        } catch (Exception e) {
            fail(e);
        }
    }

    @Test
    void convert_pngToIco_signature(@TempDir Path tmp) throws IOException {
        File src = createTestPng(tmp, 48, 48, true);
        try {
            byte[] result = service.convertToBytes(src, "ICO");
            assertEquals(0, result[0] & 0xFF);
            assertEquals(0, result[1] & 0xFF);
            assertEquals(1, result[2] & 0xFF);
        } catch (Exception e) {
            fail(e);
        }
    }

    @Test
    void convert_pngToPdf_signature(@TempDir Path tmp) throws IOException {
        File src = createTestPng(tmp, 64, 64, false);
        try {
            byte[] result = service.convertToBytes(src, "PDF");
            String header = new String(result, 0, 5, "ISO-8859-1");
            assertEquals("%PDF-", header);
        } catch (Exception e) {
            fail(e);
        }
    }

    @Test
    void convert_missingFile_throwsIOException(@TempDir Path tmp) {
        File missing = tmp.resolve("ghost.png").toFile();
        assertThrows(Exception.class, () -> service.convertToBytes(missing, "JPG"));
    }
}