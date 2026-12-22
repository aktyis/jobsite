package org.jobsite.jobposting.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobposting.domain.model.VisibilityType;

public record ChangeVisibilityCommand(
    Actor actor, JobPostingId id, VisibilityType type, String audience) implements Command<Void> {}
