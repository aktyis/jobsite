package org.jobsite.backoffice.infrastructure.adapter;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.backoffice.domain.model.PagedItems;
import org.jobsite.backoffice.domain.model.PostingStatusChange;
import org.jobsite.backoffice.domain.model.PostingSummary;
import org.jobsite.backoffice.domain.port.JobPostingModerationPort;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.contracts.api.JobPostingAdminReader;
import org.jobsite.jobposting.contracts.api.JobPostingAdminSummary;
import org.jobsite.jobposting.contracts.api.JobPostingModerationApi;
import org.jobsite.jobposting.contracts.api.JobPostingReader;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.springframework.beans.factory.ObjectProvider;

/** BC-07 moderation operations and reads (package 9.2). */
public final class JobPostingModerationPortAdapter implements JobPostingModerationPort {

  private final ObjectProvider<JobPostingModerationApi> moderation;
  private final ObjectProvider<JobPostingAdminReader> admin;
  private final ObjectProvider<JobPostingReader> postings;

  public JobPostingModerationPortAdapter(
      ObjectProvider<JobPostingModerationApi> moderation,
      ObjectProvider<JobPostingAdminReader> admin,
      ObjectProvider<JobPostingReader> postings) {
    this.moderation = Objects.requireNonNull(moderation, "moderation");
    this.admin = Objects.requireNonNull(admin, "admin");
    this.postings = Objects.requireNonNull(postings, "postings");
  }

  private static final String OWNER = "job-posting";

  @Override
  public Result<Void> suspend(
      JobPostingId id, AdminId admin, ModerationReasonCode reasonCode, String note) {
    return Upstream.call(
        OWNER,
        () ->
            Upstream.get(moderation)
                .suspend(id, admin, JobSuspensionReason.valueOf(reasonCode.name()), note));
  }

  @Override
  public Result<Void> reinstate(JobPostingId id, AdminId admin) {
    return Upstream.call(OWNER, () -> Upstream.get(moderation).reinstate(id, admin));
  }

  @Override
  public Result<Void> remove(JobPostingId id, AdminId admin, String reason) {
    return Upstream.call(OWNER, () -> Upstream.get(moderation).remove(id, admin, reason));
  }

  @Override
  public Result<Optional<PostingSummary>> findPosting(JobPostingId id) {
    return Upstream.read(
        OWNER,
        () ->
            Upstream.get(postings)
                .findById(id)
                .map(v ->
                    new PostingSummary(
                        v.jobPostingId(), v.title(), v.status(), v.employerId(), v.publishedAt())));
  }

  @Override
  public Result<PagedItems<PostingSummary>> listPostings(Set<String> statuses, int page, int size) {
    return Upstream.read(
        OWNER,
        () -> {
          Page<JobPostingAdminSummary> found = Upstream.get(admin).list(statuses, page, size);
          return new PagedItems<>(
              found.items().stream()
                  .map(s ->
                      new PostingSummary(
                          s.jobPostingId(), s.title(), s.status(), s.employerId(), s.publishedAt()))
                  .toList(),
              found.totalItems());
        });
  }

  @Override
  public Result<List<PostingStatusChange>> statusHistory(JobPostingId id) {
    return Upstream.read(
        OWNER,
        () ->
            Upstream.get(admin).statusHistory(id).stream()
                .map(c ->
                    new PostingStatusChange(
                        c.sequence(),
                        c.fromStatus(),
                        c.toStatus(),
                        c.at(),
                        c.actorType(),
                        c.actorId()))
                .toList());
  }
}
