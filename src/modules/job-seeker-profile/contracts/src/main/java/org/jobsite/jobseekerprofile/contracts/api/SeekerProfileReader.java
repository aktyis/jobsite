package org.jobsite.jobseekerprofile.contracts.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * Read API for BC-09 CVA and BC-13 APP (package §9.3). Confirmed data only; never suggestions,
 * gender, name or contact.
 */
public interface SeekerProfileReader {

  /** The confirmed profile, or empty for an unknown seeker. */
  Optional<ConfirmedSeekerProfile> findConfirmedProfile(JobSeekerId jobSeekerId);

  /**
   * Parse decisions for the given resume. Empty if the seeker is unknown or {@code resumeId} is not
   * the current resume (XR-15, INV-12).
   */
  List<ParseDecisionDto> findParseDecisions(JobSeekerId jobSeekerId, UUID resumeId);
}
