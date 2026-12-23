package org.jobsite.applicationtracking.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Objects;
import java.util.UUID;
import org.jobsite.applicationtracking.api.dto.ChangeStatusRequest;
import org.jobsite.applicationtracking.application.command.ChangeApplicationStatus;
import org.jobsite.applicationtracking.application.command.OpenApplication;
import org.jobsite.applicationtracking.application.query.ListEmployerApplications;
import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.domain.Error;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The employer's review of applications (package section 12). */
@RestController
@RequestMapping("/api/v1/employer-applications")
public class EmployerApplicationController {

  private static final String ROLE = "hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;
  private final ObjectMapper mapper;

  public EmployerApplicationController(
      CommandBus commands, QueryBus queries, CurrentUser currentUser, ObjectMapper mapper) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
    this.mapper = Objects.requireNonNull(mapper, "mapper");
  }

  @GetMapping
  @PreAuthorize(ROLE)
  public ResponseEntity<?> list(
      @RequestParam(required = false) UUID jobPostingId,
      @RequestParam(required = false) String status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Paging.check(page, size);
    ApplicationStatus parsed = status == null ? null : parse(status);
    return ResultResponses.ok(
        queries.ask(
            new ListEmployerApplications(
                currentUser.actor(),
                jobPostingId == null ? null : new JobPostingId(jobPostingId),
                parsed,
                page,
                size)),
        Dtos::employerPage);
  }

  @PostMapping("/{applicationId}/open")
  @PreAuthorize(ROLE)
  public ResponseEntity<?> open(@PathVariable UUID applicationId) {
    return ResultResponses.ok(
        commands.send(new OpenApplication(new ApplicationId(applicationId), currentUser.actor())),
        detail -> Dtos.employerDetail(detail, mapper));
  }

  @PutMapping("/{applicationId}/status")
  @PreAuthorize(ROLE)
  public ResponseEntity<Void> changeStatus(
      @PathVariable UUID applicationId, @RequestBody(required = false) ChangeStatusRequest body) {
    if (body == null || body.status() == null) {
      throw new ResultFailureException(
          Error.validation(CommonCodes.VALIDATION_FAILED, "status: is required"));
    }
    return ResultResponses.noContent(
        commands.send(
            new ChangeApplicationStatus(
                new ApplicationId(applicationId), parse(body.status()), currentUser.actor())));
  }

  private static ApplicationStatus parse(String value) {
    try {
      return ApplicationStatus.valueOf(value);
    } catch (IllegalArgumentException e) {
      throw new ResultFailureException(
          Error.validation(CommonCodes.VALIDATION_FAILED, "status: unknown value"));
    }
  }
}
