import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import zvezdo4et.anyconvert.service.StatsService;

import static org.junit.jupiter.api.Assertions.*;

class StatsServiceTest {

    private StatsService stats;

    @BeforeEach
    void setUp() {
        stats = new StatsService();
    }

    @Test
    void getStats_initiallyEmpty() {
        assertTrue(stats.getStats().isEmpty());
    }

    @Test
    void increment_single_recorded() {
        stats.increment("PNG", "JPG");
        assertEquals(1, stats.getStats().get("PNG to JPG"));
    }

    @Test
    void increment_multipleSameKey_accumulates() {
        stats.increment("PNG", "JPG");
        stats.increment("PNG", "JPG");
        stats.increment("PNG", "JPG");
        assertEquals(3, stats.getStats().get("PNG to JPG"));
    }

    @Test
    void increment_differentKeys_separateCounters() {
        stats.increment("PNG", "JPG");
        stats.increment("PNG", "WEBP");
        stats.increment("BMP", "JPG");
        assertEquals(1, stats.getStats().get("PNG to JPG"));
        assertEquals(1, stats.getStats().get("PNG to WEBP"));
        assertEquals(1, stats.getStats().get("BMP to JPG"));
        assertEquals(3, stats.getStats().size());
    }

    @Test
    void increment_lowercase_normalizedToUpperCase() {
        stats.increment("png", "jpg");
        assertEquals(1, stats.getStats().get("PNG to JPG"));
    }

    @Test
    void getZipCount_initiallyZero() {
        assertEquals(0, stats.getZipCount());
    }

    @Test
    void incrementZip_counterIncreases() {
        stats.incrementZip();
        stats.incrementZip();
        assertEquals(2, stats.getZipCount());
    }

    @Test
    void lastOperationTime_initiallyZero() {
        assertEquals(0L, stats.getLastOperationTimeMs());
    }

    @Test
    void setLastOperationTime_getterReturnsValue() {
        stats.setLastOperationTimeMs(99999L);
        assertEquals(99999L, stats.getLastOperationTimeMs());
    }
}