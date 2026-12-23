package org.jobsite.partnerintegration.domain.model;

import org.jobsite.buildingblocks.sharedkernel.schemaorg.CanonicalJobPosting;

/** A translated job with its source attribution and external reference (package §7). */
public record TaggedJob(
    CanonicalJobPosting job, SourceAttribution attribution, ExternalJobRef ref) {}
