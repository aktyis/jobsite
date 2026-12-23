package org.jobsite.applicationtracking.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The signed-in seeker's applications, newest first. */
public record ListMyApplications(Actor actor, int page, int size)
    implements Query<Page<SeekerApplicationView>> {}
