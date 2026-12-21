package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.employer.domain.model.RegistryCheckResult;
import org.jobsite.employer.domain.model.VerificationRequestId;
import org.jobsite.employer.domain.model.VerificationState;

/** Records the registry checks of a request (system, worker). */
public record RecordAutoCheckResultCommand(VerificationRequestId id, RegistryCheckResult result)
    implements Command<VerificationState> {}
