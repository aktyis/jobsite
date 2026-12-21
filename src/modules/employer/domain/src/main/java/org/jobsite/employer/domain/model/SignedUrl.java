package org.jobsite.employer.domain.model;

import java.net.URI;
import java.time.Instant;
import org.jobsite.buildingblocks.domain.ValueObject;

/** A time-limited URL of a stored document. */
public record SignedUrl(URI url, Instant expiresAt) implements ValueObject {}
