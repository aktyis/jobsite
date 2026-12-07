package org.jobsite.identityaccess.api.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The current session (§12). */
public record SessionResponse(
    UUID userAccountId, List<String> roles, Instant idleExpiresAt, Instant warnAt) {}
