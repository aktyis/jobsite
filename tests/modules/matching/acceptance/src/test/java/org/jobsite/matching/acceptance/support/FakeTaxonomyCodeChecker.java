package org.jobsite.matching.acceptance.support;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Error;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.matching.domain.port.TaxonomyCodeChecker;

/**
 * Port fake for BC-02: every skill code is ACTIVE except those marked {@link #retire retired};
 * education levels are the five of {@link Fixtures#EDUCATION}; {@link #unavailable} fails every
 * call with {@code MATCHING_UPSTREAM_UNAVAILABLE}.
 */
public final class FakeTaxonomyCodeChecker implements TaxonomyCodeChecker {

  private final Set<String> retired = new HashSet<>();
  private final Map<String, EducationLevel> levels = new HashMap<>();
  private boolean unavailable;

  public FakeTaxonomyCodeChecker() {
    for (EducationLevel l : Fixtures.EDUCATION) {
      levels.put(l.code(), l);
    }
  }

  public void retire(String skillCode) {
    retired.add(skillCode);
  }

  public void unavailable(boolean value) {
    this.unavailable = value;
  }

  private static Error down() {
    return Error.unavailable("MATCHING_UPSTREAM_UNAVAILABLE", "BC-02 is not available (test)");
  }

  @Override
  public Result<Set<SkillCode>> activeSkillCodes(Set<SkillCode> codes) {
    if (unavailable) {
      return Result.failure(down());
    }
    Set<SkillCode> active = new HashSet<>();
    for (SkillCode c : codes) {
      if (!retired.contains(c.value())) {
        active.add(c);
      }
    }
    return Result.success(active);
  }

  @Override
  public Result<Optional<EducationLevel>> educationLevel(String code) {
    return unavailable
        ? Result.failure(down())
        : Result.success(Optional.ofNullable(levels.get(code)));
  }
}
