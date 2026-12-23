package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.identityaccess.application.query.SessionView;
import org.jobsite.identityaccess.domain.model.SessionId;

/** Moves the idle expiry to now + idle timeout (AC-BC01-16). */
public record ExtendSessionCommand(SessionId sessionId) implements Command<SessionView> {}
