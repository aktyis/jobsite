package org.jobsite.taxonomy.domain.repository;

import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.taxonomy.domain.model.Occupation;

/** Published occupations (BC-02 §11 {@code occupation}). */
public interface OccupationRepository {

  Optional<Occupation> findByCode(OccupationCode code);

  /** Direct children of {@code parent} ({@code null} = roots), any status. */
  List<Occupation> findChildren(OccupationCode parent);

  /** Label contains the normalized query; ACTIVE only unless {@code includeRetired}. */
  List<Occupation> search(
      String normalizedQuery, Language language, int limit, boolean includeRetired);

  List<Occupation> findAll();

  void save(Occupation occupation);
}
