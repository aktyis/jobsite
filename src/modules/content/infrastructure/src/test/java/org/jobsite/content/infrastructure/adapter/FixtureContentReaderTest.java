package org.jobsite.content.infrastructure.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.AudienceRole;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpSearchCriteria;
import org.jobsite.content.domain.model.NewsSearchCriteria;
import org.jobsite.content.domain.model.PolicyPageKey;
import org.jobsite.content.domain.model.PublicationStatus;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Code review B-1: the stub ships bilingual seed content and every entry maps. */
@Tag("BC-06")
class FixtureContentReaderTest {

  private final FixtureContentReader reader = new FixtureContentReader(new ObjectMapper());

  @Test
  void policyPagesExistInBothLanguages() {
    for (PolicyPageKey key : PolicyPageKey.values()) {
      for (Language l : Language.values()) {
        assertThat(reader.findPolicyPage(key, l)).as(key + " " + l).isPresent();
      }
    }
  }

  @Test
  void requiredSlugsExistInBothLanguagesWithSharedRefs() {
    for (String slug : new String[] {"faq-registration-otp", "partner-onboarding-guide"}) {
      var ar = reader.findHelpBySlug(slug, Language.AR).orElseThrow();
      var en = reader.findHelpBySlug(slug, Language.EN).orElseThrow();
      assertThat(ar.ref()).isEqualTo(en.ref());
      assertThat(ar.availableLanguages()).containsExactlyInAnyOrder(Language.AR, Language.EN);
      assertThat(ar.status()).isEqualTo(PublicationStatus.PUBLISHED);
      assertThat(reader.findHelp(ar.ref(), Language.EN)).contains(en);
    }
    assertThat(reader.findNewsBySlug("vocational-training-week", Language.AR)).isPresent();
  }

  @Test
  void everyFixtureEntryMaps() {
    assertThat(
            reader
                .searchNews(
                    new NewsSearchCriteria(null, null, null, null, null, null, Language.EN, 0, 100))
                .items())
        .hasSize(4);
    assertThat(
            reader
                .searchNews(
                    new NewsSearchCriteria(null, null, null, null, null, null, Language.AR, 0, 100))
                .items())
        .hasSize(4);
    assertThat(
            reader
                .searchHelp(new HelpSearchCriteria(null, null, null, null, Language.AR, 0, 100))
                .items())
        .hasSize(4);
    assertThat(reader.guidedTours(AudienceRole.ALL, Language.EN)).hasSize(3);
    assertThat(reader.guidedTours(AudienceRole.ALL, Language.AR)).hasSize(3);
    assertThat(reader.featuredJobPicks()).hasSize(3);
    assertThat(reader.findContextHelp("job-posting-form", Optional.of("salaryRange"), Language.AR))
        .isPresent();
    assertThat(reader.findContextHelp("job-posting-form", Optional.empty(), Language.EN))
        .isPresent();
    assertThat(reader.findContextHelp("registration-form", Optional.empty(), Language.EN))
        .hasValueSatisfying(h -> assertThat(h.helpArticleRef()).isEqualTo(new ContentRef("201")));
  }

  @Test
  void missingFixtureDirectoryMeansNoContentButNoFailure() {
    FixtureContentReader empty = new FixtureContentReader(new ObjectMapper(), "no-such-dir/");
    assertThat(empty.featuredJobPicks()).isEmpty();
    assertThat(empty.findPolicyPage(PolicyPageKey.PRIVACY_POLICY, Language.EN)).isEmpty();
  }
}
