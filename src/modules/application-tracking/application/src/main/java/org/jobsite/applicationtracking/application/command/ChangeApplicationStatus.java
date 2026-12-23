package org.jobsite.applicationtracking.application.command;

import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.applicationtracking.domain.model.ApplicationStatus;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** An employer member moves an application to VIEWED, SHORTLISTED, HIRED or REJECTED. */
public record ChangeApplicationStatus(
    ApplicationId applicationId, ApplicationStatus target, Actor actor) implements Command<Void> {}
