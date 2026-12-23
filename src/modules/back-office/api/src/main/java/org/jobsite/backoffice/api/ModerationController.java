package org.jobsite.backoffice.api;

import java.net.URI;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jobsite.backoffice.api.dto.ModerationCaseResponse;
import org.jobsite.backoffice.api.dto.ModerationRequest;
import org.jobsite.backoffice.application.command.ModerateJobPosting;
import org.jobsite.backoffice.application.query.GetPostingModerationHistory;
import org.jobsite.backoffice.application.query.ListPostingsForModeration;
import org.jobsite.backoffice.domain.model.CompositeAdminActionResult;
import org.jobsite.backoffice.domain.model.ModerationCaseResult;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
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

/** Job posting moderation (package 12). */
@RestController
@RequestMapping("/api/v1/admin")
public class ModerationController {

  private static final String ADMIN = "hasRole('ADMIN')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public ModerationController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @GetMapping("/job-postings")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> postings(
      @RequestParam(required = false) Set<String> status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return ResultResponses.ok(
        queries.ask(new ListPostingsForModeration(status, page, size, currentUser.actor())),
        p -> Dtos.page(p, Dtos::posting));
  }

  @GetMapping("/job-postings/{jobPostingId}/moderation-history")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> history(@PathVariable UUID jobPostingId) {
    return ResultResponses.ok(
        queries.ask(
            new GetPostingModerationHistory(new JobPostingId(jobPostingId), currentUser.actor())),
        Dtos::postingModeration);
  }

  @PostMapping("/moderation-cases")
  @PreAuthorize(ADMIN)
  public ResponseEntity<?> moderate(@RequestBody(required = false) ModerationRequest body) {
    if (body == null || body.jobPostingId() == null || body.decision() == null) {
      throw invalid("jobPostingId and decision are required");
    }
    Result<ModerationCaseResult> result =
        commands.send(
            new ModerateJobPosting(
                new JobPostingId(body.jobPostingId()),
                parse(ModerationDecision.class, body.decision()),
                body.reasonCode() == null || body.reasonCode().isBlank()
                    ? null
                    : parse(ModerationReasonCode.class, body.reasonCode()),
                body.reason(),
                currentUser.actor()));
    return ResultResponses.created(
        result.flatMap(this::checked),
        r -> URI.create("/api/v1/admin/moderation-cases/" + r.moderationCaseId().value()),
        r -> {
          CompositeAdminActionResult c = r.result();
          var last = c.steps().get(c.steps().size() - 1);
          return new ModerationCaseResponse(
              r.moderationCaseId().value(),
              last.auditEntryId().value(),
              last.outcome().name(),
              Dtos.steps(c));
        });
  }

  private Result<ModerationCaseResult> checked(ModerationCaseResult r) {
    AdminResponses.checked(Result.success(r.result()));
    return Result.success(r);
  }

  private static <E extends Enum<E>> E parse(Class<E> type, String value) {
    try {
      return Enum.valueOf(type, value);
    } catch (IllegalArgumentException e) {
      throw invalid(type.getSimpleName() + ": unknown value");
    }
  }

  private static ResultFailureException invalid(String message) {
    return new ResultFailureException(Error.validation(CommonCodes.VALIDATION_FAILED, message));
  }
}
