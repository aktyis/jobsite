package org.jobsite.content.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.application.query.FakeReader;
import org.jobsite.content.application.query.Samples;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedback;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.domain.model.HelpFeedbackSort;
import org.jobsite.content.domain.model.HelpFeedbackSummary;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;
import org.jobsite.content.domain.service.HelpFeedbackFactory;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Package §14.1 with the comment-language rule; nothing stored on failure. */
@Tag("BC-06")
class SubmitHelpFeedbackHandlerTest {

  private static final UUID ID = UUID.fromString("00000000-0000-4000-a000-0000000000f1");
  private final List<HelpFeedback> saved = new ArrayList<>();
  private final List<Language> askedLanguages = new ArrayList<>();

  private final HelpFeedbackRepository repo =
      new HelpFeedbackRepository() {
        @Override
        public void save(HelpFeedback f) {
          saved.add(f);
        }

        @Override
        public Optional<HelpFeedback> findById(HelpFeedbackId id) {
          return Optional.empty();
        }

        @Override
        public HelpFeedbackSummary summaryFor(ContentRef ref, int recent) {
          throw new UnsupportedOperationException();
        }

        @Override
        public ContentPage<HelpFeedbackSummary> summaries(
            HelpFeedbackSort sort, int page, int size, int recent) {
          throw new UnsupportedOperationException();
        }
      };

  private SubmitHelpFeedbackHandler handler(Language availableIn, boolean retired) {
    FakeReader fake =
        new FakeReader()
            .on(
                "findHelp",
                a -> {
                  Language l = (Language) a[1];
                  askedLanguages.add(l);
                  return l == availableIn
                      ? Optional.of(Samples.help(((ContentRef) a[0]).value(), l, retired))
                      : Optional.empty();
                });
    return new SubmitHelpFeedbackHandler(
        new HelpArticleVerifier(fake.reader()),
        repo,
        new HelpFeedbackFactory(
            Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneOffset.UTC), () -> ID));
  }

  @Test
  void commentWithLanguageIsSaved() {
    Result<HelpFeedbackId> r =
        handler(Language.EN, false)
            .handle(new SubmitHelpFeedbackCommand("301", false, "unclear", Language.EN));

    assertThat(r.value().value()).isEqualTo(ID);
    assertThat(saved)
        .singleElement()
        .satisfies(f -> {
          assertThat(f.comment()).isEqualTo("unclear");
          assertThat(f.commentLanguage()).isEqualTo(Language.EN);
          assertThat(f.helpArticleRef().value()).isEqualTo("301");
        });
    assertThat(askedLanguages).containsExactly(Language.EN);
  }

  @Test
  void commentWithoutLanguageIsRejectedAndNothingSaved() {
    Result<HelpFeedbackId> r =
        handler(Language.AR, false)
            .handle(new SubmitHelpFeedbackCommand("301", true, "useful", null));

    assertThat(r.error().code()).isEqualTo(ContentErrors.FEEDBACK_COMMENT_LANGUAGE_REQUIRED);
    assertThat(saved).isEmpty();
  }

  @Test
  void withoutCommentArabicIsTriedFirstThenEnglish() {
    assertThat(
            handler(Language.EN, false)
                .handle(new SubmitHelpFeedbackCommand("301", true, null, null))
                .isSuccess())
        .isTrue();
    assertThat(askedLanguages).containsExactly(Language.AR, Language.EN);
    assertThat(saved).singleElement().satisfies(f -> assertThat(f.commentLanguage()).isNull());
  }

  @Test
  void unknownRetiredOrInvalidRefIsHelpArticleNotFound() {
    assertThat(
            handler(null, false)
                .handle(new SubmitHelpFeedbackCommand("999", true, null, null))
                .error()
                .code())
        .isEqualTo(ContentErrors.HELP_ARTICLE_NOT_FOUND);
    assertThat(
            handler(Language.AR, true)
                .handle(new SubmitHelpFeedbackCommand("302", true, null, null))
                .error()
                .code())
        .isEqualTo(ContentErrors.HELP_ARTICLE_NOT_FOUND);
    assertThat(
            handler(Language.AR, false)
                .handle(new SubmitHelpFeedbackCommand(" ", true, null, null))
                .error()
                .code())
        .isEqualTo(ContentErrors.HELP_ARTICLE_NOT_FOUND);
    assertThat(saved).isEmpty();
  }

  @Test
  void tooLongCommentIsRejected() {
    assertThat(
            handler(Language.EN, false)
                .handle(new SubmitHelpFeedbackCommand("301", false, "x".repeat(501), Language.EN))
                .error()
                .code())
        .isEqualTo(ContentErrors.FEEDBACK_COMMENT_TOO_LONG);
    assertThat(saved).isEmpty();
  }
}
