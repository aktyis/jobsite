package org.jobsite.cvjobanalysis.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.model.ConfidenceScore;
import org.jobsite.cvjobanalysis.domain.model.ExcludedProfileItem;
import org.jobsite.cvjobanalysis.domain.model.ExclusionReason;
import org.jobsite.cvjobanalysis.domain.model.ExperiencePeriod;
import org.jobsite.cvjobanalysis.domain.model.GenderRequirement;
import org.jobsite.cvjobanalysis.domain.model.InferredField;
import org.jobsite.cvjobanalysis.domain.model.MatchKind;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;
import org.jobsite.cvjobanalysis.domain.model.ProfileItemType;
import org.jobsite.cvjobanalysis.domain.model.SeekerMatchingProfile;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.SkillType;
import org.jobsite.cvjobanalysis.domain.model.WeightedSkill;
import org.jobsite.cvjobanalysis.domain.policy.JobRequirementMergePolicy;
import org.jobsite.cvjobanalysis.domain.port.CodeStatus;
import org.jobsite.cvjobanalysis.domain.port.ConfirmedSeekerData;
import org.jobsite.cvjobanalysis.domain.port.PostingData;
import org.jobsite.cvjobanalysis.domain.port.PostingSource;
import org.jobsite.cvjobanalysis.domain.port.SeekerPreferences;
import org.jobsite.cvjobanalysis.domain.port.SeekerSkill;
import org.jobsite.cvjobanalysis.domain.port.StructuredSkill;
import org.jobsite.cvjobanalysis.domain.port.TrainingRef;
import org.junit.jupiter.api.Test;

class ProfileBuilderTest {

  private static final Instant NOW = Instant.parse("2026-11-28T00:00:00Z");
  private static final SkillCode S1 = new SkillCode("S1");
  private static final SkillCode S2 = new SkillCode("S2");
  private static final SkillCode S3 = new SkillCode("S3");

  private final StubTaxonomy taxonomy = new StubTaxonomy();
  private final ProfileBuilder builder =
      new ProfileBuilder(taxonomy, new ExperienceCalculator(), new JobRequirementMergePolicy());

  private ProfileBuilderTest() {
    taxonomy
        .skill("S1", "ar-S1", "One", CodeStatus.ACTIVE)
        .skill("S2", "ar-S2", "Two", CodeStatus.ACTIVE);
    taxonomy.skill("S3", "ar-S3", "Three", CodeStatus.ACTIVE);
    taxonomy.education.put("BACHELOR", new EducationLevel("BACHELOR", 3));
    taxonomy.education.put("DIPLOMA", new EducationLevel("DIPLOMA", 2));
  }

  private static ConfirmedSeekerData seeker(
      List<SeekerSkill> skills,
      List<String> education,
      List<TrainingRef> training,
      List<ExperiencePeriod> experience,
      SeekerPreferences prefs) {
    return new ConfirmedSeekerData(
        new JobSeekerId(UUID.randomUUID()),
        true,
        4L,
        skills,
        education,
        training,
        experience,
        null,
        prefs);
  }

  private static PostingData posting(
      OccupationCode occupation,
      List<StructuredSkill> skills,
      ExperienceRange experience,
      String gender,
      String summary) {
    return new PostingData(
        new JobPostingId(UUID.randomUUID()),
        new EmployerId(UUID.randomUUID()),
        PostingSource.EMPLOYER,
        "Title",
        Language.EN,
        summary,
        Language.EN,
        occupation,
        skills,
        null,
        experience,
        WorkArrangement.PHYSICAL,
        null,
        null,
        List.of(),
        gender);
  }

  @Test
  void u24SeekerProfile() {
    var data =
        seeker(
            List.of(
                new SeekerSkill(S1, SkillImportance.PRIMARY, SkillType.HARD),
                new SeekerSkill(new SkillCode("NOPE"), SkillImportance.SECONDARY, SkillType.HARD)),
            List.of("DIPLOMA", "BACHELOR"),
            List.of(),
            List.of(),
            null);
    var build = builder.buildSeekerProfile(data, NOW).value();
    SeekerMatchingProfile p = build.profile();
    assertThat(p.normalizedSkills()).hasSize(1);
    assertThat(p.educationLevel().code()).isEqualTo("BACHELOR");
    assertThat(p.experience()).isNull();
    assertThat(p.salaryExpectation()).isNull();
    assertThat(build.excluded())
        .containsExactly(
            new ExcludedProfileItem(ProfileItemType.SKILL, "NOPE", ExclusionReason.UNKNOWN_CODE));
  }

  @Test
  void u25TrainingWithoutCode() {
    var data =
        seeker(
            List.of(), List.of(), List.of(new TrainingRef(null, "Some course")), List.of(), null);
    var build = builder.buildSeekerProfile(data, NOW).value();
    assertThat(build.profile().trainingPrograms()).isEmpty();
    assertThat(build.excluded())
        .containsExactly(
            new ExcludedProfileItem(
                ProfileItemType.TRAINING, "Some course", ExclusionReason.NOT_NORMALIZABLE));
  }

  @Test
  void u26RetiredSkillKept() {
    taxonomy.skill("S8", "ar-S8", "Old", CodeStatus.RETIRED);
    var data =
        seeker(
            List.of(new SeekerSkill(new SkillCode("S8"), SkillImportance.PRIMARY, SkillType.HARD)),
            List.of(),
            List.of(),
            List.of(),
            null);
    assertThat(builder.buildSeekerProfile(data, NOW).value().profile().normalizedSkills())
        .hasSize(1);
  }

  @Test
  void u27NoPersonalDataComponents() {
    List<String> seen = new ArrayList<>();
    collect(SeekerMatchingProfile.class, seen, new java.util.HashSet<>());
    assertThat(seen).doesNotContain("gender", "name", "email", "mobile", "address");
    assertThat(seen).isNotEmpty();
  }

  private static void collect(Class<?> type, List<String> names, Set<Class<?>> visited) {
    if (!type.isRecord() || !visited.add(type)) {
      return;
    }
    for (RecordComponent c : type.getRecordComponents()) {
      names.add(c.getName());
      collect(c.getType(), names, visited);
      if (c.getGenericType() instanceof java.lang.reflect.ParameterizedType pt) {
        for (var a : pt.getActualTypeArguments()) {
          if (a instanceof Class<?> k) {
            collect(k, names, visited);
          }
        }
      }
    }
  }

  @Test
  void u28ImportanceSidesAndDuplicates() {
    var bad =
        SeekerMatchingProfile.of(
            Set.of(new WeightedSkill(S1, SkillImportance.REQUIRED, SkillType.HARD)),
            null,
            Set.of(),
            null,
            Set.of(),
            null,
            Set.of(),
            Set.of());
    assertThat(bad.error().code()).isEqualTo("CV_JOB_ANALYSIS_IMPORTANCE_NOT_ALLOWED");
    var badJob =
        org.jobsite.cvjobanalysis.domain.model.JobRequirementProfile.of(
            null,
            Set.of(new WeightedSkill(S1, SkillImportance.PRIMARY, SkillType.HARD)),
            null,
            Set.of(),
            null,
            null,
            WorkArrangement.PHYSICAL,
            null,
            Set.of(),
            null);
    assertThat(badJob.error().code()).isEqualTo("CV_JOB_ANALYSIS_IMPORTANCE_NOT_ALLOWED");
    var dup =
        SeekerMatchingProfile.of(
            Set.of(
                new WeightedSkill(S1, SkillImportance.PRIMARY, SkillType.HARD),
                new WeightedSkill(S1, SkillImportance.SECONDARY, SkillType.HARD)),
            null,
            Set.of(),
            null,
            Set.of(),
            null,
            Set.of(),
            Set.of());
    assertThat(dup.error().code()).isEqualTo("CV_JOB_ANALYSIS_DUPLICATE_SKILL");
  }

  @Test
  void u29Overlap() {
    OccupationCode o1 = new OccupationCode("O1");
    var r =
        new ExperienceCalculator()
            .summarize(
                List.of(
                    new ExperiencePeriod(YearMonth.of(2018, 1), YearMonth.of(2020, 12), o1),
                    new ExperiencePeriod(YearMonth.of(2020, 6), YearMonth.of(2021, 12), o1)),
                NOW);
    assertThat(r.summary().orElseThrow().totalYears()).isEqualTo(4);
    assertThat(r.summary().orElseThrow().yearsByOccupation()).containsEntry(o1, 4);
    assertThat(new ExperienceCalculator().summarize(List.of(), NOW).summary()).isEmpty();
  }

  @Test
  void u30OpenEnd() {
    var r =
        new ExperienceCalculator()
            .summarize(List.of(new ExperiencePeriod(YearMonth.of(2024, 1), null, null)), NOW);
    assertThat(r.summary().orElseThrow().totalYears()).isEqualTo(2);
  }

  @Test
  void u31Merge() {
    var structured =
        Set.of(
            new WeightedSkill(S1, SkillImportance.REQUIRED, SkillType.HARD),
            new WeightedSkill(S2, SkillImportance.PREFERRED, SkillType.HARD));
    var inferred =
        Set.of(
            new NormalizationResult(S1, new ConfidenceScore(90), MatchKind.EXACT_LABEL),
            new NormalizationResult(S3, new ConfidenceScore(85), MatchKind.SYNONYM));
    var merged = new JobRequirementMergePolicy().merge(structured, inferred, c -> SkillType.HARD);
    assertThat(merged)
        .containsExactlyInAnyOrder(
            new WeightedSkill(S1, SkillImportance.REQUIRED, SkillType.HARD),
            new WeightedSkill(S2, SkillImportance.PREFERRED, SkillType.HARD),
            new WeightedSkill(S3, SkillImportance.PREFERRED, SkillType.HARD));
  }

  @Test
  void u32MergeOnlyInferred() {
    var merged =
        new JobRequirementMergePolicy()
            .merge(
                Set.of(),
                Set.of(new NormalizationResult(S3, new ConfidenceScore(85), MatchKind.SYNONYM)),
                c -> SkillType.HARD);
    assertThat(merged)
        .containsExactly(new WeightedSkill(S3, SkillImportance.PREFERRED, SkillType.HARD));
  }

  @Test
  void u33Gender() {
    var any =
        builder
            .buildJobProfile(
                posting(null, List.of(), null, "ANY", null), JobDescriptionAnalysis.empty())
            .value();
    assertThat(any.profile().genderRequirement()).isNull();
    var female =
        builder
            .buildJobProfile(
                posting(null, List.of(), null, "FEMALE", null), JobDescriptionAnalysis.empty())
            .value();
    assertThat(female.profile().genderRequirement()).isEqualTo(GenderRequirement.FEMALE);
  }

  @Test
  void u34StructuredWins() {
    var analysis =
        new JobDescriptionAnalysis(
            Set.of(),
            Optional.of(new OccupationCode("O7")),
            Optional.of(new ExperienceRange(5, 7)));
    taxonomy.occupation("O7", "ar-O7", "Seven");
    var b =
        builder
            .buildJobProfile(
                posting(null, List.of(), new ExperienceRange(2, 4), "ANY", null), analysis)
            .value();
    assertThat(b.profile().occupation()).isEqualTo(new OccupationCode("O7"));
    assertThat(b.inferredFields()).containsExactly(InferredField.OCCUPATION);
    assertThat(b.profile().experienceRange()).isEqualTo(new ExperienceRange(2, 4));
  }

  @Test
  void u46LanguagesAndTraining() {
    var s =
        builder
            .buildSeekerProfile(seeker(List.of(), List.of(), List.of(), List.of(), null), NOW)
            .value();
    assertThat(s.profile().languages()).isEmpty();
    var j =
        builder
            .buildJobProfile(
                posting(null, List.of(), null, "ANY", null), JobDescriptionAnalysis.empty())
            .value();
    assertThat(j.profile().trainingPrograms()).isEmpty();
  }

  @Test
  void u48InvalidPeriods() {
    var bad = new ExperiencePeriod(YearMonth.of(2020, 5), YearMonth.of(2019, 1), null);
    var r = new ExperienceCalculator().summarize(List.of(bad, bad), NOW);
    assertThat(r.summary()).isEmpty();
    assertThat(r.invalid()).hasSize(2);
    var data = seeker(List.of(), List.of(), List.of(), List.of(bad), null);
    var build = builder.buildSeekerProfile(data, NOW).value();
    assertThat(build.profile().experience()).isNull();
    assertThat(build.excluded())
        .extracting(ExcludedProfileItem::reason)
        .containsOnly(ExclusionReason.INVALID_PERIOD);
    assertThat(build.excluded())
        .extracting(ExcludedProfileItem::type)
        .containsOnly(ProfileItemType.EXPERIENCE_PERIOD);
  }

  @Test
  void salaryAndPreferencesFlow() {
    var prefs =
        new SeekerPreferences(
            List.of(),
            BigDecimal.valueOf(100),
            BigDecimal.valueOf(200),
            java.util.Currency.getInstance("ILS"),
            Set.of(WorkArrangement.ONLINE));
    var b =
        builder
            .buildSeekerProfile(seeker(List.of(), List.of(), List.of(), List.of(), prefs), NOW)
            .value();
    assertThat(b.profile().salaryExpectation().min()).isEqualByComparingTo("100");
    assertThat(b.profile().workArrangements()).containsExactly(WorkArrangement.ONLINE);
  }

  @Test
  void fingerprintIsStableSha256() {
    var d = posting(null, List.of(), null, "ANY", "text");
    String a = PostingFingerprint.of(d);
    assertThat(a).matches("[0-9a-f]{64}");
    assertThat(PostingFingerprint.of(d)).isEqualTo(a);
    assertThat(PostingFingerprint.of(posting(null, List.of(), null, "ANY", "text2")))
        .isNotEqualTo(a);
  }
}
