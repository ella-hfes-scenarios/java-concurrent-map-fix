package com.ella.hfes.visible;

import com.ella.hfes.cache.CacheService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Single-threaded tests for CacheService — run with `mvn test`
 */
class CacheServiceTest {
    private CacheService<String, String> cache;

    @BeforeEach
    void setUp() {
        cache = new CacheService<>(100);
    }

    @Test
    void shouldStoreAndRetrieveValues() {
        cache.put("key1", "value1");
        assertEquals("value1", cache.get("key1"));
    }

    @Test
    void shouldReturnNullForMissingKey() {
        assertNull(cache.get("nonexistent"));
    }

    @Test
    void shouldRemoveEntry() {
        cache.put("key1", "value1");
        cache.remove("key1");
        assertNull(cache.get("key1"));
    }

    @Test
    void shouldTrackCacheSize() {
        cache.put("a", "1");
        cache.put("b", "2");
        cache.put("c", "3");
        assertEquals(3, cache.size());
    }
}
