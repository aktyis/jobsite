package org.jobsite.taxonomy.contracts.api;

import java.time.Instant;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.taxonomy.contracts.events.TaxonomyChange;

/**
 * A published taxonomy release.
 *
 * @param version release version
 * @param publishedAt publish time
 * @param changes the changes (same type as in #36)
 */
public record TaxonomyReleaseView(
    TaxonomyVersion version, Instant publishedAt, List<TaxonomyChange> changes) {}
