package org.jobsite.content.acceptance.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.jobsite.buildingblocks.sharedkernel.Language;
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
 * Code-built stand-in for the external headless CMS (Q-BC06-PL-05), behaving like a
 * <b>misconfigured</b> CMS query: it never filters by publication status or the retired flag, so
 * drafts, unpublished and retired items reach the application, which must re-apply
 * ContentVisibilityPolicy (INV-01, slice plan rule 4).
 *
 * <p>What the fake does filter, like a CMS query: language (exact version only; a missing version
 * is absent, so the application applies LanguageFallbackPolicy), slug / ref / key / page key +
 * field key (exact; no page-level fallback), news kind, and the search criteria (keyword in title,
 * summary and body, case-insensitive; category; tag; inclusive UTC date range; help topic, role =
 * role or ALL, kind), with paging over the matches.
 *
 * <p>What it deliberately leaves to the application (it returns a superset): {@code latestNews} and
 * {@code newsForAudience} ignore {@code limit}; {@code newsForAudience} ignores the audience (all
 * news of that language, newest first: AudienceMatcher / DashboardNewsPolicy are the application's,
 * §7); {@code guidedTours} returns every tour of that language (role + ALL selection is the
 * application's, Q-BC06-PL-13); {@code featuredJobPicks} returns every pick (FeaturedJobsPolicy).
 *
 * <p>Mutable (tests add or replace content) and switchable to failing mode, where every method
 * throws {@link UncheckedIOException} like an unreachable CMS. {@link #calls()} counts reads (only
 * to show that the cache was bypassed; never asserted on a particular method).
 */
public final class InMemoryContentReader implements ContentReader {

  private final List<NewsArticle> news = new CopyOnWriteArrayList<>();
  private final List<HelpArticle> help = new CopyOnWriteArrayList<>();
  private final List<ContextHelp> contextHelp = new CopyOnWriteArrayList<>();
  private final List<GuidedTour> tours = new CopyOnWriteArrayList<>();
  private final List<PolicyPage> policyPages = new CopyOnWriteArrayList<>();
  private final List<FeaturedJobPick> picks = new CopyOnWriteArrayList<>();
  private final AtomicInteger calls = new AtomicInteger();
  private volatile boolean failing;

  // ------------------------------------------------------------------ test controls

  public InMemoryContentReader addNews(NewsArticle article) {
    news.add(article);
    return this;
  }

  public InMemoryContentReader addHelp(HelpArticle article) {
    help.add(article);
    return this;
  }

  public InMemoryContentReader addContextHelp(ContextHelp item) {
    contextHelp.add(item);
    return this;
  }

  public InMemoryContentReader addTour(GuidedTour tour) {
    tours.add(tour);
    return this;
  }

  public InMemoryContentReader addPolicyPage(PolicyPage page) {
    policyPages.add(page);
    return this;
  }

  public InMemoryContentReader addPick(FeaturedJobPick pick) {
    picks.add(pick);
    return this;
  }

  /** Replaces every featured pick (an editor changed the selection in the CMS). */
  public void replacePicks(List<FeaturedJobPick> newPicks) {
    picks.clear();
    picks.addAll(newPicks);
  }

  /** Removes every version of a help article (deleted in the CMS). */
  public void removeHelp(ContentRef ref) {
    help.removeIf(h -> h.ref().equals(ref));
  }

  /** Replaces all language versions of a help article with the given ones (edited in the CMS). */
  public void replaceHelp(ContentRef ref, HelpArticle... versions) {
    removeHelp(ref);
    help.addAll(List.of(versions));
  }

  /** {@code true}: every read throws like an unreachable CMS. */
  public void failing(boolean failing) {
    this.failing = failing;
  }

  /** Number of reads that reached this fake (also counted in failing mode). */
  public int calls() {
    return calls.get();
  }

  // ------------------------------------------------------------------ ContentReader

  @Override
  public ContentPage<NewsArticle> searchNews(NewsSearchCriteria c) {
    enter();
    Predicate<NewsArticle> p = n -> n.language() == c.lang();
    if (hasText(c.q())) {
      String q = norm(c.q());
      p =
          p.and(
              n -> contains(n.title(), q) || contains(n.summary(), q) || contains(n.bodyHtml(), q));
    }
    if (c.category() != null) {
      p = p.and(n -> n.categories().contains(c.category()));
    }
    if (c.tag() != null) {
      p = p.and(n -> n.tags().contains(c.tag()));
    }
    if (c.from() != null) {
      p = p.and(n -> !n.publishedAt().atZone(ZoneOffset.UTC).toLocalDate().isBefore(c.from()));
    }
    if (c.to() != null) {
      p = p.and(n -> !n.publishedAt().atZone(ZoneOffset.UTC).toLocalDate().isAfter(c.to()));
    }
    if (c.kind() != null) {
      p = p.and(n -> n.kind() == c.kind());
    }
    return page(newestFirst(news.stream().filter(p).toList()), c.page(), c.size());
  }

  @Override
  public Optional<NewsArticle> findNews(ContentRef ref, Language language) {
    enter();
    return news.stream().filter(n -> n.ref().equals(ref) && n.language() == language).findFirst();
  }

  @Override
  public Optional<NewsArticle> findNewsBySlug(String slug, Language language) {
    enter();
    return news.stream().filter(n -> n.slug().equals(slug) && n.language() == language).findFirst();
  }

  @Override
  public List<NewsArticle> latestNews(Optional<ArticleKind> kind, Language language, int limit) {
    enter();
    return newestFirst(
        news.stream()
            .filter(n -> n.language() == language)
            .filter(n -> kind.isEmpty() || n.kind() == kind.get())
            .toList());
  }

  @Override
  public List<NewsArticle> newsForAudience(Audience audience, Language language, int limit) {
    enter();
    return newestFirst(news.stream().filter(n -> n.language() == language).toList());
  }

  @Override
  public ContentPage<HelpArticle> searchHelp(HelpSearchCriteria c) {
    enter();
    Predicate<HelpArticle> p = h -> h.language() == c.lang();
    if (hasText(c.q())) {
      String q = norm(c.q());
      p = p.and(h -> contains(h.title(), q) || contains(h.bodyHtml(), q));
    }
    if (c.topic() != null) {
      p = p.and(h -> h.topic().equals(c.topic()));
    }
    if (c.role() != null) {
      p =
          p.and(h ->
              h.audienceRoles().isEmpty()
                  || h.audienceRoles().contains(c.role())
                  || h.audienceRoles().contains(AudienceRole.ALL));
    }
    if (c.kind() != null) {
      p = p.and(h -> h.kind() == c.kind());
    }
    List<HelpArticle> matches =
        help.stream().filter(p).sorted(Comparator.comparing(HelpArticle::slug)).toList();
    return page(matches, c.page(), c.size());
  }

  @Override
  public Optional<HelpArticle> findHelp(ContentRef ref, Language language) {
    enter();
    return help.stream().filter(h -> h.ref().equals(ref) && h.language() == language).findFirst();
  }

  @Override
  public Optional<HelpArticle> findHelpBySlug(String slug, Language language) {
    enter();
    return help.stream().filter(h -> h.slug().equals(slug) && h.language() == language).findFirst();
  }

  @Override
  public Optional<ContextHelp> findContextHelp(
      String pageKey, Optional<String> fieldKey, Language language) {
    enter();
    return contextHelp.stream()
        .filter(h -> h.pageKey().equals(pageKey) && h.language() == language)
        .filter(h -> fieldKey.map(f -> f.equals(h.fieldKey())).orElse(h.fieldKey() == null))
        .findFirst();
  }

  @Override
  public List<GuidedTour> guidedTours(AudienceRole role, Language language) {
    enter();
    return tours.stream().filter(t -> t.language() == language).toList();
  }

  @Override
  public Optional<PolicyPage> findPolicyPage(PolicyPageKey key, Language language) {
    enter();
    return policyPages.stream().filter(p -> p.key() == key && p.language() == language).findFirst();
  }

  @Override
  public List<FeaturedJobPick> featuredJobPicks() {
    enter();
    return List.copyOf(picks);
  }

  // ------------------------------------------------------------------ helpers

  private void enter() {
    calls.incrementAndGet();
    if (failing) {
      throw new UncheckedIOException(new IOException("CMS unreachable (test double)"));
    }
  }

  private static boolean hasText(String s) {
    return s != null && !s.isBlank();
  }

  private static String norm(String s) {
    return s.strip().toLowerCase(Locale.ROOT);
  }

  private static boolean contains(String text, String normalizedQuery) {
    return text != null && text.toLowerCase(Locale.ROOT).contains(normalizedQuery);
  }

  private static List<NewsArticle> newestFirst(List<NewsArticle> list) {
    List<NewsArticle> sorted = new ArrayList<>(list);
    sorted.sort(Comparator.comparing(NewsArticle::publishedAt).reversed());
    return sorted;
  }

  private static <T> ContentPage<T> page(List<T> matches, int page, int size) {
    int from = (int) Math.min((long) page * size, matches.size());
    int to = Math.min(from + size, matches.size());
    return new ContentPage<>(matches.subList(from, to), page, size, matches.size());
  }
}
