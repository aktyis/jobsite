package org.jobsite.content.application.query;

import java.util.List;
import org.jobsite.content.domain.model.HelpFeedbackSummary;

/**
 * Feedback results of one help article (package §10).
 *
 * @param ref help article ref
 * @param helpfulCount yes votes
 * @param notHelpfulCount no votes
 * @param helpfulRatio helpful / total (0.0 without votes)
 * @param recentComments newest first
 */
public record HelpFeedbackSummaryView(
    String ref,
    long helpfulCount,
    long notHelpfulCount,
    double helpfulRatio,
    List<FeedbackCommentView> recentComments) {

  static HelpFeedbackSummaryView of(HelpFeedbackSummary s) {
    return new HelpFeedbackSummaryView(
        s.helpArticleRef().value(),
        s.helpfulCount(),
        s.notHelpfulCount(),
        s.helpfulRatio(),
        s.recentComments().stream()
            .map(f -> new FeedbackCommentView(f.comment(), f.commentLanguage(), f.submittedAt()))
            .toList());
  }
}
