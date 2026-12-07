package org.jobsite.identityaccess.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.identityaccess.domain.model.SessionId;

/** The live session (idle-expired → SESSION_EXPIRED, INV-BC01-10). */
public record GetCurrentSession(SessionId sessionId) implements Query<SessionView> {}
