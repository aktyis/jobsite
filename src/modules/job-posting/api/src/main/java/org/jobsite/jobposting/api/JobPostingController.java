package org.jobsite.jobposting.api;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.application.CommandBus;
import org.jobsite.buildingblocks.application.QueryBus;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.infrastructure.ResultResponses;
import org.jobsite.buildingblocks.infrastructure.web.ResultFailureException;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.CurrentUser;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.api.dto.ExtendDeadlineRequest;
import org.jobsite.jobposting.api.dto.JobPostingCreatedResponse;
import org.jobsite.jobposting.api.dto.JobPostingRequest;
import org.jobsite.jobposting.api.dto.JobPostingResponse;
import org.jobsite.jobposting.api.dto.RenewRequest;
import org.jobsite.jobposting.api.dto.VisibilityRequest;
import org.jobsite.jobposting.application.command.ArchiveJobPostingCommand;
import org.jobsite.jobposting.application.command.ChangeVisibilityCommand;
import org.jobsite.jobposting.application.command.CreateJobPostingCommand;
import org.jobsite.jobposting.application.command.EditJobPostingCommand;
import org.jobsite.jobposting.application.command.ExtendDeadlineCommand;
import org.jobsite.jobposting.application.command.PauseJobPostingCommand;
import org.jobsite.jobposting.application.command.PublishJobPostingCommand;
import org.jobsite.jobposting.application.command.RenewJobPostingCommand;
import org.jobsite.jobposting.application.command.ResumeJobPostingCommand;
import org.jobsite.jobposting.application.query.GetJobPostingQuery;
import org.jobsite.jobposting.application.query.GetStatusHistoryQuery;
import org.jobsite.jobposting.application.query.JobPostingDetailsView;
import org.jobsite.jobposting.application.query.JobPostingSummaryView;
import org.jobsite.jobposting.application.query.ListJobPostingsQuery;
import org.jobsite.jobposting.application.query.StatusHistoryEntryView;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobposting.domain.model.JobPostingErrors;
import org.jobsite.jobposting.domain.model.JobPostingStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * BC-07 REST API (package §12). Membership and ownership are checked by the handlers; the role gate
 * here only keeps other account types out. Every state-changing call answers with the posting as it
 * is after the call (and its ETag), read in a second step.
 */
@RestController
@RequestMapping("/api/v1/job-postings")
public class JobPostingController {

  private static final String EMPLOYER = "hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER')";
  private static final String EMPLOYER_OR_ADMIN =
      "hasAnyRole('EMPLOYER_OWNER','EMPLOYER_RECRUITER','ADMIN')";

  private final CommandBus commands;
  private final QueryBus queries;
  private final CurrentUser currentUser;

  public JobPostingController(CommandBus commands, QueryBus queries, CurrentUser currentUser) {
    this.commands = Objects.requireNonNull(commands, "commands");
    this.queries = Objects.requireNonNull(queries, "queries");
    this.currentUser = Objects.requireNonNull(currentUser, "currentUser");
  }

  @PostMapping
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> create(@RequestBody JobPostingRequest request) {
    Result<JobPostingId> created =
        commands.send(new CreateJobPostingCommand(currentUser.actor(), request.toDetails()));
    return ResultResponses.created(
        created,
        id -> URI.create("/api/v1/job-postings/" + id.value()),
        id -> {
          JobPostingDetailsView v = read(id);
          return new JobPostingCreatedResponse(id.value(), v.status(), v.version(), v.sourceType());
        });
  }

  @GetMapping("/{id}")
  @PreAuthorize(EMPLOYER_OR_ADMIN)
  public ResponseEntity<?> get(@PathVariable UUID id) {
    return respond(read(new JobPostingId(id)));
  }

  @GetMapping
  @PreAuthorize(EMPLOYER_OR_ADMIN)
  public ResponseEntity<?> list(
      @RequestParam(name = "status", required = false) List<String> status,
      @RequestParam(name = "source", required = false) String source,
      @RequestParam(name = "page", defaultValue = "0") int page,
      @RequestParam(name = "size", defaultValue = "20") int size) {
    Set<JobPostingStatus> statuses = new LinkedHashSet<>();
    for (String s : status == null ? List.<String>of() : status) {
      statuses.add(parse(JobPostingStatus.class, s, "status"));
    }
    PostingSourceType sourceType =
        source == null || source.isBlank()
            ? null
            : parse(PostingSourceType.class, source, "source");
    Result<Page<JobPostingSummaryView>> result =
        queries.ask(
            new ListJobPostingsQuery(currentUser.actor(), statuses, sourceType, page, size));
    return ResultResponses.ok(result, p -> p);
  }

  @PutMapping("/{id}")
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> edit(
      @PathVariable UUID id,
      @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JobPostingRequest request) {
    long expected = version(ifMatch);
    return then(
        commands.send(
            new EditJobPostingCommand(
                currentUser.actor(), new JobPostingId(id), request.toDetails(), expected)),
        id);
  }

  @PostMapping("/{id}/publish")
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> publish(@PathVariable UUID id) {
    return then(
        commands.send(new PublishJobPostingCommand(currentUser.actor(), new JobPostingId(id))), id);
  }

  @PostMapping("/{id}/pause")
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> pause(@PathVariable UUID id) {
    return then(
        commands.send(new PauseJobPostingCommand(currentUser.actor(), new JobPostingId(id))), id);
  }

  @PostMapping("/{id}/resume")
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> resume(@PathVariable UUID id) {
    return then(
        commands.send(new ResumeJobPostingCommand(currentUser.actor(), new JobPostingId(id))), id);
  }

  @PostMapping("/{id}/archive")
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> archive(@PathVariable UUID id) {
    return then(
        commands.send(new ArchiveJobPostingCommand(currentUser.actor(), new JobPostingId(id))), id);
  }

  @PostMapping("/{id}/renew")
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> renew(@PathVariable UUID id, @RequestBody RenewRequest request) {
    if (request.newDeadline() == null) {
      throw new ResultFailureException(
          JobPostingErrors.validation("newDeadline", "must not be empty"));
    }
    return then(
        commands.send(
            new RenewJobPostingCommand(
                currentUser.actor(),
                new JobPostingId(id),
                request.newDeadline(),
                request.autoClose() == null || request.autoClose())),
        id);
  }

  @PutMapping("/{id}/visibility")
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> visibility(
      @PathVariable UUID id, @RequestBody VisibilityRequest request) {
    if (request.type() == null) {
      throw new ResultFailureException(JobPostingErrors.validation("type", "must not be empty"));
    }
    return then(
        commands.send(
            new ChangeVisibilityCommand(
                currentUser.actor(), new JobPostingId(id), request.type(), request.audience())),
        id);
  }

  @PutMapping("/{id}/deadline")
  @PreAuthorize(EMPLOYER)
  public ResponseEntity<?> deadline(
      @PathVariable UUID id, @RequestBody ExtendDeadlineRequest request) {
    if (request.newDeadline() == null) {
      throw new ResultFailureException(
          JobPostingErrors.validation("newDeadline", "must not be empty"));
    }
    return then(
        commands.send(
            new ExtendDeadlineCommand(
                currentUser.actor(), new JobPostingId(id), request.newDeadline())),
        id);
  }

  @GetMapping("/{id}/status-history")
  @PreAuthorize(EMPLOYER_OR_ADMIN)
  public ResponseEntity<?> statusHistory(@PathVariable UUID id) {
    Actor actor = currentUser.actor();
    Result<List<StatusHistoryEntryView>> history =
        queries.ask(new GetStatusHistoryQuery(actor, new JobPostingId(id)));
    return ResultResponses.ok(history, h -> h);
  }

  // ------------------------------------------------------------------ helpers

  private ResponseEntity<?> then(Result<Void> result, UUID id) {
    if (result.isFailure()) {
      throw new ResultFailureException(result.error());
    }
    return respond(read(new JobPostingId(id)));
  }

  private JobPostingDetailsView read(JobPostingId id) {
    Result<JobPostingDetailsView> r = queries.ask(new GetJobPostingQuery(currentUser.actor(), id));
    if (r.isFailure()) {
      throw new ResultFailureException(r.error());
    }
    return r.value();
  }

  private static ResponseEntity<?> respond(JobPostingDetailsView view) {
    return ResponseEntity.ok().eTag("\"" + view.version() + "\"").body(JobPostingResponse.of(view));
  }

  /** The version of an {@code If-Match} value such as {@code "3"} or {@code W/"3"}. */
  private static long version(String ifMatch) {
    if (ifMatch == null || ifMatch.isBlank()) {
      throw new ResultFailureException(JobPostingErrors.validation("If-Match", "is required"));
    }
    String v = ifMatch.trim();
    if (v.startsWith("W/")) {
      v = v.substring(2);
    }
    v = v.replace("\"", "");
    try {
      return Long.parseLong(v);
    } catch (NumberFormatException e) {
      throw new ResultFailureException(JobPostingErrors.validation("If-Match", "is not a version"));
    }
  }

  private static <E extends Enum<E>> E parse(Class<E> type, String value, String field) {
    try {
      return Enum.valueOf(type, value.trim());
    } catch (IllegalArgumentException e) {
      throw new ResultFailureException(JobPostingErrors.validation(field, "is not a valid value"));
    }
  }
}
