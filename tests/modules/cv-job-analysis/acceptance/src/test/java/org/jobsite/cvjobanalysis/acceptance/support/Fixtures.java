package org.jobsite.cvjobanalysis.acceptance.support;

import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.ExperienceRange;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.WorkArrangement;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.SkillType;
import org.jobsite.cvjobanalysis.domain.port.ConfirmedSeekerData;
import org.jobsite.cvjobanalysis.domain.port.PostingData;
import org.jobsite.cvjobanalysis.domain.port.PostingSource;
import org.jobsite.cvjobanalysis.domain.port.SeekerSkill;
import org.jobsite.cvjobanalysis.domain.port.StructuredSkill;

/** Builders for the port records the tests hand to the module through the fakes. */
public final class Fixtures {

  private Fixtures() {}

  public static SeekerSkill skill(SkillCode code, SkillImportance importance) {
    return new SeekerSkill(code, importance, SkillType.HARD);
  }

  /**
   * Confirmed data of an ELIGIBLE seeker at the given BC-04 revision: education BACHELOR + DIPLOMA,
   * current location Ramallah, no training, no experience, no preferences (so no salary).
   */
  public static ConfirmedSeekerData confirmed(
      JobSeekerId seeker, long revision, SeekerSkill... skills) {
    return new ConfirmedSeekerData(
        seeker,
        true,
        revision,
        List.of(skills),
        List.of(Codes.BACHELOR, Codes.DIPLOMA),
        List.of(),
        List.of(),
        new Location(Codes.RAMALLAH, null),
        null);
  }

  /** The same data with another eligibility flag (Level 2 reached and ACTIVE, G-XQ-27). */
  public static ConfirmedSeekerData eligible(ConfirmedSeekerData d, boolean eligible) {
    return new ConfirmedSeekerData(
        d.id(),
        eligible,
        d.profileRevision(),
        d.skills(),
        d.educationLevelCodes(),
        d.training(),
        d.experience(),
        d.currentLocation(),
        d.preferences());
  }

  /** A mutable builder for {@link PostingData}. */
  public static final class Posting {
    private final JobPostingId id;
    private EmployerId employer;
    private PostingSource source = PostingSource.EMPLOYER;
    private String title = "Finance role";
    private Language language = Language.EN;
    private String summary = "Generic summary.";
    private OccupationCode occupation = Codes.DEVELOPER;
    private final List<StructuredSkill> skills = new ArrayList<>();
    private ExperienceRange experience = new ExperienceRange(2, 4);
    private Location location = new Location(Codes.RAMALLAH, null);
    private String gender;

    private Posting(JobPostingId id, EmployerId employer) {
      this.id = id;
      this.employer = employer;
    }

    public static Posting employer(JobPostingId id, EmployerId employer) {
      return new Posting(id, employer);
    }

    /** A partner posting: no employer, nothing structured except the location. */
    public static Posting partner(JobPostingId id) {
      Posting p = new Posting(id, null);
      p.source = PostingSource.PARTNER;
      p.occupation = null;
      p.experience = null;
      return p;
    }

    public Posting title(String t) {
      title = t;
      return this;
    }

    public Posting summary(String s) {
      summary = s;
      return this;
    }

    public Posting language(Language l) {
      language = l;
      return this;
    }

    public Posting occupation(OccupationCode o) {
      occupation = o;
      return this;
    }

    public Posting experience(Integer min, Integer max) {
      experience = new ExperienceRange(min, max);
      return this;
    }

    public Posting skill(SkillCode code, SkillImportance importance) {
      skills.add(new StructuredSkill(code, importance));
      return this;
    }

    public Posting location(Location l) {
      location = l;
      return this;
    }

    /** {@code ANY}, {@code MALE} or {@code FEMALE} as BC-07 shows it. */
    public Posting gender(String g) {
      gender = g;
      return this;
    }

    public PostingData build() {
      return new PostingData(
          id,
          employer,
          source,
          title,
          language,
          summary,
          language,
          occupation,
          List.copyOf(skills),
          null,
          experience,
          WorkArrangement.PHYSICAL,
          location,
          null,
          List.of(),
          gender);
    }
  }
}
