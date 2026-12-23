package org.jobsite.jobdiscovery.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobdiscovery.domain.event.SavedJobAdded;

/** A seeker's saved jobs (package 5.2). No duplicates: toggling a saved job removes it (INV-03). */
public final class InterestedList extends AggregateRoot<JobSeekerId> {

  private final Instant createdAt;
  private final List<SavedJob> savedJobs;

  private InterestedList(
      JobSeekerId seeker, long version, Instant createdAt, List<SavedJob> savedJobs) {
    super(seeker, version);
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.savedJobs = new ArrayList<>(savedJobs);
  }

  /** A new, empty list (created lazily on the first save). */
  public static InterestedList createFor(JobSeekerId seeker, Instant now) {
    return new InterestedList(seeker, 0L, now, List.of());
  }

  /** Rehydrates a stored list. */
  public static InterestedList rehydrate(
      JobSeekerId seeker, long version, Instant createdAt, List<SavedJob> savedJobs) {
    return new InterestedList(seeker, version, createdAt, savedJobs);
  }

  public JobSeekerId jobSeekerId() {
    return id();
  }

  public Instant createdAt() {
    return createdAt;
  }

  public List<SavedJob> savedJobs() {
    return List.copyOf(savedJobs);
  }

  public boolean contains(JobPostingId job) {
    return savedJobs.stream().anyMatch(s -> s.jobPostingId().equals(job));
  }

  /** Adds the job (records {@code SavedJobAdded}) or removes it (no event). */
  public ToggleResult toggle(JobPostingId job, Instant now) {
    if (savedJobs.removeIf(s -> s.jobPostingId().equals(job))) {
      return ToggleResult.REMOVED;
    }
    savedJobs.add(new SavedJob(job, now));
    raise(new SavedJobAdded(id(), job, now));
    return ToggleResult.ADDED;
  }
}
