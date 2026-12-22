package org.jobsite.partnerintegration.domain.model;

/**
 * One column mapping (package §5.1). Validated when a draft is saved, not on construction.
 *
 * @param partnerField the CSV column header
 * @param standardField the target standard field
 * @param transform optional transform, may be {@code null}
 */
public record FieldMapping(
    String partnerField, StandardField standardField, FieldTransform transform) {}
