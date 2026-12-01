package org.jobsite.documentlanguage.contracts.api;

import java.net.URI;
import java.time.Instant;

/**
 * A time-limited download URL.
 *
 * @param url the URL
 * @param expiresAt expiry time
 */
public record SignedUrlView(URI url, Instant expiresAt) {}
