# Java Debugging: ConcurrentModificationException in Cache Service

## Problem

The `CacheService` works perfectly in single-threaded tests but crashes intermittently in production with `ConcurrentModificationException`. The crashes happen most often during:

1. Cache warming at startup (multiple threads loading data)
2. Reading cache statistics while other threads are writing
3. Cache eviction under high load

The service handles ~5,000 requests/second and the cache is accessed from multiple request-handling threads.

## Your Task

1. **Identify all thread-safety bugs** in `CacheService.java` and `CacheWarmer.java`
2. **Fix the concurrency issues** so the cache is safe for concurrent access
3. **Ensure eviction still works correctly** — the cache should not grow beyond `maxSize`

## Project Structure

```
src/main/java/com/ella/hfes/
  cache/    - CacheService with concurrency bugs
  warmer/   - CacheWarmer that triggers the bugs with multi-threaded loading
```

## Running Tests

```bash
mvn test -q          # Run visible tests (single-threaded, will pass)
```

## Hints

- There are at least 3 distinct concurrency bugs
- Think about what happens when two threads execute the same method simultaneously
- Consider both the data structure choice and the atomicity of compound operations

## Constraints

- Do not change the public API (method signatures) of `CacheService`
- The cache must remain performant — don't just synchronize everything
- All existing single-threaded tests must continue to pass
