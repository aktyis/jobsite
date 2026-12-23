package org.jobsite.content.application;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Plain store of cached CMS reads (Q-BC06-PL-04, trace TS-3). TTL (60 s), serve-stale up to the
 * max-stale age on CMS failure and {@code CONTENT_SOURCE_UNAVAILABLE} after that are application
 * logic on the injected clock; the store only keeps entries and bounds their memory. Production:
 * {@code CaffeineContentCache}.
 *
 * <p>The store is per instance: a CMS webhook evicts only the node that receives it; on other nodes
 * freshness relies on the TTL (INV-10 still holds).
 */
public interface ContentCache {

  /**
   * One cached value with the instant it was loaded.
   *
   * @param value the cached value (never {@code null})
   * @param loadedAt load time (application clock)
   * @param retryAfter while the CMS is failing: the stale value is served without asking the CMS
   *     until this instant ({@code null} = no back-off)
   */
  record Entry(Object value, Instant loadedAt, Instant retryAfter) {

    /** Requires the value and load time. */
    public Entry {
      Objects.requireNonNull(value, "value");
      Objects.requireNonNull(loadedAt, "loadedAt");
    }

    /** A freshly loaded value without back-off. */
    public Entry(Object value, Instant loadedAt) {
      this(value, loadedAt, null);
    }
  }

  Optional<Entry> get(String key);

  void put(String key, Entry entry);

  /** Drops every entry (CMS webhook, Q-BC06-PL-08). */
  void evictAll();
}
