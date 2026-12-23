package org.jobsite.jobdiscovery.domain.policy;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.Location;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobdiscovery.domain.model.JobDiscoveryErrors;
import org.jobsite.jobdiscovery.domain.model.ReferenceKind;
import org.jobsite.jobdiscovery.domain.model.SearchCriteria;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;

/**
 * INV-BC12-07: keywords non-blank and at most 200 characters (BC-09 rejects bad input, so the
 * module validates first); skill, sector, location, training and education codes must exist in
 * BC-02. Returns the criteria normalised (stripped keywords, education rank from BC-02).
 */
public final class SearchCriteriaValidator {

  /** Longest keyword text. */
  public static final int MAX_KEYWORDS = 200;

  private static final System.Logger LOG =
      System.getLogger(SearchCriteriaValidator.class.getName());

  private final TaxonomyPort taxonomy;

  public SearchCriteriaValidator(TaxonomyPort taxonomy) {
    this.taxonomy = Objects.requireNonNull(taxonomy, "taxonomy");
  }

  /** The normalised criteria, or the first problem found. A BC-02 outage is UNAVAILABLE. */
  public Result<SearchCriteria> validate(SearchCriteria c) {
    SearchCriteria out = c;
    if (c.keywords() != null) {
      String k = c.keywords().strip();
      if (k.isEmpty()) {
        return Result.failure(JobDiscoveryErrors.invalidCriteria("Keywords must not be blank."));
      }
      if (k.length() > MAX_KEYWORDS) {
        return Result.failure(
            JobDiscoveryErrors.invalidCriteria(
                "Keywords must not be longer than " + MAX_KEYWORDS + " characters."));
      }
      out = out.withKeywords(k);
    }
    try {
      return checkCodes(out);
    } catch (RuntimeException e) {
      LOG.log(System.Logger.Level.WARNING, "taxonomy unavailable: " + e.getClass().getSimpleName());
      return Result.failure(JobDiscoveryErrors.taxonomyUnavailable());
    }
  }

  private Result<SearchCriteria> checkCodes(SearchCriteria c) {
    for (SkillCode s : c.skills()) {
      if (!taxonomy.isActive(s)) {
        return unknown("skill");
      }
    }
    for (String sector : c.sectors()) {
      if (!taxonomy.isValidReferenceCode(ReferenceKind.INDUSTRY, sector)) {
        return unknown("sector");
      }
    }
    for (Location l : c.locations()) {
      if (!taxonomy.isValidReferenceCode(ReferenceKind.GOVERNORATE, l.governorateCode())) {
        return unknown("governorate");
      }
      if (l.localityCode() != null
          && !taxonomy.isValidReferenceCode(ReferenceKind.LOCALITY, l.localityCode())) {
        return unknown("locality");
      }
    }
    for (TrainingProgramCode t : c.trainings()) {
      if (!taxonomy.isValidReferenceCode(ReferenceKind.TRAINING_PROGRAM, t.value())) {
        return unknown("training program");
      }
    }
    SearchCriteria out = c;
    if (c.educationLevel() != null) {
      var rank = taxonomy.educationRank(c.educationLevel().code());
      if (rank.isEmpty()) {
        return unknown("education level");
      }
      out = out.withEducationLevel(new EducationLevel(c.educationLevel().code(), rank.get()));
    }
    return Result.success(out);
  }

  private static Result<SearchCriteria> unknown(String what) {
    return Result.failure(JobDiscoveryErrors.unknownTaxonomyCode(what));
  }
}
