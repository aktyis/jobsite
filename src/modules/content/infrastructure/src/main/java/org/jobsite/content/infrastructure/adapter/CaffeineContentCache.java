package org.jobsite.content.infrastructure.adapter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Optional;
import org.jobsite.content.application.ContentCache;

/**
 * In-memory Caffeine store behind {@link ContentCache} (package §11: cached CMS content is held in
 * memory). TTL and stale logic live in the application; the store drops entries older than the
 * maximum useful age (TTL + max stale) and bounds memory by <b>weight</b>: each entry weighs about
 * its text size in bytes ({@link ContentWeigher}), so guest-chosen keys cannot grow the heap past
 * the configured limit (code review B-2).
 *
 * <p>The store is per instance: a webhook eviction reaches only this node; other nodes become fresh
 * through the TTL.
 */
public final class CaffeineContentCache implements ContentCache {

  private final Cache<String, Entry> cache;

  public CaffeineContentCache(Duration maxAge, long maximumWeightBytes) {
    this.cache =
        Caffeine.newBuilder()
            .expireAfterWrite(maxAge)
            .maximumWeight(maximumWeightBytes)
            .weigher((String key, Entry entry) -> ContentWeigher.weigh(key, entry.value()))
            .executor(Runnable::run)
            .build();
  }

  @Override
  public Optional<Entry> get(String key) {
    return Optional.ofNullable(cache.getIfPresent(key));
  }

  @Override
  public void put(String key, Entry entry) {
    cache.put(key, entry);
  }

  @Override
  public void evictAll() {
    cache.invalidateAll();
  }

  /** Current total weight (approximate bytes) after pending maintenance. */
  long weightedSize() {
    cache.cleanUp();
    return cache
        .policy()
        .eviction()
        .flatMap(e -> e.weightedSize().stream().boxed().findFirst())
        .orElse(0L);
  }
}
