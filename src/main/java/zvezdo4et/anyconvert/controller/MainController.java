package zvezdo4et.anyconvert.controller;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import zvezdo4et.anyconvert.core.ConversionProfile;
import zvezdo4et.anyconvert.profile.AudioProfile;
import zvezdo4et.anyconvert.profile.DocumentProfile;
import zvezdo4et.anyconvert.profile.ImageProfile;
import zvezdo4et.anyconvert.profile.VideoProfile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;

/**
 * Корневое окно: меню «Файл» (общее для всех вкладок) + TabPane.
 * Вкладки грузятся лениво — при первом открытии, чтобы старт был быстрым
 * и FFmpeg не инициализировался, пока не открыли видео/аудио.
 */
public class MainController {

    @FXML private TabPane tabPane;
    @FXML private Menu recentMenu;

    private final List<ConversionProfile> profiles = List.of(
            new ImageProfile(),
            new VideoProfile(),
            new AudioProfile(),
            new DocumentProfile()
    );

    private final Map<ConversionProfile, ConverterPaneController> controllers = new HashMap<>();
    private final Preferences prefs = Preferences.userNodeForPackage(MainController.class);

    @FXML
    public void initialize() {
        for (ConversionProfile p : profiles) {
            Tab tab = new Tab(p.title());
            tab.setClosable(false);
            tab.setUserData(p);
            tabPane.getTabs().add(tab);
        }

        tabPane.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, tab) -> ensureLoaded(tab));
        ensureLoaded(tabPane.getTabs().get(0));

        rebuildRecentMenu();

        // Ctrl+1..Ctrl+4 — переключение вкладок (Ctrl+Tab TabPane умеет сам)
        tabPane.sceneProperty().addListener((o, oldScene, scene) -> {
            if (scene == null) return;
            KeyCode[] keys = {KeyCode.DIGIT1, KeyCode.DIGIT2, KeyCode.DIGIT3, KeyCode.DIGIT4};
            for (int i = 0; i < keys.length && i < tabPane.getTabs().size(); i++) {
                final int idx = i;
                scene.getAccelerators().put(
                        new KeyCodeCombination(keys[i], KeyCombination.CONTROL_DOWN),
                        () -> tabPane.getSelectionModel().select(idx));
            }
        });
    }

    private void ensureLoaded(Tab tab) {
        if (tab == null || tab.getContent() != null) return;
        ConversionProfile profile = (ConversionProfile) tab.getUserData();
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/zvezdo4et/anyconvert/ui/converter-pane.fxml"));
            ConverterPaneController controller = new ConverterPaneController(profile, this::rebuildRecentMenu);
            loader.setController(controller);
            controllers.put(profile, controller);
            Parent view = loader.load();
            tab.setContent(view);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Контроллер активной вкладки (или null, если она ещё не загружена). */
    private ConverterPaneController activeController() {
        Tab tab = tabPane.getSelectionModel().getSelectedItem();
        if (tab == null) return null;
        return controllers.get((ConversionProfile) tab.getUserData());
    }

    /** Перестроить общее меню «Недавние папки» из Preferences. */
    public void rebuildRecentMenu() {
        recentMenu.getItems().clear();
        String saved = prefs.get("recent_folders", "");
        if (saved.isEmpty()) return;
        for (String path : saved.split("\\|")) {
            if (path.isEmpty()) continue;
            MenuItem item = new MenuItem(path);
            item.setOnAction(e -> {
                ConverterPaneController c = activeController();
                if (c != null) c.openFromRecentFolder(path);
            });
            recentMenu.getItems().add(item);
        }
    }

    @FXML
    private void onClearRecentFolders() {
        prefs.put("recent_folders", "");
        rebuildRecentMenu();
        ConverterPaneController c = activeController();
        if (c != null) c.log("История недавних папок очищена.");
    }
}
