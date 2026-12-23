package org.jobsite.backoffice.application.query;

import org.jobsite.backoffice.domain.model.FollowUpStatus;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** Follow-ups, newest first. */
public record ListAdminFollowUps(FollowUpStatus status, int page, int size, Actor actor)
    implements Query<Page<AdminFollowUpView>> {}
