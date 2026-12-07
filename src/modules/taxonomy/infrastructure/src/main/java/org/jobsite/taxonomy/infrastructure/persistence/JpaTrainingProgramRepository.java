package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.model.TrainingProgram;
import org.jobsite.taxonomy.domain.repository.TrainingProgramRepository;

/** {@link TrainingProgramRepository} over {@code taxonomy.training_program}. */
public final class JpaTrainingProgramRepository implements TrainingProgramRepository {

  private final EntityManager em;

  public JpaTrainingProgramRepository(EntityManager em) {
    this.em = Objects.requireNonNull(em, "em");
  }

  @Override
  public Optional<TrainingProgram> findByCode(TrainingProgramCode code) {
    return Optional.ofNullable(em.find(TrainingProgramJpaEntity.class, code.value()))
        .map(JpaTrainingProgramRepository::toDomain);
  }

  @Override
  public List<TrainingProgram> search(
      String normalizedQuery, Language language, int limit, boolean includeRetired) {
    String col = Rows.labelColumn(language);
    List<String> codes =
        Rows.codes(
            em,
            "SELECT code FROM taxonomy.training_program WHERE "
                + col
                + " LIKE :p"
                + (includeRetired ? "" : " AND status = 'ACTIVE'")
                + " ORDER BY ("
                + col
                + " LIKE :prefix) DESC, code LIMIT :limit",
            Map.of(
                "p", Rows.like(normalizedQuery),
                "prefix", Rows.prefix(normalizedQuery),
                "limit", limit));
    return Rows.byIds(
            em,
            "TaxonomyTrainingProgram",
            "code",
            codes,
            e -> e.code,
            TrainingProgramJpaEntity.class)
        .stream()
        .map(JpaTrainingProgramRepository::toDomain)
        .toList();
  }

  @Override
  public List<TrainingProgram> findAll() {
    return em
        .createQuery(
            "select e from TaxonomyTrainingProgram e order by e.code",
            TrainingProgramJpaEntity.class)
        .getResultList()
        .stream()
        .map(JpaTrainingProgramRepository::toDomain)
        .toList();
  }

  @Override
  public void save(TrainingProgram program) {
    TrainingProgramJpaEntity e = em.find(TrainingProgramJpaEntity.class, program.code().value());
    boolean isNew = e == null;
    if (isNew) {
      e = new TrainingProgramJpaEntity();
      e.code = program.code().value();
    }
    Rows.write(e, program, isNew);
    e.provider = program.provider();
    if (isNew) {
      em.persist(e);
    }
    em.flush();
  }

  private static TrainingProgram toDomain(TrainingProgramJpaEntity e) {
    return TrainingProgram.rehydrate(
        new TrainingProgramCode(e.code),
        new LocalizedText(e.labelAr, e.labelEn),
        e.provider,
        TaxonomyItemStatus.valueOf(e.status),
        e.replacedBy == null ? null : new TrainingProgramCode(e.replacedBy),
        Rows.version(e.introducedInVersion),
        Rows.version(e.lastChangedInVersion),
        Rows.version(e.retiredInVersion),
        e.version);
  }
}
