package zvezdo4et.anyconvert.core;

import javafx.concurrent.Task;
import javafx.scene.Node;
import zvezdo4et.anyconvert.model.FileTask;

import java.io.File;
import java.util.List;

/** Описание вкладки: что принимает, во что конвертирует, чем и с какими опциями. */
public interface ConversionProfile {

    String title();

    /** Допустимые входные форматы, ВЕРХНИМ регистром. */
    List<String> sourceFormats();

    /**
     * Форматы, в которые можно сконвертировать файл с таким расширением.
     * srcExt == null → общий список (когда файлов в таблице ещё нет).
     */
    List<String> targetFormatsFor(String srcExt);

    String defaultTarget();

    FileConverter converter();

    /** Панель опций (качество, разрешение…) или null. */
    default OptionsPanel optionsPanel() { return null; }

    default boolean isCompatible(String srcExt, String targetExt) {
        return targetFormatsFor(srcExt).stream().anyMatch(t -> t.equalsIgnoreCase(targetExt));
    }

    /** Картинки переопределяют это и отдают задачу старого ConversionService. */
    default Task<Void> createTask(List<FileTask> files, String target, File dest,
                                  boolean zip, ConversionOptions options) {
        return new BatchConversionTask(files, target, dest, zip, options, converter());
    }

    interface OptionsPanel {
        Node node();
        ConversionOptions read();
    }
}
