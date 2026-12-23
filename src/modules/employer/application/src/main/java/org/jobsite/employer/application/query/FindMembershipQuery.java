package org.jobsite.employer.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.contracts.api.EmployerMembershipView;

/** The membership of a user account (EmployerMembershipReader). */
public record FindMembershipQuery(UserAccountId userAccountId)
    implements Query<Optional<EmployerMembershipView>> {}
