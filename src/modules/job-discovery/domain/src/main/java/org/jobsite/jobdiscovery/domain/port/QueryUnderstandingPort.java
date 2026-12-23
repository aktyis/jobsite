package org.jobsite.jobdiscovery.domain.port;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.jobdiscovery.domain.model.ExpandedQuery;

/** BC-09 query expansion; the adapter enforces the 500 ms budget. */
public interface QueryUnderstandingPort {

  Result<ExpandedQuery> expand(String query, Language language);
}
