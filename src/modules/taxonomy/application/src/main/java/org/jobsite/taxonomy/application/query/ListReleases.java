package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;

/** The release log, paged (BC-02 §10; page ≥ 0, size 1..100). */
public record ListReleases(int page, int size) implements Query<Page<TaxonomyReleaseView>> {}
