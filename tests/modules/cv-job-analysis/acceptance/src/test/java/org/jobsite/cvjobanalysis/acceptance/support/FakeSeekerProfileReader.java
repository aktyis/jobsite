package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;
import org.jobsite.cvjobanalysis.domain.port.ConfirmedSeekerData;
import org.jobsite.cvjobanalysis.domain.port.ParseDecision;
import org.jobsite.cvjobanalysis.domain.port.SeekerProfileReader;

/**
 * Port fake of the BC-04 reads. Unknown seekers answer {@code Optional.empty()} (also what BC-04
 * answers for a DELETION_REQUESTED or DELETED seeker, Q-BC09-P07); unknown (seeker, resume) pairs
 * answer an empty decision list (stale, INV-26).
 */
public final class FakeSeekerProfileReader implements SeekerProfileReader {

  private final Map<JobSeekerId, Result<Optional<ConfirmedSeekerData>>> profiles = new HashMap<>();
  private final Map<String, Result<List<ParseDecision>>> decisions = new HashMap<>();
  private int profileCalls;
  private final Map<JobSeekerId, Integer> profileCallsBySeeker = new HashMap<>();
  private int decisionCalls;

  public FakeSeekerProfileReader profile(ConfirmedSeekerData data) {
    profiles.put(data.id(), Result.success(Optional.of(data)));
    return this;
  }

  public FakeSeekerProfileReader unavailable(JobSeekerId seeker) {
    profiles.put(
        seeker, Result.failure(Error.unavailable("TEST_SEEKER_READER_UNAVAILABLE", "down")));
    return this;
  }

  /** BC-04 no longer shows this seeker (unknown, DELETION_REQUESTED or DELETED). */
  public FakeSeekerProfileReader forget(JobSeekerId seeker) {
    profiles.remove(seeker);
    return this;
  }

  public FakeSeekerProfileReader decisions(
      JobSeekerId seeker, UUID resumeId, ParseDecision... list) {
    decisions.put(key(seeker, resumeId), Result.success(List.of(list)));
    return this;
  }

  public int profileCalls() {
    return profileCalls;
  }

  public int profileCallsFor(JobSeekerId seeker) {
    return profileCallsBySeeker.getOrDefault(seeker, 0);
  }

  public int decisionCalls() {
    return decisionCalls;
  }

  private static String key(JobSeekerId seeker, UUID resumeId) {
    return seeker.value() + "/" + resumeId;
  }

  @Override
  public Result<Optional<ConfirmedSeekerData>> findConfirmedProfile(JobSeekerId id) {
    profileCalls++;
    profileCallsBySeeker.merge(id, 1, Integer::sum);
    return profiles.getOrDefault(id, Result.success(Optional.empty()));
  }

  @Override
  public Result<List<ParseDecision>> findParseDecisions(JobSeekerId id, ResumeId resumeId) {
    decisionCalls++;
    return decisions.getOrDefault(key(id, resumeId.value()), Result.success(List.of()));
  }
}
