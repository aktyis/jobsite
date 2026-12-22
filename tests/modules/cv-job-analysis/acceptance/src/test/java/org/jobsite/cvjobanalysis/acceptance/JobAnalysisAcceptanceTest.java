package org.jobsite.cvjobanalysis.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jobsite.cvjobanalysis.acceptance.support.FakeLanguageModel.analysis;
import static org.jobsite.cvjobanalysis.acceptance.support.FakeLanguageModel.mention;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertFailure;
import static org.jobsite.cvjobanalysis.acceptance.support.ResultAssertions.assertSuccess;

import java.util.List;
import org.jobsite.buildingblocks.domain.ErrorKind;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.cvjobanalysis.acceptance.support.Codes;
import org.jobsite.cvjobanalysis.acceptance.support.CvJobAnalysisHarness;
import org.jobsite.cvjobanalysis.acceptance.support.Fixtures.Posting;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.WeightedSkillView;
import org.jobsite.cvjobanalysis.contracts.events.JobRequirementProfileUpdated;
import org.jobsite.cvjobanalysis.domain.model.FieldSection;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.jobposting.contracts.events.PostingSourceType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Slice S5: #22 / #23 -> {@code AnalyzeJobPosting} -> #13 and the profile read (AC-BC09-16, 17, 18,
 * 21, 24, 25).
 */
@Tag("BC-09")
class JobAnalysisAcceptanceTest {

  private static final WeightedSkillView ACCOUNTING_REQUIRED =
      new WeightedSkillView("S-ACCOUNTING", "REQUIRED", "HARD");
  private static final WeightedSkillView EXCEL_PREFERRED =
      new WeightedSkillView("S-EXCEL", "PREFERRED", "HARD");

  private final CvJobAnalysisHarness h = new CvJobAnalysisHarness();
  private final JobPostingId job = h.newPosting();
  private final EmployerId employer = h.newEmployer();

  private Posting employerPosting() {
    return Posting.employer(job, employer).occupation(Codes.ACCOUNTANT);
  }

  private List<JobRequirementProfileUpdated> updates() {
    return h.published(JobRequirementProfileUpdated.class);
  }

  private void excelRule() {
    h.languageModel.whenContains(
        "Excel", analysis(Language.EN, mention(FieldSection.SKILL, "Excel", 90)));
  }

  @Test
  @DisplayName(
      "T-BC09-A18 AC-BC09-16 AC-BC09-17 a published posting is analyzed: structured skills stay REQUIRED, a skill found in the description is added as PREFERRED, #13 is published")
  void analyzesPublishedPosting() {
    excelRule();
    h.jobPostings.posting(
        employerPosting()
            .summary("We need strong Excel skills for monthly reporting.")
            .skill(Codes.ACCOUNTING, SkillImportance.REQUIRED)
            .build());

    assertSuccess(h.publishJob(job, employer));

    JobRequirementProfileView v = h.jobView(job);
    assertThat(v.jobPostingId()).isEqualTo(job);
    assertThat(v.employerId()).isEqualTo(employer);
    assertThat(v.profileVersion()).isEqualTo(1);
    assertThat(v.taxonomyVersion()).isEqualTo(h.taxonomy.currentVersion());
    assertThat(v.requiredSkills()).containsExactlyInAnyOrder(ACCOUNTING_REQUIRED, EXCEL_PREFERRED);
    assertThat(v.occupationCode()).isEqualTo("OCC-ACCOUNTANT");
    assertThat(v.experienceRange()).isEqualTo(new ExperienceRange(2, 4));
    assertThat(v.inferredFields()).isEmpty();
    assertThat(v.trainingProgramCodes()).as("AC-BC09-24").isEmpty();
    assertThat(updates()).hasSize(1);
    assertThat(updates().get(0).jobPostingId()).isEqualTo(job);
    assertThat(updates().get(0).profileVersion()).isEqualTo(1);
    assertThat(updates().get(0).aggregateId()).isEqualTo(job.value().toString());
  }

  @Test
  @DisplayName(
      "T-BC09-A18 AC-BC09-17 INV-BC09-14 an inferred skill never removes a structured one or changes its importance")
  void structuredSkillsWin() {
    excelRule();
    h.jobPostings.posting(
        employerPosting()
            .summary("We need strong Excel skills.")
            .skill(Codes.EXCEL, SkillImportance.REQUIRED)
            .skill(Codes.ACCOUNTING, SkillImportance.PREFERRED)
            .build());

    assertSuccess(h.publishJob(job, employer));

    assertThat(h.jobView(job).requiredSkills())
        .containsExactlyInAnyOrder(
            new WeightedSkillView("S-EXCEL", "REQUIRED", "HARD"),
            new WeightedSkillView("S-ACCOUNTING", "PREFERRED", "HARD"));
  }

  @Test
  @DisplayName(
      "T-BC09-A18 AC-BC09-17 a skill inferred below the low-confidence threshold is dropped (U44), a clearly matched one is kept")
  void lowConfidenceInferenceIsDropped() {
    h.languageModel.whenContains(
        "Excel",
        analysis(
            Language.EN,
            mention(FieldSection.SKILL, "Excel", 90),
            mention(FieldSection.SKILL, "Weldxxx", 90)));
    h.jobPostings.posting(employerPosting().summary("Excel and Weldxxx required.").build());

    assertSuccess(h.publishJob(job, employer));

    assertThat(h.jobView(job).requiredSkills()).containsExactly(EXCEL_PREFERRED);
  }

  @Test
  @DisplayName(
      "T-BC09-A18 AC-BC09-16 a posting that BC-07 does not know is REJECTED with JOB_POSTING_NOT_FOUND")
  void unknownPosting() {
    var r = h.publishJob(job, employer);

    assertFailure(r, "CV_JOB_ANALYSIS_JOB_POSTING_NOT_FOUND", ErrorKind.NOT_FOUND);
    assertThat(updates()).isEmpty();
    assertFailure(h.jobProfile(job), "CV_JOB_ANALYSIS_PROFILE_NOT_FOUND", ErrorKind.NOT_FOUND);
  }

  @Test
  @DisplayName(
      "T-BC09-A19 INV-BC09-13 the same posting published again (resume, renew): fingerprint and taxonomy version unchanged, skipped")
  void unchangedPostingIsSkipped() {
    h.jobPostings.posting(employerPosting().build());
    assertSuccess(h.publishJob(job, employer));

    assertSuccess(h.publishJob(job, employer));

    assertThat(h.jobView(job).profileVersion()).isEqualTo(1);
    assertThat(updates()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A20 an update that touches none of the analysis fields is a no-op without a BC-07 read")
  void irrelevantUpdateDoesNothing() {
    h.jobPostings.posting(employerPosting().build());
    assertSuccess(h.publishJob(job, employer));
    int reads = h.jobPostings.calls();

    assertSuccess(h.updateJob(job, "deadline", "headcount"));

    assertThat(h.jobPostings.calls()).as("no reader call").isEqualTo(reads);
    assertThat(h.jobView(job).profileVersion()).isEqualTo(1);
    assertThat(updates()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A21 AC-BC09-16 a changed summary gives version 2 with the new skill, a changed location version 3 with the new location (XR-43)")
  void relevantUpdatesRebuild() {
    h.languageModel
        .whenContains(
            "Strong Excel", analysis(Language.EN, mention(FieldSection.SKILL, "Excel", 90)))
        .whenContains(
            "SQL skills",
            analysis(
                Language.EN,
                mention(FieldSection.SKILL, "Excel", 90),
                mention(FieldSection.SKILL, "SQL", 90)));
    h.jobPostings.posting(employerPosting().summary("Strong Excel skills.").build());
    assertSuccess(h.publishJob(job, employer));

    h.jobPostings.posting(employerPosting().summary("Excel and SQL skills required.").build());
    assertSuccess(h.updateJob(job, "summary"));

    JobRequirementProfileView v2 = h.jobView(job);
    assertThat(v2.profileVersion()).isEqualTo(2);
    assertThat(v2.requiredSkills())
        .extracting(WeightedSkillView::skillCode)
        .containsExactlyInAnyOrder("S-EXCEL", "S-SQL");

    h.jobPostings.posting(
        employerPosting()
            .summary("Excel and SQL skills required.")
            .location(new Location(Codes.HEBRON, null))
            .build());
    assertSuccess(h.updateJob(job, "location"));

    JobRequirementProfileView v3 = h.jobView(job);
    assertThat(v3.profileVersion()).isEqualTo(3);
    assertThat(v3.location()).isEqualTo(new Location(Codes.HEBRON, null));
    assertThat(updates())
        .extracting(JobRequirementProfileUpdated::profileVersion)
        .containsExactly(1, 2, 3);
  }

  @Test
  @DisplayName(
      "T-BC09-A21 C-3 the BC-07 name workFormat (which embeds the location) is a relevant field too; a relevant field with nothing changed is skipped by the fingerprint")
  void workFormatChangeAndFingerprintSkip() {
    h.jobPostings.posting(employerPosting().build());
    assertSuccess(h.publishJob(job, employer));
    assertSuccess(h.updateJob(job, "title"));
    assertThat(h.jobView(job).profileVersion())
        .as("nothing analysis-relevant changed")
        .isEqualTo(1);

    h.jobPostings.posting(employerPosting().location(new Location(Codes.HEBRON, null)).build());
    assertSuccess(h.updateJob(job, "workFormat"));

    assertThat(h.jobView(job).profileVersion()).isEqualTo(2);
    assertThat(updates()).hasSize(2);
  }

  @Test
  @DisplayName(
      "T-BC09-A22 AC-BC09-18 US-38 AC3 an Arabic posting is analyzed through its Arabic text and the skills are normalized")
  void arabicPosting() {
    h.languageModel.whenContains(
        "إكسل", analysis(Language.AR, mention(FieldSection.SKILL, "إكسل", 90)));
    h.jobPostings.posting(
        employerPosting()
            .language(Language.AR)
            .title("محاسب مالي")
            .summary("مطلوب محاسب لديه خبرة في إكسل")
            .build());

    assertSuccess(h.publishJob(job, employer));

    assertThat(h.jobView(job).requiredSkills()).containsExactly(EXCEL_PREFERRED);
  }

  @Test
  @DisplayName(
      "T-BC09-A35 AC-BC09-25 G-XQ-39 a partner posting with empty occupation and experience: both are filled from explicit statements and listed in inferredFields")
  void partnerPostingFillsEmptyFields() {
    h.jobPostings.posting(
        Posting.partner(job)
            .title("Accountant")
            .summary("Accountant, 3-5 years experience")
            .build());

    assertSuccess(
        h.deliver(
            CvJobAnalysisHarness.ON_JOB_PUBLISHED,
            h.jobPublished(job, null, PostingSourceType.PARTNER)));

    JobRequirementProfileView v = h.jobView(job);
    assertThat(v.employerId()).isNull();
    assertThat(v.occupationCode()).isEqualTo("OCC-ACCOUNTANT");
    assertThat(v.experienceRange()).isEqualTo(new ExperienceRange(3, 5));
    assertThat(v.inferredFields()).containsExactlyInAnyOrder("OCCUPATION", "EXPERIENCE_RANGE");
    assertThat(updates()).hasSize(1);
  }

  @Test
  @DisplayName(
      "T-BC09-A35 AC-BC09-25 INV-BC09-24 nothing is guessed: no explicit occupation (similarity below 90) and 'experience preferred' without a number leave both fields empty")
  void nothingIsGuessed() {
    h.jobPostings.posting(
        Posting.partner(job).title("Finance role").summary("Experience preferred.").build());

    assertSuccess(
        h.deliver(
            CvJobAnalysisHarness.ON_JOB_PUBLISHED,
            h.jobPublished(job, null, PostingSourceType.PARTNER)));

    JobRequirementProfileView v = h.jobView(job);
    assertThat(v.occupationCode()).isNull();
    assertThat(v.experienceRange()).isNull();
    assertThat(v.inferredFields()).isEmpty();
  }

  @Test
  @DisplayName(
      "T-BC09-A35 AC-BC09-25 INV-BC09-24 a structured experience range is never overwritten by a different statement in the text")
  void structuredExperienceWins() {
    h.jobPostings.posting(
        employerPosting().experience(2, 4).summary("We want 5-7 years experience.").build());

    assertSuccess(h.publishJob(job, employer));

    JobRequirementProfileView v = h.jobView(job);
    assertThat(v.experienceRange()).isEqualTo(new ExperienceRange(2, 4));
    assertThat(v.inferredFields()).doesNotContain("EXPERIENCE_RANGE");
  }

  @Test
  @DisplayName(
      "T-BC09-A18 AC-BC09-21 INV-BC09-17 a gender requirement is carried only when the posting states MALE or FEMALE; ANY is absent")
  void genderRequirement() {
    JobPostingId any = h.newPosting();
    JobPostingId female = h.newPosting();
    JobPostingId male = h.newPosting();
    h.jobPostings
        .posting(Posting.employer(any, employer).gender("ANY").build())
        .posting(Posting.employer(female, employer).gender("FEMALE").build())
        .posting(Posting.employer(male, employer).gender("MALE").build());

    for (JobPostingId id : List.of(any, female, male)) {
      assertSuccess(h.publishJob(id, employer));
    }

    assertThat(h.jobView(any).genderRequirement()).isNull();
    assertThat(h.jobView(female).genderRequirement()).isEqualTo("FEMALE");
    assertThat(h.jobView(male).genderRequirement()).isEqualTo("MALE");
  }
}
