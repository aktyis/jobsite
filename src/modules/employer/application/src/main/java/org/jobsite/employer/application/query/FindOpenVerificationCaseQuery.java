package org.jobsite.employer.application.query;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.contracts.api.VerificationCaseView;

/** The open verification case (EmployerVerificationReader). */
public record FindOpenVerificationCaseQuery(EmployerId id)
    implements Query<Optional<VerificationCaseView>> {}
