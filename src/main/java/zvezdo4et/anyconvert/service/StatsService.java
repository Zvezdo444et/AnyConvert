package zvezdo4et.anyconvert.service;

import java.util.HashMap;
import java.util.Map;

public class StatsService {
    private final Map<String, Integer> conversionCounts = new HashMap<>();
    private int zipArchivesCount = 0;
    private long lastOperationTimeMs = 0;

    public void increment(String fromExt, String toExt) {
        String key = fromExt.toUpperCase() + " to " + toExt.toUpperCase();
        conversionCounts.put(key, conversionCounts.getOrDefault(key, 0) + 1);
    }

    public void incrementZip() {
        zipArchivesCount++;
    }

    public void setLastOperationTimeMs(long timeMs) {
        this.lastOperationTimeMs = timeMs;
    }

    public Map<String, Integer> getStats() {
        return conversionCounts;
    }

    public int getZipCount() {
        return zipArchivesCount;
    }

    public long getLastOperationTimeMs() {
        return lastOperationTimeMs;
    }
}