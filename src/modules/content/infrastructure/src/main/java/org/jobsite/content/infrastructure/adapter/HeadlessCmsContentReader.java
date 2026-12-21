package org.jobsite.content.infrastructure.adapter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.InputStream;
import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * {@link ContentReader} over the Strapi v4 REST API of the external headless CMS (Q-BC06-PL-16,
 * trace TS-13): {@code GET {base}/api/<plural>} with {@code Authorization: Bearer <token>} and a
 * {@code locale} parameter on localized types. Lists ask for published entries ({@code
 * publicationState=live}); the application still re-applies visibility (INV-01). A findOne 404 is
 * "absent"; any other failure propagates (CMS unavailable).
 */
public final class HeadlessCmsContentReader implements ContentReader {

  static final String NEWS = "news-articles";
  static final String HELP = "help-articles";
  static final String CONTEXT_HELP = "context-helps";
  static final String TOURS = "guided-tours";
  static final String POLICY_PAGES = "policy-pages";
  static final String FEATURED = "featured-job-postings";
  private static final int MAX_PAGE_SIZE = 100;

  /** Largest CMS response body accepted (5 MB). */
  static final int MAX_RESPONSE_BYTES = 5 * 1024 * 1024;

  private final String baseUrl;
  private final RestClient http;
  private final ObjectMapper json;

  public HeadlessCmsContentReader(
      String baseUrl,
      String apiToken,
      Duration connectTimeout,
      Duration readTimeout,
      ObjectMapper json) {
    if (baseUrl == null || baseUrl.isBlank()) {
      throw new IllegalStateException("jobsite.content.cms.base-url is required for cms");
    }
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    this.json = Objects.requireNonNull(json, "json");
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(connectTimeout);
    factory.setReadTimeout(readTimeout);
    RestClient.Builder builder = RestClient.builder().requestFactory(factory);
    if (apiToken != null && !apiToken.isBlank()) {
      builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + apiToken);
    }
    this.http = builder.build();
  }

  // ------------------------------------------------------------------ news

  @Override
  public ContentPage<NewsArticle> searchNews(NewsSearchCriteria c) {
    Query q = list(NEWS, c.lang()).sortNewest().page(c.page(), c.size());
    if (c.q() != null && !c.q().isBlank()) {
      q.param("filters[$or][0][title][$containsi]", c.q())
          .param("filters[$or][1][summary][$containsi]", c.q())
          .param("filters[$or][2][body][$containsi]", c.q());
    }
    if (c.category() != null) {
      q.param("filters[categories][$contains]", c.category());
    }
    if (c.tag() != null) {
      q.param("filters[tags][$contains]", c.tag());
    }
    if (c.from() != null) {
      q.param("filters[publishedAt][$gte]", startOf(c.from()));
    }
    if (c.to() != null) {
      q.param("filters[publishedAt][$lt]", startOf(c.to().plusDays(1)));
    }
    if (c.kind() != null) {
      q.param("filters[kind][$eq]", c.kind().name());
    }
    return page(q, StrapiMapper::news, c.page(), c.size());
  }

  @Override
  public Optional<NewsArticle> findNews(ContentRef ref, Language language) {
    return findOne(NEWS, ref, language, StrapiMapper::news);
  }

  @Override
  public Optional<NewsArticle> findNewsBySlug(String slug, Language language) {
    return entries(list(NEWS, language).param("filters[slug][$eq]", slug)).stream()
        .filter(e -> slug.equals(StrapiMapper.text(StrapiMapper.attrs(e), "slug")))
        .map(StrapiMapper::news)
        .flatMap(Optional::stream)
        .filter(n -> n.language() == language)
        .findFirst();
  }

  @Override
  public List<NewsArticle> latestNews(Optional<ArticleKind> kind, Language language, int limit) {
    Query q = list(NEWS, language).sortNewest().page(0, limit);
    kind.ifPresent(k -> q.param("filters[kind][$eq]", k.name()));
    return map(entries(q), StrapiMapper::news);
  }

  @Override
  public List<NewsArticle> newsForAudience(Audience audience, Language language, int limit) {
    // Audience matching and the general fallback are the application's (INV-04). Known limit
    // (arch review N-8): matching runs on the newest {limit} items of the language, so targeted
    // news older than that cut-off is not considered. Fine at Phase 1 volumes.
    return map(entries(list(NEWS, language).sortNewest().page(0, limit)), StrapiMapper::news);
  }

  // ------------------------------------------------------------------ help

  @Override
  public ContentPage<HelpArticle> searchHelp(HelpSearchCriteria c) {
    Query q = list(HELP, c.lang()).param("sort", "title:asc").page(c.page(), c.size());
    // retired = null counts as not retired; the role and keyword alternatives are separate $and
    // groups so they do not collide (code review S-3)
    q.param("filters[retired][$ne]", "true");
    if (c.q() != null && !c.q().isBlank()) {
      q.param("filters[$and][0][$or][0][title][$containsi]", c.q())
          .param("filters[$and][0][$or][1][body][$containsi]", c.q());
    }
    if (c.topic() != null) {
      q.param("filters[topic][$eq]", c.topic());
    }
    if (c.role() != null) {
      // the role's articles, ALL articles and articles without roles (Q-BC06-PL-10); the
      // application re-applies the same rule
      q.param("filters[$and][1][$or][0][audienceRoles][$containsi]", c.role().name())
          .param("filters[$and][1][$or][1][audienceRoles][$containsi]", AudienceRole.ALL.name())
          .param("filters[$and][1][$or][2][audienceRoles][$null]", "true");
    }
    if (c.kind() != null) {
      q.param("filters[kind][$eq]", c.kind().name());
    }
    return page(q, StrapiMapper::help, c.page(), c.size());
  }

  @Override
  public Optional<HelpArticle> findHelp(ContentRef ref, Language language) {
    return findOne(HELP, ref, language, StrapiMapper::help);
  }

  @Override
  public Optional<HelpArticle> findHelpBySlug(String slug, Language language) {
    return entries(list(HELP, language).param("filters[slug][$eq]", slug)).stream()
        .filter(e -> slug.equals(StrapiMapper.text(StrapiMapper.attrs(e), "slug")))
        .map(StrapiMapper::help)
        .flatMap(Optional::stream)
        .filter(h -> h.language() == language)
        .findFirst();
  }

  // ------------------------------------------------------------------ other types

  @Override
  public Optional<ContextHelp> findContextHelp(
      String pageKey, Optional<String> fieldKey, Language language) {
    Query q = list(CONTEXT_HELP, language).param("filters[pageKey][$eq]", pageKey);
    if (fieldKey.isPresent()) {
      q.param("filters[fieldKey][$eq]", fieldKey.get());
    } else {
      q.param("filters[fieldKey][$null]", "true");
    }
    String wanted = fieldKey.orElse(null);
    return map(entries(q), StrapiMapper::contextHelp).stream()
        .filter(h -> pageKey.equals(h.pageKey()))
        .filter(h -> Objects.equals(wanted, h.fieldKey()))
        .filter(h -> h.language() == language)
        .findFirst();
  }

  @Override
  public List<GuidedTour> guidedTours(AudienceRole role, Language language) {
    Query q =
        list(TOURS, language)
            .param("filters[role][$in][0]", role.name())
            .param("filters[role][$in][1]", AudienceRole.ALL.name());
    return map(entries(q), StrapiMapper::tour).stream()
        .filter(t -> t.language() == language)
        .toList();
  }

  @Override
  public Optional<PolicyPage> findPolicyPage(PolicyPageKey key, Language language) {
    return map(
            entries(list(POLICY_PAGES, language).param("filters[key][$eq]", key.name())),
            StrapiMapper::policyPage)
        .stream()
        .filter(p -> p.key() == key && p.language() == language)
        .findFirst();
  }

  @Override
  public List<FeaturedJobPick> featuredJobPicks() {
    Query q =
        new Query(FEATURED)
            .param("publicationState", "live")
            .param("sort", "displayOrder:asc")
            .param("pagination[pageSize]", Integer.toString(MAX_PAGE_SIZE));
    return map(entries(q), StrapiMapper::pick);
  }

  // ------------------------------------------------------------------ helpers

  private Query list(String plural, Language language) {
    return new Query(plural)
        .param("locale", language.name().toLowerCase(Locale.ROOT))
        .param("publicationState", "live")
        .param("populate", "*");
  }

  private static String startOf(LocalDate day) {
    return day.atStartOfDay().toInstant(ZoneOffset.UTC).toString();
  }

  /** findOne by canonical id, then the localization in the requested language. */
  private <T> Optional<T> findOne(
      String plural, ContentRef ref, Language language, Function<JsonNode, Optional<T>> mapper) {
    if (!ref.value().matches("[0-9]{1,18}")) {
      return Optional.empty();
    }
    Optional<JsonNode> entry = byId(plural, ref.value());
    if (entry.isEmpty()) {
      return Optional.empty();
    }
    if (StrapiMapper.localeOf(entry.get()).orElse(null) == language) {
      return mapper.apply(entry.get());
    }
    for (JsonNode loc : StrapiMapper.localizations(entry.get())) {
      if (StrapiMapper.localeOfLocalization(loc).orElse(null) == language) {
        return byId(plural, Long.toString(loc.path("id").asLong())).flatMap(mapper);
      }
    }
    return Optional.empty();
  }

  private Optional<JsonNode> byId(String plural, String id) {
    try {
      JsonNode root = get(new Query(plural + "/" + id).param("populate", "*").uri(baseUrl));
      JsonNode data = root.path("data");
      return data.isObject() ? Optional.of(data) : Optional.empty();
    } catch (CmsNotFound e) {
      return Optional.empty();
    }
  }

  private List<JsonNode> entries(Query q) {
    JsonNode data = get(q.uri(baseUrl)).path("data");
    List<JsonNode> out = new ArrayList<>();
    if (data.isArray()) {
      data.forEach(out::add);
    }
    return out;
  }

  private <T> ContentPage<T> page(
      Query q, Function<JsonNode, Optional<T>> mapper, int page, int size) {
    JsonNode root = get(q.uri(baseUrl));
    List<JsonNode> data = new ArrayList<>();
    if (root.path("data").isArray()) {
      root.path("data").forEach(data::add);
    }
    long total = root.path("meta").path("pagination").path("total").asLong(data.size());
    return new ContentPage<>(map(data, mapper), page, size, total);
  }

  private static <T> List<T> map(List<JsonNode> entries, Function<JsonNode, Optional<T>> mapper) {
    return entries.stream().map(mapper).flatMap(Optional::stream).toList();
  }

  /**
   * GET returning the parsed body. 404 is {@link CmsNotFound}; any other non-2xx is a failure; a
   * body over {@link #MAX_RESPONSE_BYTES} is refused (code review B-2) and never read whole.
   */
  private JsonNode get(URI uri) {
    return http.get()
        .uri(uri)
        .exchange((request, response) -> {
          int status = response.getStatusCode().value();
          if (status == 404) {
            throw new CmsNotFound();
          }
          if (status < 200 || status > 299) {
            throw new IllegalStateException("CMS answered HTTP " + status);
          }
          try (InputStream in = response.getBody()) {
            byte[] body = in.readNBytes(MAX_RESPONSE_BYTES + 1);
            if (body.length > MAX_RESPONSE_BYTES) {
              throw new IllegalStateException("CMS response larger than 5 MB");
            }
            return body.length == 0 ? json.createObjectNode() : json.readTree(body);
          }
        });
  }

  /** A findOne for an id the CMS does not have. */
  private static final class CmsNotFound extends RuntimeException {
    private static final long serialVersionUID = 1L;

    CmsNotFound() {
      super(null, null, false, false);
    }
  }

  /** A Strapi request: path below {@code /api/} and query parameters. */
  private static final class Query {

    private final String path;
    private final List<String[]> params = new ArrayList<>();

    Query(String path) {
      this.path = path;
    }

    Query param(String name, String value) {
      params.add(new String[] {name, value});
      return this;
    }

    Query sortNewest() {
      return param("sort", "publishedAt:desc");
    }

    Query page(int zeroBasedPage, int size) {
      int s = Math.max(1, Math.min(size, MAX_PAGE_SIZE));
      return param("pagination[page]", Integer.toString(zeroBasedPage + 1))
          .param("pagination[pageSize]", Integer.toString(s));
    }

    URI uri(String base) {
      UriComponentsBuilder b = UriComponentsBuilder.fromUriString(base).path("/api/" + path);
      for (String[] p : params) {
        b.queryParam(p[0], "{v" + params.indexOf(p) + "}");
      }
      Object[] values = params.stream().map(p -> p[1]).toArray();
      return b.encode().buildAndExpand(values).toUri();
    }
  }
}
