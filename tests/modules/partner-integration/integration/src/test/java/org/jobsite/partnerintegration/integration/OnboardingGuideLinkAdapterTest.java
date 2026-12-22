package org.jobsite.partnerintegration.integration;

import static org.assertj.core.api.Assertions.assertThat;

import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.partnerintegration.infrastructure.adapter.OnboardingGuideLinkAdapter;
import org.jobsite.partnerintegration.integration.support.FakeContentQueries;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S3 — {@code OnboardingGuideLinkAdapter} over BC-06 {@code ContentQueries.findArticleUrl}
 * with the configured slug (XR-18, Q-BC08-P18). Plain adapter test with a fake {@code
 * ContentQueries}.
 */
@Tag("BC-08")
class OnboardingGuideLinkAdapterTest {

  @Test
  @DisplayName(
      "AC-BC08-03 the guide URL of BC-06 for the configured slug, per language; not visible -> empty")
  void guideUrl() {
    FakeContentQueries content = new FakeContentQueries();
    OnboardingGuideLinkAdapter adapter =
        new OnboardingGuideLinkAdapter(content, FakeContentQueries.SLUG);

    assertThat(adapter.findOnboardingGuide(Language.AR))
        .contains(FakeContentQueries.guideUrl(Language.AR));
    assertThat(adapter.findOnboardingGuide(Language.EN))
        .contains(FakeContentQueries.guideUrl(Language.EN));

    content.setVisible(false);
    assertThat(adapter.findOnboardingGuide(Language.AR)).isEmpty();
  }

  @Test
  @DisplayName("Q-BC08-P18 the slug comes from configuration: another slug finds no article")
  void slugFromConfiguration() {
    OnboardingGuideLinkAdapter adapter =
        new OnboardingGuideLinkAdapter(new FakeContentQueries(), "another-guide");

    assertThat(adapter.findOnboardingGuide(Language.EN)).isEmpty();
  }
}
