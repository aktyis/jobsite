package org.jobsite.cvjobanalysis.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.acceptance.support.FakeLanguageModel.mention;
import static org.jobsite.cvjobanalysis.acceptance.support.Fixtures.confirmed;
import static org.jobsite.cvjobanalysis.acceptance.support.Fixtures.eligible;
import static org.jobsite.cvjobanalysis.acceptance.support.Fixtures.skill;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertSuccess;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.Currency;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.acceptance.support.Codes;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness.Cv;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.contracts.api.WeightedSkillView;
import org.jobsite.cvjobanalysis.contracts.events.SeekerMatchingProfileUpdated;
import org.jobsite.cvjobanalysis.domain.model.ExcludedProfileItem;
import org.jobsite.cvjobanalysis.domain.model.ExclusionReason;
import org.jobsite.cvjobanalysis.domain.model.ExperiencePeriod;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.ProfileItemType;
import org.jobsite.cvjobanalysis.domain.model.SeekerAnalysis;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.port.ConfirmedSeekerData;
import org.jobsite.cvjobanalysis.domain.port.SeekerPreferences;
import org.jobsite.cvjobanalysis.domain.port.TrainingRef;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S4: #4 / #5 / #48 -> {@code RebuildSeekerProfile} -> #12, and the profile read (AC-BC09-04,
 * 09, 10, 11, 12, 23, 27).
 */
@Tag("BC-09")
class SeekerProfileAcceptanceTest {

  private final CvJobAnalysisHarness h = new CvJobAnalysisHarness();
  private final JobSeekerId seeker = h.newSeeker();

  private void given(ConfirmedSeekerData data) {
    h.seekerProfiles.profile(data);
  }

  private List<SeekerMatchingProfileUpdated> updates() {
    return h.published(SeekerMatchingProfileUpdated.class);
  }

  private SeekerAnalysis analysis() {
    return h.seekerAnalyses.findById(seeker).orElseThrow();
  }

  @Test
  @DisplayName(
      "T-BC09-A12 AC-BC09-09 AC-BC09-10 AC-BC09-11 INV-BC09-09 a first #4 of an eligible seeker builds profile v1 from confirmed data and publishes #12")
  void firstBuild() {
    given(
        confirmed(
            seeker,
            7,
            skill(Codes.EXCEL, SkillImportance.PRIMARY),
            skill(Codes.LEGACY, SkillImportance.SECONDARY),
            skill(Codes.UNKNOWN, SkillImportance.SECONDARY)));

    assertSuccess(h.profileUpdate(seeker));

    SeekerMatchingProfileView v = h.seekerView(seeker);
    assertThat(v.jobSeekerId()).isEqualTo(seeker);
    assertThat(v.profileVersion()).isEqualTo(1);
    assertThat(v.taxonomyVersion()).isEqualTo(h.taxonomy.currentVersion());
    assertThat(v.skills())
        .containsExactlyInAnyOrder(
            new WeightedSkillView("S-EXCEL", "PRIMARY", "HARD"),
            new WeightedSkillView("S-OLD", "SECONDARY", "HARD"));
    assertThat(v.educationLevel()).isEqualTo(new EducationLevel(Codes.BACHELOR, 4));
    assertThat(v.trainingProgramCodes()).isEmpty();
    assertThat(v.locations()).containsExactly(new Location(Codes.RAMALLAH, null));
    assertThat(updates()).hasSize(1);
    assertThat(updates().get(0).jobSeekerId()).isEqualTo(seeker);
    assertThat(updates().get(0).profileVersion()).isEqualTo(1);
    assertThat(updates().get(0).aggregateId()).isEqualTo(seeker.toString());
    assertThat(analysis().excludedItems())
        .as("INV-BC09-10: unresolvable items are recorded, never silently dropped")
        .containsExactly(
            new ExcludedProfileItem(
                ProfileItemType.SKILL, "S-UNKNOWN", ExclusionReason.UNKNOWN_CODE));
  }

  @Test
  @DisplayName(
      "T-BC09-A12 AC-BC09-11 empty optional data stays empty: no experience is unknown (null, never 0), no salary, no languages")
  void emptyDataStaysEmpty() {
    given(confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY)));
    assertSuccess(h.profileUpdate(seeker));

    SeekerMatchingProfileView v = h.seekerView(seeker);

    assertThat(v.totalExperienceYears()).isNull();
    assertThat(v.experienceYearsByOccupation()).isEmpty();
    assertThat(v.salaryExpectation()).isNull();
    assertThat(v.workArrangements()).isEmpty();
    assertThat(v.languages()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A12 AC-BC09-10 the profile carries confirmed experience, training, locations, salary and arrangements; items without a taxonomy code are excluded")
  void richProfile() {
    ConfirmedSeekerData base = confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY));
    given(
        new ConfirmedSeekerData(
            seeker,
            true,
            7,
            base.skills(),
            List.of(Codes.DIPLOMA, Codes.UNKNOWN_EDUCATION),
            List.of(
                new TrainingRef(Codes.FIRST_AID, "First aid"),
                new TrainingRef(null, "Welding workshop")),
            List.of(
                new ExperiencePeriod(
                    YearMonth.of(2018, 1), YearMonth.of(2020, 12), Codes.ACCOUNTANT),
                new ExperiencePeriod(
                    YearMonth.of(2020, 6), YearMonth.of(2021, 12), Codes.ACCOUNTANT)),
            new Location(Codes.RAMALLAH, null),
            new SeekerPreferences(
                List.of(new Location(Codes.HEBRON, null)),
                new BigDecimal("1000"),
                new BigDecimal("2000"),
                Currency.getInstance("ILS"),
                Set.of(WorkArrangement.PHYSICAL))));
    assertSuccess(h.profileUpdate(seeker));

    SeekerMatchingProfileView v = h.seekerView(seeker);

    assertThat(v.educationLevel())
        .as("unresolved code excluded, DIPLOMA kept")
        .isEqualTo(new EducationLevel(Codes.DIPLOMA, 3));
    assertThat(v.trainingProgramCodes()).containsExactly("TP-FIRST-AID");
    assertThat(v.totalExperienceYears())
        .as("overlapping periods count once: 48 months")
        .isEqualTo(4);
    assertThat(v.experienceYearsByOccupation()).containsEntry("OCC-ACCOUNTANT", 4);
    assertThat(v.locations())
        .containsExactlyInAnyOrder(
            new Location(Codes.RAMALLAH, null), new Location(Codes.HEBRON, null));
    assertThat(v.salaryExpectation().min()).isEqualByComparingTo("1000");
    assertThat(v.salaryExpectation().max()).isEqualByComparingTo("2000");
    assertThat(v.workArrangements()).containsExactly(WorkArrangement.PHYSICAL);
    assertThat(analysis().excludedItems())
        .contains(
            new ExcludedProfileItem(
                ProfileItemType.TRAINING, "Welding workshop", ExclusionReason.NOT_NORMALIZABLE),
            new ExcludedProfileItem(
                ProfileItemType.EDUCATION_LEVEL,
                Codes.UNKNOWN_EDUCATION,
                ExclusionReason.UNKNOWN_CODE));
  }

  @Test
  @DisplayName(
      "T-BC09-A13 INV-BC09-13 the same profileRevision and taxonomy version again: skipped, no new version, no event")
  void unchangedInputsAreSkipped() {
    given(confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY)));
    assertSuccess(h.profileUpdate(seeker));

    assertSuccess(h.profileUpdate(seeker));

    assertThat(h.seekerView(seeker).profileVersion()).isEqualTo(1);
    assertThat(updates()).hasSize(1);
  }

  @Test
  @DisplayName("T-BC09-A14 AC-BC09-09 a higher profileRevision gives version 2 and a second #12")
  void changedInputsRebuild() {
    given(confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY)));
    assertSuccess(h.profileUpdate(seeker));
    given(
        confirmed(
            seeker,
            8,
            skill(Codes.EXCEL, SkillImportance.PRIMARY),
            skill(Codes.SQL, SkillImportance.SECONDARY)));

    assertSuccess(h.profileUpdate(seeker));

    SeekerMatchingProfileView v = h.seekerView(seeker);
    assertThat(v.profileVersion()).isEqualTo(2);
    assertThat(v.skills()).hasSize(2);
    assertThat(updates())
        .extracting(SeekerMatchingProfileUpdated::profileVersion)
        .containsExactly(1, 2);
  }

  @Test
  @DisplayName(
      "T-BC09-A14 AC-BC09-09 the #5 rebuild handler (after the seeker confirmed suggestions) rebuilds like #4")
  void correctedEventRebuilds() {
    given(confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY)));
    assertSuccess(h.profileUpdate(seeker));
    given(
        confirmed(
            seeker,
            8,
            skill(Codes.EXCEL, SkillImportance.PRIMARY),
            skill(Codes.SQL, SkillImportance.SECONDARY)));

    assertSuccess(
        h.deliver(
            CvJobAnalysisHarness.ON_CORRECTED_REBUILD,
            h.corrected(seeker, UUID.randomUUID(), List.of(UUID.randomUUID()))));

    assertThat(h.seekerView(seeker).profileVersion()).isEqualTo(2);
    assertThat(updates()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC09-A15 AC-BC09-23 INV-BC09-23 a seeker that is not eligible gets no profile and no #12")
  void ineligibleSeekerIsNotBuilt() {
    given(eligible(confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY)), false));

    Result<Void> r = h.profileUpdate(seeker);

    assertSuccess(r);
    assertFailure(
        h.seekerProfile(seeker), "CV_JOB_ANALYSIS_PROFILE_NOT_FOUND", ErrorKind.NOT_FOUND);
    assertThat(h.seekerAnalyses.all()).isEmpty();
    assertThat(updates()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A15 AC-BC09-23 G-XQ-27 an existing profile is kept unchanged when the seeker becomes ineligible; the first #4 after eligibility builds")
  void existingProfileIsKeptWhenIneligible() {
    given(confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY)));
    assertSuccess(h.profileUpdate(seeker));
    given(confirmed(seeker, 8, skill(Codes.EXCEL, SkillImportance.PRIMARY)));
    assertSuccess(h.profileUpdate(seeker));
    ConfirmedSeekerData later =
        eligible(
            confirmed(
                seeker,
                9,
                skill(Codes.EXCEL, SkillImportance.PRIMARY),
                skill(Codes.SQL, SkillImportance.PRIMARY)),
            false);
    given(later);

    assertSuccess(h.profileUpdate(seeker));

    SeekerMatchingProfileView v = h.seekerView(seeker);
    assertThat(v.profileVersion()).isEqualTo(2);
    assertThat(v.skills()).hasSize(1);
    assertThat(updates()).hasSize(2);

    given(eligible(later, true));
    assertSuccess(h.profileUpdate(seeker));
    assertThat(h.seekerView(seeker).profileVersion()).isEqualTo(3);
  }

  @Test
  @DisplayName(
      "T-BC09-A16 Q-BC09-P07 an unknown (or being deleted) seeker is REJECTED with SEEKER_NOT_FOUND")
  void unknownSeeker() {
    Result<Void> r = h.profileUpdate(seeker);

    assertFailure(r, "CV_JOB_ANALYSIS_SEEKER_NOT_FOUND", ErrorKind.NOT_FOUND);
    assertThat(h.events.events()).isEmpty();
  }

  @Test
  @DisplayName("T-BC09-A16 an unavailable BC-04 read is retried (UNAVAILABLE), not rejected")
  void unavailableUpstream() {
    h.seekerProfiles.unavailable(seeker);

    Result<Void> r = h.profileUpdate(seeker);

    assertFailure(r, "CV_JOB_ANALYSIS_UPSTREAM_UNAVAILABLE", ErrorKind.UNAVAILABLE);
    assertThat(h.seekerAnalyses.all()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A17 AC-BC09-04 US-10 AC4 pending (unconfirmed) CV suggestions never reach the profile: only what BC-04 reports as confirmed")
  void suggestionsAreNotInTheProfile() {
    given(confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY)));
    Cv cv = h.givenCv(Language.EN, mention(FieldSection.SKILL, "Welding", 90));
    h.givenParsed(seeker, cv);

    assertSuccess(h.profileUpdate(seeker));

    assertThat(h.seekerView(seeker).skills())
        .extracting(WeightedSkillView::skillCode)
        .containsExactly("S-EXCEL");
  }

  @Test
  @DisplayName(
      "T-BC09-A27 AC-BC09-11 AC-BC09-12 AC-BC09-24 the profile read: an unknown seeker has no profile; the view has no gender, name or contact component")
  void profileReadShape() {
    assertFailure(
        h.seekerProfile(h.newSeeker()), "CV_JOB_ANALYSIS_PROFILE_NOT_FOUND", ErrorKind.NOT_FOUND);

    List<String> names =
        Arrays.stream(SeekerMatchingProfileView.class.getRecordComponents())
            .map(RecordComponent::getName)
            .map(String::toLowerCase)
            .toList();
    assertThat(names)
        .doesNotContain(
            "gender", "name", "firstname", "lastname", "email", "phone", "mobile", "address");
  }

  @Test
  @DisplayName(
      "T-BC09-A38 AC-BC09-27 CX-10 #48 rebuilds from the current BC-04 profile (edits made while deactivated), one #12; a redelivery adds nothing")
  void reactivationRebuilds() {
    for (long revision : new long[] {5, 6, 7}) {
      given(confirmed(seeker, revision, skill(Codes.EXCEL, SkillImportance.PRIMARY)));
      assertSuccess(h.profileUpdate(seeker));
    }
    assertThat(h.seekerView(seeker).profileVersion()).isEqualTo(3);
    given(
        confirmed(
            seeker,
            9,
            skill(Codes.EXCEL, SkillImportance.PRIMARY),
            skill(Codes.SQL, SkillImportance.SECONDARY)));

    assertSuccess(h.deliver(CvJobAnalysisHarness.ON_REACTIVATED, h.reactivated(seeker)));

    assertThat(h.seekerView(seeker).profileVersion()).isEqualTo(4);
    assertThat(h.seekerView(seeker).skills()).hasSize(2);
    assertThat(updates())
        .extracting(SeekerMatchingProfileUpdated::profileVersion)
        .containsExactly(1, 2, 3, 4);

    assertSuccess(h.deliver(CvJobAnalysisHarness.ON_REACTIVATED, h.reactivated(seeker)));

    assertThat(h.seekerView(seeker).profileVersion()).isEqualTo(4);
    assertThat(updates()).hasSize(4);
  }

  @Test
  @DisplayName("T-BC09-A38 AC-BC09-27 #48 of an ineligible seeker publishes nothing")
  void reactivationOfIneligibleSeeker() {
    given(eligible(confirmed(seeker, 7, skill(Codes.EXCEL, SkillImportance.PRIMARY)), false));

    assertSuccess(h.deliver(CvJobAnalysisHarness.ON_REACTIVATED, h.reactivated(seeker)));

    assertThat(updates()).isEmpty();
    assertThat(h.seekerAnalyses.all()).isEmpty();
  }
}
