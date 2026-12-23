package org.jobsite.jobdiscovery.application.testkit;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.ContractType;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SalaryRange;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.domain.model.JobPostingSnapshot;
import org.jobsite.jobdiscovery.domain.model.PostedWithin;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;

/** Builders for postings (reader answers) and search criteria. */
public final class Fixtures {

  private Fixtures() {}

  /** A fluent {@link JobPostingSnapshot}: ACTIVE, PUBLIC, an employer posting in Ramallah. */
  public static final class Posting {
    private final JobPostingId id;
    String status = "ACTIVE";
    String visibility = "PUBLIC";
    String sourceType = "EMPLOYER";
    EmployerId employer;
    String sourceName;
    URI backlink;
    String title = "Job";
    String summary = "Role description";
    String occupation;
    List<String> skills = List.of();
    String contractType = "FULL_TIME";
    String educationLevel;
    Integer expMin;
    Integer expMax;
    String workArrangement = "PHYSICAL";
    String governorate = "PS-RBH";
    String locality;
    BigDecimal salaryMin;
    BigDecimal salaryMax;
    String salaryCurrency;
    LocalDate deadline = LocalDate.of(2027, 1, 31);
    Instant publishedAt = JobDiscoveryHarness.T0;

    Posting(JobPostingId id) {
      this.id = id;
    }

    public Posting status(String v) {
      status = v;
      return this;
    }

    public Posting visibility(String v) {
      visibility = v;
      return this;
    }

    public Posting employer(EmployerId v) {
      employer = v;
      return this;
    }

    public Posting partner(String name, String backlinkUrl) {
      sourceType = "PARTNER";
      employer = null;
      sourceName = name;
      backlink = URI.create(backlinkUrl);
      return this;
    }

    public Posting title(String v) {
      title = v;
      return this;
    }

    public Posting summary(String v) {
      summary = v;
      return this;
    }

    public Posting occupation(String v) {
      occupation = v;
      return this;
    }

    public Posting skills(String... v) {
      skills = List.of(v);
      return this;
    }

    public Posting contractType(String v) {
      contractType = v;
      return this;
    }

    public Posting education(String v) {
      educationLevel = v;
      return this;
    }

    public Posting experience(Integer min, Integer max) {
      expMin = min;
      expMax = max;
      return this;
    }

    public Posting governorate(String v) {
      governorate = v;
      return this;
    }

    public Posting locality(String v) {
      locality = v;
      return this;
    }

    public Posting salary(long min, long max) {
      salaryMin = BigDecimal.valueOf(min);
      salaryMax = BigDecimal.valueOf(max);
      salaryCurrency = "ILS";
      return this;
    }

    public Posting deadline(LocalDate v) {
      deadline = v;
      return this;
    }

    public Posting publishedAt(Instant v) {
      publishedAt = v;
      return this;
    }

    public JobPostingId id() {
      return id;
    }

    public JobPostingSnapshot build() {
      return new JobPostingSnapshot(
          id,
          status,
          visibility,
          sourceType,
          employer,
          sourceName,
          backlink,
          title,
          "EN",
          summary,
          occupation,
          skills,
          contractType,
          educationLevel,
          expMin,
          expMax,
          workArrangement,
          governorate,
          locality,
          salaryMin,
          salaryMax,
          salaryCurrency,
          deadline,
          publishedAt);
    }
  }

  public static Posting posting(JobPostingId id) {
    return new Posting(id);
  }

  /** A fluent {@link SearchCriteria}; every criterion is absent until set. */
  public static final class Crit {
    private String keywords;
    private final Set<Location> locations = new HashSet<>();
    private SalaryRange salary;
    private final Set<ContractType> contractTypes = new HashSet<>();
    private PostedWithin postedWithin;
    private LocalDate deadlineBefore;
    private final Set<SkillCode> skills = new HashSet<>();
    private EducationLevel education;
    private final Set<TrainingProgramCode> trainings = new HashSet<>();
    private ExperienceRange experience;
    private final Set<String> sectors = new HashSet<>();

    public Crit keywords(String v) {
      keywords = v;
      return this;
    }

    public Crit governorate(String code) {
      locations.add(new Location(code, null));
      return this;
    }

    public Crit location(String governorate, String locality) {
      locations.add(new Location(governorate, locality));
      return this;
    }

    public Crit salary(long min, long max) {
      salary = new SalaryRange(BigDecimal.valueOf(min), BigDecimal.valueOf(max), null);
      return this;
    }

    public Crit contractTypes(ContractType... v) {
      contractTypes.addAll(Arrays.asList(v));
      return this;
    }

    public Crit postedWithin(PostedWithin v) {
      postedWithin = v;
      return this;
    }

    public Crit deadlineBefore(LocalDate v) {
      deadlineBefore = v;
      return this;
    }

    public Crit skills(String... codes) {
      Arrays.stream(codes).map(SkillCode::new).forEach(skills::add);
      return this;
    }

    public Crit education(String code, int rank) {
      education = new EducationLevel(code, rank);
      return this;
    }

    public Crit trainings(String... codes) {
      Arrays.stream(codes).map(TrainingProgramCode::new).forEach(trainings::add);
      return this;
    }

    public Crit experience(int min, int max) {
      experience = new ExperienceRange(min, max);
      return this;
    }

    public Crit sectors(String... v) {
      sectors.addAll(Arrays.asList(v));
      return this;
    }

    public SearchCriteria build() {
      return new SearchCriteria(
          keywords,
          locations,
          salary,
          contractTypes,
          postedWithin,
          deadlineBefore,
          skills,
          education,
          trainings,
          experience,
          sectors);
    }
  }

  public static Crit crit() {
    return new Crit();
  }

  public static SearchCriteria none() {
    return new Crit().build();
  }

  public static SearchCriteria keywords(String text) {
    return new Crit().keywords(text).build();
  }
}
