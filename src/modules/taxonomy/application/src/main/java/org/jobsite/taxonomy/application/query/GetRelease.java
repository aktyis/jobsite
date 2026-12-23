package org.jobsite.taxonomy.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;

/** One release (BC-02 §10); {@code null} version = the current release. */
public record GetRelease(TaxonomyVersion version) implements Query<TaxonomyReleaseView> {}
