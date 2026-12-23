package org.jobsite.jobposting.domain.event;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.buildingblocks.sharedkernel.AdminId;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.domain.model.SourceType;

/** Domain events of the aggregate (package §8.1); the application maps them to contracts events. */
public sealed interface JobPostingEvent extends DomainEvent {

  JobPostingId jobPostingId();

  /** #22: publish, resume, renew, reinstate, import. */
  record Published(
      JobPostingId jobPostingId,
      EmployerId employerId,
      SourceType source,
      Instant publishedAt,
      LocalDate deadline,
      Instant occurredAt)
      implements JobPostingEvent {}

  /** #23. */
  record Updated(JobPostingId jobPostingId, List<String> changedFields, Instant occurredAt)
      implements JobPostingEvent {
    public Updated {
      changedFields = List.copyOf(changedFields);
    }
  }

  /** #24. */
  record DeadlineExtended(JobPostingId jobPostingId, LocalDate newDeadline, Instant occurredAt)
      implements JobPostingEvent {}

  /** #25. */
  record Paused(JobPostingId jobPostingId, Instant occurredAt) implements JobPostingEvent {}

  /** #26. */
  record Expired(JobPostingId jobPostingId, Instant occurredAt) implements JobPostingEvent {}

  /** #27. */
  record Archived(JobPostingId jobPostingId, Instant occurredAt) implements JobPostingEvent {}

  /** #28; the reason code is the name of the contract enum (the domain never imports contracts). */
  record Suspended(
      JobPostingId jobPostingId, String reasonCode, AdminId moderatorId, Instant occurredAt)
      implements JobPostingEvent {}
}
