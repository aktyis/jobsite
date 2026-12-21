package org.jobsite.jobseekerprofile.api.dto;

/** Answer of {@code PUT /job-seekers/me/behavior-consent}. */
public record BehaviorConsentResponse(boolean consentGiven) {}
