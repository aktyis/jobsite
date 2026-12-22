package org.jobsite.jobposting.application.command;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.contracts.IntegrationEvent;
import org.jobsite.buildingblocks.domain.DomainEvent;
import org.jobsite.jobposting.contracts.events.JobArchived;
import org.jobsite.jobposting.contracts.events.JobDeadlineExtended;
import org.jobsite.jobposting.contracts.events.JobExpired;
import org.jobsite.jobposting.contracts.events.JobPaused;
import org.jobsite.jobposting.contracts.events.JobPublished;
import org.jobsite.jobposting.contracts.events.JobSuspended;
import org.jobsite.jobposting.contracts.events.JobSuspensionReason;
import org.jobsite.jobposting.contracts.events.JobUpdated;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.jobsite.jobposting.domain.event.JobPostingEvent;
import org.jobsite.jobposting.domain.model.JobPosting;

/** Publishes the domain events of a saved posting as {@code contracts.events} (package §8.1). */
public final class DomainEvents {

  private DomainEvents() {}

  public static void publish(EventPublisher publisher, JobPosting posting) {
    List<IntegrationEvent> out = new ArrayList<>();
    for (DomainEvent e : posting.pullDomainEvents()) {
      if (e instanceof JobPostingEvent event) {
        out.add(map(event));
      }
    }
    if (!out.isEmpty()) {
      publisher.publishAll(out);
    }
  }

  static IntegrationEvent map(JobPostingEvent event) {
    return switch (event) {
      case JobPostingEvent.Published p ->
          new JobPublished(
              p.jobPostingId(),
              p.employerId(),
              PostingSourceType.valueOf(p.source().name()),
              p.publishedAt(),
              p.deadline());
      case JobPostingEvent.Updated u -> new JobUpdated(u.jobPostingId(), u.changedFields());
      case JobPostingEvent.DeadlineExtended d ->
          new JobDeadlineExtended(d.jobPostingId(), d.newDeadline());
      case JobPostingEvent.Paused p -> new JobPaused(p.jobPostingId());
      case JobPostingEvent.Expired x -> new JobExpired(x.jobPostingId(), x.occurredAt());
      case JobPostingEvent.Archived a -> new JobArchived(a.jobPostingId());
      case JobPostingEvent.Suspended s ->
          new JobSuspended(
              s.jobPostingId(), JobSuspensionReason.valueOf(s.reasonCode()), s.moderatorId());
    };
  }
}
