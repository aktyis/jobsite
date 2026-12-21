package org.jobsite.content.domain.model;

import java.time.Instant;
import java.util.Objects;
import org.jobsite.buildingblocks.sharedkernel.Language;

/**
 * Anonymous "was this helpful?" feedback (package §5.3): immutable, no user id (INV-11). New rows
 * come from {@code HelpFeedbackFactory}.
 *
 * @param id identity
 * @param helpArticleRef the rated help article
 * @param helpful yes / no
 * @param comment optional comment (at most 500 characters)
 * @param commentLanguage language of the comment ({@code null} without comment)
 * @param submittedAt submission time
 */
public record HelpFeedback(
    HelpFeedbackId id,
    ContentRef helpArticleRef,
    boolean helpful,
    String comment,
    Language commentLanguage,
    Instant submittedAt) {

  public static final int MAX_COMMENT_LENGTH = 500;

  /** Checks the required parts and the comment length (INV-07). */
  public HelpFeedback {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(helpArticleRef, "helpArticleRef");
    Objects.requireNonNull(submittedAt, "submittedAt");
    if (comment != null && comment.length() > MAX_COMMENT_LENGTH) {
      throw new IllegalArgumentException("comment longer than " + MAX_COMMENT_LENGTH);
    }
  }
}
