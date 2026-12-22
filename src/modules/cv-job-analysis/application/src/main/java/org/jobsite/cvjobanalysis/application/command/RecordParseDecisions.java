package org.jobsite.cvjobanalysis.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.cvjobanalysis.domain.model.ResumeId;

/** System command (package section 10). */
public record RecordParseDecisions(JobSeekerId jobSeekerId, ResumeId resumeId)
    implements Command<Integer> {}
