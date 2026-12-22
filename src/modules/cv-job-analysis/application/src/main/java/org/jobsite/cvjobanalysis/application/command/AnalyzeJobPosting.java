package org.jobsite.cvjobanalysis.application.command;

import java.util.Optional;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** System command (package section 10). */
public record AnalyzeJobPosting(JobPostingId jobPostingId, AnalysisReason reason)
    implements Command<Optional<Integer>> {}
