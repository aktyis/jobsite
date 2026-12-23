package org.jobsite.jobseekerprofile.acceptance.support;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobseekerprofile.domain.model.ReferenceList;
import org.jobsite.jobseekerprofile.domain.model.SkillStatus;
import org.jobsite.jobseekerprofile.domain.port.TaxonomyReader;

/**
 * Fake of the BC-04 {@link TaxonomyReader} port (package §9.2): a small fixed taxonomy. Skills
 * {@link #JAVA}, {@link #SQL}, {@link #WELDING}, {@link #TEAMWORK} are ACTIVE, {@link #COBOL} is
 * RETIRED; anything else is unknown. Occupation {@link #DEVELOPER}, training program {@link
 * #FORKLIFT}, education levels {@code BACHELOR}/{@code DIPLOMA}, industries {@code IT}/{@code
 * CONSTRUCTION}.
 */
public final class FakeTaxonomyReader implements TaxonomyReader {

  public static final String JAVA = "SK-JAVA";
  public static final String SQL = "SK-SQL";
  public static final String WELDING = "SK-WELDING";
  public static final String TEAMWORK = "SK-TEAMWORK";
  public static final String COBOL = "SK-COBOL";
  public static final String DEVELOPER = "OC-2512";
  public static final String FORKLIFT = "TP-FORKLIFT";
  public static final String BACHELOR = "BACHELOR";
  public static final String DIPLOMA = "DIPLOMA";
  public static final String IT = "IT";
  public static final String CONSTRUCTION = "CONSTRUCTION";

  private final Map<SkillCode, SkillStatus> skills = new HashMap<>();
  private final Set<OccupationCode> occupations = new HashSet<>();
  private final Set<TrainingProgramCode> programs = new HashSet<>();
  private final Map<ReferenceList, Set<String>> references = new HashMap<>();

  public FakeTaxonomyReader() {
    for (String s : new String[] {JAVA, SQL, WELDING, TEAMWORK}) {
      skills.put(new SkillCode(s), SkillStatus.ACTIVE);
    }
    skills.put(new SkillCode(COBOL), SkillStatus.RETIRED);
    occupations.add(new OccupationCode(DEVELOPER));
    programs.add(new TrainingProgramCode(FORKLIFT));
    references.put(ReferenceList.EDUCATION_LEVEL, Set.of(BACHELOR, DIPLOMA));
    references.put(ReferenceList.INDUSTRY, Set.of(IT, CONSTRUCTION));
  }

  /** BC-02 retires a skill later (the stored entries keep it, flagged on #36). */
  public synchronized void retire(String skillCode) {
    skills.put(new SkillCode(skillCode), SkillStatus.RETIRED);
  }

  @Override
  public synchronized Optional<SkillStatus> skillStatus(SkillCode code) {
    return Optional.ofNullable(skills.get(code));
  }

  @Override
  public synchronized boolean occupationExists(OccupationCode code) {
    return occupations.contains(code);
  }

  @Override
  public synchronized boolean trainingProgramExists(TrainingProgramCode code) {
    return programs.contains(code);
  }

  @Override
  public synchronized boolean referenceValueExists(ReferenceList list, String code) {
    return references.getOrDefault(list, Set.of()).contains(code);
  }
}
