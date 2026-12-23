package org.jobsite.identityaccess.api.dto;

/** Body of {@code POST /account-activations/resends} (§12). */
public record ResendRequest(String mobile) {}
