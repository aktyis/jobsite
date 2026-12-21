package org.jobsite.content.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.contracts.Page;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.api.dto.HelpSummaryResponse;
import org.jobsite.content.application.query.HelpArticleView;
import org.jobsite.content.application.query.HelpSummaryView;
import org.jobsite.content.application.query.MediaView;
import org.jobsite.content.application.query.PolicyPageView;
import org.jobsite.content.domain.model.ContentErrors;
import org.jobsite.content.domain.model.HelpKind;
import org.jobsite.content.domain.model.MediaType;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Arch review S-4: explicit wire values for domain enums; S-6: 400 vs 422 for feedback. */
@Tag("BC-06")
class ContentApiMapperTest {

  private static final Instant T = Instant.parse("2026-12-01T00:00:00Z");

  @Test
  void everyHelpKindHasAWireValueThatParsesBack() {
    for (HelpKind k : HelpKind.values()) {
      String wire = ContentApiMapper.wire(k);
      assertThat(wire).isEqualTo(k.name());
      assertThat(ContentApiMapper.helpKind(wire)).isEqualTo(k);
      assertThat(ContentApiMapper.helpKind(" " + wire.toLowerCase(java.util.Locale.ROOT)))
          .isEqualTo(k);
    }
    assertThat(ContentApiMapper.helpKind("NOPE")).isNull();
    assertThat(ContentApiMapper.helpKind(null)).isNull();
  }

  @Test
  void mediaTypesAndPolicyKeysHaveStableWireValues() {
    for (MediaType t : MediaType.values()) {
      assertThat(ContentApiMapper.wire(t)).isEqualTo(t.name());
    }
    for (PolicyPageKey k : PolicyPageKey.values()) {
      assertThat(ContentApiMapper.wire(k)).isEqualTo(k.name());
    }
    assertThat(ContentApiMapper.policyPageKey("privacy-policy"))
        .isEqualTo(PolicyPageKey.PRIVACY_POLICY);
    assertThat(ContentApiMapper.policyPageKey("cookie-policy"))
        .isEqualTo(PolicyPageKey.COOKIE_POLICY);
    assertThat(ContentApiMapper.policyPageKey("terms-of-use")).isNull();
    assertThat(ContentApiMapper.policyPageKey("PRIVACY_POLICY")).isNull();
  }

  @Test
  void viewsMapFieldForField() {
    MediaView video =
        new MediaView(
            MediaType.VIDEO,
            URI.create("https://cdn.example/v.mp4"),
            "alt",
            URI.create("https://cdn.example/v.vtt"),
            "t");
    var help =
        ContentApiMapper.helpArticle(
            new HelpArticleView(
                "301",
                "s",
                HelpKind.CONTRACT_TYPE,
                "topic",
                Language.EN,
                Set.of(Language.EN),
                "title",
                "<p>b</p>",
                List.of(video),
                T));
    assertThat(help.kind()).isEqualTo("CONTRACT_TYPE");
    assertThat(help.ref()).isEqualTo("301");
    assertThat(help.media())
        .singleElement()
        .satisfies(m -> {
          assertThat(m.type()).isEqualTo("VIDEO");
          assertThat(m.captionsUrl()).hasToString("https://cdn.example/v.vtt");
          assertThat(m.transcript()).isEqualTo("t");
        });
    assertThat(help.lastUpdatedAt()).isEqualTo(T);

    Page<HelpSummaryResponse> page =
        ContentApiMapper.helpPage(
            new Page<>(
                List.of(new HelpSummaryView("1", "a", HelpKind.FAQ, "t", null, Language.AR, T)),
                2,
                5,
                11));
    assertThat(page.page()).isEqualTo(2);
    assertThat(page.size()).isEqualTo(5);
    assertThat(page.totalItems()).isEqualTo(11);
    assertThat(page.items()).singleElement().satisfies(h -> assertThat(h.kind()).isEqualTo("FAQ"));

    var policy =
        ContentApiMapper.policyPage(
            new PolicyPageView(PolicyPageKey.COOKIE_POLICY, Language.AR, "t", "<p/>", T));
    assertThat(policy.key()).isEqualTo("COOKIE_POLICY");
    assertThat(policy.lastUpdatedAt()).isEqualTo(T);
  }

  @Test
  void commentTooLongIs422AndMissingCommentLanguageIs400() {
    assertThat(ContentProblemAdvice.statusOf(ContentErrors.commentTooLong()))
        .isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    assertThat(ContentProblemAdvice.statusOf(ContentErrors.commentLanguageRequired()))
        .isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(ContentProblemAdvice.statusOf(ContentErrors.webhookUnauthorized()))
        .isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(ContentProblemAdvice.statusOf(ContentErrors.sourceUnavailable()))
        .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(ContentProblemAdvice.statusOf(Error.validation("CONTENT_OTHER", "x")))
        .isEqualTo(HttpStatus.BAD_REQUEST);
  }
}
