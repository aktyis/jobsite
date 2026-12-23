package org.jobsite.backoffice.application.command;

import java.time.Duration;
import java.util.UUID;
import org.jobsite.buildingblocks.application.Command;

/** System: one attempt of a stored follow-up. */
public record RetryAdminFollowUp(UUID followUpId, Duration retryInterval, Duration giveUpAfter)
    implements Command<Void> {}
