package org.jobsite.jobseekerprofile.application.command;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.domain.IdGenerator;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobseekerprofile.domain.model.Address;
import org.jobsite.jobseekerprofile.domain.model.EducationEntry;
import org.jobsite.jobseekerprofile.domain.model.EducationEntryId;
import org.jobsite.jobseekerprofile.domain.model.ExperienceEntryId;
import org.jobsite.jobseekerprofile.domain.model.JobSeekerProfileErrors;
import org.jobsite.jobseekerprofile.domain.model.Money;
import org.jobsite.jobseekerprofile.domain.model.ReferenceList;
import org.jobsite.jobseekerprofile.domain.model.SectionData;
import org.jobsite.jobseekerprofile.domain.model.SkillEntry;
import org.jobsite.jobseekerprofile.domain.model.SkillEntryId;
import org.jobsite.jobseekerprofile.domain.model.SkillSource;
import org.jobsite.jobseekerprofile.domain.model.SkillStatus;
import org.jobsite.jobseekerprofile.domain.model.SocialLink;
import org.jobsite.jobseekerprofile.domain.model.TrainingEntry;
import org.jobsite.jobseekerprofile.domain.model.TrainingEntryId;
import org.jobsite.jobseekerprofile.domain.model.WorkExperienceEntry;
import org.jobsite.jobseekerprofile.domain.port.TaxonomyReader;

/** Validates section input against BC-02 and turns it into domain values (package §10). */
public final class SectionMapper {

  private static final int MAX_TEXT = 200;

  private final TaxonomyReader taxonomy;
  private final IdGenerator ids;

  public SectionMapper(TaxonomyReader taxonomy, IdGenerator ids) {
    this.taxonomy = taxonomy;
    this.ids = ids;
  }

  private static boolean blank(String s) {
    return s == null || s.isBlank();
  }

  private static boolean tooLong(String s) {
    return s != null && s.length() > MAX_TEXT;
  }

  /** Education: level in BC-02 EDUCATION_LEVEL, institution given, end not before start. */
  public Result<List<EducationEntry>> education(SectionData.Education data) {
    List<EducationEntry> out = new ArrayList<>();
    for (SectionData.EducationInput e : data.entries()) {
      if (e == null
          || blank(e.educationLevel())
          || blank(e.institution())
          || tooLong(e.institution())
          || tooLong(e.fieldOfStudy())
          || !taxonomy.referenceValueExists(ReferenceList.EDUCATION_LEVEL, e.educationLevel())) {
        return Result.failure(JobSeekerProfileErrors.fieldInvalid());
      }
      if (e.startDate() != null && e.endDate() != null && e.endDate().isBefore(e.startDate())) {
        return Result.failure(JobSeekerProfileErrors.invalidDateRange());
      }
      out.add(
          new EducationEntry(
              EducationEntryId.newId(ids),
              e.educationLevel(),
              e.fieldOfStudy(),
              e.institution().strip(),
              e.startDate(),
              e.endDate()));
    }
    return Result.success(out);
  }

  /** Experience: company and from given, known occupation, to not before from. */
  public Result<List<WorkExperienceEntry>> experience(SectionData.Experience data) {
    List<WorkExperienceEntry> out = new ArrayList<>();
    for (SectionData.ExperienceInput e : data.entries()) {
      if (e == null || blank(e.company()) || tooLong(e.company()) || tooLong(e.roleTitle())) {
        return Result.failure(JobSeekerProfileErrors.fieldInvalid());
      }
      OccupationCode occupation = null;
      if (!blank(e.occupationCode())) {
        Result<OccupationCode> code = OccupationCode.of(e.occupationCode());
        if (code.isFailure() || !taxonomy.occupationExists(code.value())) {
          return Result.failure(JobSeekerProfileErrors.unknownOccupation());
        }
        occupation = code.value();
      }
      if (e.from() != null && e.to() != null && e.to().isBefore(e.from())) {
        return Result.failure(JobSeekerProfileErrors.invalidDateRange());
      }
      out.add(
          new WorkExperienceEntry(
              ExperienceEntryId.newId(ids),
              e.company().strip(),
              occupation,
              e.roleTitle(),
              e.from(),
              e.to()));
    }
    return Result.success(out);
  }

  /**
   * Skills: known and active in BC-02 (INV-03). A code the seeker already holds is kept as it is,
   * even if BC-02 retired it since.
   */
  public Result<List<SkillEntry>> skills(SectionData.Skills data, List<SkillEntry> held) {
    Map<SkillCode, SkillEntry> current =
        held.stream().collect(Collectors.toMap(SkillEntry::skillCode, Function.identity()));
    List<SkillEntry> out = new ArrayList<>();
    for (SectionData.SkillInput s : data.entries()) {
      if (s == null || s.importance() == null || s.skillType() == null) {
        return Result.failure(JobSeekerProfileErrors.fieldInvalid());
      }
      Result<SkillCode> code = SkillCode.of(s.skillCode());
      if (code.isFailure()) {
        return Result.failure(JobSeekerProfileErrors.unknownSkill());
      }
      SkillEntry existing = current.get(code.value());
      if (existing == null) {
        Result<SkillCode> active = activeSkill(code.value());
        if (active.isFailure()) {
          return Result.failure(active.error());
        }
      }
      out.add(
          new SkillEntry(
              existing == null ? SkillEntryId.newId(ids) : existing.id(),
              code.value(),
              s.importance(),
              s.skillType(),
              existing == null ? SkillSource.MANUAL : existing.source(),
              existing != null && existing.retiredFlag()));
    }
    return Result.success(out);
  }

  /** A known, active skill: unknown → _UNKNOWN_SKILL, retired → _RETIRED_SKILL. */
  public Result<SkillCode> activeSkill(SkillCode code) {
    Optional<SkillStatus> status = taxonomy.skillStatus(code);
    if (status.isEmpty()) {
      return Result.failure(JobSeekerProfileErrors.unknownSkill());
    }
    if (status.get() == SkillStatus.RETIRED) {
      return Result.failure(JobSeekerProfileErrors.retiredSkill());
    }
    return Result.success(code);
  }

  /** Parses then checks a skill code given as text. */
  public Result<SkillCode> activeSkill(String code) {
    Result<SkillCode> parsed = SkillCode.of(code);
    if (parsed.isFailure()) {
      return Result.failure(JobSeekerProfileErrors.unknownSkill());
    }
    return activeSkill(parsed.value());
  }

  /** Training: title given, known program when one is named. */
  public Result<List<TrainingEntry>> training(SectionData.Training data) {
    List<TrainingEntry> out = new ArrayList<>();
    for (SectionData.TrainingInput t : data.entries()) {
      if (t == null || blank(t.title()) || tooLong(t.title()) || tooLong(t.issuer())) {
        return Result.failure(JobSeekerProfileErrors.fieldInvalid());
      }
      TrainingProgramCode program = null;
      if (!blank(t.trainingProgramCode())) {
        Result<TrainingProgramCode> code = TrainingProgramCode.of(t.trainingProgramCode());
        if (code.isFailure() || !taxonomy.trainingProgramExists(code.value())) {
          return Result.failure(JobSeekerProfileErrors.unknownTrainingProgram());
        }
        program = code.value();
      }
      out.add(
          new TrainingEntry(
              TrainingEntryId.newId(ids), program, t.title().strip(), t.issuer(), t.date()));
    }
    return Result.success(out);
  }

  /** Recent salary; {@code amount == null} clears it. */
  public Result<Optional<Money>> salary(SectionData.RecentSalary data) {
    if (data.amount() == null) {
      return Result.success(Optional.empty());
    }
    if (data.amount().signum() < 0 || data.amount().compareTo(new BigDecimal("1000000000")) > 0) {
      return Result.failure(JobSeekerProfileErrors.invalidSalary());
    }
    Currency currency = currency(data.currency());
    if (currency == null) {
      return Result.failure(JobSeekerProfileErrors.invalidSalary());
    }
    return Result.success(Optional.of(new Money(data.amount(), currency)));
  }

  /** The ISO currency, or {@code null}. */
  public static Currency currency(String code) {
    if (code == null) {
      return null;
    }
    try {
      return Currency.getInstance(code.strip());
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  /** One address; {@code null} input gives an empty success. */
  public Result<Optional<Address>> address(SectionData.AddressInput a) {
    if (a == null) {
      return Result.success(Optional.empty());
    }
    if (blank(a.governorate()) || tooLong(a.line())) {
      return Result.failure(JobSeekerProfileErrors.fieldInvalid());
    }
    String locality = blank(a.locality()) ? null : a.locality();
    return Result.success(
        Optional.of(new Address(new Location(a.governorate(), locality), a.line())));
  }

  /** Social links: absolute http(s) only. */
  public Result<List<SocialLink>> links(SectionData.SocialAndBio data) {
    List<SocialLink> out = new ArrayList<>();
    for (SectionData.SocialLinkInput l : data.links()) {
      if (l == null) {
        return Result.failure(JobSeekerProfileErrors.fieldInvalid());
      }
      Result<SocialLink> link = SocialLink.of(l.label(), l.url());
      if (link.isFailure()) {
        return Result.failure(link.error());
      }
      out.add(link.value());
    }
    return Result.success(out);
  }
}
