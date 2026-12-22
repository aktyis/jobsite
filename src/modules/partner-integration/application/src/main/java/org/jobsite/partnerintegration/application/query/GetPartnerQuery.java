package org.jobsite.partnerintegration.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** One partner (REST GET /partners/{id}); owner or ADMIN. */
public record GetPartnerQuery(Actor actor, PartnerId partnerId)
    implements Query<PartnerDetailsView> {}
