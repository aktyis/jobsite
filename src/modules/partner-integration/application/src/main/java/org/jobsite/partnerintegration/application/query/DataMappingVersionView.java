package org.jobsite.partnerintegration.application.query;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.partnerintegration.domain.model.FieldMapping;
import org.jobsite.partnerintegration.domain.model.StandardField;

/**
 * One data mapping version. {@code unmappedRequiredFields} are the required standard fields the
 * version does not cover yet (a warning on a DRAFT, AC-BC08-05).
 */
public record DataMappingVersionView(
    int version,
    String state,
    Set<FieldMapping> fieldMappings,
    List<StandardField> unmappedRequiredFields,
    Instant savedAt,
    Instant activatedAt,
    Instant retiredAt) {}
