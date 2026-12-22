package org.jobsite.cvjobanalysis.acceptance.support;

import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/** Codes of the {@link FakeTaxonomyReader} fixture (names, labels and synonyms: see there). */
public final class Codes {

  public static final SkillCode ACCOUNTING = new SkillCode("S-ACCOUNTING");
  public static final SkillCode EXCEL = new SkillCode("S-EXCEL");
  public static final SkillCode SQL = new SkillCode("S-SQL");
  public static final SkillCode WELDING = new SkillCode("S-WELDING");

  /** A RETIRED skill (label "Legacy Tool"). */
  public static final SkillCode LEGACY = new SkillCode("S-OLD");

  /** A code that is not in the taxonomy at all. */
  public static final SkillCode UNKNOWN = new SkillCode("S-UNKNOWN");

  public static final OccupationCode ACCOUNTANT = new OccupationCode("OCC-ACCOUNTANT");
  public static final OccupationCode DEVELOPER = new OccupationCode("OCC-DEVELOPER");
  public static final OccupationCode UNKNOWN_OCCUPATION = new OccupationCode("OCC-UNKNOWN");

  public static final TrainingProgramCode FIRST_AID = new TrainingProgramCode("TP-FIRST-AID");

  public static final String BACHELOR = "BACHELOR";
  public static final String DIPLOMA = "DIPLOMA";
  public static final String SECONDARY = "SECONDARY";
  public static final String UNKNOWN_EDUCATION = "PHD-UNKNOWN";

  public static final String RAMALLAH = "RAMALLAH";
  public static final String HEBRON = "HEBRON";

  private Codes() {}
}
