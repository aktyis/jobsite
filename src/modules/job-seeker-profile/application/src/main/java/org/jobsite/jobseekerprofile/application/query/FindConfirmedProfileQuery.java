package org.jobsite.jobseekerprofile.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.contracts.api.ConfirmedSeekerProfile;

/** Backs SeekerProfileReader.findConfirmedProfile. */
public record FindConfirmedProfileQuery(JobSeekerId jobSeekerId)
    implements Query<Optional<ConfirmedSeekerProfile>> {}
