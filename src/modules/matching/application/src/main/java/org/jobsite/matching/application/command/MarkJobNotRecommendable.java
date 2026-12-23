package org.jobsite.matching.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** #25, #26, #27, #28. */
public record MarkJobNotRecommendable(JobPostingId id, NotRecommendableCause cause)
    implements Command<Void> {}
