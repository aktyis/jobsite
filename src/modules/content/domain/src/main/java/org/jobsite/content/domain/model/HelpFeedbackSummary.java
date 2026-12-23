package org.jobsite.content.domain.model;

import java.util.List;

/**
 * Feedback counts of one help article (package §10).
 *
 * @param helpArticleRef the article
 * @param helpfulCount yes votes
 * @param notHelpfulCount no votes
 * @param recentComments newest rows with a comment first
 */
public record HelpFeedbackSummary(
    ContentRef helpArticleRef,
    long helpfulCount,
    long notHelpfulCount,
    List<HelpFeedback> recentComments) {

  /** Copies the comments ({@code null} = none). */
  public HelpFeedbackSummary {
    recentComments = recentComments == null ? List.of() : List.copyOf(recentComments);
  }

  /** Total votes. */
  public long total() {
    return helpfulCount + notHelpfulCount;
  }

  /** helpful / total; 0.0 without votes (Q-BC06-PL-14). */
  public double helpfulRatio() {
    long total = total();
    return total == 0 ? 0.0 : (double) helpfulCount / total;
  }
}
