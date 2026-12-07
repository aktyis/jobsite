package org.jobsite.identityaccess.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;

/** The last login and lockout entries of an account, newest first (US-53 AC2). */
public record GetAccessHistory(UserAccountId target, int limit)
    implements Query<List<AccessLogEntryView>> {}
