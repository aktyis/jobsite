package org.jobsite.matching.api;

import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.application.command.DismissRecommendation;
import org.jobsite.matching.application.command.MarkRecommendationViewed;
import org.jobsite.matching.application.query.GetJobRecommendations;
import org.jobsite.matching.application.query.RecommendedJobItem;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Job recommendations of the signed-in seeker (package §12). */
@RestController
@RequestMapping("/api/v1/job-seekers/me/job-recommendations")
public class SeekerRecommendationController {

  private static final String ROLE = "hasRole('JOB_SEEKER')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public SeekerRecommendationController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping
  @PreAuthorize(ROLE)
  public ResponseEntity<?> list(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    Paging.check(page, size);
    var result =
        queries.<Page<RecommendedJobItem>>ask(
            new GetJobRecommendations(currentUser.actor(), page, size));
    return ResultResponses.ok(result, Dtos::recommended);
  }

  @PostMapping("/{jobPostingId}/view")
  @PreAuthorize(ROLE)
  public ResponseEntity<Void> view(@PathVariable java.util.UUID jobPostingId) {
    return ResultResponses.noContent(
        commands.send(
            new MarkRecommendationViewed(currentUser.actor(), new JobPostingId(jobPostingId))));
  }

  @PostMapping("/{jobPostingId}/dismissal")
  @PreAuthorize(ROLE)
  public ResponseEntity<Void> dismiss(@PathVariable java.util.UUID jobPostingId) {
    return ResultResponses.noContent(
        commands.send(
            new DismissRecommendation(currentUser.actor(), new JobPostingId(jobPostingId))));
  }
}
