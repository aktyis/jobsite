package org.jobsite.content.application.query;

import java.time.Instant;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * A recent feedback comment.
 *
 * @param comment text
 * @param commentLanguage language
 * @param submittedAt submission time
 */
public record FeedbackCommentView(String comment, Language commentLanguage, Instant submittedAt) {}
