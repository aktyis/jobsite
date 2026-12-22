package org.jobsite.jobposting.application.subscriber;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.IntegrationEventHandler;
import org.jobsite.buildingblocks.contracts.EventEnvelope;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.employer.contracts.events.EmployerDeactivated;
import org.jobsite.jobposting.domain.repository.EmployerPauseTaskRepository;
import org.jobsite.jobposting.domain.repository.JobPostingRepository;

/**
 * #21d (SAGA-DC-1 step 1, SchedulePostingPauses): one pause task per ACTIVE posting of the
 * employer; changes no posting. The consumed {@code reason} is never read, stored or logged.
 */
public final class EmployerDeactivatedSubscriber
    implements IntegrationEventHandler<EmployerDeactivated> {

  public static final String NAME = "job-posting.EmployerDeactivatedSubscriber";

  private final JobPostingRepository postings;
  private final EmployerPauseTaskRepository tasks;
  private final Clock clock;

  public EmployerDeactivatedSubscriber(
      JobPostingRepository postings, EmployerPauseTaskRepository tasks, Clock clock) {
    this.postings = Objects.requireNonNull(postings, "postings");
    this.tasks = Objects.requireNonNull(tasks, "tasks");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<EmployerDeactivated> eventType() {
    return EmployerDeactivated.class;
  }

  @Override
  public String name() {
    return NAME;
  }

  @Override
  public Result<Void> handle(EventEnvelope<EmployerDeactivated> envelope) {
    var employerId = envelope.payload().employerId();
    for (JobPostingId id : postings.findActiveIdsByEmployer(employerId)) {
      tasks.addIfAbsent(employerId, id, clock.instant());
    }
    return Result.success();
  }
}
