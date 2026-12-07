package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.identityaccess.domain.model.SessionId;

/** Ends the session (AC-BC01-21). */
public record LogOutCommand(SessionId sessionId) implements Command<Void> {}
