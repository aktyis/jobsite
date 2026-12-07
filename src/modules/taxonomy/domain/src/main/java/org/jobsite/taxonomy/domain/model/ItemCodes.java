package org.jobsite.taxonomy.domain.model;

import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/**
 * Parsing of item codes (INV-BC02-01): the kernel K-11 rule, with {@code
 * COMMON_INVALID_TAXONOMY_CODE} mapped to {@code TAXONOMY_INVALID_CODE} (BC-02 §10).
 */
public final class ItemCodes {

  private ItemCodes() {}

  public static Result<SkillCode> skill(String raw) {
    return mapped(SkillCode.of(raw));
  }

  public static Result<OccupationCode> occupation(String raw) {
    return mapped(OccupationCode.of(raw));
  }

  public static Result<TrainingProgramCode> trainingProgram(String raw) {
    return mapped(TrainingProgramCode.of(raw));
  }

  public static Result<ReferenceCode> reference(String raw) {
    return ReferenceCode.of(raw);
  }

  /** The change code of a reference item: {@code "<listKey>:<code>"} (BC-02 §5.5). */
  public static String referenceItemCode(ReferenceListKey key, ReferenceCode code) {
    return key.name() + ":" + code.value();
  }

  private static <T> Result<T> mapped(Result<T> parsed) {
    return parsed.isSuccess() ? parsed : Result.failure(TaxonomyErrors.invalidCode());
  }
}
