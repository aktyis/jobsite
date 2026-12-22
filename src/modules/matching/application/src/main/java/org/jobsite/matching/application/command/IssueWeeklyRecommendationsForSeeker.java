package org.jobsite.matching.application.command;

import java.time.LocalDate;
import java.util.List;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.RecommendationId;

/** The weekly digest of one seeker. */
public record IssueWeeklyRecommendationsForSeeker(JobSeekerId id, LocalDate weekOf)
    implements Command<List<RecommendationId>> {}
