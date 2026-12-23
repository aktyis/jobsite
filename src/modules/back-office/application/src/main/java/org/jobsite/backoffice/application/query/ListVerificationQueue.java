package org.jobsite.backoffice.application.query;

import org.jobsite.backoffice.domain.model.QueueState;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The verification queue, oldest first. */
public record ListVerificationQueue(QueueState state, int page, int size, Actor actor)
    implements Query<Page<VerificationQueueItem>> {}
