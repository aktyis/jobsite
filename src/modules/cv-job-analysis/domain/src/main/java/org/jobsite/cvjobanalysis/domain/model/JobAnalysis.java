package org.jobsite.cvjobanalysis.domain.model;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.event.JobRequirementProfileRebuilt;

/** The current Job Requirement Profile of one posting (package §5.3). */
public final class JobAnalysis extends AggregateRoot<JobPostingId> {

  private final EmployerId employerId;
  private JobRequirementProfile profile;
  private int profileVersion;
  private TaxonomyVersion builtFromTaxonomyVersion;
  private String sourceFingerprint;
  private Set<SkillCode> inferredSkillCodes;
  private Set<InferredField> inferredFields;
  private List<ExcludedProfileItem> excludedItems;
  private Instant rebuiltAt;

  private JobAnalysis(
      JobPostingId id,
      EmployerId employerId,
      JobRequirementProfile profile,
      int profileVersion,
      TaxonomyVersion taxonomyVersion,
      String fingerprint,
      Set<SkillCode> inferredSkillCodes,
      Set<InferredField> inferredFields,
      List<ExcludedProfileItem> excluded,
      Instant rebuiltAt,
      long version) {
    super(id, version);
    this.employerId = employerId;
    this.profile = Objects.requireNonNull(profile, "profile");
    this.profileVersion = profileVersion;
    this.builtFromTaxonomyVersion = Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
    this.sourceFingerprint = Objects.requireNonNull(fingerprint, "fingerprint");
    this.inferredSkillCodes = Set.copyOf(inferredSkillCodes);
    this.inferredFields = Set.copyOf(inferredFields);
    this.excludedItems = List.copyOf(excluded);
    this.rebuiltAt = Objects.requireNonNull(rebuiltAt, "rebuiltAt");
  }

  /** The first build: version 1. */
  public static JobAnalysis firstBuild(
      JobPostingId id,
      EmployerId employerId,
      JobRequirementProfile profile,
      Set<SkillCode> inferredSkillCodes,
      Set<InferredField> inferredFields,
      List<ExcludedProfileItem> excluded,
      TaxonomyVersion taxonomyVersion,
      String fingerprint,
      Instant now) {
    JobAnalysis a =
        new JobAnalysis(
            id,
            employerId,
            profile,
            1,
            taxonomyVersion,
            fingerprint,
            inferredSkillCodes,
            inferredFields,
            excluded,
            now,
            0L);
    a.raise(new JobRequirementProfileRebuilt(id, 1, now));
    return a;
  }

  /** Rebuilds a stored analysis. */
  public static JobAnalysis restore(
      JobPostingId id,
      EmployerId employerId,
      JobRequirementProfile profile,
      int profileVersion,
      TaxonomyVersion taxonomyVersion,
      String fingerprint,
      Set<SkillCode> inferredSkillCodes,
      Set<InferredField> inferredFields,
      List<ExcludedProfileItem> excluded,
      Instant rebuiltAt,
      long version) {
    return new JobAnalysis(
        id,
        employerId,
        profile,
        profileVersion,
        taxonomyVersion,
        fingerprint,
        inferredSkillCodes,
        inferredFields,
        excluded,
        rebuiltAt,
        version);
  }

  /** Replaces the profile as a whole and raises the rebuilt event with version + 1. */
  public Result<Void> rebuild(
      JobRequirementProfile newProfile,
      Set<SkillCode> inferred,
      Set<InferredField> inferredFieldSet,
      List<ExcludedProfileItem> excluded,
      TaxonomyVersion taxonomyVersion,
      String fingerprint,
      Instant now) {
    this.profile = Objects.requireNonNull(newProfile, "newProfile");
    this.inferredSkillCodes = Set.copyOf(inferred);
    this.inferredFields = Set.copyOf(inferredFieldSet);
    this.excludedItems = List.copyOf(excluded);
    this.builtFromTaxonomyVersion = Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
    this.sourceFingerprint = Objects.requireNonNull(fingerprint, "fingerprint");
    this.rebuiltAt = Objects.requireNonNull(now, "now");
    this.profileVersion = profileVersion + 1;
    raise(new JobRequirementProfileRebuilt(id(), profileVersion, now));
    return Result.success();
  }

  /** True when a rebuild from this fingerprint and taxonomy version would change nothing. */
  public boolean isBuiltFrom(String fingerprint, TaxonomyVersion taxonomyVersion) {
    return sourceFingerprint.equals(fingerprint)
        && builtFromTaxonomyVersion.equals(taxonomyVersion);
  }

  /** The taxonomy codes this profile uses (skills and occupation). */
  public Set<TaxonomyCodeRef> usedCodes() {
    Set<TaxonomyCodeRef> codes = new LinkedHashSet<>();
    profile
        .requiredSkills()
        .forEach(
            s -> codes.add(new TaxonomyCodeRef(TaxonomyItemType.SKILL, s.skillCode().value())));
    if (profile.occupation() != null) {
      codes.add(new TaxonomyCodeRef(TaxonomyItemType.OCCUPATION, profile.occupation().value()));
    }
    return codes;
  }

  /** The employer, null for a partner posting. */
  public EmployerId employerId() {
    return employerId;
  }

  public JobRequirementProfile profile() {
    return profile;
  }

  public int profileVersion() {
    return profileVersion;
  }

  public TaxonomyVersion builtFromTaxonomyVersion() {
    return builtFromTaxonomyVersion;
  }

  public String sourceFingerprint() {
    return sourceFingerprint;
  }

  public Set<SkillCode> inferredSkillCodes() {
    return inferredSkillCodes;
  }

  public Set<InferredField> inferredFields() {
    return inferredFields;
  }

  public List<ExcludedProfileItem> excludedItems() {
    return excludedItems;
  }

  public Instant rebuiltAt() {
    return rebuiltAt;
  }
}
