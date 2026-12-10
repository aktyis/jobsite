package org.jobsite.jobseekerprofile.integration.support;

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
import org.jobsite.taxonomy.contracts.api.SkillType;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyItemStatus;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;

/**
 * BC-02 {@code TaxonomyReader} stub with a fixed catalogue: skills {@value #JAVA}, {@value #SQL}
 * (ACTIVE) and {@value #COBOL} (RETIRED), occupation {@value #DEVELOPER}, training program {@value
 * #FORKLIFT}, education levels BACHELOR/DIPLOMA, industries IT/CONSTRUCTION.
 */
public final class StubTaxonomyReader implements org.jobsite.taxonomy.contracts.api.TaxonomyReader {

  public static final String JAVA = "SK-JAVA";
  public static final String SQL = "SK-SQL";
  public static final String COBOL = "SK-COBOL";
  public static final String DEVELOPER = "OC-2512";
  public static final String FORKLIFT = "TP-FORKLIFT";
  public static final String BACHELOR = "BACHELOR";

  private static final TaxonomyVersion V = new TaxonomyVersion(1);

  private static final Map<String, SkillView> SKILLS =
      Map.of(
          JAVA, skill(JAVA, TaxonomyItemStatus.ACTIVE),
          SQL, skill(SQL, TaxonomyItemStatus.ACTIVE),
          COBOL, skill(COBOL, TaxonomyItemStatus.RETIRED));

  private static SkillView skill(String code, TaxonomyItemStatus status) {
    return new SkillView(
        new SkillCode(code), code, code, SkillType.HARD, status, null, List.of(), V);
  }

  private static ReferenceItemView item(String code, int order) {
    return new ReferenceItemView(code, code, code, order, Map.of(), TaxonomyItemStatus.ACTIVE);
  }

  @Override
  public TaxonomyVersion currentVersion() {
    return V;
  }

  @Override
  public Optional<SkillView> findSkill(SkillCode code) {
    return Optional.ofNullable(SKILLS.get(code.value()));
  }

  @Override
  public List<SkillView> findSkills(Collection<SkillCode> codes) {
    return codes.stream().map(c -> SKILLS.get(c.value())).filter(s -> s != null).toList();
  }

  @Override
  public Optional<OccupationView> findOccupation(OccupationCode code) {
    return DEVELOPER.equals(code.value())
        ? Optional.of(
            new OccupationView(code, "dev", "Developer", null, TaxonomyItemStatus.ACTIVE, null))
        : Optional.empty();
  }

  @Override
  public Optional<TrainingProgramView> findTrainingProgram(TrainingProgramCode code) {
    return FORKLIFT.equals(code.value())
        ? Optional.of(
            new TrainingProgramView(
                code, "forklift", "Forklift", "VTC", TaxonomyItemStatus.ACTIVE, null))
        : Optional.empty();
  }

  @Override
  public Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired) {
    return switch (key) {
      case EDUCATION_LEVEL ->
          Optional.of(
              new ReferenceListView(key, true, List.of(item(BACHELOR, 1), item("DIPLOMA", 2))));
      case INDUSTRY ->
          Optional.of(
              new ReferenceListView(key, false, List.of(item("IT", 1), item("CONSTRUCTION", 2))));
      default -> Optional.of(new ReferenceListView(key, false, List.of()));
    };
  }

  private static UnsupportedOperationException unused() {
    return new UnsupportedOperationException("not used by BC-04");
  }

  @Override
  public List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options) {
    throw unused();
  }

  @Override
  public List<SkillView> findSkillsByTerm(String term, Language language) {
    throw unused();
  }

  @Override
  public List<OccupationView> searchOccupations(String query, Language language, int limit) {
    throw unused();
  }

  @Override
  public List<OccupationView> childrenOf(OccupationCode parent) {
    throw unused();
  }

  @Override
  public List<TrainingProgramView> searchTrainingPrograms(
      String query, Language language, int limit) {
    throw unused();
  }

  @Override
  public Optional<TaxonomyReleaseView> release(TaxonomyVersion version) {
    throw unused();
  }

  @Override
  public List<TaxonomyReleaseView> releasesSince(TaxonomyVersion exclusive) {
    throw unused();
  }
}
