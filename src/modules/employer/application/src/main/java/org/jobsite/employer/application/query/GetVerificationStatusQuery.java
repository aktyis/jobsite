package org.jobsite.employer.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;

/** Verification status for members (package §10, Q-BC05-P16). */
public record GetVerificationStatusQuery(EmployerId id, Actor actor)
    implements Query<VerificationStatusDto> {}
