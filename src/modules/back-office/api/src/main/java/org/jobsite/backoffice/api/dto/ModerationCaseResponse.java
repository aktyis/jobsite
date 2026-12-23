package org.jobsite.backoffice.api.dto;

import java.util.List;
import java.util.UUID;

/** Answer of a moderation decision. */
public record ModerationCaseResponse(
    UUID moderationCaseId, UUID auditEntryId, String outcome, List<AdminStepResponse> steps) {}
