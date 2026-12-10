package org.jobsite.content.integration.support;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.WireMockServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * WireMock stand-in for the external headless CMS in the Strapi v4 REST shape (Q-BC06-PL-16):
 * {@code GET {base}/api/<plural>?locale=..} returns {@code {data: [{id, attributes}], meta:
 * {pagination}}}, {@code GET {base}/api/<plural>/<id>} returns {@code {data: {id, attributes}}} or
 * 404. The data comes from the recorded files under {@code src/test/resources/cms/}.
 *
 * <p>Like a misconfigured CMS (plan rule 4) the stubs ignore {@code publicationState} and every
 * filter except: {@code locale} (exact; {@code all} returns every locale), a filter whose value is
 * a known slug or id (any Strapi filter syntax, encoded or not: only those entries), and a slug /
 * id filter with an unknown value (empty {@code data}). Lists therefore contain drafts ({@code
 * publishedAt = null}) and retired items, and audience / kind / keyword filtering is the
 * application's safety net. Non-localized types (featured picks) ignore the query entirely.
 */
public final class CmsStubs {

  public static final String NEWS = "news-articles";
  public static final String HELP = "help-articles";
  public static final String FEATURED = "featured-job-postings";

  private static final ObjectMapper JSON = new ObjectMapper();

  private final WireMockServer server;

  public CmsStubs(WireMockServer server) {
    this.server = server;
  }

  /** Resets WireMock and registers the default data set. */
  public void defaults() {
    server.resetAll();
    localized(NEWS, "cms/news-articles.json");
    localized(HELP, "cms/help-articles.json");
    plain(FEATURED, "cms/featured-job-postings.json");
  }

  /** Registers a localized collection (later registrations win over earlier ones). */
  public void localized(String plural, String resource) {
    List<JsonNode> entries = entries(resource);
    String path = "/api/" + plural;
    Set<String> locales = new LinkedHashSet<>();
    entries.forEach(e -> locales.add(e.path("attributes").path("locale").asText()));

    // generic lists per locale (priority 10), and locale=all
    for (String locale : locales) {
      server.stubFor(
          get(urlPathEqualTo(path))
              .withQueryParam("locale", equalTo(locale))
              .atPriority(10)
              .willReturn(json(200, page(filter(entries, e -> locale.equals(localeOf(e)))))));
    }
    server.stubFor(
        get(urlPathEqualTo(path))
            .withQueryParam("locale", equalTo("all"))
            .atPriority(10)
            .willReturn(json(200, page(entries))));

    // unknown slug / id filter -> empty list (priority 4)
    server.stubFor(
        get(urlMatching("(?i)" + Pattern.quote(path) + "\\?(?=.*slug[^=&]*=).*"))
            .atPriority(4)
            .willReturn(json(200, page(List.of()))));
    server.stubFor(
        get(urlMatching("(?i)" + Pattern.quote(path) + "\\?(?=.*(\\[|%5B)id(\\]|%5D)[^=&]*=).*"))
            .atPriority(4)
            .willReturn(json(200, page(List.of()))));
    // unknown id path -> 404 (priority 5)
    server.stubFor(
        get(urlPathMatching(Pattern.quote(path) + "/[0-9]+"))
            .atPriority(5)
            .willReturn(
                json(
                    404,
                    "{\"data\":null,\"error\":{\"status\":404,\"name\":\"NotFoundError\","
                        + "\"message\":\"Not Found\",\"details\":{}}}")));

    for (JsonNode e : entries) {
      String id = e.path("id").asText();
      String slug = e.path("attributes").path("slug").asText();
      String locale = localeOf(e);
      // findOne by id (priority 1)
      server.stubFor(
          get(urlPathEqualTo(path + "/" + id)).atPriority(1).willReturn(json(200, single(e))));
      // id filter, any syntax (priority 2)
      server.stubFor(
          get(urlMatching(
                  "(?i)"
                      + Pattern.quote(path)
                      + "\\?(?=.*(\\[|%5B)id(\\]|%5D)[^=&]*="
                      + id
                      + "(&|$)).*"))
              .atPriority(2)
              .willReturn(json(200, page(List.of(e)))));
      // slug filter in this locale (priority 2); locale=all -> every version of the slug
      server.stubFor(
          get(urlMatching(
                  "(?i)"
                      + Pattern.quote(path)
                      + "\\?(?=(.*&)?locale="
                      + locale
                      + "(&|$))"
                      + "(?=.*slug[^=&]*="
                      + Pattern.quote(slug)
                      + "(&|$)).*"))
              .atPriority(2)
              .willReturn(
                  json(
                      200,
                      page(
                          filter(
                              entries,
                              x ->
                                  slug.equals(x.path("attributes").path("slug").asText())
                                      && locale.equals(localeOf(x)))))));
      server.stubFor(
          get(urlMatching(
                  "(?i)"
                      + Pattern.quote(path)
                      + "\\?(?=(.*&)?locale=all(&|$))"
                      + "(?=.*slug[^=&]*="
                      + Pattern.quote(slug)
                      + "(&|$)).*"))
              .atPriority(2)
              .willReturn(
                  json(
                      200,
                      page(
                          filter(
                              entries,
                              x -> slug.equals(x.path("attributes").path("slug").asText()))))));
    }
  }

  /** Registers a non-localized collection: every request to the path returns every entry. */
  public void plain(String plural, String resource) {
    server.stubFor(
        get(urlPathEqualTo("/api/" + plural))
            .atPriority(10)
            .willReturn(json(200, page(entries(resource)))));
  }

  /** Every request to {@code /api/<plural>...} is answered after {@code delayMillis}. */
  public void delayed(String plural, String resource, int delayMillis) {
    server.stubFor(
        get(urlPathMatching("/api/" + Pattern.quote(plural) + "(/.*)?"))
            .atPriority(1)
            .willReturn(json(200, page(entries(resource))).withFixedDelay(delayMillis)));
  }

  /** Every request to {@code /api/<plural>...} fails with HTTP 500 (CMS down). */
  public void down(String plural) {
    server.stubFor(
        get(urlPathMatching("/api/" + Pattern.quote(plural) + "(/.*)?"))
            .atPriority(1)
            .willReturn(aResponse().withStatus(500).withBody("CMS down")));
  }

  // ------------------------------------------------------------------ helpers

  private static String localeOf(JsonNode entry) {
    return entry.path("attributes").path("locale").asText();
  }

  private static List<JsonNode> entries(String resource) {
    try (InputStream in = CmsStubs.class.getClassLoader().getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("missing test resource " + resource);
      }
      List<JsonNode> list = new ArrayList<>();
      JSON.readTree(in).path("data").forEach(list::add);
      return list;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static List<JsonNode> filter(List<JsonNode> entries, Predicate<JsonNode> p) {
    return entries.stream().filter(p).toList();
  }

  private static String page(List<JsonNode> entries) {
    ObjectNode root = JSON.createObjectNode();
    ArrayNode data = root.putArray("data");
    entries.forEach(data::add);
    ObjectNode pagination = root.putObject("meta").putObject("pagination");
    pagination.put("page", 1).put("pageSize", 100).put("pageCount", 1).put("total", entries.size());
    return root.toString();
  }

  private static String single(JsonNode entry) {
    ObjectNode root = JSON.createObjectNode();
    root.set("data", entry);
    root.putObject("meta");
    return root.toString();
  }

  private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder json(
      int status, String body) {
    return aResponse()
        .withStatus(status)
        .withHeader("Content-Type", "application/json; charset=utf-8")
        .withBody(body);
  }
}
