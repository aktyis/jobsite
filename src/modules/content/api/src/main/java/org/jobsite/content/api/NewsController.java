package org.jobsite.content.api;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.content.application.query.GetDashboardNews;
import org.jobsite.content.application.query.GetLatestNews;
import org.jobsite.content.application.query.GetNewsArticle;
import org.jobsite.content.application.query.SearchNews;
import org.jobsite.content.contracts.api.ArticleKind;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** BC-06 news endpoints (package §12): public archive, detail and latest; dashboard news. */
@RestController
@RequestMapping("/api/v1/")
public class NewsController {

  private final QueryBus queries;
  private final CurrentUser currentUser;

  public NewsController(QueryBus queries, CurrentUser currentUser) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/news-articles")
  @PublicEndpoint
  public ResponseEntity<?> search(
      @RequestParam(name = "q", required = false) String q,
      @RequestParam(name = "category", required = false) String category,
      @RequestParam(name = "tag", required = false) String tag,
      @RequestParam(name = "from", required = false) String from,
      @RequestParam(name = "to", required = false) String to,
      @RequestParam(name = "kind", required = false) String kind,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    return ContentResponses.publicOk(
        queries.ask(
            new SearchNews(
                q,
                blankToNull(category),
                blankToNull(tag),
                date(from),
                date(to),
                ContentResponses.enumParam(ArticleKind.class, kind, "kind"),
                ContentResponses.language(lang, accept),
                page,
                size)),
        x -> x);
  }

  @GetMapping("/news-articles/latest")
  @PublicEndpoint
  public ResponseEntity<?> latest(
      @RequestParam(name = "kind", required = false) String kind,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestParam(name = "limit", defaultValue = "5") int limit,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    return ContentResponses.publicOk(
        queries.ask(
            new GetLatestNews(
                ContentResponses.enumParam(ArticleKind.class, kind, "kind"),
                ContentResponses.language(lang, accept),
                limit)),
        x -> x);
  }

  @GetMapping("/news-articles/{slug}")
  @PublicEndpoint
  public ResponseEntity<?> article(
      @PathVariable("slug") String slug,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    return ContentResponses.publicOk(
        queries.ask(new GetNewsArticle(slug, ContentResponses.language(lang, accept))),
        ContentApiMapper::newsArticle);
  }

  @GetMapping("/dashboard-news")
  @PreAuthorize("hasAnyRole('JOB_SEEKER','EMPLOYER_OWNER','EMPLOYER_RECRUITER')")
  public ResponseEntity<?> dashboard(
      @RequestParam(name = "sector", required = false) String sector,
      @RequestParam(name = "governorate", required = false) String governorate,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestParam(name = "limit", defaultValue = "10") int limit,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    return ResultResponses.ok(
        queries.ask(
            new GetDashboardNews(
                currentUser.actor(),
                sector,
                governorate,
                ContentResponses.language(lang, accept),
                limit)),
        x -> x);
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static LocalDate date(String value) {
    if (value == null || value.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(value.strip());
    } catch (DateTimeParseException e) {
      throw ContentResponses.invalid("dates must be yyyy-MM-dd");
    }
  }
}
