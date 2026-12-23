package org.jobsite.jobseekerprofile.application.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.SectionData;
import org.jobsite.jobseekerprofile.domain.model.SkillEntry;
import org.jobsite.jobseekerprofile.domain.model.SkillEntryId;
import org.jobsite.jobseekerprofile.domain.model.SkillImportance;
import org.jobsite.jobseekerprofile.domain.model.SkillSource;
import org.jobsite.jobseekerprofile.domain.model.SkillType;
import org.junit.jupiter.api.Test;

/** T7: section validation, its boundaries, INV-03 and new entry ids. */
class SectionMapperTest {

  private final SectionMapper mapper = new SectionMapper(new Fakes.Taxonomy(), UUID::randomUUID);
  private static final String A200 = "a".repeat(200);
  private static final String A201 = "a".repeat(201);

  private static void fails(Result<?> r, String code) {
    assertThat(r).isNotNull();
    assertThat(r.isFailure()).isTrue();
    assertThat(r.error().code()).isEqualTo(code);
  }

  private Result<?> experience(SectionData.ExperienceInput e) {
    return mapper.experience(new SectionData.Experience(List.of(e)));
  }

  @Test
  void experienceRules() {
    YearMonth jan = YearMonth.of(2020, 1);
    fails(
        experience(new SectionData.ExperienceInput(" ", null, null, null, null)),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        experience(new SectionData.ExperienceInput(A201, null, null, null, null)),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        experience(new SectionData.ExperienceInput("Co", null, A201, null, null)),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        experience(new SectionData.ExperienceInput("Co", "9999", null, null, null)),
        JobSeekerProfileErrors.UNKNOWN_OCCUPATION);
    fails(
        experience(new SectionData.ExperienceInput("Co", null, null, jan, jan.minusMonths(1))),
        JobSeekerProfileErrors.INVALID_DATE_RANGE);
    assertThat(
            experience(new SectionData.ExperienceInput(A200, "2512", A200, jan, jan)).isSuccess())
        .isTrue();
    assertThat(experience(new SectionData.ExperienceInput("Co", null, null, jan, null)).isSuccess())
        .isTrue();
    assertThat(experience(new SectionData.ExperienceInput("Co", null, null, null, jan)).isSuccess())
        .isTrue();
  }

  @Test
  void educationRules() {
    LocalDate d = LocalDate.of(2020, 1, 1);
    fails(
        mapper.education(
            new SectionData.Education(
                List.of(
                    new SectionData.EducationInput("BACHELOR", "CS", "Uni", d, d.minusDays(1))))),
        JobSeekerProfileErrors.INVALID_DATE_RANGE);
    fails(
        mapper.education(
            new SectionData.Education(
                List.of(new SectionData.EducationInput("PHD", "CS", "Uni", d, d)))),
        JobSeekerProfileErrors.FIELD_INVALID);
    assertThat(
            mapper
                .education(
                    new SectionData.Education(
                        List.of(new SectionData.EducationInput("BACHELOR", A200, A200, d, d))))
                .isSuccess())
        .isTrue();
  }

  @Test
  void skillRules() {
    fails(
        mapper.skills(
            new SectionData.Skills(
                List.of(new SectionData.SkillInput("JAVA", null, SkillType.HARD))),
            List.of()),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        mapper.skills(
            new SectionData.Skills(
                List.of(new SectionData.SkillInput("JAVA", SkillImportance.PRIMARY, null))),
            List.of()),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        mapper.skills(
            new SectionData.Skills(
                List.of(new SectionData.SkillInput(" ", SkillImportance.PRIMARY, SkillType.HARD))),
            List.of()),
        JobSeekerProfileErrors.UNKNOWN_SKILL);
    fails(
        mapper.skills(
            new SectionData.Skills(
                List.of(
                    new SectionData.SkillInput("RUST", SkillImportance.PRIMARY, SkillType.HARD))),
            List.of()),
        JobSeekerProfileErrors.UNKNOWN_SKILL);
    fails(
        mapper.skills(
            new SectionData.Skills(
                List.of(
                    new SectionData.SkillInput("COBOL", SkillImportance.PRIMARY, SkillType.HARD))),
            List.of()),
        JobSeekerProfileErrors.RETIRED_SKILL);
  }

  @Test
  void editingSkillsKeepsTheRetiredFlagOfAHeldSkillOnly() {
    SkillEntry heldRetired =
        new SkillEntry(
            new SkillEntryId(UUID.randomUUID()),
            new SkillCode("COBOL"),
            SkillImportance.PRIMARY,
            SkillType.HARD,
            SkillSource.FROM_CV,
            true);
    SkillEntry heldActive =
        new SkillEntry(
            new SkillEntryId(UUID.randomUUID()),
            new SkillCode("SQL"),
            SkillImportance.PRIMARY,
            SkillType.HARD,
            SkillSource.MANUAL,
            false);
    Result<List<SkillEntry>> r =
        mapper.skills(
            new SectionData.Skills(
                List.of(
                    new SectionData.SkillInput("COBOL", SkillImportance.SECONDARY, SkillType.SOFT),
                    new SectionData.SkillInput("SQL", SkillImportance.SECONDARY, SkillType.HARD),
                    new SectionData.SkillInput("JAVA", SkillImportance.PRIMARY, SkillType.HARD))),
            List.of(heldRetired, heldActive));
    List<SkillEntry> skills = r.value();
    assertThat(skills.get(0).retiredFlag()).isTrue();
    assertThat(skills.get(0).id()).isEqualTo(heldRetired.id());
    assertThat(skills.get(0).source()).isEqualTo(SkillSource.FROM_CV);
    assertThat(skills.get(0).importance()).isEqualTo(SkillImportance.SECONDARY);
    assertThat(skills.get(1).retiredFlag()).isFalse();
    assertThat(skills.get(2).retiredFlag()).isFalse();
    assertThat(skills.get(2).source()).isEqualTo(SkillSource.MANUAL);
    assertThat(skills.get(2).id()).isNotNull();
    assertThat(skills.get(2).id().value()).isNotNull();
    assertThat(skills.get(2).id()).isNotEqualTo(heldRetired.id()).isNotEqualTo(heldActive.id());
  }

  @Test
  void trainingRules() {
    fails(
        mapper.training(
            new SectionData.Training(
                List.of(new SectionData.TrainingInput(null, " ", null, null)))),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        mapper.training(
            new SectionData.Training(
                List.of(new SectionData.TrainingInput(null, A201, null, null)))),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        mapper.training(
            new SectionData.Training(
                List.of(new SectionData.TrainingInput(null, "T", A201, null)))),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        mapper.training(
            new SectionData.Training(
                List.of(new SectionData.TrainingInput("TP-9", "T", null, null)))),
        JobSeekerProfileErrors.UNKNOWN_TRAINING_PROGRAM);
    assertThat(
            mapper
                .training(
                    new SectionData.Training(
                        List.of(new SectionData.TrainingInput("TP-1", A200, A200, null))))
                .isSuccess())
        .isTrue();
  }

  @Test
  void salaryRules() {
    assertThat(mapper.salary(new SectionData.RecentSalary(null, "ILS")).value()).isEmpty();
    assertThat(mapper.salary(new SectionData.RecentSalary(BigDecimal.ZERO, "ILS")).value())
        .isPresent();
    assertThat(
            mapper
                .salary(new SectionData.RecentSalary(new BigDecimal("1000000000"), "ILS"))
                .value())
        .isPresent();
    fails(
        mapper.salary(new SectionData.RecentSalary(new BigDecimal("-0.01"), "ILS")),
        JobSeekerProfileErrors.INVALID_SALARY);
    fails(
        mapper.salary(new SectionData.RecentSalary(new BigDecimal("1000000000.01"), "ILS")),
        JobSeekerProfileErrors.INVALID_SALARY);
    fails(
        mapper.salary(new SectionData.RecentSalary(BigDecimal.TEN, "XXZ")),
        JobSeekerProfileErrors.INVALID_SALARY);
    fails(
        mapper.salary(new SectionData.RecentSalary(BigDecimal.TEN, null)),
        JobSeekerProfileErrors.INVALID_SALARY);
    assertThat(
            mapper
                .salary(new SectionData.RecentSalary(BigDecimal.TEN, " ILS "))
                .value()
                .orElseThrow()
                .currency()
                .getCurrencyCode())
        .isEqualTo("ILS");
  }

  @Test
  void addressRules() {
    assertThat(mapper.address(null).value()).isEmpty();
    fails(
        mapper.address(new SectionData.AddressInput(" ", null, null)),
        JobSeekerProfileErrors.FIELD_INVALID);
    fails(
        mapper.address(new SectionData.AddressInput("RAMALLAH", null, A201)),
        JobSeekerProfileErrors.FIELD_INVALID);
    assertThat(
            mapper
                .address(new SectionData.AddressInput("RAMALLAH", " ", A200))
                .value()
                .orElseThrow()
                .location()
                .localityCode())
        .isNull();
    assertThat(
            mapper
                .address(new SectionData.AddressInput("RAMALLAH", "AL_BIREH", null))
                .value()
                .orElseThrow()
                .location()
                .localityCode())
        .isEqualTo("AL_BIREH");
  }

  @Test
  void linkRules() {
    fails(
        mapper.links(
            new SectionData.SocialAndBio(
                List.of(new SectionData.SocialLinkInput("Blog", "nope")), null, null, null)),
        JobSeekerProfileErrors.INVALID_URL);
    assertThat(
            mapper
                .links(
                    new SectionData.SocialAndBio(
                        List.of(new SectionData.SocialLinkInput("Blog", "https://example.ps")),
                        null,
                        null,
                        null))
                .value())
        .hasSize(1);
  }

  @Test
  void malformedSkillCodeTextIsUnknown() {
    fails(mapper.activeSkill(" "), JobSeekerProfileErrors.UNKNOWN_SKILL);
    fails(mapper.activeSkill("bad code!"), JobSeekerProfileErrors.UNKNOWN_SKILL);
    assertThat(mapper.activeSkill("JAVA").value()).isEqualTo(new SkillCode("JAVA"));
  }
}
