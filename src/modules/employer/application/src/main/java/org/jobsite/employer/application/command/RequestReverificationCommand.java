package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.employer.domain.model.VerificationRequestId;

/** Opens a new request after UNVERIFIED/REVOKED (OWNER, BC05-Q05). */
public record RequestReverificationCommand(EmployerId id, Actor actor)
    implements Command<VerificationRequestId> {}
