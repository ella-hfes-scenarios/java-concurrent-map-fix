package com.ella.hfes.warmer;

import com.ella.hfes.cache.CacheService;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Pre-loads the cache at application startup using multiple threads
 * to speed up the warming process.
 *
 * This is where the concurrency bugs in CacheService become visible:
 * multiple threads writing to the cache simultaneously cause crashes.
 */
public class CacheWarmer {
    private final CacheService<String, String> cacheService;

    public CacheWarmer(CacheService<String, String> cacheService) {
        this.cacheService = cacheService;
    }

    /**
     * Warms the cache by loading entries from the given data source
     * using the specified number of threads.
     *
     * @param entries   list of key-value pairs to load
     * @param threadCount number of threads to use for parallel loading
     * @return true if warming completed without errors
     */
    public boolean warmCache(List<CacheEntry> entries, int threadCount) {
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);

        try {
            for (CacheEntry entry : entries) {
                executor.submit(() -> {
                    cacheService.put(entry.key(), entry.value());
                });
            }
        } finally {
            executor.shutdown();
            try {
                return executor.awaitTermination(30, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
    }

    /**
     * Warms the cache and then collects stats — triggers the iteration bug.
     */
    public CacheService.CacheStats warmAndReport(List<CacheEntry> entries, int threadCount) {
        warmCache(entries, threadCount);
        return cacheService.getStats();
    }

    public record CacheEntry(String key, String value) {}
}
