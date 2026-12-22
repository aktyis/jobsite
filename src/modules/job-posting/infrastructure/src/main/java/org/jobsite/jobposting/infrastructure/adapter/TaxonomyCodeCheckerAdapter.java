package org.jobsite.jobposting.infrastructure.adapter;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobposting.domain.port.ReferenceKind;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;

/**
 * BC-02 as the {@link TaxonomyCodeChecker} (XR-47, Q-BC07-P10): only ACTIVE items count, a skill
 * missing from the result is inactive. Failures of the reader propagate.
 */
public final class TaxonomyCodeCheckerAdapter implements TaxonomyCodeChecker {

  private final TaxonomyReader reader;

  public TaxonomyCodeCheckerAdapter(TaxonomyReader reader) {
    this.reader = Objects.requireNonNull(reader, "reader");
  }

  @Override
  public Set<String> inactiveSkillCodes(Set<SkillCode> codes) {
    if (codes.isEmpty()) {
      return Set.of();
    }
    Set<String> active =
        reader.findSkills(codes).stream()
            .filter(s -> s.status() == TaxonomyItemStatus.ACTIVE)
            .map(SkillView::code)
            .map(SkillCode::value)
            .collect(Collectors.toSet());
    Set<String> inactive = new LinkedHashSet<>();
    for (SkillCode c : codes) {
      if (!active.contains(c.value())) {
        inactive.add(c.value());
      }
    }
    return inactive;
  }

  @Override
  public boolean isActiveOccupation(OccupationCode code) {
    return reader
        .findOccupation(code)
        .filter(o -> o.status() == TaxonomyItemStatus.ACTIVE)
        .isPresent();
  }

  @Override
  public boolean isValidReferenceCode(ReferenceKind kind, String code) {
    return item(kind, code).isPresent();
  }

  @Override
  public Optional<Integer> referenceRank(ReferenceKind kind, String code) {
    return item(kind, code).map(ReferenceItemView::order);
  }

  @Override
  public Optional<String> regionOf(String governorateCode) {
    return item(ReferenceKind.GOVERNORATE, governorateCode)
        .map(i -> i.attributes() == null ? null : i.attributes().get("region"));
  }

  private Optional<ReferenceItemView> item(ReferenceKind kind, String code) {
    if (code == null) {
      return Optional.empty();
    }
    List<ReferenceItemView> items =
        reader
            .referenceList(key(kind), false)
            .map(l -> l.items())
            .orElse(List.of());
    return items.stream()
        .filter(i -> i.status() == TaxonomyItemStatus.ACTIVE && code.equals(i.code()))
        .findFirst();
  }

  private static ReferenceListKey key(ReferenceKind kind) {
    return switch (kind) {
      case EDUCATION_LEVEL -> ReferenceListKey.EDUCATION_LEVEL;
      case GOVERNORATE -> ReferenceListKey.GOVERNORATE;
      case LOCALITY -> ReferenceListKey.LOCALITY;
      case LANGUAGE_LEVEL -> ReferenceListKey.LANGUAGE_LEVEL;
    };
  }
}
