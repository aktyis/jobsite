package org.jobsite.jobseekerprofile.application.query;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.jobseekerprofile.application.command.InMemorySeekers;
import org.jobsite.jobseekerprofile.application.command.TestSeekers;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.JobSeeker;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.junit.jupiter.api.Test;

/** US-12: weighted completeness and the next missing section. */
class ProfileCompletenessTest {

  @Test
  void emptyProfileStartsAtZeroWithEducationNext() {
    ProfileCompletenessDto c = GetProfileCompletenessHandler.completeness(TestSeekers.active());
    assertThat(c.percent()).isZero();
    assertThat(c.nextMissingSection()).isEqualTo("EDUCATION");
    assertThat(c.nudgesDismissed()).isFalse();
  }

  @Test
  void level2SectionsCountFiftyFivePercent() {
    JobSeeker s = TestSeekers.active();
    TestSeekers.withLevel2Sections(s);
    ProfileCompletenessDto c = GetProfileCompletenessHandler.completeness(s);
    assertThat(c.percent()).isEqualTo(55);
    assertThat(c.nextMissingSection()).isEqualTo("EXPERIENCE");
  }

  @Test
  void preferencesAndLevelThreeAddTheirWeights() {
    JobSeeker s = TestSeekers.active();
    TestSeekers.withLevel2Sections(s);
    s.setPreferences(
        new JobPreference(Set.of(ContractType.FULL_TIME), Set.of(), Set.of(), null, Set.of()));
    s.completeLevel(OnboardingLevel.LEVEL_2);
    s.completeLevel(OnboardingLevel.LEVEL_3);
    s.dismissNudges(TestSeekers.T0);
    ProfileCompletenessDto c = GetProfileCompletenessHandler.completeness(s);
    assertThat(c.percent()).isEqualTo(75);
    assertThat(c.nudgesDismissed()).isTrue();
  }

  @Test
  void handlerAnswersNotFoundForUnknownSeeker() {
    InMemorySeekers repository = new InMemorySeekers();
    GetProfileCompletenessHandler handler = new GetProfileCompletenessHandler(repository);
    assertThat(
            handler
                .handle(new GetProfileCompletenessQuery(new JobSeekerId(UUID.randomUUID())))
                .error()
                .code())
        .isEqualTo(JobSeekerProfileErrors.NOT_FOUND);
    JobSeeker s = TestSeekers.active();
    repository.add(s);
    assertThat(handler.handle(new GetProfileCompletenessQuery(s.id())).value().percent()).isZero();
  }
}
