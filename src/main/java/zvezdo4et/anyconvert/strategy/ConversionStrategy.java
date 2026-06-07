package zvezdo4et.anyconvert.strategy;

import java.io.File;
import java.io.IOException;

public interface ConversionStrategy {
    void convert(File source, File destination, String format) throws IOException;
}