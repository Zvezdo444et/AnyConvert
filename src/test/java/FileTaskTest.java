import org.junit.jupiter.api.Test;
import zvezdo4et.anyconvert.model.FileTask;

import static org.junit.jupiter.api.Assertions.*;

class FileTaskTest {

    @Test
    void constructor_setsAllFields() {
        FileTask task = new FileTask("img.png", 2048L, "Ready", "/tmp/img.png");
        assertEquals("img.png", task.getName());
        assertEquals(2048L, task.getSize());
        assertEquals("Ready", task.getStatus());
        assertEquals("/tmp/img.png", task.getPath());
    }

    @Test
    void setStatus_updatesToDone() {
        FileTask task = new FileTask("img.png", 1024L, "Ready", "/tmp/img.png");
        task.setStatus("Done");
        assertEquals("Done", task.getStatus());
    }

    @Test
    void setStatus_updatesToError() {
        FileTask task = new FileTask("bad.png", 0L, "Ready", "/tmp/bad.png");
        task.setStatus("Error");
        assertEquals("Error", task.getStatus());
    }

    @Test
    void setStatus_updatesToConverting() {
        FileTask task = new FileTask("img.png", 512L, "Ready", "/tmp/img.png");
        task.setStatus("Converting...");
        assertEquals("Converting...", task.getStatus());
    }

    @Test
    void nameProperty_reflectsName() {
        FileTask task = new FileTask("test.jpg", 512L, "Ready", "/tmp/test.jpg");
        assertNotNull(task.nameProperty());
        assertEquals("test.jpg", task.nameProperty().get());
    }

    @Test
    void sizeProperty_reflectsSize() {
        FileTask task = new FileTask("test.jpg", 4096L, "Ready", "/tmp/test.jpg");
        assertNotNull(task.sizeProperty());
        assertEquals(4096L, task.sizeProperty().get());
    }

    @Test
    void statusProperty_reflectsSetStatus() {
        FileTask task = new FileTask("test.jpg", 512L, "Ready", "/tmp/test.jpg");
        task.setStatus("Done");
        assertEquals("Done", task.statusProperty().get());
    }
}