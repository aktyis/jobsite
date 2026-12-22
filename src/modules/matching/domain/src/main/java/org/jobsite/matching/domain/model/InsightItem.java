package org.jobsite.matching.domain.model;

import java.util.Objects;
import org.jobsite.buildingblocks.domain.ValueObject;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/** A strength or gap: a criterion and optionally a taxonomy code, never a personal value. */
public record InsightItem(
    MatchingCriterion criterion, SkillCode skillCode, TrainingProgramCode trainingProgram)
    implements ValueObject {

  public InsightItem {
    Objects.requireNonNull(criterion, "criterion");
  }

  public static InsightItem of(MatchingCriterion criterion) {
    return new InsightItem(criterion, null, null);
  }
}
