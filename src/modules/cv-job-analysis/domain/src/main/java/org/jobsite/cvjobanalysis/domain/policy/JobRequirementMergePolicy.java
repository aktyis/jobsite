package org.jobsite.cvjobanalysis.domain.policy;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.cvjobanalysis.domain.model.NormalizationResult;
import org.jobsite.cvjobanalysis.domain.model.SkillImportance;
import org.jobsite.cvjobanalysis.domain.model.SkillType;
import org.jobsite.cvjobanalysis.domain.model.WeightedSkill;

/** Structured skills always win; inferred ones are added as PREFERRED (INV-BC09-14). */
public final class JobRequirementMergePolicy {

  public Set<WeightedSkill> merge(
      Set<WeightedSkill> structured,
      Set<NormalizationResult> inferred,
      Function<SkillCode, SkillType> typeOf) {
    Set<WeightedSkill> out = new LinkedHashSet<>(structured);
    Set<SkillCode> taken = new LinkedHashSet<>();
    structured.forEach(s -> taken.add(s.skillCode()));
    inferred.stream()
        .sorted(java.util.Comparator.comparing(r -> r.code().value()))
        .forEach(r -> {
          if (taken.add(r.code())) {
            out.add(new WeightedSkill(r.code(), SkillImportance.PREFERRED, typeOf.apply(r.code())));
          }
        });
    return out;
  }
}
