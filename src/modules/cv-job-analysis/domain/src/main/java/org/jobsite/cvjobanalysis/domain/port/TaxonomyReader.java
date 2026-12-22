package org.jobsite.cvjobanalysis.domain.port;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.EducationLevel;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/** Port to BC-02 (taxonomy); reads are against the current version. */
public interface TaxonomyReader {
  TaxonomyVersion currentVersion();

  Optional<SkillInfo> skill(SkillCode code);

  /** Skills whose label or synonym equals the text (accent- and case-insensitive). */
  List<SkillCode> findSkillsByExactTerm(String text, Language language);

  List<SkillInfo> searchSkillCandidates(String text, Language language, int limit);

  List<OccupationInfo> searchOccupationCandidates(String text, Language language, int limit);

  Optional<CodeStatus> occupationStatus(OccupationCode code);

  Optional<CodeStatus> trainingProgramStatus(TrainingProgramCode code);

  Optional<EducationLevel> educationLevel(String code);

  Optional<LocalizedText> occupationLabel(OccupationCode code);
}
