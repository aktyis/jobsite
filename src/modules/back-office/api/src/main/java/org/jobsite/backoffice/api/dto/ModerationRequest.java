package org.jobsite.backoffice.api.dto;

import java.util.UUID;

/** A moderation decision. */
public record ModerationRequest(
    UUID jobPostingId, String decision, String reasonCode, String reason) {}
