package org.jobsite.jobdiscovery.application.query;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.domain.model.FilterValue;
import org.jobsite.jobdiscovery.domain.model.ReferenceKind;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;

/**
 * Caches the BC-02 lists of the filters per language for {@code ttl} (package 9.1). {@code #36
 * TaxonomyUpdated} evicts it. Skills are not cached: they come from the live index.
 */
public final class FilterValueCache {

  /** The three BC-02 lists. */
  public record Lists(
      List<FilterValue> governorates,
      List<FilterValue> sectors,
      List<FilterValue> educationLevels) {}

  private record Entry(Instant loadedAt, Lists lists) {}

  private final TaxonomyPort taxonomy;
  private final Clock clock;
  private final Duration ttl;
  private final Map<Language, Entry> entries = new ConcurrentHashMap<>();

  public FilterValueCache(TaxonomyPort taxonomy, Clock clock, Duration ttl) {
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ttl = Objects.requireNonNull(ttl, "ttl");
  }

  /** The lists for the language; reloaded when older than the TTL. */
  public Lists get(Language lang) {
    Instant now = clock.instant();
    Entry cached = entries.get(lang);
    if (cached != null && now.isBefore(cached.loadedAt().plus(ttl))) {
      return cached.lists();
    }
    Lists loaded =
        new Lists(
            taxonomy.filterValues(ReferenceKind.GOVERNORATE, lang),
            taxonomy.filterValues(ReferenceKind.INDUSTRY, lang),
            taxonomy.filterValues(ReferenceKind.EDUCATION_LEVEL, lang));
    entries.put(lang, new Entry(now, loaded));
    return loaded;
  }

  /** Drops everything (a new taxonomy release). */
  public void evictAll() {
    entries.clear();
  }
}
