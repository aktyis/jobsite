package org.jobsite.applicationtracking.application.query;

import org.jobsite.applicationtracking.domain.model.ApplicationId;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** One of the signed-in seeker's applications with its history. */
public record GetMyApplication(ApplicationId applicationId, Actor actor)
    implements Query<SeekerApplicationDetail> {}
