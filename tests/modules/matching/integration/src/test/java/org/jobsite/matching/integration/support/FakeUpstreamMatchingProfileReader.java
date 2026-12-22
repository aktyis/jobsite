package org.jobsite.matching.integration.support;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;

/**
 * The state is static on purpose: the latency test runs in a second Spring context (worker enabled)
 * while the cached first context keeps polling the same inbox, and both contexts must see the same
 * upstream answers.
 *
 * <p>Fake of the BC-09 {@link MatchingProfileReader} contract (thread-safe). Unknown ids answer an
 * empty Optional. {@link #unavailable(boolean)} makes both reads throw, like a failing upstream.
 */
public final class FakeUpstreamMatchingProfileReader implements MatchingProfileReader {

  private static final Map<JobSeekerId, SeekerMatchingProfileView> seekers =
      new ConcurrentHashMap<>();
  private static final Map<JobPostingId, JobRequirementProfileView> jobs =
      new ConcurrentHashMap<>();
  private static final AtomicBoolean unavailable = new AtomicBoolean();

  public void put(SeekerMatchingProfileView view) {
    seekers.put(view.jobSeekerId(), view);
  }

  public void put(JobRequirementProfileView view) {
    jobs.put(view.jobPostingId(), view);
  }

  public void remove(JobSeekerId id) {
    seekers.remove(id);
  }

  public void unavailable(boolean value) {
    unavailable.set(value);
  }

  public void reset() {
    unavailable.set(false);
  }

  private void check() {
    if (unavailable.get()) {
      throw new IllegalStateException("BC-09 is down (integration test)");
    }
  }

  @Override
  public Optional<SeekerMatchingProfileView> findSeekerMatchingProfile(JobSeekerId id) {
    check();
    return Optional.ofNullable(seekers.get(id));
  }

  @Override
  public Optional<JobRequirementProfileView> findJobRequirementProfile(JobPostingId id) {
    check();
    return Optional.ofNullable(jobs.get(id));
  }
}
