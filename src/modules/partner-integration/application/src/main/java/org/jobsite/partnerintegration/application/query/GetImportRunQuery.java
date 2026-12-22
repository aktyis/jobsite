package org.jobsite.partnerintegration.application.query;

import java.util.UUID;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;
import org.jobsite.buildingblocks.sharedkernel.PartnerId;

/** One import run of a partner; owner or ADMIN. */
public record GetImportRunQuery(Actor actor, PartnerId partnerId, UUID importRunId)
    implements Query<ImportRunView> {}
