package org.jobsite.jobseekerprofile.infrastructure.adapter;

import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.jobseekerprofile.domain.model.ReferenceList;
import org.jobsite.jobseekerprofile.domain.model.SkillStatus;
import org.jobsite.jobseekerprofile.domain.port.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;

/** {@link TaxonomyReader} over BC-02 (package §9.2). */
public final class TaxonomyReaderAdapter implements TaxonomyReader {

  private final org.jobsite.taxonomy.contracts.api.TaxonomyReader taxonomy;

  public TaxonomyReaderAdapter(org.jobsite.taxonomy.contracts.api.TaxonomyReader taxonomy) {
    this.taxonomy = taxonomy;
  }

  @Override
  public Optional<SkillStatus> skillStatus(SkillCode code) {
    return taxonomy
        .findSkill(code)
        .map(s ->
            s.status() == TaxonomyItemStatus.ACTIVE ? SkillStatus.ACTIVE : SkillStatus.RETIRED);
  }

  @Override
  public boolean occupationExists(OccupationCode code) {
    return taxonomy.findOccupation(code).isPresent();
  }

  @Override
  public boolean trainingProgramExists(TrainingProgramCode code) {
    return taxonomy.findTrainingProgram(code).isPresent();
  }

  @Override
  public boolean referenceValueExists(ReferenceList list, String code) {
    ReferenceListKey key =
        switch (list) {
          case EDUCATION_LEVEL -> ReferenceListKey.EDUCATION_LEVEL;
          case INDUSTRY -> ReferenceListKey.INDUSTRY;
        };
    return taxonomy
        .referenceList(key, false)
        .map(v ->
            v.items().stream()
                .anyMatch(i -> i.code().equals(code) && i.status() == TaxonomyItemStatus.ACTIVE))
        .orElse(false);
  }
}
