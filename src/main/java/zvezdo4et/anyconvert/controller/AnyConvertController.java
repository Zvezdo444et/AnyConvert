package zvezdo4et.anyconvert.controller;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.Button;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextArea;
import javafx.scene.input.Clipboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.VBox;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import zvezdo4et.anyconvert.model.FileTask;
import zvezdo4et.anyconvert.service.ConversionService;
import zvezdo4et.anyconvert.util.ConversionValidator;

import javax.imageio.ImageIO;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;

import static com.twelvemonkeys.io.FileUtil.getExtension;
import static zvezdo4et.anyconvert.util.ImageIOUtils.getFileExtension;

public class AnyConvertController {
    @FXML private VBox root;
    @FXML private TableView<FileTask> fileTable;
    @FXML private TableColumn<FileTask, Long> sizeColumn;
    @FXML private Menu recentMenu;
    @FXML private ComboBox<String> sourceFormatCombo;
    @FXML private ComboBox<String> targetFormatCombo;
    @FXML private RadioButton radioFolder, radioZip;
    @FXML private Button btnSelect, btnPaste, btnClear, btnConvert;
    @FXML private ProgressBar progressBar;
    @FXML private TextArea logArea;

    private final ObservableList<FileTask> fileList = FXCollections.observableArrayList();
    private final Preferences prefs = Preferences.userNodeForPackage(AnyConvertController.class);
    private final BooleanProperty isProcessing = new SimpleBooleanProperty(false);
    private final ConversionService conversionService = new ConversionService();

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

        setupSearchableCombo(sourceFormatCombo, ConversionValidator.ALL_FORMATS);
        setupSearchableCombo(targetFormatCombo, ConversionValidator.getSupportedTargets());

        // ── DEFAULT OUTPUT FORMAT = PNG ────────────────────────────────────────
        targetFormatCombo.setValue("PNG");

        btnSelect.disableProperty().bind(isProcessing);
        btnPaste.disableProperty().bind(isProcessing);
        fileTable.disableProperty().bind(isProcessing);
        btnClear.disableProperty().bind(isProcessing);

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

        loadRecentFolders();
        setupDragAndDrop();
        setupClipboardHandler(root, fileList);
    }

    private void setupSearchableCombo(ComboBox<String> combo, List<String> items) {
        ObservableList<String> rawList = FXCollections.observableArrayList(items);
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

    @FXML
    private void onSelectFiles() {
        FileChooser fc = new FileChooser();
        String desktopPath = System.getProperty("user.home") + File.separator + "Desktop";
        String lastPath = prefs.get("last_save_path", desktopPath);
        File initialDir = new File(lastPath);
        if (initialDir.exists() && initialDir.isDirectory()) {
            fc.setInitialDirectory(initialDir);
        } else {
            fc.setInitialDirectory(new File(System.getProperty("user.home")));
        }
        String ext = sourceFormatCombo.getValue();
        if (ext != null && !ext.isBlank()) {
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                    ext + " files", "*." + ext.toLowerCase(), "*." + ext.toUpperCase()));
        } else {
            fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("All Supported Images",
                    ConversionValidator.ALL_FORMATS.stream()
                            .flatMap(f -> java.util.stream.Stream.of("*." + f.toLowerCase(), "*." + f.toUpperCase()))
                            .toArray(String[]::new)));
        }
        List<File> files = fc.showOpenMultipleDialog(new Stage());
        if (files != null && !files.isEmpty()) {
            addFiles(files);
            saveFolder(files.get(0).getParent());
        }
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
            String sourceExt = getExtension(new File(task.getPath()));

            if (!ConversionValidator.isCompatible(sourceExt, targetFormat)) {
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
            isProcessing.set(true);
            final String finalTargetFormat = targetFormat;
            boolean isZip = radioZip.isSelected();

            Task<Void> task = conversionService.createConversionTask(
                    fileList, finalTargetFormat, destination, isZip, null);

            progressBar.progressProperty().bind(task.progressProperty());
            task.messageProperty().addListener((obs, o, n) -> logArea.appendText(n + "\n"));

            task.setOnSucceeded(e -> {
                isProcessing.set(false);
                progressBar.progressProperty().unbind();
                progressBar.setProgress(1.0);
                openOutput(destination);
            });
            task.setOnFailed(e -> {
                isProcessing.set(false);
                progressBar.progressProperty().unbind();
                Throwable ex = task.getException();
                logArea.appendText("Критическая ошибка: " + (ex != null ? ex.getMessage() : "неизвестно") + "\n");
            });

            new Thread(task).start();
        }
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
                        fileTasks.add(new FileTask(file.getName(), file.length(), "Ready", file.getAbsolutePath()));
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
        boolean isSupportedFormat = ConversionValidator.ALL_FORMATS.contains(fileExt);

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
        recentMenu.getItems().clear();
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
        loadRecentFolders();
    }

    private void loadRecentFolders() {
        recentMenu.getItems().clear();
        String saved = prefs.get("recent_folders", "");
        if (!saved.isEmpty()) {
            for (String path : saved.split("\\|")) {
                MenuItem item = new MenuItem(path);
                item.setOnAction(e -> {
                    FileChooser fc = new FileChooser();
                    fc.setInitialDirectory(new File(path));
                    String ext = sourceFormatCombo.getValue();
                    if (ext != null && !ext.isBlank()) {
                        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter(ext, "*." + ext.toLowerCase()));
                    } else {
                        fc.getExtensionFilters().add(new FileChooser.ExtensionFilter("All Supported Images",
                                ConversionValidator.ALL_FORMATS.stream().map(f -> "*." + f.toLowerCase()).toArray(String[]::new)));
                    }
                    List<File> files = fc.showOpenMultipleDialog(new Stage());
                    if (files != null) addFiles(files);
                });
                recentMenu.getItems().add(item);
            }
        }
    }
}