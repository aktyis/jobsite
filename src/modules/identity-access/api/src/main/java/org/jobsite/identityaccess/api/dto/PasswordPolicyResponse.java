package org.jobsite.identityaccess.api.dto;

/** The current password rules (§12). */
public record PasswordPolicyResponse(
    int minLength,
    boolean requireUpper,
    boolean requireLower,
    boolean requireDigit,
    boolean requireSymbol) {}
