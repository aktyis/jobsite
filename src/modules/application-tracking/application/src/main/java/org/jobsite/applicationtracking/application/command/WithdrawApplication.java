package org.jobsite.applicationtracking.application.command;

import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The applicant withdraws an application. */
public record WithdrawApplication(ApplicationId applicationId, Actor actor)
    implements Command<Void> {}
