package org.jobsite.jobseekerprofile.api.dto;

import java.time.Instant;

/** A short-lived download link and when it expires. */
public record SignedUrlResponse(String url, Instant expiresAt) {}
