package org.jobsite.taxonomy.application.query;

import java.io.InputStream;
import java.util.List;
import org.jobsite.buildingblocks.application.Query;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.events.TaxonomyItemType;

/**
 * The row errors an {@code ImportTaxonomyCsvCommand} with this file would report (empty if it is
 * valid); used by the API to list {@code rowErrors[]} of a {@code TAXONOMY_CSV_INVALID} reject.
 */
public record CheckTaxonomyCsv(TaxonomyItemType type, ReferenceListKey key, InputStream csv)
    implements Query<List<ImportRowError>> {}
