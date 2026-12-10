package org.jobsite.content.application;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Plain store of cached CMS reads (Q-BC06-PL-04, trace TS-3). TTL (60 s), serve-stale up to the
 * max-stale age on CMS failure and {@code CONTENT_SOURCE_UNAVAILABLE} after that are application
 * logic on the injected clock; the store only keeps entries. Production: {@code
 * CaffeineContentCache}.
 */
public interface ContentCache {

  /**
   * One cached value with the instant it was loaded.
   *
   * @param value the cached value (never {@code null})
   * @param loadedAt load time (application clock)
   */
  record Entry(Object value, Instant loadedAt) {

    /** Requires both parts. */
    public Entry {
      Objects.requireNonNull(value, "value");
      Objects.requireNonNull(loadedAt, "loadedAt");
    }
  }

  Optional<Entry> get(String key);

  void put(String key, Entry entry);

  /** Drops every entry (CMS webhook, Q-BC06-PL-08). */
  void evictAll();
}
