package org.jobsite.content.application.query;

import org.jobsite.buildingblocks.application.Query;
import org.jobsite.buildingblocks.sharedkernel.Actor;

/**
 * Feedback results of one help article (US-78 AC2).
 *
 * @param helpArticleRef help article ref
 * @param recentComments 0-50 newest comments
 * @param actor caller (CONTENT_EDITOR or ADMIN with MFA)
 */
public record GetHelpFeedbackSummary(String helpArticleRef, int recentComments, Actor actor)
    implements Query<HelpFeedbackSummaryView> {}
