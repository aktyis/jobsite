package org.jobsite.cvjobanalysis.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.cvjobanalysis.domain.model.ExpandedQuery;

/** Semantic expansion of a search text (1 to 200 characters). */
public record ExpandQuery(String text, Language language) implements Query<ExpandedQuery> {}
