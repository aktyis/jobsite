package org.jobsite.jobseekerprofile.api.dto;

/** Body of {@code PUT /job-seekers/me/behavior-consent}. */
public record BehaviorConsentRequest(boolean consentGiven) {}
