package org.jobsite.jobdiscovery.application.command;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.application.CommandHandler;
import org.jobsite.buildingblocks.application.EventPublisher;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.contracts.events.JobSaved;
import org.jobsite.jobdiscovery.domain.model.InterestedList;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.JobListingDocument;
import org.jobsite.jobdiscovery.domain.model.ToggleResult;
import org.jobsite.jobdiscovery.domain.port.JobListingIndex;
import org.jobsite.jobdiscovery.domain.repository.InterestedListRepository;

/**
 * US-07: add or remove a job. Adding needs a searchable job (INV-BC12-04); an already saved job can
 * always be removed. {@code JobSaved} is published only on ADD (INV-BC12-05 keeps expired entries).
 */
public final class ToggleSavedJobHandler implements CommandHandler<ToggleSavedJob, ToggleResult> {

  private final InterestedListRepository lists;
  private final JobListingIndex listings;
  private final SeekerGuard guard;
  private final EventPublisher publisher;
  private final Clock clock;

  public ToggleSavedJobHandler(
      InterestedListRepository lists,
      JobListingIndex listings,
      SeekerGuard guard,
      EventPublisher publisher,
      Clock clock) {
    this.lists = Objects.requireNonNull(lists, "lists");
    this.listings = Objects.requireNonNull(listings, "listings");
    this.guard = Objects.requireNonNull(guard, "guard");
    this.publisher = Objects.requireNonNull(publisher, "publisher");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Class<ToggleSavedJob> commandType() {
    return ToggleSavedJob.class;
  }

  @Override
  public Result<ToggleResult> handle(ToggleSavedJob c) {
    JobSeekerId seeker = c.seeker();
    Result<Void> entered = guard.enter(seeker);
    if (!entered.isSuccess()) {
      return Result.failure(entered.error());
    }
    InterestedList list =
        lists.findById(seeker).orElseGet(() -> InterestedList.createFor(seeker, clock.instant()));
    if (!list.contains(c.job())) {
      boolean available;
      try {
        available = listings.findById(c.job()).filter(JobListingDocument::searchable).isPresent();
      } catch (RuntimeException e) {
        return Result.failure(JobDiscoveryErrors.searchUnavailable());
      }
      if (!available) {
        return Result.failure(JobDiscoveryErrors.jobNotAvailable());
      }
    }
    ToggleResult result = list.toggle(c.job(), clock.instant());
    lists.save(list);
    if (result == ToggleResult.ADDED) {
      publisher.publish(new JobSaved(seeker, c.job()));
    }
    list.pullDomainEvents();
    return Result.success(result);
  }
}
