package org.jobsite.employer.api.dto;

/** Verification status for members (Q-BC05-P16). */
public record VerificationStatusResponse(
    String verificationStatus, String requestState, String nextStepMessageKey) {}
