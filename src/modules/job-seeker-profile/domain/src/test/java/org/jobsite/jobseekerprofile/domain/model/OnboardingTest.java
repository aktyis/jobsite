package org.jobsite.jobseekerprofile.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.domain.model.Seekers.T0;

import org.junit.jupiter.api.Test;

class OnboardingTest {

  @Test
  void newSeekerIsOnLevelOneAndNotMatchable() {
    JobSeeker s = Seekers.active();
    assertThat(s.onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_1);
    assertThat(s.eligibleForMatching()).isFalse();
  }

  @Test
  void levelTwoNeedsEducationSkillAndCurrentAddress() {
    JobSeeker s = Seekers.active();
    assertThat(s.missingForLevel2())
        .containsExactly(ProfileSection.EDUCATION, ProfileSection.SKILLS, ProfileSection.ADDRESSES);
    assertThat(s.completeLevel(OnboardingLevel.LEVEL_2).error().code())
        .isEqualTo(JobSeekerProfileErrors.LEVEL2_INCOMPLETE);

    s.replaceEducation(Seekers.education());
    s.changeAddresses(Seekers.address(), null);
    assertThat(s.missingForLevel2()).containsExactly(ProfileSection.SKILLS);

    s.replaceSkills(Seekers.skills());
    assertThat(s.missingForLevel2()).isEmpty();
    assertThat(s.completeLevel(OnboardingLevel.LEVEL_2).isSuccess()).isTrue();
    assertThat(s.onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_2);
    assertThat(s.eligibleForMatching()).isTrue();
  }

  @Test
  void levelsAreCompletedInOrder() {
    JobSeeker s = Seekers.full();
    assertThat(s.completeLevel(OnboardingLevel.LEVEL_3).error().code())
        .isEqualTo(JobSeekerProfileErrors.LEVEL_ORDER);
    assertThat(s.completeLevel(OnboardingLevel.LEVEL_1).error().code())
        .isEqualTo(JobSeekerProfileErrors.LEVEL_ORDER);
    assertThat(s.completeLevel(OnboardingLevel.LEVEL_2).isSuccess()).isTrue();
    assertThat(s.completeLevel(OnboardingLevel.LEVEL_3).isSuccess()).isTrue();
    assertThat(s.onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_3);
  }

  @Test
  void pendingSeekerCannotOnboard() {
    assertThat(Seekers.registered().completeLevel(OnboardingLevel.LEVEL_2).error().code())
        .isEqualTo(JobSeekerProfileErrors.NOT_ACTIVATED);
  }

  @Test
  void deactivatedSeekerIsNotMatchable() {
    JobSeeker s = Seekers.full();
    s.completeLevel(OnboardingLevel.LEVEL_2);
    s.deactivate(null, false, true, T0);
    assertThat(s.eligibleForMatching()).isFalse();
  }

  @Test
  void levelNumbersRoundTrip() {
    for (OnboardingLevel l : OnboardingLevel.values()) {
      assertThat(OnboardingLevel.ofNumber(l.number())).isEqualTo(l);
    }
    assertThat(OnboardingLevel.ofNumber(4)).isNull();
  }
}
