package org.jobsite.taxonomy.infrastructure.persistence;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.taxonomy.domain.model.ChangeSetId;
import org.jobsite.taxonomy.domain.model.ChangeSetStatus;
import org.jobsite.taxonomy.domain.model.Proposal;
import org.jobsite.taxonomy.domain.model.ProposedChange;
import org.jobsite.taxonomy.domain.model.ProposedChangeId;
import org.jobsite.taxonomy.domain.model.TaxonomyChangeSet;
import org.jobsite.taxonomy.domain.model.TaxonomyItemType;
import org.jobsite.taxonomy.domain.repository.TaxonomyChangeSetRepository;

/**
 * {@link TaxonomyChangeSetRepository} over {@code taxonomy_change_set} + {@code proposed_change}.
 * "For update" is {@code SELECT … FOR UPDATE} on the change set row, re-reading the committed state
 * (Q-BC02-P07).
 */
public final class JpaTaxonomyChangeSetRepository implements TaxonomyChangeSetRepository {

  private final EntityManager em;
  private final ProposalDataJson data;

  public JpaTaxonomyChangeSetRepository(EntityManager em, ObjectMapper json) {
    this.em = Objects.requireNonNull(em, "em");
    this.data = new ProposalDataJson(json);
  }

  @Override
  public Optional<TaxonomyChangeSet> findOpen() {
    return em.createQuery(
            "select c from TaxonomyChangeSet c where c.status = 'OPEN'",
            TaxonomyChangeSetJpaEntity.class)
        .getResultStream()
        .findFirst()
        .map(this::toDomain);
  }

  @Override
  public Optional<TaxonomyChangeSet> findOpenForUpdate() {
    return findOpen().flatMap(c -> findByIdForUpdate(c.id())).filter(TaxonomyChangeSet::isOpen);
  }

  @Override
  public Optional<TaxonomyChangeSet> findByIdForUpdate(ChangeSetId id) {
    TaxonomyChangeSetJpaEntity e = em.find(TaxonomyChangeSetJpaEntity.class, id.value());
    if (e == null) {
      return Optional.empty();
    }
    em.refresh(e, LockModeType.PESSIMISTIC_WRITE);
    return Optional.of(toDomain(e));
  }

  @Override
  public void save(TaxonomyChangeSet changeSet) {
    TaxonomyChangeSetJpaEntity e =
        em.find(TaxonomyChangeSetJpaEntity.class, changeSet.id().value());
    boolean isNew = e == null;
    if (isNew) {
      e = new TaxonomyChangeSetJpaEntity();
      e.id = changeSet.id().value();
    } else if (e.version != changeSet.version()) {
      throw new OptimisticLockException("stale change set " + changeSet.id());
    }
    e.status = changeSet.status().name();
    e.openedAt = changeSet.openedAt();
    e.publishedAt = changeSet.publishedAt();
    e.publishedVersion =
        changeSet.publishedVersion() == null ? null : changeSet.publishedVersion().value();
    if (isNew) {
      em.persist(e);
    } else {
      em.lock(e, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
    }
    Map<UUID, ProposedChangeJpaEntity> existing =
        proposalRows(e.id).stream().collect(Collectors.toMap(p -> p.id, Function.identity()));
    Set<UUID> kept = new HashSet<>();
    int seq = 0;
    for (ProposedChange p : changeSet.proposals()) {
      seq++;
      kept.add(p.id().value());
      ProposedChangeJpaEntity row = existing.get(p.id().value());
      if (row == null) {
        row = new ProposedChangeJpaEntity();
        row.id = p.id().value();
        row.changeSetId = e.id;
        row.itemType = p.itemType().name();
        row.itemCode = p.code();
        row.changeType = p.changeType().name();
        row.data = data.write(p.data());
        row.proposedBy = p.proposedBy().value();
        row.proposedAt = p.proposedAt();
        row.seq = seq;
        em.persist(row);
      } else {
        row.seq = seq;
      }
    }
    for (ProposedChangeJpaEntity row : existing.values()) {
      if (!kept.contains(row.id)) {
        em.remove(row);
      }
    }
    em.flush();
  }

  private List<ProposedChangeJpaEntity> proposalRows(UUID changeSetId) {
    return em.createQuery(
            "select p from TaxonomyProposedChange p where p.changeSetId = :id order by p.seq",
            ProposedChangeJpaEntity.class)
        .setParameter("id", changeSetId)
        .getResultList();
  }

  private TaxonomyChangeSet toDomain(TaxonomyChangeSetJpaEntity e) {
    List<ProposedChange> proposals =
        proposalRows(e.id).stream()
            .map(p ->
                ProposedChange.rehydrate(
                    new ProposedChangeId(p.id),
                    new Proposal(
                        TaxonomyItemType.valueOf(p.itemType), p.itemCode, data.read(p.data)),
                    new UserAccountId(p.proposedBy),
                    p.proposedAt))
            .toList();
    return TaxonomyChangeSet.rehydrate(
        new ChangeSetId(e.id),
        ChangeSetStatus.valueOf(e.status),
        proposals,
        e.openedAt,
        e.publishedAt,
        Rows.version(e.publishedVersion),
        e.version);
  }
}
