package org.jobsite.jobseekerprofile.api.dto;

/** Answer of the onboarding level completion. */
public record OnboardingStatusResponse(int level, boolean eligibleForMatching) {}
