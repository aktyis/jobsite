package org.jobsite.jobdiscovery.api;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.api.dto.InterestedJobResponse;
import org.jobsite.jobdiscovery.api.dto.ToggleSavedJobResponse;
import org.jobsite.jobdiscovery.application.command.ToggleSavedJob;
import org.jobsite.jobdiscovery.application.query.GetInterestedList;
import org.jobsite.jobdiscovery.domain.model.InterestedJobView;
import org.jobsite.jobdiscovery.domain.model.ToggleResult;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The Interested List of the signed-in seeker (US-07). */
@RestController
@RequestMapping("/api/v1/interested-list")
public class InterestedListController {

  private static final String ROLE = "hasRole('JOB_SEEKER')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public InterestedListController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping
  @PreAuthorize(ROLE)
  public ResponseEntity<?> list() {
    Result<List<InterestedJobView>> result = queries.ask(new GetInterestedList(seeker()));
    return ResultResponses.ok(
        result, views -> views.stream().<InterestedJobResponse>map(Dtos::interested).toList());
  }

  @PostMapping("/jobs/{jobPostingId}/toggle")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> toggle(@PathVariable UUID jobPostingId) {
    Result<ToggleResult> result =
        commands.send(new ToggleSavedJob(seeker(), new JobPostingId(jobPostingId)));
    return ResultResponses.ok(result, r -> new ToggleSavedJobResponse(r == ToggleResult.ADDED));
  }

  private JobSeekerId seeker() {
    return JobSeekerId.forUserAccount(currentUser.actor().userAccountId());
  }
}
