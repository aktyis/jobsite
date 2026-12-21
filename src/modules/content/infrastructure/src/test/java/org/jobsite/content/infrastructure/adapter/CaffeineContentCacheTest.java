package org.jobsite.content.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.ContentCache;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review B-2: the cache is bounded by weight, not by entry count. */
@Tag("BC-06")
class CaffeineContentCacheTest {

  private static final Instant T = Instant.parse("2026-12-01T00:00:00Z");

  private static NewsArticle article(int i, int bodyChars) {
    return new NewsArticle(
        new ContentRef("r" + i),
        "s" + i,
        ArticleKind.NEWS,
        Language.EN,
        Set.of(Language.EN),
        "title",
        "summary",
        "x".repeat(bodyChars),
        null,
        null,
        Audience.everyone(),
        null,
        PublicationStatus.PUBLISHED,
        T,
        T);
  }

  @Test
  void manyDistinctSearchKeysStayUnderTheWeightBound() {
    long bound = 2L * 1024 * 1024;
    CaffeineContentCache cache = new CaffeineContentCache(Duration.ofHours(1), bound);
    List<NewsArticle> page = new ArrayList<>();
    for (int i = 0; i < 100; i++) {
      page.add(article(i, 5_000));
    }
    ContentPage<NewsArticle> value = new ContentPage<>(page, 0, 100, 100);
    for (int i = 0; i < 1_000; i++) {
      cache.put("content|searchNews|q=" + i, new ContentCache.Entry(value, T));
    }
    assertThat(cache.weightedSize()).isLessThanOrEqualTo(bound).isPositive();
  }

  @Test
  void storesReturnsAndEvicts() {
    CaffeineContentCache cache = new CaffeineContentCache(Duration.ofHours(1), 1024 * 1024);
    ContentCache.Entry entry = new ContentCache.Entry(Optional.of(article(1, 10)), T);
    cache.put("k", entry);
    assertThat(cache.get("k")).contains(entry);
    assertThat(cache.get("other")).isEmpty();
    cache.evictAll();
    assertThat(cache.get("k")).isEmpty();
  }

  @Test
  void weightGrowsWithTextSize() {
    long small = ContentWeigher.weight(article(1, 10));
    long big = ContentWeigher.weight(article(1, 10_010));
    assertThat(big - small).isEqualTo(20_000);
    assertThat(ContentWeigher.weight(List.of(article(1, 10), article(2, 10))))
        .isGreaterThan(2 * small);
    assertThat(ContentWeigher.weight(Optional.empty())).isEqualTo(ContentWeigher.OVERHEAD);
    assertThat(ContentWeigher.weight(null)).isZero();
    assertThat(ContentWeigher.weigh("key", null)).isEqualTo(ContentWeigher.OVERHEAD + 6);
  }
}
