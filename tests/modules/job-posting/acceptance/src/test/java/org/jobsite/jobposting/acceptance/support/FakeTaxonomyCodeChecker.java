package org.jobsite.jobposting.acceptance.support;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.jobposting.domain.port.ReferenceKind;
import org.jobsite.jobposting.domain.port.TaxonomyCodeChecker;

/**
 * Fake {@link TaxonomyCodeChecker} (plan S0/S1, Q-BC07-P10): active and retired skills and
 * occupations, and the reference lists EDUCATION_LEVEL (rank = order), GOVERNORATE (with the {@code
 * region} attribute, G-XQ-24), LOCALITY and the BC-02 {@code LANGUAGE_LEVEL} seed {@code BASIC,
 * INTERMEDIATE, ADVANCED, FLUENT, NATIVE} (CX-04). A code missing from a list is invalid.
 */
public final class FakeTaxonomyCodeChecker implements TaxonomyCodeChecker {

  public static final String JAVA = "S-JAVA";
  public static final String SQL = "S-SQL";
  public static final String WELDING = "S-WELD";
  public static final String EXCEL = "S-EXCEL";
  public static final String DEVELOPER = "OCC-2512";
  public static final String WELDER = "OCC-7212";
  public static final String BACHELOR = "BACHELOR";
  public static final String DIPLOMA = "DIPLOMA";
  public static final String RAMALLAH = "RAMALLAH";
  public static final String HEBRON = "HEBRON";
  public static final String GAZA = "GAZA";
  public static final String AL_BIREH = "AL_BIREH";
  public static final String DURA = "DURA";
  public static final String RIMAL = "RIMAL";
  public static final List<String> LANGUAGE_LEVELS =
      List.of("BASIC", "INTERMEDIATE", "ADVANCED", "FLUENT", "NATIVE");

  private final Set<String> activeSkills = new LinkedHashSet<>(List.of(JAVA, SQL, WELDING, EXCEL));
  private final Set<String> activeOccupations = new LinkedHashSet<>(List.of(DEVELOPER, WELDER));
  private final Map<ReferenceKind, Map<String, Integer>> lists = new HashMap<>();
  private final Map<String, String> regions = new HashMap<>();
  private final Set<String> retiredReferenceCodes = new HashSet<>();

  public FakeTaxonomyCodeChecker() {
    Map<String, Integer> education = new LinkedHashMap<>();
    education.put("SECONDARY", 2);
    education.put(DIPLOMA, 3);
    education.put(BACHELOR, 4);
    lists.put(ReferenceKind.EDUCATION_LEVEL, education);
    Map<String, Integer> governorates = new LinkedHashMap<>();
    governorates.put(RAMALLAH, 1);
    governorates.put(HEBRON, 2);
    governorates.put(GAZA, 3);
    lists.put(ReferenceKind.GOVERNORATE, governorates);
    Map<String, Integer> localities = new LinkedHashMap<>();
    localities.put(AL_BIREH, 1);
    localities.put(DURA, 2);
    localities.put(RIMAL, 3);
    lists.put(ReferenceKind.LOCALITY, localities);
    Map<String, Integer> levels = new LinkedHashMap<>();
    for (int i = 0; i < LANGUAGE_LEVELS.size(); i++) {
      levels.put(LANGUAGE_LEVELS.get(i), i + 1);
    }
    lists.put(ReferenceKind.LANGUAGE_LEVEL, levels);
    regions.put(RAMALLAH, "WEST_BANK");
    regions.put(HEBRON, "WEST_BANK");
    regions.put(GAZA, "GAZA");
  }

  @Override
  public synchronized Set<String> inactiveSkillCodes(Set<SkillCode> codes) {
    Set<String> inactive = new LinkedHashSet<>();
    for (SkillCode c : codes) {
      if (!activeSkills.contains(c.value())) {
        inactive.add(c.value());
      }
    }
    return inactive;
  }

  @Override
  public synchronized boolean isActiveOccupation(OccupationCode code) {
    return activeOccupations.contains(code.value());
  }

  @Override
  public synchronized boolean isValidReferenceCode(ReferenceKind kind, String code) {
    Map<String, Integer> list = lists.get(kind);
    return list != null
        && code != null
        && list.containsKey(code)
        && !retiredReferenceCodes.contains(kind + "/" + code);
  }

  @Override
  public synchronized Optional<Integer> referenceRank(ReferenceKind kind, String code) {
    if (!isValidReferenceCode(kind, code)) {
      return Optional.empty();
    }
    return Optional.of(lists.get(kind).get(code));
  }

  @Override
  public synchronized Optional<String> regionOf(String governorateCode) {
    return Optional.ofNullable(regions.get(governorateCode));
  }

  /** BC-02 retires a skill: it stays known but is no longer active. */
  public synchronized void retireSkill(String code) {
    activeSkills.remove(code);
  }

  public synchronized void retireOccupation(String code) {
    activeOccupations.remove(code);
  }

  /** A reference item (e.g. a LANGUAGE_LEVEL code) is retired in BC-02. */
  public synchronized void retireReference(ReferenceKind kind, String code) {
    retiredReferenceCodes.add(kind + "/" + code);
  }
}
