package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.application.Command;

/** Behaviour-tracking consent (Q-GAP-08). */
public record ChangeBehaviorConsentCommand(JobSeekerId jobSeekerId, boolean consentGiven) implements Command<Void> {}
