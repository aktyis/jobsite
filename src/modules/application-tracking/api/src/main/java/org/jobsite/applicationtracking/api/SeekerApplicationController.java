package org.jobsite.applicationtracking.api;

import java.net.URI;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.applicationtracking.api.dto.ApplyRequest;
import org.jobsite.applicationtracking.api.dto.ApplyResponse;
import org.jobsite.applicationtracking.application.command.ApplyToJob;
import org.jobsite.applicationtracking.application.command.WithdrawApplication;
import org.jobsite.applicationtracking.application.query.GetMyApplication;
import org.jobsite.applicationtracking.application.query.ListMyApplications;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplyOutcome;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.CommonCodes;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The signed-in seeker's applications (package section 12). */
@RestController
@RequestMapping("/api/v1/job-seekers/me/applications")
public class SeekerApplicationController {

  private static final String ROLE = "hasRole('JOB_SEEKER')";
  private static final String BASE = "/api/v1/job-seekers/me/applications/";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public SeekerApplicationController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @PostMapping
  @PreAuthorize(ROLE)
  public ResponseEntity<?> apply(@RequestBody(required = false) ApplyRequest body) {
    if (body == null || body.jobPostingId() == null) {
      throw new ResultFailureException(
          Error.validation(CommonCodes.VALIDATION_FAILED, "jobPostingId: is required"));
    }
    Result<ApplyOutcome> result =
        commands.send(new ApplyToJob(new JobPostingId(body.jobPostingId()), currentUser.actor()));
    if (result.isFailure()) {
      throw new ResultFailureException(result.error());
    }
    return switch (result.value()) {
      case ApplyOutcome.Submitted s ->
          ResponseEntity.created(URI.create(BASE + s.applicationId().value()))
              .body(new ApplyResponse("SUBMITTED", s.applicationId().value(), null));
      case ApplyOutcome.RedirectToPartner r ->
          ResponseEntity.ok(
              new ApplyResponse("REDIRECT_TO_PARTNER", null, r.backlinkUrl().toString()));
    };
  }

  @GetMapping
  @PreAuthorize(ROLE)
  public ResponseEntity<?> list(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    Paging.check(page, size);
    return ResultResponses.ok(
        queries.ask(new ListMyApplications(currentUser.actor(), page, size)), Dtos::seekerPage);
  }

  @GetMapping("/{applicationId}")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> get(@PathVariable UUID applicationId) {
    return ResultResponses.ok(
        queries.ask(new GetMyApplication(new ApplicationId(applicationId), currentUser.actor())),
        Dtos::seekerDetail);
  }

  @PostMapping("/{applicationId}/withdrawal")
  @PreAuthorize(ROLE)
  public ResponseEntity<Void> withdraw(@PathVariable UUID applicationId) {
    return ResultResponses.noContent(
        commands.send(
            new WithdrawApplication(new ApplicationId(applicationId), currentUser.actor())));
  }
}
