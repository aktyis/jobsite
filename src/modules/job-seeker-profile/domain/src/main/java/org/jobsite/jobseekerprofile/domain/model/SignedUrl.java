package org.jobsite.jobseekerprofile.domain.model;

import java.net.URI;
import java.time.Instant;

/** A signed, expiring download URL. */
public record SignedUrl(URI url, Instant expiresAt) {}
