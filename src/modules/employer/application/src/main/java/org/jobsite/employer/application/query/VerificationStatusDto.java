package org.jobsite.employer.application.query;

/** Verification status, latest request state (or null) and the next-step message key. */
public record VerificationStatusDto(
    String verificationStatus, String requestState, String nextStepMessageKey) {}
