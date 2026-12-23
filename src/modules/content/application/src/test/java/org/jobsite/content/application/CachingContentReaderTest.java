package org.jobsite.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.query.ContentSourceUnavailableException;
import org.jobsite.content.application.query.FakeReader;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** INV-10 / AC-BC06-09: TTL, serve-stale up to max-stale, then unavailable. */
@Tag("BC-06")
class CachingContentReaderTest {

  private static final Duration TTL = Duration.ofSeconds(60);
  private static final Duration MAX_STALE = Duration.ofHours(24);
  private static final Instant T0 = Instant.parse("2026-12-10T10:00:00Z");

  /** A clock the test moves. */
  static final class MutableClock extends Clock {
    Instant now = T0;

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }

  static final class MapCache implements ContentCache {
    final Map<String, Entry> entries = new HashMap<>();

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
  }

  private final MutableClock clock = new MutableClock();
  private final MapCache cache = new MapCache();
  private final AtomicInteger loads = new AtomicInteger();
  private boolean cmsDown;
  private final FakeReader fake =
      new FakeReader()
          .on(
              "featuredJobPicks",
              a -> {
                if (cmsDown) {
                  throw new IllegalStateException("CMS down");
                }
                loads.incrementAndGet();
                return List.<FeaturedJobPick>of();
              })
          .on("guidedTours", a -> List.of());
  private final CachingContentReader reader =
      new CachingContentReader(fake.reader(), cache, clock, TTL, MAX_STALE);

  private String load(String value) {
    return reader.load(
        "op",
        "k",
        () -> {
          if (cmsDown) {
            throw new IllegalStateException("CMS down");
          }
          loads.incrementAndGet();
          return value;
        });
  }

  @Test
  void freshValueIsServedFromTheCacheWithinTtl() {
    assertThat(load("v1")).isEqualTo("v1");
    clock.now = T0.plus(TTL).minusMillis(1);
    assertThat(load("v2")).isEqualTo("v1");
    assertThat(loads).hasValue(1);
    assertThat(cache.entries.get("k").loadedAt()).isEqualTo(T0);
  }

  @Test
  void atTtlTheCmsIsAskedAgainAndTheEntryRefreshed() {
    load("v1");
    clock.now = T0.plus(TTL);
    assertThat(load("v2")).isEqualTo("v2");
    assertThat(loads).hasValue(2);
    assertThat(cache.entries.get("k").loadedAt()).isEqualTo(T0.plus(TTL));
  }

  @Test
  void cmsDownServesStaleUpToAndIncludingMaxStale() {
    load("v1");
    cmsDown = true;
    clock.now = T0.plus(MAX_STALE);
    assertThat(load("v2")).isEqualTo("v1");
    assertThat(cache.entries.get("k").loadedAt()).as("stale entry not refreshed").isEqualTo(T0);
  }

  @Test
  void cmsDownBeyondMaxStaleIsUnavailable() {
    load("v1");
    cmsDown = true;
    clock.now = T0.plus(MAX_STALE).plusMillis(1);
    assertThatThrownBy(() -> load("v2"))
        .isInstanceOf(ContentSourceUnavailableException.class)
        .hasCauseInstanceOf(IllegalStateException.class);
  }

  @Test
  void cmsDownWithColdCacheIsUnavailable() {
    cmsDown = true;
    assertThatThrownBy(() -> load("v1")).isInstanceOf(ContentSourceUnavailableException.class);
    assertThat(cache.entries).isEmpty();
  }

  @Test
  void nullFromTheAdapterCountsAsAFailure() {
    Supplier<String> nothing = () -> null;
    assertThatThrownBy(() -> reader.load("op", "n", nothing))
        .isInstanceOf(ContentSourceUnavailableException.class);
    assertThat(cache.entries).doesNotContainKey("n");
  }

  @Test
  void portMethodsCacheUnderDistinctKeys() {
    reader.featuredJobPicks();
    reader.featuredJobPicks();
    assertThat(loads).hasValue(1);

    reader.guidedTours(org.jobsite.content.domain.model.AudienceRole.ALL, Language.AR);
    reader.guidedTours(org.jobsite.content.domain.model.AudienceRole.ALL, Language.EN);
    reader.guidedTours(org.jobsite.content.domain.model.AudienceRole.ALL, Language.AR);
    assertThat(fake.calls).containsExactly("featuredJobPicks", "guidedTours", "guidedTours");
    assertThat(cache.entries).hasSize(3);

    cache.evictAll();
    reader.featuredJobPicks();
    assertThat(loads).hasValue(2);
  }
}
