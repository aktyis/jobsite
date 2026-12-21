package org.jobsite.content.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development / Phase 1 {@link ContentReader} (Foundations §7.3 stub, Q-BC06-PL-02): bilingual seed
 * content as Strapi-shaped JSON under {@code classpath:content-fixtures/<plural>.json}, mapped with
 * the same {@link StrapiMapper} as the real adapter and queried in memory like a CMS. A missing
 * fixture file is logged once at WARN when the reader is built (code review B-1).
 */
public final class FixtureContentReader implements ContentReader {

  private static final Logger LOG = LoggerFactory.getLogger(FixtureContentReader.class);
  static final String ROOT = "content-fixtures/";

  private final List<NewsArticle> news;
  private final List<HelpArticle> help;
  private final List<ContextHelp> contextHelp;
  private final List<GuidedTour> tours;
  private final List<PolicyPage> policyPages;
  private final List<FeaturedJobPick> picks;

  public FixtureContentReader(ObjectMapper json) {
    this(json, ROOT);
  }

  FixtureContentReader(ObjectMapper json, String root) {
    this.news = load(json, root, "news-articles", StrapiMapper::news);
    this.help = load(json, root, "help-articles", StrapiMapper::help);
    this.contextHelp = load(json, root, "context-helps", StrapiMapper::contextHelp);
    this.tours = load(json, root, "guided-tours", StrapiMapper::tour);
    this.policyPages = load(json, root, "policy-pages", StrapiMapper::policyPage);
    this.picks = load(json, root, "featured-job-postings", StrapiMapper::pick);
  }

  private static <T> List<T> load(
      ObjectMapper json, String root, String plural, Function<JsonNode, Optional<T>> mapper) {
    String resource = root + plural + ".json";
    try (InputStream in =
        FixtureContentReader.class.getClassLoader().getResourceAsStream(resource)) {
      if (in == null) {
        LOG.warn("Content fixture {} is missing: the stub serves no {}", resource, plural);
        return List.of();
      }
      List<T> out = new ArrayList<>();
      json.readTree(in).path("data").forEach(e -> mapper.apply(e).ifPresent(out::add));
      return List.copyOf(out);
    } catch (IOException e) {
      throw new UncheckedIOException("cannot read " + resource, e);
    }
  }

  private static boolean contains(String text, String q) {
    return text != null && text.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT));
  }

  private static <T> ContentPage<T> page(List<T> all, int page, int size) {
    int from = (int) Math.min((long) page * size, all.size());
    int to = Math.min(from + size, all.size());
    return new ContentPage<>(all.subList(from, to), page, size, all.size());
  }

  private List<NewsArticle> newest(Predicate<NewsArticle> p) {
    return news.stream()
        .filter(p)
        .sorted(
            Comparator.comparing(
                NewsArticle::publishedAt, Comparator.nullsLast(Comparator.reverseOrder())))
        .toList();
  }

  @Override
  public ContentPage<NewsArticle> searchNews(NewsSearchCriteria c) {
    Predicate<NewsArticle> p = n -> n.language() == c.lang();
    if (c.q() != null && !c.q().isBlank()) {
      p =
          p.and(n ->
              contains(n.title(), c.q())
                  || contains(n.summary(), c.q())
                  || contains(n.bodyHtml(), c.q()));
    }
    if (c.category() != null) {
      p = p.and(n -> n.categories().contains(c.category()));
    }
    if (c.tag() != null) {
      p = p.and(n -> n.tags().contains(c.tag()));
    }
    if (c.from() != null) {
      p =
          p.and(n ->
              n.publishedAt() != null
                  && !n.publishedAt().atZone(ZoneOffset.UTC).toLocalDate().isBefore(c.from()));
    }
    if (c.to() != null) {
      p =
          p.and(n ->
              n.publishedAt() != null
                  && !n.publishedAt().atZone(ZoneOffset.UTC).toLocalDate().isAfter(c.to()));
    }
    if (c.kind() != null) {
      p = p.and(n -> n.kind() == c.kind());
    }
    return page(newest(p), c.page(), c.size());
  }

  @Override
  public Optional<NewsArticle> findNews(ContentRef ref, Language language) {
    return news.stream().filter(n -> n.ref().equals(ref) && n.language() == language).findFirst();
  }

  @Override
  public Optional<NewsArticle> findNewsBySlug(String slug, Language language) {
    return news.stream().filter(n -> slug.equals(n.slug()) && n.language() == language).findFirst();
  }

  @Override
  public List<NewsArticle> latestNews(Optional<ArticleKind> kind, Language language, int limit) {
    return newest(n -> n.language() == language && (kind.isEmpty() || n.kind() == kind.get()))
        .stream()
        .limit(Math.max(0, limit))
        .toList();
  }

  @Override
  public List<NewsArticle> newsForAudience(Audience audience, Language language, int limit) {
    return newest(n -> n.language() == language).stream().limit(Math.max(0, limit)).toList();
  }

  @Override
  public ContentPage<HelpArticle> searchHelp(HelpSearchCriteria c) {
    Predicate<HelpArticle> p = h -> h.language() == c.lang();
    if (c.q() != null && !c.q().isBlank()) {
      p = p.and(h -> contains(h.title(), c.q()) || contains(h.bodyHtml(), c.q()));
    }
    if (c.topic() != null) {
      p = p.and(h -> c.topic().equals(h.topic()));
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
    List<HelpArticle> all =
        help.stream()
            .filter(p)
            .sorted(
                Comparator.comparing(
                    HelpArticle::slug, Comparator.nullsLast(Comparator.naturalOrder())))
            .toList();
    return page(all, c.page(), c.size());
  }

  @Override
  public Optional<HelpArticle> findHelp(ContentRef ref, Language language) {
    return help.stream().filter(h -> h.ref().equals(ref) && h.language() == language).findFirst();
  }

  @Override
  public Optional<HelpArticle> findHelpBySlug(String slug, Language language) {
    return help.stream().filter(h -> slug.equals(h.slug()) && h.language() == language).findFirst();
  }

  @Override
  public Optional<ContextHelp> findContextHelp(
      String pageKey, Optional<String> fieldKey, Language language) {
    String wanted = fieldKey.orElse(null);
    return contextHelp.stream()
        .filter(h -> pageKey.equals(h.pageKey()) && h.language() == language)
        .filter(h -> Objects.equals(wanted, h.fieldKey()))
        .findFirst();
  }

  @Override
  public List<GuidedTour> guidedTours(AudienceRole role, Language language) {
    return tours.stream().filter(t -> t.language() == language).toList();
  }

  @Override
  public Optional<PolicyPage> findPolicyPage(PolicyPageKey key, Language language) {
    return policyPages.stream().filter(p -> p.key() == key && p.language() == language).findFirst();
  }

  @Override
  public List<FeaturedJobPick> featuredJobPicks() {
    return picks;
  }
}
