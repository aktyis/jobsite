package org.jobsite.identityaccess.application.query;

import java.time.Instant;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.api.AccessLogEntryView;
import org.jobsite.identityaccess.domain.model.AccessEventType;

/**
 * Admin search of the access log (AC-BC01-22), newest first; a {@code null} filter value matches
 * everything ({@code userAccountId == null}: all accounts).
 */
public record SearchAccessLog(
    UserAccountId userAccountId,
    AccessEventType eventType,
    Instant from,
    Instant to,
    String sourceIp,
    int page,
    int size)
    implements Query<Page<AccessLogEntryView>> {}
