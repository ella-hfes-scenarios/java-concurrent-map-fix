package com.ella.hfes.cache;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

/**
 * A simple in-memory cache with eviction support.
 * Used by multiple services concurrently for caching expensive computations.
 *
 * Known issue: intermittent ConcurrentModificationException in production
 * under load. Works fine in single-threaded tests.
 */
public class CacheService<K, V> {
    // BUG 1: HashMap is NOT thread-safe — should be ConcurrentHashMap
    private final Map<K, V> cache = new HashMap<>();
    private final int maxSize;
    private int hits = 0;
    private int misses = 0;

    public CacheService(int maxSize) {
        this.maxSize = maxSize;
    }

    /**
     * Retrieves a value from the cache.
     */
    public V get(K key) {
        V value = cache.get(key);
        if (value != null) {
            hits++;
        } else {
            misses++;
        }
        return value;
    }

    /**
     * Stores a value in the cache. Triggers eviction if cache is full.
     */
    public void put(K key, V value) {
        // BUG 3: size check + eviction + put is not atomic
        // Another thread can also pass the size check and add entries
        if (cache.size() >= maxSize) {
            evictOldest();
        }
        cache.put(key, value);
    }

    /**
     * Removes a specific entry from the cache.
     */
    public V remove(K key) {
        return cache.remove(key);
    }

    /**
     * Returns the current number of entries in the cache.
     */
    public int size() {
        return cache.size();
    }

    /**
     * Clears all entries from the cache.
     */
    public void clear() {
        cache.clear();
        hits = 0;
        misses = 0;
    }

    /**
     * Returns cache statistics.
     * BUG 2: iterates over the map to count entries while other threads
     * may be modifying it — ConcurrentModificationException
     */
    public CacheStats getStats() {
        int entryCount = 0;
        long totalKeyLength = 0;

        // BUG 2: Iterating HashMap while other threads modify it
        for (Map.Entry<K, V> entry : cache.entrySet()) {
            entryCount++;
            totalKeyLength += entry.getKey().toString().length();
        }

        return new CacheStats(entryCount, hits, misses, totalKeyLength);
    }

    /**
     * Returns all keys currently in the cache.
     * Also not thread-safe.
     */
    public List<K> getKeys() {
        // BUG: iterating keySet() while other threads modify the map
        List<K> keys = new ArrayList<>();
        for (K key : cache.keySet()) {
            keys.add(key);
        }
        return keys;
    }

    /**
     * Evicts the "oldest" entry (in practice, an arbitrary entry from HashMap).
     */
    private void evictOldest() {
        if (!cache.isEmpty()) {
            // BUG: iterator() on HashMap during concurrent modification
            K firstKey = cache.keySet().iterator().next();
            cache.remove(firstKey);
        }
    }

    /**
     * Simple stats record.
     */
    public record CacheStats(int entryCount, int hits, int misses, long totalKeyLength) {
        public double hitRate() {
            int total = hits + misses;
            return total == 0 ? 0.0 : (double) hits / total;
        }
    }
}
