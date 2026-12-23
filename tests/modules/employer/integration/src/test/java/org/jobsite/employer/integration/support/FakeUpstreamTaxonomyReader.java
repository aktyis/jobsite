package org.jobsite.employer.integration.support;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ReferenceItemView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;

/**
 * Fake of the BC-02 {@link TaxonomyReader} contract: reference lists INDUSTRY (active {@code
 * INFORMATION_TECHNOLOGY}, retired {@code MINING}) and COMPANY_SIZE ({@code SIZE_11_50}). Other
 * methods are not used by BC-05.
 */
public final class FakeUpstreamTaxonomyReader implements TaxonomyReader {

  public static final String INDUSTRY = "INFORMATION_TECHNOLOGY";
  public static final String RETIRED_INDUSTRY = "MINING";
  public static final String SIZE = "SIZE_11_50";

  private static ReferenceItemView item(String code, TaxonomyItemStatus status) {
    return new ReferenceItemView(code, code, code, 0, Map.of(), status);
  }

  @Override
  public Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired) {
    return switch (key) {
      case INDUSTRY ->
          Optional.of(
              new ReferenceListView(
                  key,
                  false,
                  includeRetired
                      ? List.of(
                          item(INDUSTRY, TaxonomyItemStatus.ACTIVE),
                          item(RETIRED_INDUSTRY, TaxonomyItemStatus.RETIRED))
                      : List.of(item(INDUSTRY, TaxonomyItemStatus.ACTIVE))));
      case COMPANY_SIZE ->
          Optional.of(
              new ReferenceListView(key, true, List.of(item(SIZE, TaxonomyItemStatus.ACTIVE))));
      default -> Optional.empty();
    };
  }

  @Override
  public TaxonomyVersion currentVersion() {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public Optional<SkillView> findSkill(SkillCode code) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public List<SkillView> findSkills(Collection<SkillCode> codes) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public List<SkillView> findSkillsByTerm(String term, Language language) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public Optional<OccupationView> findOccupation(OccupationCode code) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public List<OccupationView> searchOccupations(String query, Language language, int limit) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public List<OccupationView> childrenOf(OccupationCode parent) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public Optional<TrainingProgramView> findTrainingProgram(TrainingProgramCode code) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public List<TrainingProgramView> searchTrainingPrograms(
      String query, Language language, int limit) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public Optional<TaxonomyReleaseView> release(TaxonomyVersion version) {
    throw new UnsupportedOperationException("not used by BC-05");
  }

  @Override
  public List<TaxonomyReleaseView> releasesSince(TaxonomyVersion exclusive) {
    throw new UnsupportedOperationException("not used by BC-05");
  }
}
