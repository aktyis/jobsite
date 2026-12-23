package org.jobsite.content.api;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.PublicEndpoint;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.api.dto.HelpFeedbackRequest;
import org.jobsite.content.api.dto.HelpFeedbackResponse;
import org.jobsite.content.application.command.HelpArticleVerifier;
import org.jobsite.content.application.command.SubmitHelpFeedbackCommand;
import org.jobsite.content.application.query.GetContextHelp;
import org.jobsite.content.application.query.GetGuidedTours;
import org.jobsite.content.application.query.GetHelpArticle;
import org.jobsite.content.application.query.GetPolicyPage;
import org.jobsite.content.application.query.SearchHelp;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * BC-06 public help endpoints (package §12): help center, guest feedback, context help, guided
 * tours and policy pages.
 */
@RestController
@RequestMapping("/api/v1/")
public class HelpController {

  private final QueryBus queries;
  private final CommandBus commands;
  private final HelpArticleVerifier helpArticles;

  public HelpController(QueryBus queries, CommandBus commands, HelpArticleVerifier helpArticles) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.commands = Objects.requireNonNull(commands, "commands");
    this.helpArticles = Objects.requireNonNull(helpArticles, "helpArticles");
  }

  private static HelpKind helpKind(String kind) {
    if (kind == null || kind.isBlank()) {
      return null;
    }
    HelpKind parsed = ContentApiMapper.helpKind(kind);
    if (parsed == null) {
      throw ContentResponses.invalid("unknown kind");
    }
    return parsed;
  }

  @GetMapping("/help-articles")
  @PublicEndpoint
  public ResponseEntity<?> search(
      @RequestParam(name = "q", required = false) String q,
      @RequestParam(name = "topic", required = false) String topic,
      @RequestParam(name = "role", required = false) String role,
      @RequestParam(name = "kind", required = false) String kind,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    return ContentResponses.publicOk(
        queries.ask(
            new SearchHelp(
                q,
                topic == null || topic.isBlank() ? null : topic.strip(),
                ContentResponses.enumParam(AudienceRole.class, role, "role"),
                helpKind(kind),
                ContentResponses.language(lang, accept),
                page,
                size)),
        ContentApiMapper::helpPage);
  }

  @GetMapping("/help-articles/{refOrSlug}")
  @PublicEndpoint
  public ResponseEntity<?> article(
      @PathVariable("refOrSlug") String refOrSlug,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    return ContentResponses.publicOk(
        queries.ask(new GetHelpArticle(refOrSlug, ContentResponses.language(lang, accept))),
        ContentApiMapper::helpArticle);
  }

  @PostMapping("/help-articles/{ref}/feedback")
  @PublicEndpoint
  public ResponseEntity<?> feedback(
      @PathVariable("ref") String ref, @RequestBody(required = false) HelpFeedbackRequest body) {
    if (body == null || body.helpful() == null) {
      throw ContentResponses.invalid("helpful is required");
    }
    Language commentLanguage = null;
    if (body.commentLanguage() != null && !body.commentLanguage().isBlank()) {
      Result<Language> parsed = Language.of(body.commentLanguage().strip());
      if (parsed.isFailure()) {
        throw ContentResponses.invalid("commentLanguage must be ar or en");
      }
      commentLanguage = parsed.value();
    }
    // resolve the article (CMS, cached) before the write transaction opens (arch review S-1)
    ContentResponses.value(helpArticles.verify(ref, commentLanguage));
    HelpFeedbackId id =
        ContentResponses.value(
            commands.send(
                new SubmitHelpFeedbackCommand(
                    ref, body.helpful(), body.comment(), commentLanguage)));
    return ResponseEntity.status(HttpStatus.CREATED).body(new HelpFeedbackResponse(id.value()));
  }

  @GetMapping("/context-help")
  @PublicEndpoint
  public ResponseEntity<?> contextHelp(
      @RequestParam(name = "pageKey", required = false) String pageKey,
      @RequestParam(name = "fieldKey", required = false) String fieldKey,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    return ContentResponses.publicOk(
        queries.ask(new GetContextHelp(pageKey, fieldKey, ContentResponses.language(lang, accept))),
        x -> x);
  }

  @GetMapping("/guided-tours")
  @PublicEndpoint
  public ResponseEntity<?> guidedTours(
      @RequestParam(name = "role", required = false) String role,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    return ContentResponses.publicOk(
        queries.ask(
            new GetGuidedTours(
                ContentResponses.enumParam(AudienceRole.class, role, "role"),
                ContentResponses.language(lang, accept))),
        x -> x);
  }

  @GetMapping("/policy-pages/{key}")
  @PublicEndpoint
  public ResponseEntity<?> policyPage(
      @PathVariable("key") String key,
      @RequestParam(name = "lang", required = false) String lang,
      @RequestHeader(name = HttpHeaders.ACCEPT_LANGUAGE, required = false) String accept) {
    PolicyPageKey pageKey = ContentApiMapper.policyPageKey(key);
    if (pageKey == null) {
      return ResultResponses.ok(Result.failure(ContentErrors.notFound()), x -> x);
    }
    return ContentResponses.publicOk(
        queries.ask(new GetPolicyPage(pageKey, ContentResponses.language(lang, accept))),
        ContentApiMapper::policyPage);
  }
}
