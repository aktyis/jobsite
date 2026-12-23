package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.taxonomy.domain.model.Occupation;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.repository.OccupationRepository;

/** {@link OccupationRepository} over {@code taxonomy.occupation}. */
public final class JpaOccupationRepository implements OccupationRepository {

  private final EntityManager em;

  public JpaOccupationRepository(EntityManager em) {
    this.em = Objects.requireNonNull(em, "em");
  }

  @Override
  public Optional<Occupation> findByCode(OccupationCode code) {
    return Optional.ofNullable(em.find(OccupationJpaEntity.class, code.value()))
        .map(JpaOccupationRepository::toDomain);
  }

  @Override
  public List<Occupation> findChildren(OccupationCode parent) {
    var q =
        parent == null
            ? em.createQuery(
                "select e from TaxonomyOccupation e where e.parentCode is null order by e.code",
                OccupationJpaEntity.class)
            : em.createQuery(
                    "select e from TaxonomyOccupation e where e.parentCode = :p order by e.code",
                    OccupationJpaEntity.class)
                .setParameter("p", parent.value());
    return q.getResultList().stream().map(JpaOccupationRepository::toDomain).toList();
  }

  @Override
  public List<Occupation> search(
      String normalizedQuery, Language language, int limit, boolean includeRetired) {
    String col = Rows.labelColumn(language);
    List<String> codes =
        Rows.codes(
            em,
            "SELECT occupation_code FROM taxonomy.occupation WHERE "
                + col
                + " LIKE :p"
                + (includeRetired ? "" : " AND status = 'ACTIVE'")
                + " ORDER BY ("
                + col
                + " LIKE :prefix) DESC, occupation_code LIMIT :limit",
            Map.of(
                "p", Rows.like(normalizedQuery),
                "prefix", Rows.prefix(normalizedQuery),
                "limit", limit));
    return Rows.byIds(
            em, "TaxonomyOccupation", "code", codes, e -> e.code, OccupationJpaEntity.class)
        .stream()
        .map(JpaOccupationRepository::toDomain)
        .toList();
  }

  @Override
  public List<Occupation> findAll() {
    return em
        .createQuery(
            "select e from TaxonomyOccupation e order by e.code", OccupationJpaEntity.class)
        .getResultList()
        .stream()
        .map(JpaOccupationRepository::toDomain)
        .toList();
  }

  @Override
  public void save(Occupation occupation) {
    OccupationJpaEntity e = em.find(OccupationJpaEntity.class, occupation.code().value());
    boolean isNew = e == null;
    if (isNew) {
      e = new OccupationJpaEntity();
      e.code = occupation.code().value();
    }
    Rows.write(e, occupation, isNew);
    e.parentCode = occupation.parent() == null ? null : occupation.parent().value();
    e.externalRef = occupation.externalRef() == null ? null : occupation.externalRef().toString();
    if (isNew) {
      em.persist(e);
    }
    em.flush();
  }

  private static Occupation toDomain(OccupationJpaEntity e) {
    return Occupation.rehydrate(
        new OccupationCode(e.code),
        new LocalizedText(e.labelAr, e.labelEn),
        e.parentCode == null ? null : new OccupationCode(e.parentCode),
        TaxonomyItemStatus.valueOf(e.status),
        e.replacedBy == null ? null : new OccupationCode(e.replacedBy),
        Rows.uri(e.externalRef),
        Rows.version(e.introducedInVersion),
        Rows.version(e.lastChangedInVersion),
        Rows.version(e.retiredInVersion),
        e.version);
  }
}
