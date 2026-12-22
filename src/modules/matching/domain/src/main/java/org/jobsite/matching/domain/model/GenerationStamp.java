package org.jobsite.matching.domain.model;

import java.time.Instant;
import org.jobsite.buildingblocks.domain.ValueObject;

/** Which policy version and when a shortlist was last generated. */
public record GenerationStamp(PolicyVersionNumber policyVersion, Instant generatedAt)
    implements ValueObject {}
