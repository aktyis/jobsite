package org.jobsite.backoffice.application.query;

import java.time.Instant;
import org.jobsite.backoffice.domain.model.ActionOutcome;
import org.jobsite.backoffice.domain.model.AdminAuditEntryId;
import org.jobsite.backoffice.domain.model.ModerationCaseId;
import org.jobsite.backoffice.domain.model.ModerationDecision;
import org.jobsite.backoffice.domain.model.ModerationReasonCode;

/** One moderation case. */
public record ModerationCaseView(
    ModerationCaseId id,
    ModerationDecision decision,
    ModerationReasonCode reasonCode,
    String reason,
    ActionOutcome outcome,
    String ownerErrorCode,
    Instant decidedAt,
    AdminAuditEntryId auditEntryId) {}
