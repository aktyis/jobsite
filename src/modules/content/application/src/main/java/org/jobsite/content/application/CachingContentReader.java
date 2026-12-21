package org.jobsite.content.application;

import java.lang.System.Logger;
import java.lang.System.Logger.Level;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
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
 * The cached read path (package §7 ContentCache, INV-10, AC-BC06-09).
 *
 * <ul>
 *   <li>A value younger than the TTL is served from the store; otherwise the CMS is asked.
 *   <li>When the CMS fails, a cached value up to the max-stale age is served and the CMS is not
 *       asked again for that key until one TTL later (back-off, so an outage does not make every
 *       request wait for the CMS timeout); without such a value, {@link
 *       ContentSourceUnavailableException}.
 *   <li>Concurrent misses of one key share a single CMS call (single flight).
 *   <li>A load that started before {@link #evictAll()} does not write its (older) value back.
 *   <li>List and search results are cached without bodies and media (summaries never need them), so
 *       a list entry costs little memory; bodies are cached only by the single-item lookups.
 *   <li>{@code newsForAudience} is keyed by language and size only: adapters return candidates and
 *       the application does the audience matching (INV-04), so guest-chosen sector or governorate
 *       values create no extra entries.
 * </ul>
 */
final class CachingContentReader implements ContentReader {

  private static final Logger LOG = System.getLogger(CachingContentReader.class.getName());

  private final ContentReader delegate;
  private final ContentCache cache;
  private final Clock clock;
  private final Duration ttl;
  private final Duration maxStale;
  private final ConcurrentMap<String, CompletableFuture<Object>> inFlight =
      new ConcurrentHashMap<>();
  private final AtomicLong generation = new AtomicLong();

  CachingContentReader(
      ContentReader delegate, ContentCache cache, Clock clock, Duration ttl, Duration maxStale) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.cache = Objects.requireNonNull(cache, "cache");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ttl = Objects.requireNonNull(ttl, "ttl");
    this.maxStale = Objects.requireNonNull(maxStale, "maxStale");
  }

  /** Evicts every entry; loads already running do not write their values back. */
  void evictAll() {
    generation.incrementAndGet();
    cache.evictAll();
  }

  @SuppressWarnings("unchecked")
  <T> T load(String operation, String key, Supplier<T> loader) {
    Instant now = clock.instant();
    Optional<ContentCache.Entry> cached = cache.get(key);
    if (cached.isPresent() && servable(cached.get(), now)) {
      return (T) cached.get().value();
    }
    CompletableFuture<Object> mine = new CompletableFuture<>();
    CompletableFuture<Object> running = inFlight.putIfAbsent(key, mine);
    if (running != null) {
      try {
        return (T) running.join();
      } catch (CompletionException e) {
        return (T) stale(operation, key, cached, now, e.getCause());
      }
    }
    long gen = generation.get();
    try {
      T value;
      try {
        value = Objects.requireNonNull(loader.get(), "CMS adapter returned null");
      } catch (RuntimeException e) {
        mine.completeExceptionally(e);
        return (T) stale(operation, key, cached, now, e);
      }
      if (generation.get() == gen) {
        cache.put(key, new ContentCache.Entry(value, now));
      }
      mine.complete(value);
      return value;
    } finally {
      // an Error (or anything else not handled above) must not leave waiters hanging (R-1)
      if (!mine.isDone()) {
        mine.completeExceptionally(new IllegalStateException("content load aborted: " + operation));
      }
      inFlight.remove(key, mine);
    }
  }

  private boolean servable(ContentCache.Entry entry, Instant now) {
    if (age(entry, now).compareTo(ttl) < 0) {
      return true;
    }
    return entry.retryAfter() != null
        && now.isBefore(entry.retryAfter())
        && age(entry, now).compareTo(maxStale) <= 0;
  }

  private Object stale(
      String operation,
      String key,
      Optional<ContentCache.Entry> cached,
      Instant now,
      Throwable cause) {
    if (cached.isPresent() && age(cached.get(), now).compareTo(maxStale) <= 0) {
      LOG.log(Level.WARNING, "CMS unavailable, serving stale content for {0}", operation);
      ContentCache.Entry entry = cached.get();
      cache.put(key, new ContentCache.Entry(entry.value(), entry.loadedAt(), now.plus(ttl)));
      return entry.value();
    }
    LOG.log(Level.WARNING, "CMS unavailable and no usable cached value for {0}", operation);
    throw new ContentSourceUnavailableException(cause);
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

  /** A list item without body and media (list views are summaries). */
  static NewsArticle withoutBody(NewsArticle a) {
    return new NewsArticle(
        a.ref(),
        a.slug(),
        a.kind(),
        a.language(),
        a.availableLanguages(),
        a.title(),
        a.summary(),
        null,
        a.categories(),
        a.tags(),
        a.audience(),
        List.of(),
        a.status(),
        a.publishedAt(),
        a.updatedAt());
  }

  static HelpArticle withoutBody(HelpArticle a) {
    return new HelpArticle(
        a.ref(),
        a.slug(),
        a.kind(),
        a.topic(),
        a.audienceRoles(),
        a.language(),
        a.availableLanguages(),
        a.title(),
        null,
        List.of(),
        a.status(),
        a.retired(),
        a.lastUpdatedAt());
  }

  private static List<NewsArticle> newsList(List<NewsArticle> items) {
    return items.stream().map(CachingContentReader::withoutBody).toList();
  }

  @Override
  public ContentPage<NewsArticle> searchNews(NewsSearchCriteria c) {
    return load(
        "searchNews",
        k("searchNews", c),
        () -> {
          ContentPage<NewsArticle> p = delegate.searchNews(c);
          return new ContentPage<>(newsList(p.items()), p.page(), p.size(), p.totalItems());
        });
  }

  @Override
  public Optional<NewsArticle> findNews(ContentRef ref, Language language) {
    return load("findNews", k("findNews", ref, language), () -> delegate.findNews(ref, language));
  }

  @Override
  public Optional<NewsArticle> findNewsBySlug(String slug, Language language) {
    return load(
        "findNewsBySlug",
        k("findNewsBySlug", slug, language),
        () -> delegate.findNewsBySlug(slug, language));
  }

  @Override
  public List<NewsArticle> latestNews(Optional<ArticleKind> kind, Language language, int limit) {
    return load(
        "latestNews",
        k("latestNews", kind.map(Enum::name).orElse("*"), language, limit),
        () -> newsList(delegate.latestNews(kind, language, limit)));
  }

  @Override
  public List<NewsArticle> newsForAudience(Audience audience, Language language, int limit) {
    return load(
        "newsForAudience",
        k("newsForAudience", language, limit),
        () -> newsList(delegate.newsForAudience(audience, language, limit)));
  }

  @Override
  public ContentPage<HelpArticle> searchHelp(HelpSearchCriteria c) {
    return load(
        "searchHelp",
        k("searchHelp", c),
        () -> {
          ContentPage<HelpArticle> p = delegate.searchHelp(c);
          return new ContentPage<>(
              p.items().stream().map(CachingContentReader::withoutBody).toList(),
              p.page(),
              p.size(),
              p.totalItems());
        });
  }

  @Override
  public Optional<HelpArticle> findHelp(ContentRef ref, Language language) {
    return load("findHelp", k("findHelp", ref, language), () -> delegate.findHelp(ref, language));
  }

  @Override
  public Optional<HelpArticle> findHelpBySlug(String slug, Language language) {
    return load(
        "findHelpBySlug",
        k("findHelpBySlug", slug, language),
        () -> delegate.findHelpBySlug(slug, language));
  }

  @Override
  public Optional<ContextHelp> findContextHelp(
      String pageKey, Optional<String> fieldKey, Language language) {
    return load(
        "findContextHelp",
        k("findContextHelp", pageKey, fieldKey.orElse("*"), language),
        () -> delegate.findContextHelp(pageKey, fieldKey, language));
  }

  @Override
  public List<GuidedTour> guidedTours(AudienceRole role, Language language) {
    return load(
        "guidedTours",
        k("guidedTours", role, language),
        () -> delegate.guidedTours(role, language));
  }

  @Override
  public Optional<PolicyPage> findPolicyPage(PolicyPageKey key, Language language) {
    return load(
        "findPolicyPage",
        k("findPolicyPage", key, language),
        () -> delegate.findPolicyPage(key, language));
  }

  @Override
  public List<FeaturedJobPick> featuredJobPicks() {
    return load("featuredJobPicks", k("featuredJobPicks"), delegate::featuredJobPicks);
  }
}
