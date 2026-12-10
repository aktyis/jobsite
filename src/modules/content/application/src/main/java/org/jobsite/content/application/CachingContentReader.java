package org.jobsite.content.application;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.query.ContentSourceUnavailableException;
import org.jobsite.content.domain.model.ArticleKind;
import org.jobsite.content.domain.model.Audience;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.ContextHelp;
import org.jobsite.content.domain.model.FeaturedJobPick;
import org.jobsite.content.domain.model.GuidedTour;
import org.jobsite.content.domain.model.HelpArticle;
import org.jobsite.content.domain.model.HelpSearchCriteria;
import org.jobsite.content.domain.model.NewsArticle;
import org.jobsite.content.domain.model.NewsSearchCriteria;
import org.jobsite.content.domain.model.PolicyPage;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.jobsite.content.domain.port.ContentReader;

/**
 * The cached read path (package §7 ContentCache, INV-10, AC-BC06-09): a value younger than the TTL
 * is served from the store; otherwise the CMS is asked. When the CMS fails, a cached value up to
 * the max-stale age is served; without one, {@link ContentSourceUnavailableException}.
 */
final class CachingContentReader implements ContentReader {

  private static final Logger LOG = System.getLogger(CachingContentReader.class.getName());

  private final ContentReader delegate;
  private final ContentCache cache;
  private final Clock clock;
  private final Duration ttl;
  private final Duration maxStale;

  CachingContentReader(
      ContentReader delegate, ContentCache cache, Clock clock, Duration ttl, Duration maxStale) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.cache = Objects.requireNonNull(cache, "cache");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ttl = Objects.requireNonNull(ttl, "ttl");
    this.maxStale = Objects.requireNonNull(maxStale, "maxStale");
  }

  @SuppressWarnings("unchecked")
  <T> T load(String key, Supplier<T> loader) {
    Instant now = clock.instant();
    Optional<ContentCache.Entry> cached = cache.get(key);
    if (cached.isPresent() && age(cached.get(), now).compareTo(ttl) < 0) {
      return (T) cached.get().value();
    }
    T value;
    try {
      value = Objects.requireNonNull(loader.get(), "CMS adapter returned null");
    } catch (RuntimeException e) {
      if (cached.isPresent() && age(cached.get(), now).compareTo(maxStale) <= 0) {
        LOG.log(Level.WARNING, "CMS unavailable, serving stale content for {0}", key);
        return (T) cached.get().value();
      }
      LOG.log(Level.WARNING, "CMS unavailable and no usable cached value for {0}", key);
      throw new ContentSourceUnavailableException(e);
    }
    cache.put(key, new ContentCache.Entry(value, now));
    return value;
  }

  private static Duration age(ContentCache.Entry entry, Instant now) {
    return Duration.between(entry.loadedAt(), now);
  }

  private static String k(Object... parts) {
    StringBuilder sb = new StringBuilder("content");
    for (Object p : parts) {
      sb.append('|').append(p);
    }
    return sb.toString();
  }

  @Override
  public ContentPage<NewsArticle> searchNews(NewsSearchCriteria c) {
    return load(k("searchNews", c), () -> delegate.searchNews(c));
  }

  @Override
  public Optional<NewsArticle> findNews(ContentRef ref, Language language) {
    return load(k("findNews", ref, language), () -> delegate.findNews(ref, language));
  }

  @Override
  public Optional<NewsArticle> findNewsBySlug(String slug, Language language) {
    return load(k("findNewsBySlug", slug, language), () -> delegate.findNewsBySlug(slug, language));
  }

  @Override
  public List<NewsArticle> latestNews(Optional<ArticleKind> kind, Language language, int limit) {
    return load(
        k("latestNews", kind.map(Enum::name).orElse("*"), language, limit),
        () -> delegate.latestNews(kind, language, limit));
  }

  @Override
  public List<NewsArticle> newsForAudience(Audience audience, Language language, int limit) {
    return load(
        k("newsForAudience", audience, language, limit),
        () -> delegate.newsForAudience(audience, language, limit));
  }

  @Override
  public ContentPage<HelpArticle> searchHelp(HelpSearchCriteria c) {
    return load(k("searchHelp", c), () -> delegate.searchHelp(c));
  }

  @Override
  public Optional<HelpArticle> findHelp(ContentRef ref, Language language) {
    return load(k("findHelp", ref, language), () -> delegate.findHelp(ref, language));
  }

  @Override
  public Optional<HelpArticle> findHelpBySlug(String slug, Language language) {
    return load(k("findHelpBySlug", slug, language), () -> delegate.findHelpBySlug(slug, language));
  }

  @Override
  public Optional<ContextHelp> findContextHelp(
      String pageKey, Optional<String> fieldKey, Language language) {
    return load(
        k("findContextHelp", pageKey, fieldKey.orElse("*"), language),
        () -> delegate.findContextHelp(pageKey, fieldKey, language));
  }

  @Override
  public List<GuidedTour> guidedTours(AudienceRole role, Language language) {
    return load(k("guidedTours", role, language), () -> delegate.guidedTours(role, language));
  }

  @Override
  public Optional<PolicyPage> findPolicyPage(PolicyPageKey key, Language language) {
    return load(k("findPolicyPage", key, language), () -> delegate.findPolicyPage(key, language));
  }

  @Override
  public List<FeaturedJobPick> featuredJobPicks() {
    return load(k("featuredJobPicks"), delegate::featuredJobPicks);
  }
}
