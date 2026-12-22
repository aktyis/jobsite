package org.jobsite.cvjobanalysis.domain.port;

import java.util.UUID;

/** The seeker's decision on one extracted field as BC-04 stored it. */
public record ParseDecision(UUID fieldId, String decision, String correctedValue) {}
