package zvezdo4et.anyconvert.profile;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import zvezdo4et.anyconvert.core.ConversionOptions;
import zvezdo4et.anyconvert.core.ConversionProfile;
import zvezdo4et.anyconvert.core.MediaOptions;

/** Панель «Качество / Разрешение / Звук, кбит/с» для вкладок Видео и Аудио. */
final class MediaOptionsPanel implements ConversionProfile.OptionsPanel {

    private record Res(String label, int height) {
        @Override public String toString() { return label; }
    }

    private final HBox box = new HBox(15);
    private final ComboBox<MediaOptions.Quality> quality = new ComboBox<>();
    private final ComboBox<Res> resolution = new ComboBox<>();
    private final ComboBox<Integer> audioKbps = new ComboBox<>();

    MediaOptionsPanel(boolean showVideoOptions) {
        quality.setItems(FXCollections.observableArrayList(MediaOptions.Quality.values()));
        quality.setValue(MediaOptions.Quality.BALANCED);

        resolution.setItems(FXCollections.observableArrayList(
                new Res("Как в оригинале", 0), new Res("2160p (4K)", 2160), new Res("1440p", 1440),
                new Res("1080p", 1080), new Res("720p", 720), new Res("480p", 480), new Res("360p", 360)));
        resolution.setValue(resolution.getItems().get(0));

        audioKbps.setItems(FXCollections.observableArrayList(64, 96, 128, 160, 192, 256, 320));
        audioKbps.setValue(192);

        if (showVideoOptions) {
            box.getChildren().addAll(labeled("Качество:", quality), labeled("Разрешение:", resolution));
        }
        box.getChildren().add(labeled("Звук, кбит/с:", audioKbps));
        box.setAlignment(Pos.CENTER_LEFT);
    }

    private static Node labeled(String text, Node control) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: bold;");
        VBox v = new VBox(5, l, control);
        v.setPadding(Insets.EMPTY);
        return v;
    }

    @Override public Node node() { return box; }

    @Override public ConversionOptions read() {
        return new MediaOptions(quality.getValue(), resolution.getValue().height(), audioKbps.getValue());
    }
}
