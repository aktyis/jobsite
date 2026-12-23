package org.jobsite.taxonomy.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.TrainingProgram;

/** Published training programs (BC-02 §11 {@code training_program}). */
public interface TrainingProgramRepository {

  Optional<TrainingProgram> findByCode(TrainingProgramCode code);

  /** Label contains the normalized query; ACTIVE only unless {@code includeRetired}. */
  List<TrainingProgram> search(
      String normalizedQuery, Language language, int limit, boolean includeRetired);

  List<TrainingProgram> findAll();

  void save(TrainingProgram program);
}
