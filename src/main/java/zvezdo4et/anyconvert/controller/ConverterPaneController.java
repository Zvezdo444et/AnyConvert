package zvezdo4et.anyconvert.controller;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.Clipboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import zvezdo4et.anyconvert.core.ConversionOptions;
import zvezdo4et.anyconvert.core.ConversionProfile;
import zvezdo4et.anyconvert.core.FileNames;
import zvezdo4et.anyconvert.model.FileTask;

import javax.imageio.ImageIO;
import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.prefs.Preferences;

import static zvezdo4et.anyconvert.util.ImageIOUtils.getFileExtension;

/**
 * Контроллер одной вкладки. Общий вид (converter-pane.fxml) у всех вкладок,
 * различие — в ConversionProfile: форматы, конвертер, панель опций.
 */
public class ConverterPaneController {
    @FXML private VBox root;
    @FXML private TableView<FileTask> fileTable;
    @FXML private TableColumn<FileTask, Long> sizeColumn;
    @FXML private ComboBox<String> sourceFormatCombo;
    @FXML private ComboBox<String> targetFormatCombo;
    @FXML private RadioButton radioFolder, radioZip;
    @FXML private Button btnSelect, btnPaste, btnClear, btnConvert, btnCancel;
    @FXML private StackPane optionsHolder;
    @FXML private ProgressBar progressBar;
    @FXML private TextArea logArea;

    private final ConversionProfile profile;
    /** Вызывается после изменения списка недавних папок (меню живёт в MainController). */
    private final Runnable onRecentChanged;

    private final ObservableList<FileTask> fileList = FXCollections.observableArrayList();
    private final ObservableList<String> targetItems = FXCollections.observableArrayList();
    private final Preferences prefs = Preferences.userNodeForPackage(ConverterPaneController.class);
    private final BooleanProperty isProcessing = new SimpleBooleanProperty(false);
    private ConversionProfile.OptionsPanel optionsPanel;
    private Task<Void> currentTask;

    public ConverterPaneController(ConversionProfile profile, Runnable onRecentChanged) {
        this.profile = profile;
        this.onRecentChanged = onRecentChanged;
    }

    @FXML
    public void initialize() {
        if (root != null) {
            String css = getClass().getResource("/zvezdo4et/anyconvert/ui/theme.css").toExternalForm();
            if (css != null) {
                root.getStylesheets().add(css);
            } else {
                System.err.println("CSS файл не найден!");
            }
        }
        fileTable.setItems(fileList);
        fileTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        setupSearchableCombo(sourceFormatCombo, FXCollections.observableArrayList(profile.sourceFormats()));
        setupSearchableCombo(targetFormatCombo, targetItems);
        targetItems.setAll(profile.targetFormatsFor(null));
        targetFormatCombo.setValue(profile.defaultTarget());

        optionsPanel = profile.optionsPanel();
        if (optionsPanel != null && optionsHolder != null) {
            optionsHolder.getChildren().add(optionsPanel.node());
        }

        btnSelect.disableProperty().bind(isProcessing);
        btnPaste.disableProperty().bind(isProcessing);
        fileTable.disableProperty().bind(isProcessing);
        btnClear.disableProperty().bind(isProcessing);
        if (btnCancel != null) btnCancel.disableProperty().bind(isProcessing.not());

        btnConvert.disableProperty().bind(
                Bindings.isEmpty(fileList)
                        .or(targetFormatCombo.valueProperty().isNull())
                        .or(isProcessing)
        );

        ToggleGroup group = new ToggleGroup();
        radioFolder.setToggleGroup(group);
        radioZip.setToggleGroup(group);
        radioFolder.setSelected(true);

        sizeColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Long bytes, boolean empty) {
                super.updateItem(bytes, empty);
                if (empty || bytes == null) setText(null);
                else setText(formatSize(bytes));
            }
        });

        // список целевых форматов зависит от файлов в таблице (важно для вкладки «Документы»)
        fileList.addListener((ListChangeListener<FileTask>) c -> refreshTargets());

        setupDragAndDrop();
        setupClipboardHandler(root, fileList);

        // Подсказка в лог для вкладки документов: какой офисный бэкенд доступен.
        if (profile instanceof zvezdo4et.anyconvert.profile.DocumentProfile) {
            boolean lo = zvezdo4et.anyconvert.docs.LibreOffice.isAvailable();
            boolean ms = zvezdo4et.anyconvert.docs.MsOffice.anyAvailable();
            if (!lo && !ms) {
                log("Ни LibreOffice, ни Microsoft Office не найдены — доступны только базовые конвертации. "
                        + "Установи один из офисов для DOCX/XLSX/PPTX → PDF.");
            } else if (!lo) {
                log("LibreOffice не найден — тяжёлые конвертации выполнятся через Microsoft Office.");
            }
        }
    }

    public void log(String s) {
        if (logArea != null) logArea.appendText(s.endsWith("\n") ? s : s + "\n");
    }

    private void refreshTargets() {
        Set<String> common = null;
        for (FileTask t : fileList) {
            Set<String> s = new LinkedHashSet<>(profile.targetFormatsFor(FileNames.extension(t.getName())));
            if (common == null) common = s; else common.retainAll(s);
        }
        List<String> list = common == null ? profile.targetFormatsFor(null) : new ArrayList<>(common);
        targetItems.setAll(list);
        if (!list.contains(targetFormatCombo.getValue())) {
            targetFormatCombo.setValue(list.isEmpty() ? null : list.get(0));
        }
    }

    private void setupSearchableCombo(ComboBox<String> combo, ObservableList<String> rawList) {
        FilteredList<String> filteredList = new FilteredList<>(rawList, p -> true);
        combo.setItems(filteredList);
        combo.setEditable(true);

        combo.getEditor().textProperty().addListener((obs, oldValue, newValue) -> {
            Platform.runLater(() -> {
                if (combo.getSelectionModel().getSelectedItem() == null ||
                        !combo.getSelectionModel().getSelectedItem().equals(newValue)) {
                    filteredList.setPredicate(item -> {
                        if (newValue == null || newValue.isEmpty()) return true;
                        return item.toUpperCase().contains(newValue.toUpperCase());
                    });
                    if (!filteredList.isEmpty()) combo.show();
                }
            });
        });
    }

    @FXML
    private void onDelete() {
        fileList.removeAll(fileTable.getSelectionModel().getSelectedItems());
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        char pre = "KMGTPE".charAt(exp - 1);
        return String.format("%.2f %sB", bytes / Math.pow(1024, exp), pre);
    }

    private FileChooser.ExtensionFilter supportedFilter() {
        String ext = sourceFormatCombo.getValue();
        if (ext != null && !ext.isBlank()) {
            return new FileChooser.ExtensionFilter(
                    ext + " files", "*." + ext.toLowerCase(), "*." + ext.toUpperCase());
        }
        return new FileChooser.ExtensionFilter("Supported files",
                profile.sourceFormats().stream()
                        .flatMap(f -> java.util.stream.Stream.of("*." + f.toLowerCase(), "*." + f.toUpperCase()))
                        .toArray(String[]::new));
    }

    private FileChooser chooserIn(String dir) {
        FileChooser fc = new FileChooser();
        File initialDir = dir != null ? new File(dir) : null;
        if (initialDir != null && initialDir.exists() && initialDir.isDirectory()) {
            fc.setInitialDirectory(initialDir);
        } else {
            fc.setInitialDirectory(new File(System.getProperty("user.home")));
        }
        fc.getExtensionFilters().add(supportedFilter());
        return fc;
    }

    @FXML
    private void onSelectFiles() {
        String lastPath = prefs.get("last_save_path", System.getProperty("user.home") + File.separator + "Desktop");
        List<File> files = chooserIn(lastPath).showOpenMultipleDialog(new Stage());
        if (files != null && !files.isEmpty()) {
            addFiles(files);
            saveFolder(files.get(0).getParent());
        }
    }

    /** Открыть диалог выбора из недавней папки (вызывается из общего меню MainController). */
    public void openFromRecentFolder(String path) {
        List<File> files = chooserIn(path).showOpenMultipleDialog(new Stage());
        if (files != null) addFiles(files);
    }

    @FXML
    private void onPaste() {
        Clipboard cb = Clipboard.getSystemClipboard();
        if (cb.hasFiles()) addFiles(cb.getFiles());
    }

    @FXML
    private void clearList() {
        fileList.clear();
        logArea.clear();
        progressBar.setProgress(0);
    }

    @FXML
    private void onConvert() {
        String targetFormat = targetFormatCombo.getValue();
        if (targetFormat == null || targetFormat.isBlank()) {
            showError("Не выбран формат", "Пожалуйста, выберите целевой формат.");
            return;
        }
        targetFormat = targetFormat.toLowerCase();

        List<FileTask> validTasks = new LinkedList<>();

        for (FileTask task : fileList) {
            String sourceExt = FileNames.extension(task.getName());

            if (!profile.isCompatible(sourceExt, targetFormat)) {
                if (fileList.size() == 1) {
                    showError("Несовместимый формат",
                            "Файл '" + task.getName() + "' нельзя конвертировать в " + targetFormat.toUpperCase());
                    return;
                } else {
                    logArea.appendText("Пропуск: " + task.getName() + " (формат не поддерживается)\n");
                    continue;
                }
            }
            validTasks.add(task);
        }

        if (validTasks.isEmpty()) {
            logArea.appendText("Нет доступных для конвертации файлов.\n");
            return;
        }

        File destination;
        Stage stage = (Stage) root.getScene().getWindow();
        String defaultName = "result[" + LocalDateTime.now()
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + "]";
        String lastSavePath = prefs.get("last_save_path",
                System.getProperty("user.home") + File.separator + "Desktop");

        if (radioZip.isSelected()) {
            FileChooser fc = new FileChooser();
            fc.setTitle("Сохранить ZIP");
            fc.setInitialDirectory(
                    new File(lastSavePath).exists() ? new File(lastSavePath) : new File(System.getProperty("user.home")));
            fc.setInitialFileName(defaultName + ".zip");
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("ZIP archive", "*.zip"));
            destination = fc.showSaveDialog(stage);
            if (destination != null) prefs.put("last_save_path", destination.getParent());
        } else {
            DirectoryChooser dc = new DirectoryChooser();
            dc.setTitle("Выбрать папку для сохранения");
            dc.setInitialDirectory(
                    new File(lastSavePath).exists() ? new File(lastSavePath) : new File(System.getProperty("user.home")));
            destination = dc.showDialog(stage);
            if (destination != null) prefs.put("last_save_path", destination.getAbsolutePath());
        }

        if (destination != null) {
            final String finalTargetFormat = targetFormat;
            boolean isZip = radioZip.isSelected();
            ConversionOptions opts = optionsPanel != null ? optionsPanel.read() : ConversionOptions.NONE;

            currentTask = profile.createTask(validTasks, finalTargetFormat, destination, isZip, opts);
            progressBar.progressProperty().bind(currentTask.progressProperty());
            currentTask.messageProperty().addListener((obs, o, n) -> { if (n != null) logArea.appendText(n + "\n"); });

            final File dest = destination;
            currentTask.setOnSucceeded(e -> finish(dest));
            currentTask.setOnCancelled(e -> {
                logArea.appendText("─── Отменено пользователем ───\n");
                finish(null);
            });
            currentTask.setOnFailed(e -> {
                finish(null);
                Throwable ex = currentTask.getException();
                logArea.appendText("Критическая ошибка: " + (ex != null ? ex.getMessage() : "неизвестно") + "\n");
            });

            isProcessing.set(true);
            Thread t = new Thread(currentTask, "convert-worker");
            t.setDaemon(true);                 // не держит JVM при закрытии окна
            t.start();
        }
    }

    private void finish(File out) {
        isProcessing.set(false);
        progressBar.progressProperty().unbind();
        progressBar.setProgress(out != null ? 1.0 : 0);
        if (out != null) openOutput(out);
    }

    @FXML private void onCancel() {
        if (currentTask != null) currentTask.cancel();
    }

    private void showError(String header, String content) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Ошибка выбора");
        alert.setHeaderText(header);
        alert.setContentText(content);
        alert.showAndWait();
    }

    private void openOutput(File output) {
        if (output == null || !output.exists()) return;
        try {
            if (Desktop.isDesktopSupported()) {
                Desktop desktop = Desktop.getDesktop();
                if (desktop.isSupported(Desktop.Action.OPEN)) {
                    desktop.open(output);
                }
            }
        } catch (IOException ex) {
            logArea.appendText("⚠ Не удалось автоматически открыть результат: " + ex.getMessage() + "\n");
        } catch (UnsupportedOperationException ignored) {}
    }

    public void setupClipboardHandler(javafx.scene.Node root, ObservableList<FileTask> fileTasks) {
        root.addEventHandler(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
            if (event.isControlDown() && event.getCode() == javafx.scene.input.KeyCode.V) {
                Clipboard clipboard = Clipboard.getSystemClipboard();
                if (clipboard.hasFiles()) {
                    addFiles(clipboard.getFiles());
                } else if (clipboard.hasImage()) {
                    javafx.scene.image.Image image = clipboard.getImage();
                    File file = new File(System.getProperty("java.io.tmpdir"), UUID.randomUUID().toString() + ".png");
                    try {
                        ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", file);
                        addFiles(List.of(file));   // через processFile — с проверкой профиля вкладки
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
            }
        });
    }

    private void addFiles(List<File> files) {
        for (File f : files) processFile(f);
    }

    private void processFile(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) processFile(child);
            }
            return;
        }

        String fileExt = getFileExtension(file).toUpperCase();
        boolean isSupportedFormat = profile.sourceFormats().contains(fileExt);

        String selectedExt = sourceFormatCombo.getValue();
        boolean matchesSelection;
        if (selectedExt != null && !selectedExt.isBlank()) {
            matchesSelection = fileExt.equalsIgnoreCase(selectedExt);
        } else {
            matchesSelection = isSupportedFormat;
        }

        if (matchesSelection) {
            boolean alreadyExists = fileList.stream()
                    .anyMatch(task -> task.getPath().equals(file.getAbsolutePath()));
            if (!alreadyExists) {
                fileList.add(new FileTask(file.getName(), file.length(), "Ready", file.getAbsolutePath()));
            }
        } else {
            logArea.appendText("Пропущен файл неподдерживаемого формата: " + file.getName() + "\n");
        }
    }

    @FXML
    private void onClearRecentFolders() {
        prefs.put("recent_folders", "");
        if (onRecentChanged != null) onRecentChanged.run();
        logArea.appendText("История недавних папок очищена.\n");
    }

    private void setupDragAndDrop() {
        root.setOnDragOver(e -> {
            if (!isProcessing.get() && e.getDragboard().hasFiles()) {
                e.acceptTransferModes(TransferMode.COPY);
            }
            e.consume();
        });
        root.setOnDragDropped(e -> {
            addFiles(e.getDragboard().getFiles());
            e.setDropCompleted(true);
            e.consume();
        });
    }

    private void saveFolder(String path) {
        if (path == null || path.isEmpty()) return;
        String saved = prefs.get("recent_folders", "");
        List<String> list = saved.isEmpty() ? new LinkedList<>() : new LinkedList<>(Arrays.asList(saved.split("\\|")));
        list.removeIf(String::isEmpty);
        list.remove(path);
        list.add(0, path);
        if (list.size() > 5) list = list.subList(0, 5);
        prefs.put("recent_folders", String.join("|", list));
        if (onRecentChanged != null) onRecentChanged.run();
    }
}
