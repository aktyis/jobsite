package org.jobsite.taxonomy.contracts.api;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;

/**
 * Read side of the taxonomy (BC-02 §9.3). Method names are authoritative (XR-47); consumers map in
 * their adapters. Search results carry no similarity score (XR-48).
 */
public interface TaxonomyReader {

  /** The current published release version. */
  TaxonomyVersion currentVersion();

  /** A skill by code, RETIRED included. */
  Optional<SkillView> findSkill(SkillCode code);

  /** The known skills among the given codes (RETIRED included). */
  List<SkillView> findSkills(Collection<SkillCode> codes);

  /** Search by label or synonym; ACTIVE only unless {@code options.includeRetired()}. */
  List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options);

  /** Exact normalized label or synonym match, ACTIVE only (CVA). */
  List<SkillView> findSkillsByTerm(String term, Language language);

  /** An occupation by code, RETIRED included. */
  Optional<OccupationView> findOccupation(OccupationCode code);

  /** Search occupations by label. */
  List<OccupationView> searchOccupations(String query, Language language, int limit);

  /** Direct children of an occupation; {@code null} parent returns the roots. */
  List<OccupationView> childrenOf(OccupationCode parent);

  /** A training program by code, RETIRED included. */
  Optional<TrainingProgramView> findTrainingProgram(TrainingProgramCode code);

  /** Search training programs by label. */
  List<TrainingProgramView> searchTrainingPrograms(String query, Language language, int limit);

  /** A reference list with its items. */
  Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired);

  /** One published release. */
  Optional<TaxonomyReleaseView> release(TaxonomyVersion version);

  /** Releases after the given version (exclusive), ascending; for consumers catching up. */
  List<TaxonomyReleaseView> releasesSince(TaxonomyVersion exclusive);
}
