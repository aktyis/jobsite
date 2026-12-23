package org.jobsite.jobseekerprofile.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.BACHELOR;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.COBOL;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.DEVELOPER;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.FORKLIFT;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.JAVA;
import static org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader.TEAMWORK;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.EMAIL;
import static org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness.MOBILE;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.jobseekerprofile.acceptance.support.ResultAssertions.assertSuccess;

import java.math.BigDecimal;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.jobseekerprofile.acceptance.support.Codes;
import org.jobsite.jobseekerprofile.acceptance.support.FakeTaxonomyReader;
import org.jobsite.jobseekerprofile.acceptance.support.JobSeekerProfileHarness;
import org.jobsite.jobseekerprofile.acceptance.support.Sections;
import org.jobsite.jobseekerprofile.application.command.DismissNudgesCommand;
import org.jobsite.jobseekerprofile.application.command.SetJobPreferencesCommand;
import org.jobsite.jobseekerprofile.application.query.GetProfileCompletenessQuery;
import org.jobsite.jobseekerprofile.application.query.MyProfileDto;
import org.jobsite.jobseekerprofile.application.query.ProfileCompletenessDto;
import org.jobsite.jobseekerprofile.contracts.events.JobPreferencesChanged;
import org.jobsite.jobseekerprofile.contracts.events.OnboardingLevelCompleted;
import org.jobsite.jobseekerprofile.contracts.events.PreferencesPayload;
import org.jobsite.jobseekerprofile.contracts.events.ProfileUpdated;
import org.jobsite.jobseekerprofile.domain.model.JobPreference;
import org.jobsite.jobseekerprofile.domain.model.OnboardingLevel;
import org.jobsite.jobseekerprofile.domain.model.ProfileSection;
import org.jobsite.jobseekerprofile.domain.model.SalaryRange;
import org.jobsite.jobseekerprofile.domain.model.SkillImportance;
import org.jobsite.jobseekerprofile.domain.model.SkillSource;
import org.jobsite.jobseekerprofile.domain.model.SkillType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S2 — profile sections, onboarding levels, preferences and completeness (US-07, US-08,
 * US-12, US-13, US-14; INV-BC04-01, -02, -03, -09; §14.1 worked slice at application level). The
 * localised {@code errors[]} body (AC-26) and the 422 {@code missing[]} body (AC-10) are REST
 * concerns asserted in {@code RestEndpointsIT}.
 */
@Tag("BC-04")
class ProfileContentAcceptanceTest {

  private final JobSeekerProfileHarness jsp = new JobSeekerProfileHarness();

  private JobSeekerId activeSeeker() {
    JobSeekerId id = jsp.givenActiveSeeker();
    jsp.events.clear();
    return id;
  }

  private static JobPreference preferences(BigDecimal min, BigDecimal max, String industry) {
    return new JobPreference(
        Set.of(ContractType.FULL_TIME),
        Set.of(industry),
        Set.of(new Location("RAMALLAH", null)),
        new SalaryRange(min, max, Currency.getInstance("ILS")),
        Set.of(WorkArrangement.HYBRID));
  }

  private static JobPreference emptyPreferences() {
    return new JobPreference(Set.of(), Set.of(), Set.of(), null, Set.of());
  }

  @Test
  @DisplayName(
      "AC-BC04-07 AC-BC04-25 each Level 2 section (education, experience, skills primary/secondary hard/soft, training, recent salary, addresses) is saved and returned by GetMyProfile; each save publishes #4 changedSections=[section]")
  void level2Sections() {
    JobSeekerId id = activeSeeker();

    jsp.givenSection(id, ProfileSection.EDUCATION, Sections.education("Birzeit University"));
    jsp.givenSection(id, ProfileSection.EXPERIENCE, Sections.experience("Asal", DEVELOPER));
    jsp.givenSection(
        id, ProfileSection.SKILLS, Sections.primaryHardAndSecondarySoft(JAVA, TEAMWORK));
    jsp.givenSection(id, ProfileSection.TRAINING, Sections.training(FORKLIFT, "Forklift safety"));
    jsp.givenSection(id, ProfileSection.RECENT_SALARY, Sections.salary("4500"));
    jsp.givenSection(id, ProfileSection.ADDRESSES, Sections.addresses("RAMALLAH"));

    MyProfileDto p = jsp.profile(id);
    assertThat(p.education())
        .singleElement()
        .satisfies(e -> {
          assertThat(e.institution()).isEqualTo("Birzeit University");
          assertThat(e.educationLevel()).isEqualTo(BACHELOR);
        });
    assertThat(p.experience())
        .singleElement()
        .satisfies(e -> {
          assertThat(e.company()).isEqualTo("Asal");
          assertThat(e.occupationCode()).isEqualTo(DEVELOPER);
        });
    assertThat(p.skills())
        .extracting(s -> s.skillCode(), s -> s.importance(), s -> s.skillType(), s -> s.source())
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(
                JAVA, SkillImportance.PRIMARY, SkillType.HARD, SkillSource.MANUAL),
            org.assertj.core.groups.Tuple.tuple(
                TEAMWORK, SkillImportance.SECONDARY, SkillType.SOFT, SkillSource.MANUAL));
    assertThat(p.training())
        .singleElement()
        .satisfies(t -> {
          assertThat(t.title()).isEqualTo("Forklift safety");
          assertThat(t.trainingProgramCode()).isEqualTo(FORKLIFT);
        });
    assertThat(p.recentSalary().amount()).isEqualByComparingTo("4500");
    assertThat(p.recentSalary().currency()).isEqualTo("ILS");
    assertThat(p.currentAddress().governorate()).isEqualTo("RAMALLAH");
    assertThat(p.permanentAddress().governorate()).isEqualTo("NABLUS");

    assertThat(jsp.events.eventsOfType(ProfileUpdated.class))
        .extracting(ProfileUpdated::changedSections)
        .containsExactly(
            List.of("EDUCATION"),
            List.of("EXPERIENCE"),
            List.of("SKILLS"),
            List.of("TRAINING"),
            List.of("RECENT_SALARY"),
            List.of("ADDRESSES"));
    assertThat(jsp.events.events()).allMatch(e -> e instanceof ProfileUpdated);
  }

  @Test
  @DisplayName(
      "T-BC04-A07 AC-BC04-08 INV-BC04-03 a skill the TaxonomyReader does not know (S9) → _UNKNOWN_SKILL, nothing saved, no event")
  void unknownSkill() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.edit(id, ProfileSection.SKILLS, Sections.skills(JAVA, "S9")),
        Codes.UNKNOWN_SKILL,
        ErrorKind.VALIDATION);

    assertThat(jsp.profile(id).skills()).isEmpty();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-08 INV-BC04-03 a skill BC-02 reports as RETIRED cannot be added: _RETIRED_SKILL, no event")
  void retiredSkill() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.edit(id, ProfileSection.SKILLS, Sections.skills(COBOL)),
        Codes.RETIRED_SKILL,
        ErrorKind.VALIDATION);

    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "package §10 EditProfileSection: unknown occupation → _UNKNOWN_OCCUPATION; unknown training program → _UNKNOWN_TRAINING_PROGRAM; education level not in BC-02 EDUCATION_LEVEL → _FIELD_INVALID (Q-BC04-PL-12); end before start → _INVALID_DATE_RANGE")
  void referenceChecks() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.edit(id, ProfileSection.EXPERIENCE, Sections.experience("Asal", "OC-0000")),
        Codes.UNKNOWN_OCCUPATION);
    assertFailure(
        jsp.edit(id, ProfileSection.TRAINING, Sections.training("TP-NONE", "Unknown")),
        Codes.UNKNOWN_TRAINING_PROGRAM);
    assertFailure(
        jsp.edit(id, ProfileSection.EDUCATION, Sections.educationWithLevel("PHD_OF_MAGIC")),
        Codes.FIELD_INVALID);
    assertFailure(
        jsp.edit(id, ProfileSection.EDUCATION, Sections.educationEndingBeforeStart()),
        Codes.INVALID_DATE_RANGE);

    assertThat(jsp.events.events()).isEmpty();
    MyProfileDto p = jsp.profile(id);
    assertThat(p.experience()).isEmpty();
    assertThat(p.training()).isEmpty();
    assertThat(p.education()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-09 a section saved without completing the level is persisted; a later GetMyProfile returns it unchanged and the level stays LEVEL_1")
  void savedWithoutCompleting() {
    JobSeekerId id = activeSeeker();

    jsp.givenSection(id, ProfileSection.EDUCATION, Sections.education("An-Najah University"));

    MyProfileDto first = jsp.profile(id);
    MyProfileDto again = jsp.profile(id);
    assertThat(first.education())
        .extracting(e -> e.institution())
        .containsExactly("An-Najah University");
    assertThat(again.education()).isEqualTo(first.education());
    assertThat(again.onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_1);
  }

  @Test
  @DisplayName(
      "AC-BC04-10 §14.1 completing Level 2 with ≥1 education, ≥1 skill and a current address: LEVEL_2, #2(level 2) then #4[ONBOARDING_LEVEL], eligibleForMatching=true")
  void completeLevel2() {
    JobSeekerId id = activeSeeker();
    jsp.givenLevel2Minimum(id);
    jsp.events.clear();

    assertSuccess(jsp.complete(id, OnboardingLevel.LEVEL_2));

    assertThat(jsp.events.events())
        .containsExactly(
            new OnboardingLevelCompleted(id, 2),
            new ProfileUpdated(id, List.of("ONBOARDING_LEVEL")));
    MyProfileDto p = jsp.profile(id);
    assertThat(p.onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_2);
    assertThat(p.eligibleForMatching()).isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC04-10 INV-BC04-02 completing Level 2 without a skill → _LEVEL2_INCOMPLETE (VALIDATION, 422 locally), level unchanged, no event")
  void level2Incomplete() {
    JobSeekerId id = activeSeeker();
    jsp.givenSection(id, ProfileSection.EDUCATION, Sections.education("Birzeit University"));
    jsp.givenSection(id, ProfileSection.ADDRESSES, Sections.addresses("RAMALLAH"));
    jsp.events.clear();

    assertFailure(
        jsp.complete(id, OnboardingLevel.LEVEL_2), Codes.LEVEL2_INCOMPLETE, ErrorKind.VALIDATION);

    assertThat(jsp.profile(id).onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_1);
    assertThat(jsp.profile(id).eligibleForMatching()).isFalse();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName("INV-BC04-01 completing Level 3 while at LEVEL_1 → _LEVEL_ORDER (INVALID_STATE)")
  void levelOrder() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.complete(id, OnboardingLevel.LEVEL_3), Codes.LEVEL_ORDER, ErrorKind.INVALID_STATE);
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "INV-BC04-09 a PENDING_ACTIVATION seeker cannot edit Level 2/3 sections: _NOT_ACTIVATED (INVALID_STATE), nothing saved")
  void pendingCannotEdit() {
    JobSeekerId id = jsp.givenRegistered(EMAIL, MOBILE);
    jsp.events.clear();

    assertFailure(
        jsp.edit(id, ProfileSection.EDUCATION, Sections.education("Birzeit University")),
        Codes.NOT_ACTIVATED,
        ErrorKind.INVALID_STATE);
    assertFailure(
        jsp.edit(id, ProfileSection.SOCIAL_AND_BIO, Sections.socialAndBio("https://x.ps/lina")),
        Codes.NOT_ACTIVATED);

    assertThat(jsp.profile(id).education()).isEmpty();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-11 social links, bio and personal statement are saved through SOCIAL_AND_BIO and published as #4[SOCIAL_AND_BIO]")
  void socialAndBio() {
    JobSeekerId id = activeSeeker();

    jsp.givenSection(
        id, ProfileSection.SOCIAL_AND_BIO, Sections.socialAndBio("https://linkedin.com/in/lina"));

    MyProfileDto p = jsp.profile(id);
    assertThat(p.socialLinks())
        .extracting(l -> l.url())
        .containsExactly("https://linkedin.com/in/lina");
    assertThat(p.bio()).isEqualTo("Backend developer from Ramallah.");
    assertThat(p.personalStatement()).isEqualTo("I build reliable systems.");
    assertThat(jsp.events.events())
        .containsExactly(new ProfileUpdated(id, List.of("SOCIAL_AND_BIO")));
  }

  @Test
  @DisplayName(
      "AC-BC04-12 a Level 2 seeker without any Level 3 data is eligible for matching; completing Level 3 with all fields empty succeeds and keeps eligibility")
  void level3Optional() {
    JobSeekerId id = jsp.givenLevel2Seeker(EMAIL, MOBILE);
    assertThat(jsp.profile(id).eligibleForMatching()).isTrue();
    jsp.givenSection(id, ProfileSection.SOCIAL_AND_BIO, Sections.emptySocialAndBio());

    assertSuccess(jsp.complete(id, OnboardingLevel.LEVEL_3));

    MyProfileDto p = jsp.profile(id);
    assertThat(p.onboardingLevel()).isEqualTo(OnboardingLevel.LEVEL_3);
    assertThat(p.eligibleForMatching()).isTrue();
    assertThat(jsp.events.eventsOfType(OnboardingLevelCompleted.class))
        .contains(new OnboardingLevelCompleted(id, 3));
  }

  @Test
  @DisplayName(
      "AC-BC04-13 a social link that is not an absolute http(s) URL (\"linkedin.com/in/x\", ftp://…) → _INVALID_URL (VALIDATION), nothing saved")
  void invalidUrl() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.edit(id, ProfileSection.SOCIAL_AND_BIO, Sections.socialAndBio("linkedin.com/in/x")),
        Codes.INVALID_URL,
        ErrorKind.VALIDATION);
    assertFailure(
        jsp.edit(id, ProfileSection.SOCIAL_AND_BIO, Sections.socialAndBio("ftp://files.ps/cv")),
        Codes.INVALID_URL);

    assertThat(jsp.profile(id).socialLinks()).isEmpty();
    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-22 T-BC04-U23 (application level) completeness with education + skills only: 40 %, next missing EXPERIENCE")
  void completeness() {
    JobSeekerId id = activeSeeker();
    jsp.givenSection(id, ProfileSection.EDUCATION, Sections.education("Birzeit University"));
    jsp.givenSection(id, ProfileSection.SKILLS, Sections.skills(JAVA));

    ProfileCompletenessDto c = assertSuccess(jsp.bus.ask(new GetProfileCompletenessQuery(id)));

    assertThat(c.percent()).isEqualTo(40);
    assertThat(String.valueOf(c.nextMissingSection())).isEqualTo("EXPERIENCE");
    assertThat(c.nudgesDismissed()).isFalse();
  }

  @Test
  @DisplayName(
      "AC-BC04-23 a complete profile (all weighted sections + Level 3) is 100 % with no next missing section; DismissNudges sets nudgesDismissed=true")
  void fullCompletenessAndDismissal() {
    JobSeekerId id = jsp.givenLevel2Seeker(EMAIL, MOBILE);
    jsp.givenSection(id, ProfileSection.EXPERIENCE, Sections.experience("Asal", DEVELOPER));
    jsp.givenSection(id, ProfileSection.TRAINING, Sections.training(FORKLIFT, "Forklift safety"));
    jsp.givenSection(
        id, ProfileSection.SOCIAL_AND_BIO, Sections.socialAndBio("https://linkedin.com/in/lina"));
    assertSuccess(
        jsp.bus.send(
            new SetJobPreferencesCommand(
                id,
                preferences(
                    new BigDecimal("3000"), new BigDecimal("5000"), FakeTaxonomyReader.IT))));
    assertSuccess(jsp.complete(id, OnboardingLevel.LEVEL_3));

    ProfileCompletenessDto full = assertSuccess(jsp.bus.ask(new GetProfileCompletenessQuery(id)));
    assertThat(full.percent()).isEqualTo(100);
    assertThat(full.nextMissingSection()).isNull();

    assertSuccess(jsp.bus.send(new DismissNudgesCommand(id)));

    assertThat(assertSuccess(jsp.bus.ask(new GetProfileCompletenessQuery(id))).nudgesDismissed())
        .isTrue();
  }

  @Test
  @DisplayName(
      "AC-BC04-27 AC-BC04-28 job type, industry, location, salary range and work arrangement are set; #6 carries the full set, and no #4 is published (G-XQ-30)")
  void preferencesSet() {
    JobSeekerId id = activeSeeker();

    assertSuccess(
        jsp.bus.send(
            new SetJobPreferencesCommand(
                id,
                preferences(
                    new BigDecimal("3000"), new BigDecimal("5000"), FakeTaxonomyReader.IT))));

    assertThat(jsp.events.events()).singleElement().isInstanceOf(JobPreferencesChanged.class);
    JobPreferencesChanged changed = jsp.events.eventsOfType(JobPreferencesChanged.class).get(0);
    assertThat(changed.jobSeekerId()).isEqualTo(id);
    PreferencesPayload p = changed.preferences();
    assertThat(p.jobTypes()).containsExactly("FULL_TIME");
    assertThat(p.industryCodes()).containsExactly("IT");
    assertThat(p.locations())
        .singleElement()
        .satisfies(l -> {
          assertThat(l.governorate()).isEqualTo("RAMALLAH");
          assertThat(l.locality()).isNull();
        });
    assertThat(p.salaryRange().min()).isEqualByComparingTo("3000");
    assertThat(p.salaryRange().max()).isEqualByComparingTo("5000");
    assertThat(p.salaryRange().currency()).isEqualTo("ILS");
    assertThat(p.workArrangements()).containsExactly("HYBRID");
  }

  @Test
  @DisplayName(
      "package §10 SetJobPreferences: min > max → _INVALID_SALARY; an industry not in BC-02 INDUSTRY → _FIELD_INVALID; no event")
  void preferencesRejected() {
    JobSeekerId id = activeSeeker();

    assertFailure(
        jsp.bus.send(
            new SetJobPreferencesCommand(
                id,
                preferences(
                    new BigDecimal("5000"), new BigDecimal("3000"), FakeTaxonomyReader.IT))),
        Codes.INVALID_SALARY,
        ErrorKind.VALIDATION);
    assertFailure(
        jsp.bus.send(
            new SetJobPreferencesCommand(
                id, preferences(new BigDecimal("3000"), new BigDecimal("5000"), "ALCHEMY"))),
        Codes.FIELD_INVALID,
        ErrorKind.VALIDATION);

    assertThat(jsp.events.events()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-BC04-29 empty preferences are accepted (#6 with empty lists, null salary range) and a Level 2 seeker stays eligible for matching")
  void emptyPreferencesAreAccepted() {
    JobSeekerId id = jsp.givenLevel2Seeker(EMAIL, MOBILE);
    jsp.events.clear();

    assertSuccess(jsp.bus.send(new SetJobPreferencesCommand(id, emptyPreferences())));

    JobPreferencesChanged changed = jsp.events.eventsOfType(JobPreferencesChanged.class).get(0);
    assertThat(changed.preferences().jobTypes()).isEmpty();
    assertThat(changed.preferences().industryCodes()).isEmpty();
    assertThat(changed.preferences().locations()).isEmpty();
    assertThat(changed.preferences().salaryRange()).isNull();
    assertThat(changed.preferences().workArrangements()).isEmpty();
    assertThat(jsp.profile(id).eligibleForMatching()).isTrue();
  }
}
