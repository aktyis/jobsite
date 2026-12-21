package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.employer.domain.model.MembershipRole;

/** Adds an existing IAM user as member (package §10). */
public record AddMemberCommand(
    EmployerId id, UserAccountId userAccountId, MembershipRole role, Actor actor)
    implements Command<Void> {}
