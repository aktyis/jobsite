package org.jobsite.identityaccess.application.process;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Saga 1 step 3g-ii: erases a due PURGE_PENDING account (one account per transaction). */
public record CompleteIdentityPurgeCommand(UserAccountId userAccountId) implements Command<Void> {}
