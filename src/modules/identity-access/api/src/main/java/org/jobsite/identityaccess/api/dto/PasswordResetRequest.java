package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /password-reset-requests} (§12). */
public record PasswordResetRequest(String loginName) {}
