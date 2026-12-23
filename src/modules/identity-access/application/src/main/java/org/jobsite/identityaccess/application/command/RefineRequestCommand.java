package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * Per-request identity refinement (kernel {@code AuthenticatedRequestRefiner}; AC-BC01-15, 16, 28):
 * the actor from the credentials and the session reference ({@code sid}), if any.
 */
public record RefineRequestCommand(Actor actor, String sessionRef) implements Command<Actor> {}
