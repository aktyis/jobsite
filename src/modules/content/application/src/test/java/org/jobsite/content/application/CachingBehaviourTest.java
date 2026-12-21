package org.jobsite.content.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.CachingContentReaderTest.MapCache;
import org.jobsite.content.application.CachingContentReaderTest.MutableClock;
import org.jobsite.content.application.query.ContentSourceUnavailableException;
import org.jobsite.content.application.query.FakeReader;
import org.jobsite.content.application.query.Samples;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpSearchCriteria;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.NewsSearchCriteria;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review S-1 (back-off, single flight), N-5 (eviction race), B-2 (lean list entries). */
@Tag("BC-06")
class CachingBehaviourTest {

  private static final Duration TTL = Duration.ofSeconds(60);
  private final MutableClock clock = new MutableClock();
  private final MapCache cache = new MapCache();

  private CachingContentReader reader(FakeReader fake) {
    return new CachingContentReader(fake.reader(), cache, clock, TTL, Duration.ofHours(24));
  }

  @Test
  void failingCmsIsAskedOncePerBackOffWindowWhileStaleIsServed() {
    AtomicInteger calls = new AtomicInteger();
    boolean[] down = {false};
    CachingContentReader r =
        reader(
            new FakeReader()
                .on(
                    "featuredJobPicks",
                    a -> {
                      calls.incrementAndGet();
                      if (down[0]) {
                        throw new IllegalStateException("down");
                      }
                      return List.of();
                    }));
    r.featuredJobPicks();
    down[0] = true;
    Instant t0 = clock.now;

    clock.now = t0.plus(TTL);
    r.featuredJobPicks();
    assertThat(calls).hasValue(2);
    for (int i = 0; i < 5; i++) {
      clock.now = t0.plus(TTL).plusSeconds(10 * i);
      r.featuredJobPicks();
    }
    assertThat(calls).as("no CMS call inside the back-off window").hasValue(2);

    clock.now = t0.plus(TTL).plus(TTL);
    r.featuredJobPicks();
    assertThat(calls).hasValue(3);

    down[0] = false;
    clock.now = t0.plus(TTL.multipliedBy(3));
    r.featuredJobPicks();
    assertThat(calls).hasValue(4);
    assertThat(cache.entries.values())
        .singleElement()
        .satisfies(e -> {
          assertThat(e.retryAfter()).isNull();
          assertThat(e.loadedAt()).isEqualTo(t0.plus(TTL.multipliedBy(3)));
        });
  }

  @Test
  void backOffNeverExtendsPastMaxStale() {
    AtomicInteger calls = new AtomicInteger();
    CachingContentReader r =
        new CachingContentReader(
            new FakeReader()
                .on(
                    "featuredJobPicks",
                    a -> {
                      if (calls.incrementAndGet() > 1) {
                        throw new IllegalStateException("down");
                      }
                      return List.of();
                    })
                .reader(),
            cache,
            clock,
            TTL,
            Duration.ofSeconds(90));
    Instant t0 = clock.now;
    r.featuredJobPicks();
    clock.now = t0.plusSeconds(80);
    r.featuredJobPicks();
    clock.now = t0.plusSeconds(91);
    assertThatThrownBy(r::featuredJobPicks).isInstanceOf(ContentSourceUnavailableException.class);
  }

  @Test
  void concurrentMissesShareOneCmsCall() throws Exception {
    AtomicInteger calls = new AtomicInteger();
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    CachingContentReader r =
        reader(
            new FakeReader()
                .on(
                    "featuredJobPicks",
                    a -> {
                      calls.incrementAndGet();
                      entered.countDown();
                      try {
                        release.await(5, TimeUnit.SECONDS);
                      } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                      }
                      return List.of();
                    }));
    ExecutorService pool = Executors.newFixedThreadPool(4);
    try {
      Future<?> first = pool.submit(r::featuredJobPicks);
      assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
      List<Future<?>> others =
          List.of(
              pool.submit(r::featuredJobPicks),
              pool.submit(r::featuredJobPicks),
              pool.submit(r::featuredJobPicks));
      Thread.sleep(100);
      release.countDown();
      first.get(5, TimeUnit.SECONDS);
      for (Future<?> f : others) {
        f.get(5, TimeUnit.SECONDS);
      }
    } finally {
      pool.shutdownNow();
    }
    assertThat(calls).hasValue(1);
  }

  @Test
  void sharedFailureWithoutCacheIsUnavailableForWaitersToo() throws Exception {
    CountDownLatch entered = new CountDownLatch(1);
    CountDownLatch release = new CountDownLatch(1);
    CachingContentReader r =
        reader(
            new FakeReader()
                .on(
                    "featuredJobPicks",
                    a -> {
                      entered.countDown();
                      try {
                        release.await(5, TimeUnit.SECONDS);
                      } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                      }
                      throw new IllegalStateException("down");
                    }));
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<?> first = pool.submit(r::featuredJobPicks);
      assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
      Future<?> waiter = pool.submit(r::featuredJobPicks);
      Thread.sleep(100);
      release.countDown();
      assertThatThrownBy(() -> first.get(5, TimeUnit.SECONDS))
          .hasCauseInstanceOf(ContentSourceUnavailableException.class);
      assertThatThrownBy(() -> waiter.get(5, TimeUnit.SECONDS))
          .hasCauseInstanceOf(ContentSourceUnavailableException.class);
    } finally {
      pool.shutdownNow();
    }
  }

  @Test
  void loadThatRacesAnEvictionIsNotWrittenBack() {
    CachingContentReader[] self = new CachingContentReader[1];
    self[0] =
        reader(
            new FakeReader()
                .on(
                    "featuredJobPicks",
                    a -> {
                      self[0].evictAll();
                      return List.of();
                    }));
    assertThat(self[0].featuredJobPicks()).isEmpty();
    assertThat(cache.entries).isEmpty();
  }

  @Test
  void listEntriesAreCachedWithoutBodiesAndAudienceIsNotPartOfTheKey() {
    NewsArticle full = Samples.news("a", Audience.everyone(), Samples.T0);
    HelpArticle help = Samples.help("301", Language.EN, false);
    AtomicInteger audienceCalls = new AtomicInteger();
    FakeReader fake =
        new FakeReader()
            .on("searchNews", a -> new ContentPage<>(List.of(full), 0, 20, 1))
            .on("latestNews", a -> List.of(full))
            .on(
                "newsForAudience",
                a -> {
                  audienceCalls.incrementAndGet();
                  return List.of(full);
                })
            .on("searchHelp", a -> new ContentPage<>(List.of(help), 0, 20, 7))
            .on("findNewsBySlug", a -> Optional.of(full));
    CachingContentReader r = reader(fake);

    ContentPage<NewsArticle> page =
        r.searchNews(
            new NewsSearchCriteria(null, null, null, null, null, null, Language.EN, 0, 20));
    assertThat(page.items())
        .singleElement()
        .satisfies(n -> {
          assertThat(n.bodyHtml()).isNull();
          assertThat(n.media()).isEmpty();
          assertThat(n.title()).isEqualTo(full.title());
          assertThat(n.slug()).isEqualTo("a");
        });
    assertThat(page.totalItems()).isEqualTo(1);
    assertThat(r.latestNews(Optional.empty(), Language.EN, 5).get(0).bodyHtml()).isNull();
    ContentPage<HelpArticle> helpPage =
        r.searchHelp(new HelpSearchCriteria(null, null, null, null, Language.EN, 0, 20));
    assertThat(helpPage.items().get(0).bodyHtml()).isNull();
    assertThat(helpPage.items().get(0).lastUpdatedAt()).isEqualTo(help.lastUpdatedAt());
    assertThat(helpPage.totalItems()).isEqualTo(7);
    assertThat(r.findNewsBySlug("a", Language.EN)).contains(full);

    r.newsForAudience(
        new Audience(Set.of(AudienceRole.JOB_SEEKER), Set.of("ICT"), null), Language.EN, 100);
    r.newsForAudience(
        new Audience(Set.of(AudienceRole.EMPLOYER), Set.of("random-" + 1), null), Language.EN, 100);
    assertThat(audienceCalls).hasValue(1);
    r.newsForAudience(Audience.everyone(), Language.AR, 100);
    assertThat(audienceCalls).hasValue(2);
  }
}
