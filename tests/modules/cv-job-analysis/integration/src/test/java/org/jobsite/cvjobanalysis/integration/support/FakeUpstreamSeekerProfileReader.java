package org.jobsite.cvjobanalysis.integration.support;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;
import org.jobsite.jobseekerprofile.contracts.api.ParseDecisionDto;
import org.jobsite.jobseekerprofile.contracts.api.SeekerProfileReader;

/** Fake of the BC-04 {@link SeekerProfileReader} contract. */
public final class FakeUpstreamSeekerProfileReader implements SeekerProfileReader {

  private final Map<JobSeekerId, ConfirmedSeekerProfile> profiles = new ConcurrentHashMap<>();
  private final Map<String, List<ParseDecisionDto>> decisions = new ConcurrentHashMap<>();

  public void put(ConfirmedSeekerProfile profile) {
    profiles.put(profile.jobSeekerId(), profile);
  }

  public void decisions(JobSeekerId seeker, UUID resumeId, ParseDecisionDto... list) {
    decisions.put(seeker.value() + "/" + resumeId, List.of(list));
  }

  @Override
  public Optional<ConfirmedSeekerProfile> findConfirmedProfile(JobSeekerId id) {
    return Optional.ofNullable(profiles.get(id));
  }

  @Override
  public List<ParseDecisionDto> findParseDecisions(JobSeekerId id, UUID resumeId) {
    return decisions.getOrDefault(id.value() + "/" + resumeId, List.of());
  }
}
