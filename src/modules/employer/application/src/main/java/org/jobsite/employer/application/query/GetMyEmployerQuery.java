package org.jobsite.employer.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/** The employer of the calling member (package §10). */
public record GetMyEmployerQuery(Actor actor) implements Query<MyEmployerDto> {}
