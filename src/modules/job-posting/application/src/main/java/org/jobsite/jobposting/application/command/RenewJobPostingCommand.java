package org.jobsite.jobposting.application.command;

import java.time.LocalDate;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

public record RenewJobPostingCommand(
    Actor actor, JobPostingId id, LocalDate newDeadline, boolean autoClose)
    implements Command<Void> {}
