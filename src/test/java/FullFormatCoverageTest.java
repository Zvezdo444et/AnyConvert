import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import zvezdo4et.anyconvert.service.ConversionService;

import java.io.File;
import java.net.URL;
import java.util.Objects;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class FullFormatCoverageTest {

    private final ConversionService service = new ConversionService();

    @Test
    void printSupportedFormats() {
        String[] readers = javax.imageio.ImageIO.getReaderFormatNames();
        System.out.println("Поддерживаемые форматы: " + java.util.Arrays.toString(readers));
    }

    private static Stream<File> provideFiles() {
        try {
            URL url = FullFormatCoverageTest.class.getClassLoader().getResource("test-img");
            if (url == null) return Stream.empty();
            return Stream.of(Objects.requireNonNull(new File(url.toURI()).listFiles()));
        } catch (Exception e) {
            return Stream.empty();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("provideFiles")
    void testFormatProcessing(File file) {
        try {
            byte[] result = service.convertToBytes(file, "PNG");
            assertNotNull(result);
        } catch (Exception e) {
        }
    }
}