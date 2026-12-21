package org.jobsite.jobseekerprofile.application.process;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;

/** One reconciler step for one process (SAGA-AD-3); sent under the origin #8 context. */
public record ReconcileAccountDeletionCommand(JobSeekerId jobSeekerId) implements Command<Void> {}
