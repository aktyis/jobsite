package org.jobsite.jobdiscovery.application.testkit;

import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobdiscovery.domain.model.FilterValue;
import org.jobsite.jobdiscovery.domain.model.ReferenceKind;
import org.jobsite.jobdiscovery.domain.port.TaxonomyPort;

/**
 * BC-02 port fake. Active skills S1..S4 (S9 is retired); governorates {@code PS-RBH}, {@code
 * PS-NBS}, {@code PS-HBN}; localities {@code RBH-CITY}, {@code RBH-BIREH}; sectors (industries)
 * {@code IT}, {@code FINANCE}; training program {@code TP1}; education levels HIGH_SCHOOL 1,
 * DIPLOMA 2, BACHELOR 3, MASTER 4. Counts the filter-value reads so that the cache can be seen.
 */
public final class FakeTaxonomyPort implements TaxonomyPort {

  private final Set<String> activeSkills = new HashSet<>(Set.of("S1", "S2", "S3", "S4"));
  private final Map<ReferenceKind, List<FilterValue>> lists = new EnumMap<>(ReferenceKind.class);
  private final Map<String, Integer> ranks = new LinkedHashMap<>();
  private int filterValueReads;

  public FakeTaxonomyPort() {
    lists.put(
        ReferenceKind.GOVERNORATE,
        List.of(
            new FilterValue("PS-RBH", "Ramallah"),
            new FilterValue("PS-NBS", "Nablus"),
            new FilterValue("PS-HBN", "Hebron")));
    lists.put(
        ReferenceKind.LOCALITY,
        List.of(
            new FilterValue("RBH-CITY", "Ramallah city"), new FilterValue("RBH-BIREH", "Bireh")));
    lists.put(
        ReferenceKind.INDUSTRY,
        List.of(
            new FilterValue("IT", "Information technology"),
            new FilterValue("FINANCE", "Finance")));
    lists.put(ReferenceKind.TRAINING_PROGRAM, List.of(new FilterValue("TP1", "Training 1")));
    ranks.put("HIGH_SCHOOL", 1);
    ranks.put("DIPLOMA", 2);
    ranks.put("BACHELOR", 3);
    ranks.put("MASTER", 4);
    lists.put(
        ReferenceKind.EDUCATION_LEVEL,
        ranks.keySet().stream().map(c -> new FilterValue(c, c + " label")).toList());
  }

  /** Replaces the values of a reference list (a taxonomy release changed it). */
  public void setValues(ReferenceKind kind, FilterValue... values) {
    lists.put(kind, List.of(values));
  }

  public int filterValueReads() {
    return filterValueReads;
  }

  @Override
  public boolean isActive(SkillCode code) {
    return activeSkills.contains(code.value());
  }

  @Override
  public boolean isValidReferenceCode(ReferenceKind kind, String code) {
    return lists.getOrDefault(kind, List.of()).stream().anyMatch(v -> v.code().equals(code));
  }

  @Override
  public Optional<Integer> educationRank(String educationLevelCode) {
    return Optional.ofNullable(ranks.get(educationLevelCode));
  }

  @Override
  public List<FilterValue> filterValues(ReferenceKind kind, Language lang) {
    filterValueReads++;
    return lists.getOrDefault(kind, List.of());
  }

  @Override
  public List<FilterValue> skillLabels(Collection<String> codes, Language lang) {
    return codes.stream()
        .filter(c -> activeSkills.contains(c))
        .map(c -> new FilterValue(c, "Skill " + c))
        .toList();
  }
}
