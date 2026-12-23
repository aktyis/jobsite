package org.jobsite.backoffice.domain.model;

/** Result of ModerateJobPosting: the case and its steps. */
public record ModerationCaseResult(
    ModerationCaseId moderationCaseId, CompositeAdminActionResult result) {}
