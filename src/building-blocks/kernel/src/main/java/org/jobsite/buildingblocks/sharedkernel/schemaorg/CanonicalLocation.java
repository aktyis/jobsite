package org.jobsite.buildingblocks.sharedkernel.schemaorg;

/**
 * Location of a {@link CanonicalJobPosting} (Foundations §5.2.1). No validation (K-08).
 *
 * @param governorate governorate code or name, may be {@code null}
 * @param locality locality code or name, may be {@code null}
 */
public record CanonicalLocation(String governorate, String locality) {}
