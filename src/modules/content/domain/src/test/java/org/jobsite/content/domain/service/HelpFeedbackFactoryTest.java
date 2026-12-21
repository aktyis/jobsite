package org.jobsite.content.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedback;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** INV-07 / INV-11 and the comment-language rule. */
@Tag("BC-06")
class HelpFeedbackFactoryTest {

  private static final Instant NOW = Instant.parse("2026-12-10T09:00:00Z");
  private static final UUID ID = UUID.fromString("00000000-0000-4000-a000-0000000000f1");
  private static final ContentRef REF = new ContentRef("301");

  private final HelpFeedbackFactory factory =
      new HelpFeedbackFactory(Clock.fixed(NOW, ZoneOffset.UTC), () -> ID);

  @Test
  void commentWithLanguageIsKept() {
    Result<HelpFeedback> r = factory.create(REF, false, "الرمز لم يصل", Language.AR);

    assertThat(r.isSuccess()).isTrue();
    HelpFeedback f = r.value();
    assertThat(f.id().value()).isEqualTo(ID);
    assertThat(f.helpArticleRef()).isEqualTo(REF);
    assertThat(f.helpful()).isFalse();
    assertThat(f.comment()).isEqualTo("الرمز لم يصل");
    assertThat(f.commentLanguage()).isEqualTo(Language.AR);
    assertThat(f.submittedAt()).isEqualTo(NOW);
  }

  @Test
  void commentWithoutLanguageIsRejected() {
    Result<HelpFeedback> r = factory.create(REF, true, "useful", null);

    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(ContentErrors.FEEDBACK_COMMENT_LANGUAGE_REQUIRED);
  }

  @Test
  void noCommentNeedsNoLanguageAndDropsAGivenOne() {
    HelpFeedback none = factory.create(REF, true, null, null).value();
    assertThat(none.comment()).isNull();
    assertThat(none.commentLanguage()).isNull();
    assertThat(none.helpful()).isTrue();

    HelpFeedback blank = factory.create(REF, true, "   ", Language.EN).value();
    assertThat(blank.comment()).isNull();
    assertThat(blank.commentLanguage()).isNull();
  }

  @Test
  void fiveHundredCharactersPassAndFiveHundredOneFail() {
    assertThat(factory.create(REF, false, "x".repeat(500), Language.EN).isSuccess()).isTrue();

    Result<HelpFeedback> tooLong = factory.create(REF, false, "x".repeat(501), Language.EN);
    assertThat(tooLong.error().code()).isEqualTo(ContentErrors.FEEDBACK_COMMENT_TOO_LONG);
  }

  @Test
  void tooLongWinsOverMissingLanguage() {
    Result<HelpFeedback> r = factory.create(REF, false, "x".repeat(501), null);
    assertThat(r.error().code()).isEqualTo(ContentErrors.FEEDBACK_COMMENT_TOO_LONG);
  }
}
