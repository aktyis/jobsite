package org.jobsite.partnerintegration.application.query;

import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** All data mapping versions of a partner, newest version first; owner or ADMIN. */
public record GetDataMappingsQuery(Actor actor, PartnerId partnerId)
    implements Query<List<DataMappingVersionView>> {}
