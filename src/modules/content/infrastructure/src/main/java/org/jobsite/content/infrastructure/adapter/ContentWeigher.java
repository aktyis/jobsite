package org.jobsite.content.infrastructure.adapter;

import java.util.Collection;
import java.util.Optional;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContextHelp;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.MediaItem;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.PolicyPage;
import org.jobsite.content.domain.model.TourStep;

/**
 * Approximate memory weight of a cached content value: two bytes per character of its strings plus
 * a fixed overhead per object. Precise enough to bound the cache; not a heap measurement.
 */
final class ContentWeigher {

  static final int OVERHEAD = 64;

  private ContentWeigher() {}

  static int weigh(String key, Object value) {
    long w = OVERHEAD + text(key) + weight(value);
    return (int) Math.min(Integer.MAX_VALUE, w);
  }

  static long weight(Object value) {
    if (value == null) {
      return 0;
    }
    if (value instanceof Optional<?> o) {
      return OVERHEAD + o.map(ContentWeigher::weight).orElse(0L);
    }
    if (value instanceof ContentPage<?> p) {
      return OVERHEAD + weight(p.items());
    }
    if (value instanceof Collection<?> c) {
      long w = OVERHEAD;
      for (Object item : c) {
        w += weight(item);
      }
      return w;
    }
    if (value instanceof NewsArticle a) {
      return OVERHEAD
          + text(a.slug())
          + text(a.title())
          + text(a.summary())
          + text(a.bodyHtml())
          + strings(a.categories())
          + strings(a.tags())
          + weight(a.media())
          + strings(a.audience().sectorCodes())
          + strings(a.audience().governorateCodes());
    }
    if (value instanceof HelpArticle a) {
      return OVERHEAD
          + text(a.slug())
          + text(a.topic())
          + text(a.title())
          + text(a.bodyHtml())
          + weight(a.media());
    }
    if (value instanceof MediaItem m) {
      return OVERHEAD
          + text(m.altText())
          + text(m.transcript())
          + (m.url() == null ? 0 : text(m.url().toString()))
          + (m.captionsUrl() == null ? 0 : text(m.captionsUrl().toString()));
    }
    if (value instanceof ContextHelp h) {
      return OVERHEAD + text(h.pageKey()) + text(h.fieldKey()) + text(h.title()) + text(h.body());
    }
    if (value instanceof GuidedTour t) {
      return OVERHEAD + text(t.tourKey()) + weight(t.steps());
    }
    if (value instanceof TourStep s) {
      return OVERHEAD + text(s.targetKey()) + text(s.title()) + text(s.body());
    }
    if (value instanceof PolicyPage p) {
      return OVERHEAD + text(p.title()) + text(p.bodyHtml());
    }
    if (value instanceof FeaturedJobPick) {
      return 2L * OVERHEAD;
    }
    return OVERHEAD + text(String.valueOf(value));
  }

  private static long strings(Collection<String> values) {
    long w = 0;
    for (String v : values) {
      w += OVERHEAD + text(v);
    }
    return w;
  }

  private static long text(String s) {
    return s == null ? 0 : 2L * s.length();
  }
}
