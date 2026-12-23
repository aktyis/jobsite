package org.jobsite.matching.infrastructure.adapter;

import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.matching.domain.model.MatchingErrors;
import org.jobsite.matching.domain.port.TaxonomyCodeChecker;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.springframework.beans.factory.ObjectProvider;

/**
 * BC-02 {@link TaxonomyReader} as the {@link TaxonomyCodeChecker} port; an upstream failure is
 * {@code MATCHING_UPSTREAM_UNAVAILABLE}. The upstream bean is resolved at call time.
 */
public final class TaxonomyCodeCheckerAdapter implements TaxonomyCodeChecker {

  private static final System.Logger LOG =
      System.getLogger(TaxonomyCodeCheckerAdapter.class.getName());

  private final ObjectProvider<TaxonomyReader> upstream;

  public TaxonomyCodeCheckerAdapter(ObjectProvider<TaxonomyReader> upstream) {
    this.upstream = Objects.requireNonNull(upstream, "upstream");
  }

  @Override
  public Result<Set<SkillCode>> activeSkillCodes(Set<SkillCode> codes) {
    if (codes.isEmpty()) {
      return Result.success(Set.of());
    }
    try {
      Set<SkillCode> active = new HashSet<>();
      for (SkillView v : upstream.getObject().findSkills(codes)) {
        if (v.status() == TaxonomyItemStatus.ACTIVE) {
          active.add(v.code());
        }
      }
      return Result.success(active);
    } catch (RuntimeException e) {
      return unavailable(e);
    }
  }

  @Override
  public Result<Optional<EducationLevel>> educationLevel(String code) {
    try {
      return Result.success(
          upstream
              .getObject()
              .referenceList(ReferenceListKey.EDUCATION_LEVEL, false)
              .flatMap(list ->
                  list.items().stream()
                      .filter(i -> i.status() == TaxonomyItemStatus.ACTIVE)
                      .filter(i -> i.code().equals(code))
                      .findFirst()
                      .map(TaxonomyCodeCheckerAdapter::level)));
    } catch (RuntimeException e) {
      return unavailable(e);
    }
  }

  private static EducationLevel level(ReferenceItemView item) {
    return new EducationLevel(item.code(), item.order());
  }

  private static <T> Result<T> unavailable(RuntimeException e) {
    LOG.log(System.Logger.Level.WARNING, "BC-02 read failed: " + e.getClass().getSimpleName());
    return Result.failure(MatchingErrors.upstreamUnavailable());
  }
}
