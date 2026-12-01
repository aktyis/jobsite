package org.jobsite.employer.contracts.api;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/**
 * Public company data for BC-07, BC-12, BC-13 (name/logo after #21c) and the public company page
 * (package §9.3). No contact data.
 */
public interface EmployerPublicProfileReader {

  /** The public profile, or empty for an unknown employer. */
  Optional<EmployerPublicProfile> findPublicProfile(EmployerId employerId);
}
