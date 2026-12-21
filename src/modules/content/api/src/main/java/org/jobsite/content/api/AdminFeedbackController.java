package org.jobsite.content.api;

import java.util.Objects;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.content.application.query.GetHelpFeedbackSummary;
import org.jobsite.content.application.query.ListHelpFeedbackSummaries;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** BC-06 editor endpoints: help feedback results (INV-08; CONTENT_EDITOR or ADMIN with MFA). */
@RestController
@RequestMapping("/api/v1/admin/")
public class AdminFeedbackController {

  private final QueryBus queries;
  private final CurrentUser currentUser;

  public AdminFeedbackController(QueryBus queries, CurrentUser currentUser) {
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/help-articles/{ref}/feedback-summary")
  @PreAuthorize("hasAnyRole('CONTENT_EDITOR','ADMIN')")
  public ResponseEntity<?> summary(
      @PathVariable("ref") String ref,
      @RequestParam(name = "recentComments", defaultValue = "10") int recentComments) {
    return ResultResponses.ok(
        queries.ask(new GetHelpFeedbackSummary(ref, recentComments, currentUser.actor())), x -> x);
  }

  @GetMapping("/help-feedback-summaries")
  @PreAuthorize("hasAnyRole('CONTENT_EDITOR','ADMIN')")
  public ResponseEntity<?> summaries(
      @RequestParam(name = "sort", defaultValue = "notHelpfulRatio") String sort,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size) {
    return ResultResponses.ok(
        queries.ask(new ListHelpFeedbackSummaries(sort, page, size, currentUser.actor())), x -> x);
  }
}
