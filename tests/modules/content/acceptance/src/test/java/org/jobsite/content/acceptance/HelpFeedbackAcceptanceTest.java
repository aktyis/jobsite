package org.jobsite.content.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_DRAFT_REF;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_FIXED_TERM_REF;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_OTP_REF;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_RETIRED_REF;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_WORKING_HOURS_REF;
import static org.jobsite.content.acceptance.support.ContentFixtures.T0;
import static org.jobsite.content.acceptance.support.ContentHarness.ADMIN;
import static org.jobsite.content.acceptance.support.ContentHarness.CONTENT_EDITOR;
import static org.jobsite.content.acceptance.support.ContentHarness.CONTENT_EDITOR_NO_MFA;
import static org.jobsite.content.acceptance.support.ContentHarness.EMPLOYER_OWNER;
import static org.jobsite.content.acceptance.support.ContentHarness.JOB_SEEKER;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertSuccess;

import java.time.Duration;
import java.util.List;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.acceptance.support.ContentHarness;
import org.jobsite.content.application.query.FeedbackCommentView;
import org.jobsite.content.application.query.GetHelpFeedbackSummary;
import org.jobsite.content.application.query.HelpFeedbackSummaryView;
import org.jobsite.content.application.query.ListHelpFeedbackSummaries;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedback;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S6 — SubmitHelpFeedback, GetHelpFeedbackSummary, ListHelpFeedbackSummaries (package §14.1
 * worked slice; US-78; INV-07, INV-08, INV-11; Q-BC06-PL-14 zero summary).
 */
@Tag("BC-06")
class HelpFeedbackAcceptanceTest {

  private final ContentHarness content = new ContentHarness();

  @Test
  @DisplayName(
      "T-BC06-A13 AC-BC06-16 SubmitHelpFeedback(ref, helpful=false, \"unclear\") stores an anonymous row at now")
  void submitStored() {
    HelpFeedbackId id = assertSuccess(content.submit(H_OTP_REF, false, "unclear", Language.EN));

    HelpFeedback row = content.feedback.findById(id).orElseThrow();
    assertThat(row.helpArticleRef()).isEqualTo(new ContentRef(H_OTP_REF));
    assertThat(row.helpful()).isFalse();
    assertThat(row.comment()).isEqualTo("unclear");
    assertThat(row.commentLanguage()).isEqualTo(Language.EN);
    assertThat(row.submittedAt()).isEqualTo(T0);
    assertThat(content.feedback.all()).hasSize(1);
  }

  @Test
  @DisplayName(
      "§14.1 AC-BC06-16 a guest submits Yes without a comment, and No with an Arabic comment")
  void yesWithoutCommentAndArabicComment() {
    HelpFeedbackId yes = assertSuccess(content.submit(H_OTP_REF, true, null, null));
    HelpFeedbackId no =
        assertSuccess(content.submit(H_OTP_REF, false, "الرمز لم يصل", Language.AR));

    HelpFeedback yesRow = content.feedback.findById(yes).orElseThrow();
    assertThat(yesRow.helpful()).isTrue();
    assertThat(yesRow.comment()).isNull();
    HelpFeedback noRow = content.feedback.findById(no).orElseThrow();
    assertThat(noRow.comment()).isEqualTo("الرمز لم يصل");
    assertThat(noRow.commentLanguage()).isEqualTo(Language.AR);
    assertThat(yes).isNotEqualTo(no);
  }

  @Test
  @DisplayName(
      "T-BC06-A13 AC-BC06-16 feedback for an unknown ref fails CONTENT_HELP_ARTICLE_NOT_FOUND; nothing stored")
  void unknownRef() {
    assertFailure(content.submit("h-999", true, null, null), "CONTENT_HELP_ARTICLE_NOT_FOUND");
    assertThat(content.feedback.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-07 AC-BC06-16 feedback for a retired, a draft or a news article fails CONTENT_HELP_ARTICLE_NOT_FOUND")
  void notPublishedHelp() {
    assertFailure(
        content.submit(H_RETIRED_REF, true, null, null), "CONTENT_HELP_ARTICLE_NOT_FOUND");
    assertFailure(content.submit(H_DRAFT_REF, true, null, null), "CONTENT_HELP_ARTICLE_NOT_FOUND");
    assertFailure(content.submit("n-101", true, null, null), "CONTENT_HELP_ARTICLE_NOT_FOUND");
    assertThat(content.feedback.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-07 AC-BC06-16 a comment of 501 characters fails CONTENT_FEEDBACK_COMMENT_TOO_LONG; 500 is accepted")
  void commentLength() {
    assertFailure(
        content.submit(H_OTP_REF, false, "x".repeat(501), Language.EN),
        "CONTENT_FEEDBACK_COMMENT_TOO_LONG");
    assertThat(content.feedback.all()).isEmpty();

    HelpFeedbackId id =
        assertSuccess(content.submit(H_OTP_REF, false, "x".repeat(500), Language.EN));
    assertThat(content.feedback.findById(id).orElseThrow().comment()).hasSize(500);
  }

  @Test
  @DisplayName(
      "T-BC06-A14 AC-BC06-17 3 yes and 1 no: summary helpful 3, notHelpful 1, ratio 0.75, recent comments newest first")
  void summary() {
    content.givenFeedback(H_OTP_REF, true, "clear");
    content.clock.advance(Duration.ofMinutes(1));
    content.givenFeedback(H_OTP_REF, true, null);
    content.clock.advance(Duration.ofMinutes(1));
    content.givenFeedback(H_OTP_REF, false, "unclear");
    content.clock.advance(Duration.ofMinutes(1));
    content.givenFeedback(H_OTP_REF, true, "thanks");
    content.givenFeedback(H_WORKING_HOURS_REF, false, "other article");

    HelpFeedbackSummaryView view =
        assertSuccess(content.bus.ask(new GetHelpFeedbackSummary(H_OTP_REF, 10, CONTENT_EDITOR)));

    assertThat(view.ref()).isEqualTo(H_OTP_REF);
    assertThat(view.helpfulCount()).isEqualTo(3);
    assertThat(view.notHelpfulCount()).isEqualTo(1);
    assertThat(view.helpfulRatio()).isCloseTo(0.75, within(1e-9));
    assertThat(view.recentComments())
        .extracting(FeedbackCommentView::comment)
        .containsExactly("thanks", "unclear", "clear");
    assertThat(view.recentComments().get(0).submittedAt()).isEqualTo(T0.plusSeconds(180));
    assertThat(view.recentComments().get(0).commentLanguage()).isEqualTo(Language.EN);
  }

  @Test
  @DisplayName("AC-BC06-17 recentComments limits the number of comments (newest kept)")
  void recentCommentsLimit() {
    for (String c : List.of("one", "two", "three")) {
      content.givenFeedback(H_OTP_REF, false, c);
      content.clock.advance(Duration.ofSeconds(10));
    }

    HelpFeedbackSummaryView view =
        assertSuccess(content.bus.ask(new GetHelpFeedbackSummary(H_OTP_REF, 2, ADMIN)));

    assertThat(view.recentComments())
        .extracting(FeedbackCommentView::comment)
        .containsExactly("three", "two");
    assertThat(view.notHelpfulCount()).isEqualTo(3);
  }

  @Test
  @DisplayName("Q-BC06-PL-14 a ref without feedback has a zero summary (ratio 0.0), no error")
  void emptySummary() {
    HelpFeedbackSummaryView view =
        assertSuccess(content.bus.ask(new GetHelpFeedbackSummary(H_OTP_REF, 5, CONTENT_EDITOR)));

    assertThat(view.helpfulCount()).isZero();
    assertThat(view.notHelpfulCount()).isZero();
    assertThat(view.helpfulRatio()).isZero();
    assertThat(view.recentComments()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC06-A14 AC-BC06-17 INV-08 summary for JOB_SEEKER / EMPLOYER_OWNER fails COMMON_FORBIDDEN; CONTENT_EDITOR without MFA fails COMMON_MFA_REQUIRED")
  void summaryAccess() {
    content.givenFeedback(H_OTP_REF, true, null);

    assertFailure(
        content.bus.ask(new GetHelpFeedbackSummary(H_OTP_REF, 5, JOB_SEEKER)), "COMMON_FORBIDDEN");
    assertFailure(
        content.bus.ask(new GetHelpFeedbackSummary(H_OTP_REF, 5, EMPLOYER_OWNER)),
        "COMMON_FORBIDDEN");
    assertFailure(
        content.bus.ask(new GetHelpFeedbackSummary(H_OTP_REF, 5, CONTENT_EDITOR_NO_MFA)),
        "COMMON_MFA_REQUIRED");
    assertSuccess(content.bus.ask(new GetHelpFeedbackSummary(H_OTP_REF, 5, ADMIN)));
  }

  @Test
  @DisplayName(
      "AC-BC06-17 ListHelpFeedbackSummaries(sort notHelpfulRatio) lists every article with feedback, highest not-helpful ratio first")
  void listByNotHelpfulRatio() {
    givenThreeArticlesWithFeedback();

    Page<HelpFeedbackSummaryView> page =
        assertSuccess(
            content.bus.ask(
                new ListHelpFeedbackSummaries("notHelpfulRatio", 0, 10, CONTENT_EDITOR)));

    assertThat(page.items())
        .extracting(HelpFeedbackSummaryView::ref)
        .containsExactly(H_WORKING_HOURS_REF, H_FIXED_TERM_REF, H_OTP_REF);
    assertThat(page.totalItems()).isEqualTo(3);
    assertThat(page.items().get(2).helpfulRatio()).isCloseTo(0.75, within(1e-9));
  }

  @Test
  @DisplayName("AC-BC06-17 ListHelpFeedbackSummaries(sort total) puts the most rated article first")
  void listByTotal() {
    givenThreeArticlesWithFeedback();

    Page<HelpFeedbackSummaryView> page =
        assertSuccess(content.bus.ask(new ListHelpFeedbackSummaries("total", 0, 10, ADMIN)));

    assertThat(page.items()).hasSize(3);
    assertThat(page.items().get(0).ref()).isEqualTo(H_OTP_REF);
    assertThat(page.items().get(0).helpfulCount() + page.items().get(0).notHelpfulCount())
        .isEqualTo(4);
  }

  @Test
  @DisplayName(
      "AC-BC06-17 INV-08 ListHelpFeedbackSummaries for JOB_SEEKER fails COMMON_FORBIDDEN; without MFA COMMON_MFA_REQUIRED")
  void listAccess() {
    givenThreeArticlesWithFeedback();

    assertFailure(
        content.bus.ask(new ListHelpFeedbackSummaries("total", 0, 10, JOB_SEEKER)),
        "COMMON_FORBIDDEN");
    assertFailure(
        content.bus.ask(new ListHelpFeedbackSummaries("total", 0, 10, CONTENT_EDITOR_NO_MFA)),
        "COMMON_MFA_REQUIRED");
  }

  private void givenThreeArticlesWithFeedback() {
    content.givenFeedback(H_OTP_REF, true, null);
    content.givenFeedback(H_OTP_REF, true, null);
    content.givenFeedback(H_OTP_REF, true, null);
    content.givenFeedback(H_OTP_REF, false, "unclear");
    content.givenFeedback(H_WORKING_HOURS_REF, false, null);
    content.givenFeedback(H_WORKING_HOURS_REF, false, "outdated");
    content.givenFeedback(H_FIXED_TERM_REF, true, null);
    content.givenFeedback(H_FIXED_TERM_REF, false, null);
  }
}
