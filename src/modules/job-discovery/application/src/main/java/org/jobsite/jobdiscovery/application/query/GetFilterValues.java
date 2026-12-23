package org.jobsite.jobdiscovery.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.domain.model.FilterValues;

/** The values of the search filters. */
public record GetFilterValues(Language lang) implements Query<FilterValues> {}
