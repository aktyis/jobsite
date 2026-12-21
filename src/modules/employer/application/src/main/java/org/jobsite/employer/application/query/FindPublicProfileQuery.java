package org.jobsite.employer.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.EmployerPublicProfile;

/** The public profile in any status (EmployerPublicProfileReader). */
public record FindPublicProfileQuery(EmployerId id)
    implements Query<Optional<EmployerPublicProfile>> {}
