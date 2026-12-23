package org.jobsite.backoffice.api.dto;

import java.util.List;
import java.util.UUID;

/** Answer of a routed command. */
public record AdminActionResponse(
    UUID auditEntryId, String outcome, List<AdminStepResponse> steps) {}
