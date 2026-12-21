package org.jobsite.employer.api.dto;

import java.time.Instant;

/** A signed, expiring document URL. */
public record SignedUrlResponse(String url, Instant expiresAt) {}
