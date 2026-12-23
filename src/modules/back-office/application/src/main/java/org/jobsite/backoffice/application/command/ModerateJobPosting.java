package org.jobsite.backoffice.application.command;

import org.jobsite.backoffice.domain.model.ModerationCaseResult;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;
import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;

/** Suspends, removes or reinstates a job posting. */
public record ModerateJobPosting(
    JobPostingId jobPostingId,
    ModerationDecision decision,
    ModerationReasonCode reasonCode,
    String reason,
    Actor actor)
    implements Command<ModerationCaseResult> {}
