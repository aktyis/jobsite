package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;

/** CSV of the current published items of a type (BC-02 §10, BC02-Q04); key for reference items. */
public record ExportTaxonomyCsv(TaxonomyItemType type, ReferenceListKey key, boolean includeRetired)
    implements Query<String> {}
