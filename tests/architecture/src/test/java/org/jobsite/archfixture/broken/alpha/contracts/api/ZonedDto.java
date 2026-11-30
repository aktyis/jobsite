package org.jobsite.archfixture.broken.alpha.contracts.api;

import java.time.ZonedDateTime;

/** S34a: no ZonedDateTime in contracts. */
public record ZonedDto(ZonedDateTime at) {}
