package org.jobsite.matching.domain.port;

import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.matching.domain.model.JobRequirementProfile;

/** A job profile as BC-09 answers it now; {@code employerId} is null for partner jobs. */
public record JobProfileSnapshot(
    JobRequirementProfile profile, int profileVersion, EmployerId employerId) {}
