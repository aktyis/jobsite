package org.jobsite.cvjobanalysis.domain.model;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jobsite.buildingblocks.domain.AggregateRoot;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.cvjobanalysis.domain.event.SeekerMatchingProfileRebuilt;

/** The current Seeker Matching Profile of one eligible seeker (package §5.2). */
public final class SeekerAnalysis extends AggregateRoot<JobSeekerId> {

  private SeekerMatchingProfile profile;
  private int profileVersion;
  private TaxonomyVersion builtFromTaxonomyVersion;
  private long builtFromProfileRevision;
  private List<ExcludedProfileItem> excludedItems;
  private Instant rebuiltAt;

  private SeekerAnalysis(
      JobSeekerId id,
      SeekerMatchingProfile profile,
      int profileVersion,
      TaxonomyVersion taxonomyVersion,
      long profileRevision,
      List<ExcludedProfileItem> excluded,
      Instant rebuiltAt,
      long version) {
    super(id, version);
    this.profile = Objects.requireNonNull(profile, "profile");
    this.profileVersion = profileVersion;
    this.builtFromTaxonomyVersion = Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
    this.builtFromProfileRevision = profileRevision;
    this.excludedItems = List.copyOf(excluded);
    this.rebuiltAt = Objects.requireNonNull(rebuiltAt, "rebuiltAt");
  }

  /** The first build: version 1. */
  public static SeekerAnalysis firstBuild(
      JobSeekerId id,
      SeekerMatchingProfile profile,
      List<ExcludedProfileItem> excluded,
      TaxonomyVersion taxonomyVersion,
      long profileRevision,
      Instant now) {
    SeekerAnalysis a =
        new SeekerAnalysis(id, profile, 1, taxonomyVersion, profileRevision, excluded, now, 0L);
    a.raise(new SeekerMatchingProfileRebuilt(id, 1, now));
    return a;
  }

  /** Rebuilds a stored analysis. */
  public static SeekerAnalysis restore(
      JobSeekerId id,
      SeekerMatchingProfile profile,
      int profileVersion,
      TaxonomyVersion taxonomyVersion,
      long profileRevision,
      List<ExcludedProfileItem> excluded,
      Instant rebuiltAt,
      long version) {
    return new SeekerAnalysis(
        id,
        profile,
        profileVersion,
        taxonomyVersion,
        profileRevision,
        excluded,
        rebuiltAt,
        version);
  }

  /** Replaces the profile as a whole and raises the rebuilt event with version + 1. */
  public Result<Void> rebuild(
      SeekerMatchingProfile newProfile,
      List<ExcludedProfileItem> excluded,
      TaxonomyVersion taxonomyVersion,
      long profileRevision,
      Instant now) {
    this.profile = Objects.requireNonNull(newProfile, "newProfile");
    this.excludedItems = List.copyOf(excluded);
    this.builtFromTaxonomyVersion = Objects.requireNonNull(taxonomyVersion, "taxonomyVersion");
    this.builtFromProfileRevision = profileRevision;
    this.rebuiltAt = Objects.requireNonNull(now, "now");
    this.profileVersion = profileVersion + 1;
    raise(new SeekerMatchingProfileRebuilt(id(), profileVersion, now));
    return Result.success();
  }

  /** True when a rebuild from these inputs would change nothing (INV-BC09-13). */
  public boolean isBuiltFrom(long profileRevision, TaxonomyVersion taxonomyVersion) {
    return builtFromProfileRevision == profileRevision
        && builtFromTaxonomyVersion.equals(taxonomyVersion);
  }

  /** The taxonomy codes this profile uses (skills, training programs, occupations). */
  public Set<TaxonomyCodeRef> usedCodes() {
    Set<TaxonomyCodeRef> codes = new LinkedHashSet<>();
    profile
        .normalizedSkills()
        .forEach(
            s -> codes.add(new TaxonomyCodeRef(TaxonomyItemType.SKILL, s.skillCode().value())));
    profile
        .trainingPrograms()
        .forEach(t -> codes.add(new TaxonomyCodeRef(TaxonomyItemType.TRAINING_PROGRAM, t.value())));
    if (profile.experience() != null) {
      for (OccupationCode o : profile.experience().yearsByOccupation().keySet()) {
        codes.add(new TaxonomyCodeRef(TaxonomyItemType.OCCUPATION, o.value()));
      }
    }
    return codes;
  }

  public SeekerMatchingProfile profile() {
    return profile;
  }

  public int profileVersion() {
    return profileVersion;
  }

  public TaxonomyVersion builtFromTaxonomyVersion() {
    return builtFromTaxonomyVersion;
  }

  public long builtFromProfileRevision() {
    return builtFromProfileRevision;
  }

  public List<ExcludedProfileItem> excludedItems() {
    return excludedItems;
  }

  public Instant rebuiltAt() {
    return rebuiltAt;
  }
}
