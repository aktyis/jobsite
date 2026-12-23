package org.jobsite.identityaccess.application.query;

/** The current password rules. */
public record PasswordPolicyView(
    int minLength,
    boolean requireUpper,
    boolean requireLower,
    boolean requireDigit,
    boolean requireSymbol) {}
