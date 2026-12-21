package org.jobsite.content.infrastructure.adapter;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.util.Optional;
import org.jobsite.content.application.ContentCache;

/**
 * In-memory Caffeine store behind {@link ContentCache} (package §11: cached CMS content is held in
 * memory). TTL and stale logic live in the application; the store only drops entries older than the
 * maximum useful age (TTL + max stale) and bounds the size.
 */
public final class CaffeineContentCache implements ContentCache {

  private final Cache<String, Entry> cache;

  public CaffeineContentCache(Duration maxAge, long maximumSize) {
    this.cache = Caffeine.newBuilder().expireAfterWrite(maxAge).maximumSize(maximumSize).build();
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
}
