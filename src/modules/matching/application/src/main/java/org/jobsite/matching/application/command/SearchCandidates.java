package org.jobsite.matching.application.command;

import java.util.Set;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.matching.application.query.CandidateCardView;

/** Candidate search; a command because it records employer activity (#52). */
public record SearchCandidates(
    Actor actor,
    Set<String> skillCodes,
    String minEducationLevelCode,
    Set<String> trainingProgramCodes,
    Integer minYearsExperience,
    Set<String> governorateCodes,
    String availability,
    JobPostingId forJob,
    int page,
    int size)
    implements Command<Page<CandidateCardView>> {}
