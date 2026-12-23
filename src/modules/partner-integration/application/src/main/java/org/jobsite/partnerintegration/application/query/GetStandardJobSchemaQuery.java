package org.jobsite.partnerintegration.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** The standard job schema in one language; public, no actor. */
public record GetStandardJobSchemaQuery(Language language)
    implements Query<StandardJobSchemaView> {}
