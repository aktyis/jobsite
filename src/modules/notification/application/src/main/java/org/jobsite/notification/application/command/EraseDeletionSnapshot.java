package org.jobsite.notification.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** Erases the contact snapshot of a seeker; idempotent (UC1). */
public record EraseDeletionSnapshot(JobSeekerId jobSeekerId) implements Command<Void> {}
