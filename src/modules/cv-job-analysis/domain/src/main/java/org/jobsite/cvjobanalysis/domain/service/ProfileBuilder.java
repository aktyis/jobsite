package org.jobsite.cvjobanalysis.domain.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.cvjobanalysis.domain.model.ExcludedProfileItem;
import org.jobsite.cvjobanalysis.domain.model.ExclusionReason;
import org.jobsite.cvjobanalysis.domain.model.ExperiencePeriod;
import org.jobsite.cvjobanalysis.domain.model.ExperienceSummary;
import org.jobsite.cvjobanalysis.domain.model.GenderRequirement;
import org.jobsite.cvjobanalysis.domain.model.InferredField;
import org.jobsite.cvjobanalysis.domain.model.JobRequirementProfile;
import org.jobsite.cvjobanalysis.domain.model.ProfileItemType;
import org.jobsite.cvjobanalysis.domain.model.SeekerMatchingProfile;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.WeightedSkill;
import org.jobsite.cvjobanalysis.domain.policy.JobRequirementMergePolicy;
import org.jobsite.cvjobanalysis.domain.port.ConfirmedSeekerData;
import org.jobsite.cvjobanalysis.domain.port.PostingData;
import org.jobsite.cvjobanalysis.domain.port.SeekerPreferences;
import org.jobsite.cvjobanalysis.domain.port.SeekerSkill;
import org.jobsite.cvjobanalysis.domain.port.SkillInfo;
import org.jobsite.cvjobanalysis.domain.port.StructuredSkill;
import org.jobsite.cvjobanalysis.domain.port.TaxonomyReader;
import org.jobsite.cvjobanalysis.domain.port.TrainingRef;

/**
 * Builds the two profiles from plain inputs. Codes must exist in the taxonomy (a RETIRED code is
 * kept: the rebuild of a retirement keeps the item, BC-11 decides what to do with it); anything
 * else is excluded and reported (INV-BC09-10). It does not decide eligibility.
 */
public final class ProfileBuilder {

  private final TaxonomyReader taxonomy;
  private final ExperienceCalculator experience;
  private final JobRequirementMergePolicy merge;

  public ProfileBuilder(
      TaxonomyReader taxonomy, ExperienceCalculator experience, JobRequirementMergePolicy merge) {
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
    this.experience = Objects.requireNonNull(experience, "experience");
    this.merge = Objects.requireNonNull(merge, "merge");
  }

  public Result<SeekerProfileBuild> buildSeekerProfile(ConfirmedSeekerData data, Instant now) {
    List<ExcludedProfileItem> excluded = new ArrayList<>();

    Map<SkillCode, WeightedSkill> skills = new LinkedHashMap<>();
    for (SeekerSkill s : data.skills()) {
      Optional<SkillInfo> info = taxonomy.skill(s.code());
      if (info.isEmpty()) {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.SKILL, s.code().value(), ExclusionReason.UNKNOWN_CODE));
        continue;
      }
      WeightedSkill w = new WeightedSkill(s.code(), s.importance(), s.type());
      skills.merge(s.code(), w, (a, b) -> b.importance() == SkillImportance.PRIMARY ? b : a);
    }

    EducationLevel level = null;
    for (String code : data.educationLevelCodes()) {
      Optional<EducationLevel> resolved = taxonomy.educationLevel(code);
      if (resolved.isEmpty()) {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.EDUCATION_LEVEL, code, ExclusionReason.UNKNOWN_CODE));
      } else if (level == null || resolved.get().rank() > level.rank()) {
        level = resolved.get();
      }
    }

    Set<TrainingProgramCode> training = new LinkedHashSet<>();
    for (TrainingRef t : data.training()) {
      if (t.code() == null) {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.TRAINING, t.title(), ExclusionReason.NOT_NORMALIZABLE));
      } else if (taxonomy.trainingProgramStatus(t.code()).isEmpty()) {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.TRAINING, t.code().value(), ExclusionReason.UNKNOWN_CODE));
      } else {
        training.add(t.code());
      }
    }

    List<ExperiencePeriod> periods = new ArrayList<>();
    for (ExperiencePeriod p : data.experience()) {
      if (p.occupation() != null && taxonomy.occupationStatus(p.occupation()).isEmpty()) {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.OCCUPATION, p.occupation().value(), ExclusionReason.UNKNOWN_CODE));
        periods.add(new ExperiencePeriod(p.from(), p.to(), null));
      } else {
        periods.add(p);
      }
    }
    ExperienceCalculator.Summary summary = experience.summarize(periods, now);
    for (ExperiencePeriod bad : summary.invalid()) {
      excluded.add(
          new ExcludedProfileItem(
              ProfileItemType.EXPERIENCE_PERIOD,
              bad.from() + "/" + bad.to(),
              ExclusionReason.INVALID_PERIOD));
    }
    ExperienceSummary exp = summary.summary().orElse(null);

    Set<Location> locations = new LinkedHashSet<>();
    if (data.currentLocation() != null) {
      locations.add(data.currentLocation());
    }
    Set<org.jobsite.buildingblocks.sharedkernel.WorkArrangement> arrangements =
        new LinkedHashSet<>();
    SalaryRange salary = null;
    SeekerPreferences prefs = data.preferences();
    if (prefs != null) {
      if (prefs.locations() != null) {
        locations.addAll(prefs.locations());
      }
      if (prefs.arrangements() != null) {
        arrangements.addAll(prefs.arrangements());
      }
      if (prefs.salaryMin() != null || prefs.salaryMax() != null) {
        Result<SalaryRange> r =
            SalaryRange.of(prefs.salaryMin(), prefs.salaryMax(), prefs.currency());
        if (r.isFailure()) {
          return Result.failure(r.error());
        }
        salary = r.value();
      }
    }

    return SeekerMatchingProfile.of(
            new LinkedHashSet<>(skills.values()),
            level,
            training,
            exp,
            locations,
            salary,
            arrangements,
            Set.of())
        .map(p -> new SeekerProfileBuild(p, excluded));
  }

  public Result<JobProfileBuild> buildJobProfile(
      PostingData data, JobDescriptionAnalysis analysis) {
    List<ExcludedProfileItem> excluded = new ArrayList<>();
    Set<InferredField> inferredFields = new LinkedHashSet<>();

    Map<SkillCode, WeightedSkill> structured = new LinkedHashMap<>();
    for (StructuredSkill s : data.requiredSkills()) {
      Optional<SkillInfo> info = taxonomy.skill(s.code());
      if (info.isEmpty()) {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.SKILL, s.code().value(), ExclusionReason.UNKNOWN_CODE));
      } else if (s.importance().isSeekerSide()) {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.SKILL, s.code().value(), ExclusionReason.NOT_NORMALIZABLE));
      } else {
        WeightedSkill w = new WeightedSkill(s.code(), s.importance(), info.get().type());
        structured.merge(s.code(), w, (a, b) -> b.importance() == SkillImportance.REQUIRED ? b : a);
      }
    }
    Set<WeightedSkill> structuredSet = new LinkedHashSet<>(structured.values());
    Set<WeightedSkill> merged =
        merge.merge(
            structuredSet,
            analysis.skills(),
            code ->
                taxonomy
                    .skill(code)
                    .map(SkillInfo::type)
                    .orElse(org.jobsite.cvjobanalysis.domain.model.SkillType.HARD));
    Set<SkillCode> inferredCodes = new LinkedHashSet<>();
    merged.stream()
        .map(WeightedSkill::skillCode)
        .filter(c -> !structured.containsKey(c))
        .sorted(Comparator.comparing(SkillCode::value))
        .forEach(inferredCodes::add);

    OccupationCode occupation = null;
    if (data.occupation() != null) {
      if (taxonomy.occupationStatus(data.occupation()).isPresent()) {
        occupation = data.occupation();
      } else {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.OCCUPATION,
                data.occupation().value(),
                ExclusionReason.UNKNOWN_CODE));
      }
    } else if (analysis.occupation().isPresent()) {
      occupation = analysis.occupation().get();
      inferredFields.add(InferredField.OCCUPATION);
    }

    EducationLevel level = null;
    if (data.educationLevelCode() != null) {
      level = taxonomy.educationLevel(data.educationLevelCode()).orElse(null);
      if (level == null) {
        excluded.add(
            new ExcludedProfileItem(
                ProfileItemType.EDUCATION_LEVEL,
                data.educationLevelCode(),
                ExclusionReason.UNKNOWN_CODE));
      }
    }

    ExperienceRange range = data.experience();
    if (range != null && range.minYears() == null && range.maxYears() == null) {
      range = null;
    }
    if (range == null && analysis.experience().isPresent()) {
      range = analysis.experience().get();
      inferredFields.add(InferredField.EXPERIENCE_RANGE);
    }

    GenderRequirement gender = null;
    if ("MALE".equals(data.genderRequirement())) {
      gender = GenderRequirement.MALE;
    } else if ("FEMALE".equals(data.genderRequirement())) {
      gender = GenderRequirement.FEMALE;
    }

    return JobRequirementProfile.of(
            occupation,
            merged,
            level,
            Set.of(),
            range,
            data.location(),
            data.arrangement(),
            data.salary(),
            new LinkedHashSet<>(data.languages()),
            gender)
        .map(p -> new JobProfileBuild(p, inferredCodes, inferredFields, excluded));
  }
}
