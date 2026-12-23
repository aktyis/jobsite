package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/** Logs a 403 as PERMISSION_DENIED (Q-BC01-P04; detail = the error code only). */
public record RecordPermissionDeniedCommand(
    UserAccountId userAccountId, String sourceIp, String userAgent, String detailCode)
    implements Command<Void> {}
