package org.jobsite.content.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.content.acceptance.support.ContentFixtures.FOREIGN_EMBED;
import static org.jobsite.content.acceptance.support.ContentFixtures.H_PROFILE;
import static org.jobsite.content.acceptance.support.ContentFixtures.LOOKALIKE_EMBEDS;
import static org.jobsite.content.acceptance.support.ContentFixtures.VIDEO_BARE;
import static org.jobsite.content.acceptance.support.ContentFixtures.VIDEO_CAPTIONED;
import static org.jobsite.content.acceptance.support.ContentFixtures.VIDEO_CAPTIONS;
import static org.jobsite.content.acceptance.support.ContentFixtures.VIDEO_TRANSCRIBED;
import static org.jobsite.content.acceptance.support.ContentFixtures.YOUTUBE_EMBED;
import static org.jobsite.content.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.acceptance.support.ContentHarness;
import org.jobsite.content.application.query.GetGuidedTours;
import org.jobsite.content.application.query.GetHelpArticle;
import org.jobsite.content.application.query.GuidedTourView;
import org.jobsite.content.application.query.HelpArticleView;
import org.jobsite.content.application.query.MediaView;
import org.jobsite.content.application.query.TourStepView;
import org.jobsite.content.contracts.api.AudienceRole;
import org.jobsite.content.domain.model.MediaType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5 — GetGuidedTours (US-79 AC1 content part; tours for the role plus ALL, Q-BC06-PL-13) and
 * accessible media in help content (US-79 AC2, AC3; INV-05; NFR-82; Q-BC06-PL-07 placeholder).
 */
@Tag("BC-06")
class GuidedToursAndMediaAcceptanceTest {

  private final ContentHarness content = new ContentHarness();

  private List<GuidedTourView> tours(AudienceRole role) {
    return assertSuccess(content.bus.ask(new GetGuidedTours(role, Language.EN)));
  }

  @Test
  @DisplayName(
      "T-BC06-A15 AC-BC06-18 GetGuidedTours(JOB_SEEKER) returns the seeker tour and the ALL tour, steps ordered by order")
  void seekerTours() {
    List<GuidedTourView> tours = tours(AudienceRole.JOB_SEEKER);

    assertThat(tours)
        .extracting(GuidedTourView::tourKey)
        .containsExactlyInAnyOrder("seeker-first-steps", "help-center-tour");
    GuidedTourView seeker =
        tours.stream().filter(t -> t.tourKey().equals("seeker-first-steps")).findFirst().get();
    assertThat(seeker.role()).isEqualTo(AudienceRole.JOB_SEEKER);
    assertThat(seeker.language()).isEqualTo(Language.EN);
    assertThat(seeker.steps()).extracting(TourStepView::order).containsExactly(1, 2, 3);
    assertThat(seeker.steps())
        .extracting(TourStepView::targetKey)
        .containsExactly("profile-menu", "search-bar", "alerts");
  }

  @Test
  @DisplayName(
      "T-BC06-A15 AC-BC06-18 GetGuidedTours(EMPLOYER) returns the employer tour and the ALL tour, no seeker or partner tour")
  void employerTours() {
    List<GuidedTourView> tours = tours(AudienceRole.EMPLOYER);

    assertThat(tours)
        .extracting(GuidedTourView::tourKey)
        .containsExactlyInAnyOrder("employer-first-steps", "help-center-tour");
    assertThat(
            tours.stream()
                .filter(t -> t.tourKey().equals("employer-first-steps"))
                .findFirst()
                .get()
                .steps())
        .extracting(TourStepView::order)
        .containsExactly(1, 2);
  }

  @Test
  @DisplayName("AC-BC06-18 tours are served in Arabic")
  void arabicTours() {
    List<GuidedTourView> tours =
        assertSuccess(content.bus.ask(new GetGuidedTours(AudienceRole.JOB_SEEKER, Language.AR)));

    assertThat(tours).isNotEmpty().allSatisfy(t -> assertThat(t.language()).isEqualTo(Language.AR));
  }

  private List<MediaView> profileMedia() {
    HelpArticleView view =
        assertSuccess(content.bus.ask(new GetHelpArticle(H_PROFILE, Language.EN)));
    return view.media();
  }

  @Test
  @DisplayName(
      "T-BC06-A16 AC-BC06-19 AC-BC06-20 a help video with captions is exposed with its captionsUrl")
  void captionedVideo() {
    assertThat(profileMedia())
        .filteredOn(m -> VIDEO_CAPTIONED.equals(m.url()))
        .singleElement()
        .satisfies(m -> {
          assertThat(m.type()).isEqualTo(MediaType.VIDEO);
          assertThat(m.captionsUrl()).isEqualTo(VIDEO_CAPTIONS);
          assertThat(m.altText()).isEqualTo("Profile video");
        });
  }

  @Test
  @DisplayName(
      "AC-BC06-20 a help video with a transcript (no captions) is exposed with the transcript")
  void transcribedVideo() {
    assertThat(profileMedia())
        .filteredOn(m -> VIDEO_TRANSCRIBED.equals(m.url()))
        .singleElement()
        .satisfies(m -> {
          assertThat(m.type()).isEqualTo(MediaType.VIDEO);
          assertThat(m.transcript()).isEqualTo("Narrator: add your skills one by one.");
        });
  }

  @Test
  @DisplayName(
      "AC-BC06-19 an interactive guide (EMBED from an allow-listed host) is exposed; embeds from other or look-alike hosts and javascript: embeds are not")
  void embeds() {
    List<MediaView> media = profileMedia();

    assertThat(media)
        .filteredOn(m -> m.type() == MediaType.EMBED)
        .singleElement()
        .satisfies(m -> {
          assertThat(m.url()).isEqualTo(YOUTUBE_EMBED);
          assertThat(m.altText()).isEqualTo("Interactive guide");
        });
    assertThat(media).extracting(MediaView::url).doesNotContain(FOREIGN_EMBED);
    assertThat(media).extracting(MediaView::url).doesNotContainAnyElementsOf(LOOKALIKE_EMBEDS);
  }

  @Test
  @DisplayName(
      "AC-BC06-20 INV-05 a video without captions or transcript is replaced by a PLACEHOLDER (url null, altText kept)")
  void uncaptionedVideoReplaced() {
    List<MediaView> media = profileMedia();

    assertThat(media).extracting(MediaView::url).doesNotContain(VIDEO_BARE);
    assertThat(media)
        .filteredOn(m -> m.type() == MediaType.PLACEHOLDER)
        .singleElement()
        .satisfies(m -> {
          assertThat(m.url()).isNull();
          assertThat(m.altText()).isEqualTo("Uncaptioned video");
        });
    assertThat(media)
        .filteredOn(m -> m.type() == MediaType.VIDEO)
        .allSatisfy(m -> assertThat(m.captionsUrl() != null || m.transcript() != null).isTrue());
    assertThat(media).hasSize(4);
  }

  @Test
  @DisplayName("AC-BC06-07 INV-06 help article bodies are sanitized too")
  void helpBodySanitized() {
    HelpArticleView view =
        assertSuccess(content.bus.ask(new GetHelpArticle(H_PROFILE, Language.EN)));

    assertThat(view.bodyHtml()).contains("Add your skills.").doesNotContainIgnoringCase("<script");
    assertThat(view.bodyHtml()).doesNotContain("track()").doesNotContainIgnoringCase("javascript");
    assertThat(view.bodyHtml()).doesNotContainIgnoringCase("<object").contains("Help js link");
  }
}
