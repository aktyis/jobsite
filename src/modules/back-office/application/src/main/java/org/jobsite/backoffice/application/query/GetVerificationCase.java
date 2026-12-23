package org.jobsite.backoffice.application.query;

import org.jobsite.backoffice.domain.model.VerificationCase;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** A queued open case. */
public record GetVerificationCase(EmployerId employerId, Actor actor)
    implements Query<VerificationCase> {}
