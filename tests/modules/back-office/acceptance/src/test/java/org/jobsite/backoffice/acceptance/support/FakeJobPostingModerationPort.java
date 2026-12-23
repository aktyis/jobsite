package org.jobsite.backoffice.acceptance.support;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.PostingStatusChange;
import org.jobsite.backoffice.domain.model.PostingSummary;
import org.jobsite.backoffice.domain.port.JobPostingModerationPort;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/**
 * BC-07 moderation API and admin readers as seen by BC-14. The fake knows the postings it was given
 * and applies the BC-07 state rules the package cases rely on: {@code suspend} needs ACTIVE or
 * PAUSED (as BC-07), {@code remove} and {@code reinstate} need SUSPENDED, anything else is {@code
 * JOB_POSTING_INVALID_TRANSITION}; an unknown posting is {@code JOB_POSTING_NOT_FOUND}. A scripted
 * failure ({@link #failing}) wins over the state rules.
 */
public final class FakeJobPostingModerationPort extends FakePort
    implements JobPostingModerationPort {

  private final Map<JobPostingId, PostingSummary> postings = new LinkedHashMap<>();
  private final Map<JobPostingId, List<PostingStatusChange>> histories = new HashMap<>();

  FakeJobPostingModerationPort(CallLog log) {
    super("jobPostings", log);
  }

  /** A posting known to BC-07 in the given status. */
  public JobPostingId posting(JobPostingId id, String status) {
    postings.put(
        id,
        new PostingSummary(
            id,
            "Title " + id,
            status,
            new EmployerId(id.value()),
            Instant.parse("2026-12-10T08:00:00Z")));
    return id;
  }

  public String statusOf(JobPostingId id) {
    return postings.get(id).status();
  }

  public void history(JobPostingId id, List<PostingStatusChange> changes) {
    histories.put(id, List.copyOf(changes));
  }

  private Result<Void> transition(
      String method,
      JobPostingId id,
      java.util.Set<String> required,
      String target,
      Object... args) {
    log.record("jobPostings", method, args);
    Optional<Error> scripted = scriptedFailure(method, id);
    if (scripted.isPresent()) {
      return Result.failure(scripted.get());
    }
    PostingSummary current = postings.get(id);
    if (current == null) {
      return Result.failure(Error.notFound("JOB_POSTING_NOT_FOUND", "Unknown posting."));
    }
    if (!required.contains(current.status())) {
      return Result.failure(
          Error.invalidState(Codes.JOB_INVALID_TRANSITION, "Transition not allowed."));
    }
    postings.put(
        id,
        new PostingSummary(
            id, current.title(), target, current.employerId(), current.publishedAt()));
    return Result.success();
  }

  @Override
  public Result<Void> suspend(
      JobPostingId id, AdminId admin, ModerationReasonCode reasonCode, String note) {
    return transition(
        "suspend",
        id,
        java.util.Set.of("ACTIVE", "PAUSED"),
        "SUSPENDED",
        id,
        admin,
        reasonCode,
        note);
  }

  @Override
  public Result<Void> reinstate(JobPostingId id, AdminId admin) {
    return transition("reinstate", id, java.util.Set.of("SUSPENDED"), "ACTIVE", id, admin);
  }

  @Override
  public Result<Void> remove(JobPostingId id, AdminId admin, String reason) {
    return transition("remove", id, java.util.Set.of("SUSPENDED"), "ARCHIVED", id, admin, reason);
  }

  @Override
  public Result<Optional<PostingSummary>> findPosting(JobPostingId id) {
    return call("findPosting", id, () -> Optional.ofNullable(postings.get(id)), id);
  }

  @Override
  public Result<PagedItems<PostingSummary>> listPostings(Set<String> statuses, int page, int size) {
    return call(
        "listPostings",
        "*",
        () ->
            Slices.page(
                postings.values().stream()
                    .filter(p ->
                        statuses == null || statuses.isEmpty() || statuses.contains(p.status()))
                    .toList(),
                page,
                size),
        statuses,
        page,
        size);
  }

  @Override
  public Result<List<PostingStatusChange>> statusHistory(JobPostingId id) {
    return call("statusHistory", id, () -> histories.getOrDefault(id, List.of()), id);
  }
}
