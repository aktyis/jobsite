package org.jobsite.jobseekerprofile.application.process;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/**
 * One reconciler step for one process (SAGA-AD-3); sent under the origin #8 context. The answer
 * says what changed, so the reconciler logs and counts it only after the commit (code review S4).
 */
public record ReconcileAccountDeletionCommand(JobSeekerId jobSeekerId)
    implements Command<ReconcileOutcome> {}
