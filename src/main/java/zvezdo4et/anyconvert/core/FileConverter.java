package zvezdo4et.anyconvert.core;

import java.io.File;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleConsumer;

/** Один файл на входе → один файл на выходе. */
@FunctionalInterface
public interface FileConverter {
    /**
     * @param progress  доля 0..1 по текущему файлу
     * @param cancelled проверяй регулярно в долгих циклах
     */
    void convert(File in, File out, String targetExt, ConversionOptions options,
                 DoubleConsumer progress, BooleanSupplier cancelled) throws Exception;
}
