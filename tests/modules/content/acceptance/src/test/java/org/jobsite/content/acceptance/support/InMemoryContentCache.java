package org.jobsite.content.acceptance.support;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.content.application.ContentCache;

/**
 * Plain in-memory store behind the application port {@link ContentCache} (Q-BC06-PL-04). It keeps
 * every entry with the instant it was loaded and never expires anything by itself: TTL (60 s,
 * INV-10) and serve-stale-up-to-24-h on CMS failure (§7 ContentCache) are application behaviour
 * driven by the injected clock, so the acceptance tests exercise them for real. The production
 * Caffeine store may additionally drop entries older than the max-stale age.
 */
public final class InMemoryContentCache implements ContentCache {

  private final Map<String, Entry> entries = new ConcurrentHashMap<>();

  @Override
  public Optional<Entry> get(String key) {
    return Optional.ofNullable(entries.get(key));
  }

  @Override
  public void put(String key, Entry entry) {
    entries.put(key, entry);
  }

  @Override
  public void evictAll() {
    entries.clear();
  }

  /** Number of cached entries. */
  public int size() {
    return entries.size();
  }
}
