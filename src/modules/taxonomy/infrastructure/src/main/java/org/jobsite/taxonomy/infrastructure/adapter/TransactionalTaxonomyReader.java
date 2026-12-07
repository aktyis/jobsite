package org.jobsite.taxonomy.infrastructure.adapter;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.contracts.api.OccupationView;
import org.jobsite.taxonomy.contracts.api.ReferenceListKey;
import org.jobsite.taxonomy.contracts.api.ReferenceListView;
import org.jobsite.taxonomy.contracts.api.SkillSearchOptions;
import org.jobsite.taxonomy.contracts.api.SkillView;
import org.jobsite.taxonomy.contracts.api.TaxonomyReader;
import org.jobsite.taxonomy.contracts.api.TaxonomyReleaseView;
import org.jobsite.taxonomy.contracts.api.TrainingProgramView;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The exported {@link TaxonomyReader} bean: the application reader run in a read-only transaction
 * (joining the caller's transaction when there is one), so every call sees one consistent published
 * version (INV-BC02-11): REPEATABLE READ, one snapshot per call. When it joins a caller's
 * transaction, the caller's isolation applies.
 */
public final class TransactionalTaxonomyReader implements TaxonomyReader {

  private final TaxonomyReader delegate;
  private final TransactionTemplate tx;

  public TransactionalTaxonomyReader(TaxonomyReader delegate, PlatformTransactionManager tm) {
    this.delegate = Objects.requireNonNull(delegate, "delegate");
    this.tx = new TransactionTemplate(tm);
    this.tx.setReadOnly(true);
    // One snapshot per call (architect review S-1): a skill and its synonyms come from one release.
    this.tx.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
  }

  private <T> T read(Supplier<T> call) {
    return tx.execute(s -> call.get());
  }

  @Override
  public TaxonomyVersion currentVersion() {
    return read(delegate::currentVersion);
  }

  @Override
  public Optional<SkillView> findSkill(SkillCode code) {
    return read(() -> delegate.findSkill(code));
  }

  @Override
  public List<SkillView> findSkills(Collection<SkillCode> codes) {
    return read(() -> delegate.findSkills(codes));
  }

  @Override
  public List<SkillView> searchSkills(String query, Language language, SkillSearchOptions options) {
    return read(() -> delegate.searchSkills(query, language, options));
  }

  @Override
  public List<SkillView> findSkillsByTerm(String term, Language language) {
    return read(() -> delegate.findSkillsByTerm(term, language));
  }

  @Override
  public Optional<OccupationView> findOccupation(OccupationCode code) {
    return read(() -> delegate.findOccupation(code));
  }

  @Override
  public List<OccupationView> searchOccupations(String query, Language language, int limit) {
    return read(() -> delegate.searchOccupations(query, language, limit));
  }

  @Override
  public List<OccupationView> childrenOf(OccupationCode parent) {
    return read(() -> delegate.childrenOf(parent));
  }

  @Override
  public Optional<TrainingProgramView> findTrainingProgram(TrainingProgramCode code) {
    return read(() -> delegate.findTrainingProgram(code));
  }

  @Override
  public List<TrainingProgramView> searchTrainingPrograms(
      String query, Language language, int limit) {
    return read(() -> delegate.searchTrainingPrograms(query, language, limit));
  }

  @Override
  public Optional<ReferenceListView> referenceList(ReferenceListKey key, boolean includeRetired) {
    return read(() -> delegate.referenceList(key, includeRetired));
  }

  @Override
  public Optional<TaxonomyReleaseView> release(TaxonomyVersion version) {
    return read(() -> delegate.release(version));
  }

  @Override
  public List<TaxonomyReleaseView> releasesSince(TaxonomyVersion exclusive) {
    return read(() -> delegate.releasesSince(exclusive));
  }
}
