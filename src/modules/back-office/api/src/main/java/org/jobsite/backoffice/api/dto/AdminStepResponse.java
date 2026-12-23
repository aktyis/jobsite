package org.jobsite.backoffice.api.dto;

import java.util.UUID;

/** One step of a routed command. */
public record AdminStepResponse(
    String action, String targetId, UUID auditEntryId, String outcome, String ownerErrorCode) {}
