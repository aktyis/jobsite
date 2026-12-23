package org.jobsite.jobseekerprofile.domain.port;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobseekerprofile.domain.model.ReferenceList;
import org.jobsite.jobseekerprofile.domain.model.SkillStatus;

/** BC-02 taxonomy lookups (package §7.1). */
public interface TaxonomyReader {

  /** The skill's status, empty if BC-02 does not know it. */
  Optional<SkillStatus> skillStatus(SkillCode code);

  boolean occupationExists(OccupationCode code);

  boolean trainingProgramExists(TrainingProgramCode code);

  /** Whether the code is an active value of the reference list. */
  boolean referenceValueExists(ReferenceList list, String code);
}
