package zvezdo4et.anyconvert.model;

import javafx.beans.property.*;

public class FileTask {
    private final StringProperty name = new SimpleStringProperty();
    private final LongProperty size = new SimpleLongProperty();
    private final StringProperty status = new SimpleStringProperty();
    private final StringProperty path = new SimpleStringProperty();

    public FileTask(String name, long size, String status, String path) {
        this.name.set(name);
        this.size.set(size);
        this.status.set(status);
        this.path.set(path);
    }

    public String getName() { return name.get(); }
    public StringProperty nameProperty() { return name; }
    public long getSize() { return size.get(); }
    public LongProperty sizeProperty() { return size; }
    public String getStatus() { return status.get(); }
    public StringProperty statusProperty() { return status; }
    public void setStatus(String status) { this.status.set(status); }
    public String getPath() { return path.get(); }
}