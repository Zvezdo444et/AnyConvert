package zvezdo4et.anyconvert.profile;

import javafx.concurrent.Task;
import zvezdo4et.anyconvert.core.ConversionOptions;
import zvezdo4et.anyconvert.core.ConversionProfile;
import zvezdo4et.anyconvert.core.FileConverter;
import zvezdo4et.anyconvert.model.FileTask;
import zvezdo4et.anyconvert.service.ConversionService;
import zvezdo4et.anyconvert.util.ConversionValidator;

import java.io.File;
import java.util.List;

/** Картинки: подключаем старый ConversionService без переписывания его логики. */
public final class ImageProfile implements ConversionProfile {

    private final ConversionService service = new ConversionService();

    @Override public String title() { return "🖼 Картинки"; }
    @Override public List<String> sourceFormats() { return ConversionValidator.ALL_FORMATS; }
    @Override public List<String> targetFormatsFor(String srcExt) {
        if (srcExt == null) return ConversionValidator.getSupportedTargets();
        return ConversionValidator.isCompatible(srcExt, "png")
                ? ConversionValidator.getSupportedTargets() : List.of();
    }
    @Override public String defaultTarget() { return "PNG"; }

    /** Не используется: у картинок свой Task (PDF по страницам и т.п.). */
    @Override public FileConverter converter() {
        return (in, out, ext, o, p, c) -> java.nio.file.Files.write(out.toPath(), service.convertToBytes(in, ext));
    }

    @Override
    public Task<Void> createTask(List<FileTask> files, String target, File dest,
                                 boolean zip, ConversionOptions options) {
        return service.createConversionTask(files, target, dest, zip, null);
    }

    @Override public boolean isCompatible(String src, String target) {
        return ConversionValidator.isCompatible(src, target);
    }
}
