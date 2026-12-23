package org.jobsite.cvjobanalysis.integration.support;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.jobsite.buildingblocks.testing.MutableClock;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Test beans of the BC-09 integration context (slice plan rule 12): fakes of the upstream {@code
 * contracts.api} BC-02 {@code TaxonomyReader}, BC-03 {@code TextExtractor} / {@code Translator},
 * BC-04 {@code SeekerProfileReader}, BC-07 {@code JobPostingReader}; a {@code @Primary} {@link
 * ScriptedLanguageModel} instead of the rule-based model (its rules are covered by {@code
 * RuleBasedLanguageModelTest}); a {@code @Primary} {@link MutableClock} at the real current time.
 */
@TestConfiguration(proxyBeanMethods = false)
public class UpstreamFakesConfiguration {

  @Bean
  @Primary
  MutableClock testClock() {
    return new MutableClock(Instant.now().truncatedTo(ChronoUnit.MILLIS));
  }

  @Bean
  FakeUpstreamTaxonomyReader fakeUpstreamTaxonomyReader() {
    return new FakeUpstreamTaxonomyReader();
  }

  @Bean
  FakeUpstreamTextExtractor fakeUpstreamTextExtractor() {
    return new FakeUpstreamTextExtractor();
  }

  @Bean
  FakeUpstreamTranslator fakeUpstreamTranslator() {
    return new FakeUpstreamTranslator();
  }

  @Bean
  FakeUpstreamSeekerProfileReader fakeUpstreamSeekerProfileReader() {
    return new FakeUpstreamSeekerProfileReader();
  }

  @Bean
  FakeUpstreamJobPostingReader fakeUpstreamJobPostingReader() {
    return new FakeUpstreamJobPostingReader();
  }

  @Bean
  @Primary
  ScriptedLanguageModel scriptedLanguageModel() {
    return new ScriptedLanguageModel();
  }
}
