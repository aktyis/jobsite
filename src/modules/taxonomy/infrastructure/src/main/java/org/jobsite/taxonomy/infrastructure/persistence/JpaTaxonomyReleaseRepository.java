package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.ChangeType;
import org.jobsite.taxonomy.domain.model.ReleaseChange;
import org.jobsite.taxonomy.domain.model.ReleaseVersionTakenException;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.model.TaxonomyRelease;
import org.jobsite.taxonomy.domain.repository.TaxonomyReleaseRepository;

/** {@link TaxonomyReleaseRepository} over {@code taxonomy_release} + changes (insert only). */
public final class JpaTaxonomyReleaseRepository implements TaxonomyReleaseRepository {

  private final EntityManager em;

  public JpaTaxonomyReleaseRepository(EntityManager em) {
    this.em = Objects.requireNonNull(em, "em");
  }

  @Override
  public Optional<TaxonomyVersion> latestVersion() {
    Long max =
        em.createQuery("select max(r.version) from TaxonomyRelease r", Long.class)
            .getSingleResult();
    return Optional.ofNullable(max).map(TaxonomyVersion::new);
  }

  @Override
  public Optional<TaxonomyRelease> findByVersion(TaxonomyVersion version) {
    return releases(
            em.createQuery(
                    "select r from TaxonomyRelease r where r.version = :v",
                    TaxonomyReleaseJpaEntity.class)
                .setParameter("v", version.value())
                .getResultList())
        .stream()
        .findFirst();
  }

  @Override
  public List<TaxonomyRelease> findSince(TaxonomyVersion exclusive) {
    return releases(
        em.createQuery(
                "select r from TaxonomyRelease r where r.version > :v order by r.version",
                TaxonomyReleaseJpaEntity.class)
            .setParameter("v", exclusive.value())
            .getResultList());
  }

  @Override
  public List<TaxonomyRelease> findPage(int page, int size) {
    return releases(
        em.createQuery(
                "select r from TaxonomyRelease r order by r.version desc",
                TaxonomyReleaseJpaEntity.class)
            .setFirstResult(page * size)
            .setMaxResults(size)
            .getResultList());
  }

  @Override
  public long count() {
    return em.createQuery("select count(r) from TaxonomyRelease r", Long.class).getSingleResult();
  }

  @Override
  public void save(TaxonomyRelease release) {
    TaxonomyReleaseJpaEntity e = new TaxonomyReleaseJpaEntity();
    e.version = release.version().value();
    e.changeSetId = release.changeSetId() == null ? null : release.changeSetId().value();
    e.publishedBy = release.publishedBy().value();
    e.publishedAt = release.publishedAt();
    try {
      em.persist(e);
      em.flush();
    } catch (PersistenceException ex) {
      if (isDuplicateKey(ex)) {
        throw new ReleaseVersionTakenException(release.version(), ex);
      }
      throw ex;
    }
    int seq = 0;
    for (ReleaseChange c : release.changes()) {
      TaxonomyReleaseChangeJpaEntity row = new TaxonomyReleaseChangeJpaEntity();
      row.version = e.version;
      row.seq = ++seq;
      row.itemType = c.itemType().name();
      row.itemCode = c.code();
      row.changeType = c.changeType().name();
      em.persist(row);
    }
    em.flush();
  }

  private static boolean isDuplicateKey(Throwable ex) {
    for (Throwable t = ex; t != null; t = t.getCause()) {
      if (t instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
        return true;
      }
      if (t instanceof jakarta.persistence.EntityExistsException) {
        return true;
      }
    }
    return false;
  }

  private List<TaxonomyRelease> releases(List<TaxonomyReleaseJpaEntity> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<Long, List<ReleaseChange>> changes = new LinkedHashMap<>();
    em.createQuery(
            "select c from TaxonomyReleaseChange c where c.version in :vs order by c.version, c.seq",
            TaxonomyReleaseChangeJpaEntity.class)
        .setParameter("vs", rows.stream().map(r -> r.version).toList())
        .getResultList()
        .forEach(c ->
            changes
                .computeIfAbsent(c.version, k -> new ArrayList<>())
                .add(
                    new ReleaseChange(
                        TaxonomyItemType.valueOf(c.itemType),
                        c.itemCode,
                        ChangeType.valueOf(c.changeType))));
    return rows.stream()
        .map(r ->
            TaxonomyRelease.rehydrate(
                new TaxonomyVersion(r.version),
                changes.getOrDefault(r.version, List.of()),
                new UserAccountId(r.publishedBy),
                r.publishedAt,
                r.changeSetId == null ? null : new ChangeSetId(r.changeSetId)))
        .toList();
  }
}
