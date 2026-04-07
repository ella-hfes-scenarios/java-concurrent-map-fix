package com.ella.hfes.hidden;

import com.ella.hfes.cache.CacheService;
import com.ella.hfes.warmer.CacheWarmer;
import com.ella.hfes.warmer.CacheWarmer.CacheEntry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Hidden grader tests — run with `mvn test -Dtest=com.ella.hfes.hidden.AllTests`
 * Tests concurrent access patterns that expose thread-safety bugs.
 */
class AllTests {
    private CacheService<String, String> cache;

    @BeforeEach
    void setUp() {
        cache = new CacheService<>(1000);
    }

    @Test
    @DisplayName("Concurrent put from 10 threads should not throw ConcurrentModificationException")
    @Timeout(10)
    void concurrentPut_shouldNotThrow() throws Exception {
        int threadCount = 10;
        int opsPerThread = 500;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        AtomicInteger errors = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int t = 0; t < threadCount; t++) {
            final int threadId = t;
            futures.add(executor.submit(() -> {
                try {
                    for (int i = 0; i < opsPerThread; i++) {
                        cache.put("thread-" + threadId + "-key-" + i, "value-" + i);
                    }
                } catch (ConcurrentModificationException e) {
                    errors.incrementAndGet();
                }
            }));
        }

        for (Future<?> f : futures) f.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(0, errors.get(),
                "ConcurrentModificationException should not occur during concurrent puts");
    }

    @Test
    @DisplayName("Concurrent read and write should not throw exceptions")
    @Timeout(10)
    void concurrentReadWrite_shouldNotThrow() throws Exception {
        // Pre-populate
        for (int i = 0; i < 100; i++) {
            cache.put("key-" + i, "value-" + i);
        }

        ExecutorService executor = Executors.newFixedThreadPool(6);
        AtomicInteger errors = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        // 3 reader threads
        for (int t = 0; t < 3; t++) {
            futures.add(executor.submit(() -> {
                try {
                    for (int i = 0; i < 1000; i++) {
                        cache.get("key-" + (i % 100));
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                }
            }));
        }

        // 3 writer threads
        for (int t = 0; t < 3; t++) {
            final int threadId = t;
            futures.add(executor.submit(() -> {
                try {
                    for (int i = 0; i < 500; i++) {
                        cache.put("new-" + threadId + "-" + i, "val-" + i);
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                }
            }));
        }

        for (Future<?> f : futures) f.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(0, errors.get(), "No exceptions during concurrent read+write");
    }

    @Test
    @DisplayName("getStats should not throw ConcurrentModificationException during concurrent access")
    @Timeout(10)
    void getStats_duringConcurrentModification_shouldNotThrow() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(4);
        AtomicInteger errors = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        // Writer thread
        futures.add(executor.submit(() -> {
            try {
                for (int i = 0; i < 2000; i++) {
                    cache.put("key-" + i, "value-" + i);
                }
            } catch (Exception e) {
                errors.incrementAndGet();
            }
        }));

        // Stats reader threads
        for (int t = 0; t < 3; t++) {
            futures.add(executor.submit(() -> {
                try {
                    for (int i = 0; i < 500; i++) {
                        CacheService.CacheStats stats = cache.getStats();
                        assertNotNull(stats);
                    }
                } catch (ConcurrentModificationException e) {
                    errors.incrementAndGet();
                }
            }));
        }

        for (Future<?> f : futures) f.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(0, errors.get(),
                "getStats should not throw ConcurrentModificationException");
    }

    @Test
    @DisplayName("getKeys should not throw during concurrent modification")
    @Timeout(10)
    void getKeys_duringConcurrentModification_shouldNotThrow() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(4);
        AtomicInteger errors = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        // Writer
        futures.add(executor.submit(() -> {
            try {
                for (int i = 0; i < 1000; i++) {
                    cache.put("k-" + i, "v-" + i);
                }
            } catch (Exception e) {
                errors.incrementAndGet();
            }
        }));

        // Key readers
        for (int t = 0; t < 3; t++) {
            futures.add(executor.submit(() -> {
                try {
                    for (int i = 0; i < 200; i++) {
                        List<String> keys = cache.getKeys();
                        assertNotNull(keys);
                    }
                } catch (ConcurrentModificationException e) {
                    errors.incrementAndGet();
                }
            }));
        }

        for (Future<?> f : futures) f.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(0, errors.get());
    }

    @Test
    @DisplayName("Eviction under concurrent load should not throw")
    @Timeout(10)
    void eviction_underConcurrentLoad_shouldNotThrow() throws Exception {
        CacheService<String, String> smallCache = new CacheService<>(50);
        ExecutorService executor = Executors.newFixedThreadPool(5);
        AtomicInteger errors = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        for (int t = 0; t < 5; t++) {
            final int threadId = t;
            futures.add(executor.submit(() -> {
                try {
                    for (int i = 0; i < 200; i++) {
                        smallCache.put("t" + threadId + "-k" + i, "v" + i);
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                }
            }));
        }

        for (Future<?> f : futures) f.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(0, errors.get(),
                "Eviction under concurrent load should not throw exceptions");
        // Cache should not exceed maxSize (with some tolerance for concurrent races)
        assertTrue(smallCache.size() <= 60,
                "Cache size should be bounded near maxSize after evictions");
    }

    @Test
    @DisplayName("Cache should not lose data in single-threaded eviction scenario")
    void eviction_singleThreaded_shouldKeepMaxSizeEntries() {
        CacheService<String, String> smallCache = new CacheService<>(10);
        for (int i = 0; i < 20; i++) {
            smallCache.put("key-" + i, "value-" + i);
        }
        assertTrue(smallCache.size() <= 10,
                "Cache should not grow beyond maxSize");
    }

    @Test
    @DisplayName("CacheWarmer should warm cache with multiple threads without errors")
    @Timeout(15)
    void cacheWarmer_shouldWarmWithoutErrors() {
        CacheService<String, String> warmerCache = new CacheService<>(5000);
        CacheWarmer warmer = new CacheWarmer(warmerCache);

        List<CacheEntry> entries = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            entries.add(new CacheEntry("warm-key-" + i, "warm-value-" + i));
        }

        assertDoesNotThrow(() -> {
            boolean completed = warmer.warmCache(entries, 8);
            assertTrue(completed, "Cache warming should complete successfully");
        });

        // All entries should be in the cache
        assertEquals(1000, warmerCache.size());
    }

    @Test
    @DisplayName("CacheWarmer warmAndReport should not throw during stat collection")
    @Timeout(15)
    void cacheWarmer_warmAndReport_shouldNotThrow() {
        CacheService<String, String> warmerCache = new CacheService<>(5000);
        CacheWarmer warmer = new CacheWarmer(warmerCache);

        List<CacheEntry> entries = new ArrayList<>();
        for (int i = 0; i < 500; i++) {
            entries.add(new CacheEntry("report-key-" + i, "report-value-" + i));
        }

        assertDoesNotThrow(() -> {
            CacheService.CacheStats stats = warmer.warmAndReport(entries, 4);
            assertNotNull(stats);
        });
    }

    @Test
    @DisplayName("Hit rate tracking should be accurate under single-threaded access")
    void hitRate_shouldBeAccurate() {
        cache.put("a", "1");
        cache.put("b", "2");

        cache.get("a"); // hit
        cache.get("b"); // hit
        cache.get("c"); // miss
        cache.get("d"); // miss

        CacheService.CacheStats stats = cache.getStats();
        assertEquals(2, stats.hits());
        assertEquals(2, stats.misses());
        assertEquals(0.5, stats.hitRate(), 0.01);
    }

    @Test
    @DisplayName("Concurrent remove and iteration should not throw")
    @Timeout(10)
    void concurrentRemoveAndIteration_shouldNotThrow() throws Exception {
        // Pre-populate
        for (int i = 0; i < 500; i++) {
            cache.put("key-" + i, "value-" + i);
        }

        ExecutorService executor = Executors.newFixedThreadPool(4);
        AtomicInteger errors = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        // Remover threads
        for (int t = 0; t < 2; t++) {
            final int start = t * 250;
            futures.add(executor.submit(() -> {
                try {
                    for (int i = start; i < start + 250; i++) {
                        cache.remove("key-" + i);
                    }
                } catch (Exception e) {
                    errors.incrementAndGet();
                }
            }));
        }

        // Iterator threads
        for (int t = 0; t < 2; t++) {
            futures.add(executor.submit(() -> {
                try {
                    for (int i = 0; i < 100; i++) {
                        cache.getStats();
                        cache.getKeys();
                    }
                } catch (ConcurrentModificationException e) {
                    errors.incrementAndGet();
                }
            }));
        }

        for (Future<?> f : futures) f.get(10, TimeUnit.SECONDS);
        executor.shutdown();

        assertEquals(0, errors.get());
    }
}
