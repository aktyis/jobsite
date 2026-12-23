package org.jobsite.jobposting.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.jobposting.contracts.api.StandardJobSchemaView;

public record StandardSchemaQuery() implements Query<StandardJobSchemaView> {}
