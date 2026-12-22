package org.jobsite.matching.application.command;

import java.util.Set;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Replaces the qualification requirement of a job. */
public record SetJobQualificationRequirement(
    Actor actor,
    JobPostingId job,
    String minEducationLevelCode,
    Integer minYearsExperience,
    Set<String> mandatorySkillCodes)
    implements Command<Void> {}
