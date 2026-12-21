package org.jobsite.jobseekerprofile.api.dto;

import java.time.Instant;

/** Answer of {@code PUT /job-seekers/me/behavior-consent}. */
public record BehaviorConsentResponse(boolean consentGiven, Instant changedAt) {}
