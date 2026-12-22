package org.jobsite.matching.infrastructure.adapter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.cvjobanalysis.contracts.api.JobRequirementProfileView;
import org.jobsite.cvjobanalysis.contracts.api.MatchingProfileReader;
import org.jobsite.cvjobanalysis.contracts.api.SeekerMatchingProfileView;
import org.jobsite.cvjobanalysis.contracts.api.WeightedSkillView;
import org.jobsite.matching.domain.model.ExperienceSummary;
import org.jobsite.matching.domain.model.GenderRequirement;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SkillImportance;
import org.jobsite.matching.domain.model.SkillType;
import org.jobsite.matching.domain.model.WeightedSkill;
import org.jobsite.matching.domain.port.JobProfileSnapshot;
import org.jobsite.matching.domain.port.MatchingProfileSource;
import org.jobsite.matching.domain.port.SeekerProfileSnapshot;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-09 {@code MatchingProfileReader} as the {@link MatchingProfileSource} port. The upstream bean
 * is resolved at call time, never in the constructor (host bean-cycle lesson). An unknown profile
 * is empty; any upstream failure is {@code MATCHING_UPSTREAM_UNAVAILABLE}. {@code
 * genderRequirement} is carried display-only: only MALE and FEMALE are mapped, anything else is
 * null (slice plan rule 9).
 */
public final class MatchingProfileSourceAdapter implements MatchingProfileSource {

  private static final System.Logger LOG =
      System.getLogger(MatchingProfileSourceAdapter.class.getName());

  private final ObjectProvider<MatchingProfileReader> upstream;

  public MatchingProfileSourceAdapter(ObjectProvider<MatchingProfileReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<Optional<SeekerProfileSnapshot>> seekerProfile(JobSeekerId id) {
    try {
      return Result.success(
          upstream
              .getObject()
              .findSeekerMatchingProfile(id)
              .map(v -> new SeekerProfileSnapshot(seeker(v), v.profileVersion())));
    } catch (RuntimeException e) {
      return unavailable(e);
    }
  }

  @Override
  public Result<Optional<JobProfileSnapshot>> jobProfile(JobPostingId id) {
    try {
      return Result.success(
          upstream
              .getObject()
              .findJobRequirementProfile(id)
              .map(v -> new JobProfileSnapshot(job(v), v.profileVersion(), v.employerId())));
    } catch (RuntimeException e) {
      return unavailable(e);
    }
  }

  private static <T> Result<T> unavailable(RuntimeException e) {
    LOG.log(
        System.Logger.Level.WARNING, "BC-09 profile read failed: " + e.getClass().getSimpleName());
    return Result.failure(MatchingErrors.upstreamUnavailable());
  }

  static SeekerMatchingProfile seeker(SeekerMatchingProfileView v) {
    ExperienceSummary experience = null;
    if (v.totalExperienceYears() != null) {
      Map<OccupationCode, Integer> byOccupation = new HashMap<>();
      if (v.experienceYearsByOccupation() != null) {
        v.experienceYearsByOccupation()
            .forEach((code, years) -> byOccupation.put(new OccupationCode(code), years));
      }
      experience = new ExperienceSummary(v.totalExperienceYears(), byOccupation);
    }
    return new SeekerMatchingProfile(
        skills(v.skills()),
        v.educationLevel(),
        trainingCodes(v.trainingProgramCodes()),
        experience,
        v.locations() == null ? Set.of() : new HashSet<>(v.locations()),
        v.salaryExpectation(),
        v.workArrangements() == null ? Set.of() : new HashSet<>(v.workArrangements()));
  }

  static JobRequirementProfile job(JobRequirementProfileView v) {
    return new JobRequirementProfile(
        v.occupationCode() == null ? null : new OccupationCode(v.occupationCode()),
        skills(v.requiredSkills()),
        v.educationLevel(),
        trainingCodes(v.trainingProgramCodes()),
        v.experienceRange(),
        v.location(),
        v.workArrangement(),
        v.salaryRange(),
        gender(v.genderRequirement()));
  }

  static GenderRequirement gender(String value) {
    if (value == null) {
      return null;
    }
    return switch (value) {
      case "MALE" -> GenderRequirement.MALE;
      case "FEMALE" -> GenderRequirement.FEMALE;
      default -> {
        LOG.log(System.Logger.Level.INFO, "unmapped gender requirement ignored");
        yield null;
      }
    };
  }

  private static Set<TrainingProgramCode> trainingCodes(List<String> codes) {
    Set<TrainingProgramCode> out = new HashSet<>();
    if (codes != null) {
      codes.forEach(c -> out.add(new TrainingProgramCode(c)));
    }
    return out;
  }

  private static Set<WeightedSkill> skills(List<WeightedSkillView> views) {
    List<WeightedSkill> out = new ArrayList<>();
    if (views != null) {
      for (WeightedSkillView s : views) {
        try {
          out.add(
              new WeightedSkill(
                  new SkillCode(s.skillCode()),
                  SkillImportance.valueOf(s.importance()),
                  SkillType.valueOf(s.skillType())));
        } catch (IllegalArgumentException | NullPointerException e) {
          LOG.log(System.Logger.Level.WARNING, "skill with unmapped code or enum ignored");
        }
      }
    }
    return new HashSet<>(out);
  }
}
