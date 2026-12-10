package org.jobsite.content.domain.service;

import java.time.Clock;
import java.util.Objects;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedback;
import org.jobsite.content.domain.model.HelpFeedbackId;

/**
 * INV-07 factory: a blank comment is no comment; a comment longer than 500 characters fails {@code
 * CONTENT_FEEDBACK_COMMENT_TOO_LONG}; a comment needs its language. No user id (INV-11).
 */
public final class HelpFeedbackFactory {

  private final Clock clock;
  private final IdGenerator ids;

  public HelpFeedbackFactory(Clock clock, IdGenerator ids) {
    this.clock = Objects.requireNonNull(clock, "clock");
    this.ids = Objects.requireNonNull(ids, "ids");
  }

  public Result<HelpFeedback> create(
      ContentRef ref, boolean helpful, String comment, Language commentLanguage) {
    String text = comment == null || comment.isBlank() ? null : comment;
    if (text != null && text.length() > HelpFeedback.MAX_COMMENT_LENGTH) {
      return Result.failure(ContentErrors.commentTooLong());
    }
    if (text != null && commentLanguage == null) {
      return Result.failure(ContentErrors.commentLanguageRequired());
    }
    return Result.success(
        new HelpFeedback(
            new HelpFeedbackId(ids.newUuid()),
            ref,
            helpful,
            text,
            text == null ? null : commentLanguage,
            clock.instant()));
  }
}
