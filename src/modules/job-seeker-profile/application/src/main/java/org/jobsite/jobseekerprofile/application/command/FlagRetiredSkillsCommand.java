package org.jobsite.jobseekerprofile.application.command;

import java.util.Set;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;

/** Flags retired skills of one seeker (Q-BC04-PL-03). */
public record FlagRetiredSkillsCommand(JobSeekerId jobSeekerId, Set<SkillCode> retiredCodes)
    implements Command<Void> {}
