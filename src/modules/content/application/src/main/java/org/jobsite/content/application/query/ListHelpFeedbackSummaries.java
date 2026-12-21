package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * Feedback results of every rated help article (US-78 AC2).
 *
 * @param sort {@code notHelpfulRatio} or {@code total} (descending)
 * @param page page
 * @param size size
 * @param actor caller (CONTENT_EDITOR or ADMIN with MFA)
 */
public record ListHelpFeedbackSummaries(String sort, int page, int size, Actor actor)
    implements Query<Page<HelpFeedbackSummaryView>> {}
