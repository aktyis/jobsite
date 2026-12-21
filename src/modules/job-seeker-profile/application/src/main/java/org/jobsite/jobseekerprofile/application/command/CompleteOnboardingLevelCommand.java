package org.jobsite.jobseekerprofile.application.command;

import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.buildingblocks.application.Command;

/** Completes the next onboarding level. */
public record CompleteOnboardingLevelCommand(JobSeekerId jobSeekerId, OnboardingLevel level) implements Command<Void> {}
