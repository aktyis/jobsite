package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Removes a member (package §10). */
public record RemoveMemberCommand(EmployerId id, UserAccountId userAccountId, Actor actor)
    implements Command<Void> {}
