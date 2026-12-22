package org.jobsite.matching.acceptance.support;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.matching.domain.model.ExperienceSummary;
import org.jobsite.matching.domain.model.GenderRequirement;
import org.jobsite.matching.domain.model.JobRequirementProfile;
import org.jobsite.matching.domain.model.SeekerMatchingProfile;
import org.jobsite.matching.domain.model.SkillImportance;
import org.jobsite.matching.domain.model.SkillType;
import org.jobsite.matching.domain.model.WeightedSkill;

/**
 * Profile builders. Scoring is driven through the EXPERIENCE criterion wherever only a percentage
 * matters: a seeker with {@code years(100)} against a job whose minimum is {@link JobP#scoring(int)
 * scoring(s)} years scores exactly {@code s} (all other criteria are NOT_APPLICABLE for the job, so
 * the overall equals that one score under every weight set).
 */
public final class Fixtures {

  public static final EducationLevel HIGH_SCHOOL = new EducationLevel("HIGH_SCHOOL", 1);
  public static final EducationLevel DIPLOMA = new EducationLevel("DIPLOMA", 2);
  public static final EducationLevel BACHELOR = new EducationLevel("BACHELOR", 3);
  public static final EducationLevel MASTER = new EducationLevel("MASTER", 4);
  public static final EducationLevel DOCTORATE = new EducationLevel("DOCTORATE", 5);
  public static final List<EducationLevel> EDUCATION =
      List.of(HIGH_SCHOOL, DIPLOMA, BACHELOR, MASTER, DOCTORATE);

  public static final Location RAMALLAH = new Location("RAMALLAH", null);
  public static final Location RAMALLAH_BIREH = new Location("RAMALLAH", "AL_BIREH");
  public static final Location NABLUS = new Location("NABLUS", null);
  public static final Location HEBRON = new Location("HEBRON", null);

  private Fixtures() {}

  public static SkillCode skill(String code) {
    return new SkillCode(code);
  }

  /** The smallest minimum (>= 100 years) for which a 100-year seeker scores exactly {@code s}. */
  public static int minYearsForScore(int s) {
    if (s < 1 || s > 100) {
      throw new IllegalArgumentException("score " + s);
    }
    for (int m = 100; m <= 100_000; m++) {
      double v = 10_000.0 / m;
      if (v > s - 0.45 && v < s + 0.45) {
        return m;
      }
    }
    throw new IllegalArgumentException("no minimum for score " + s);
  }

  public static SeekerP seeker() {
    return new SeekerP();
  }

  public static JobP job() {
    return new JobP();
  }

  /** A seeker whose only strong point is 100 years of experience (see the class comment). */
  public static SeekerMatchingProfile centurion() {
    return seeker().years(100).build();
  }

  /** Builder of {@link SeekerMatchingProfile}; nothing set means unknown / empty. */
  public static final class SeekerP {
    private final Set<WeightedSkill> skills = new HashSet<>();
    private EducationLevel education;
    private final Set<TrainingProgramCode> training = new HashSet<>();
    private ExperienceSummary experience;
    private final Set<Location> locations = new HashSet<>();
    private SalaryRange salary;
    private final Set<WorkArrangement> arrangements = new HashSet<>();

    public SeekerP skills(String... codes) {
      Arrays.stream(codes)
          .forEach(c ->
              skills.add(new WeightedSkill(skill(c), SkillImportance.PRIMARY, SkillType.HARD)));
      return this;
    }

    public SeekerP education(EducationLevel level) {
      this.education = level;
      return this;
    }

    public SeekerP training(String... codes) {
      Arrays.stream(codes).forEach(c -> training.add(new TrainingProgramCode(c)));
      return this;
    }

    public SeekerP years(int total) {
      this.experience = new ExperienceSummary(total, new HashMap<>());
      return this;
    }

    public SeekerP years(int total, String occupation, int inOccupation) {
      this.experience =
          new ExperienceSummary(total, Map.of(new OccupationCode(occupation), inOccupation));
      return this;
    }

    public SeekerP locations(Location... l) {
      locations.addAll(Arrays.asList(l));
      return this;
    }

    public SeekerP salary(long min, long max) {
      this.salary = new SalaryRange(BigDecimal.valueOf(min), BigDecimal.valueOf(max), null);
      return this;
    }

    public SeekerP arrangements(WorkArrangement... a) {
      arrangements.addAll(Arrays.asList(a));
      return this;
    }

    public SeekerMatchingProfile build() {
      return new SeekerMatchingProfile(
          Set.copyOf(skills),
          education,
          Set.copyOf(training),
          experience,
          Set.copyOf(locations),
          salary,
          Set.copyOf(arrangements));
    }
  }

  /**
   * Builder of {@link JobRequirementProfile}; nothing set means "the job states no requirement".
   */
  public static final class JobP {
    private OccupationCode occupation;
    private final Set<WeightedSkill> skills = new HashSet<>();
    private EducationLevel education;
    private final Set<TrainingProgramCode> training = new HashSet<>();
    private ExperienceRange experience;
    private Location location;
    private WorkArrangement arrangement;
    private SalaryRange salary;
    private GenderRequirement gender;

    public JobP occupation(String code) {
      this.occupation = new OccupationCode(code);
      return this;
    }

    public JobP required(String... codes) {
      Arrays.stream(codes)
          .forEach(c ->
              skills.add(new WeightedSkill(skill(c), SkillImportance.REQUIRED, SkillType.HARD)));
      return this;
    }

    public JobP preferred(String... codes) {
      Arrays.stream(codes)
          .forEach(c ->
              skills.add(new WeightedSkill(skill(c), SkillImportance.PREFERRED, SkillType.HARD)));
      return this;
    }

    public JobP education(EducationLevel level) {
      this.education = level;
      return this;
    }

    public JobP minYears(int years) {
      this.experience = new ExperienceRange(years, null);
      return this;
    }

    /** Experience minimum such that {@link #centurion()} scores exactly {@code s} (1..100). */
    public JobP scoring(int s) {
      return minYears(minYearsForScore(s));
    }

    public JobP location(Location l) {
      this.location = l;
      return this;
    }

    public JobP arrangement(WorkArrangement a) {
      this.arrangement = a;
      return this;
    }

    public JobP salary(long min, long max) {
      this.salary = new SalaryRange(BigDecimal.valueOf(min), BigDecimal.valueOf(max), null);
      return this;
    }

    public JobP gender(GenderRequirement g) {
      this.gender = g;
      return this;
    }

    public JobRequirementProfile build() {
      return new JobRequirementProfile(
          occupation,
          Set.copyOf(skills),
          education,
          Set.copyOf(training),
          experience,
          location,
          arrangement,
          salary,
          gender);
    }
  }
}
