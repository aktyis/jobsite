package org.jobsite.taxonomy.infrastructure.persistence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.taxonomy.domain.model.ReferenceCode;
import org.jobsite.taxonomy.domain.model.ReferenceItem;
import org.jobsite.taxonomy.domain.model.ReferenceList;
import org.jobsite.taxonomy.domain.model.ReferenceListKey;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.repository.ReferenceListRepository;

/** {@link ReferenceListRepository} over {@code reference_list} + {@code reference_list_item}. */
public final class JpaReferenceListRepository implements ReferenceListRepository {

  private static final TypeReference<Map<String, String>> ATTRIBUTES = new TypeReference<>() {};

  private final EntityManager em;
  private final ObjectMapper json;

  public JpaReferenceListRepository(EntityManager em, ObjectMapper json) {
    this.em = Objects.requireNonNull(em, "em");
    this.json = Objects.requireNonNull(json, "json");
  }

  @Override
  public Optional<ReferenceList> findByKey(ReferenceListKey key) {
    ReferenceListJpaEntity list = em.find(ReferenceListJpaEntity.class, key.name());
    if (list == null) {
      return Optional.empty();
    }
    var items =
        em
            .createQuery(
                "select i from TaxonomyReferenceListItem i where i.listKey = :k"
                    + " order by i.sortOrder, i.code",
                ReferenceListItemJpaEntity.class)
            .setParameter("k", key.name())
            .getResultList()
            .stream()
            .map(this::toDomain)
            .toList();
    return Optional.of(ReferenceList.rehydrate(key, items, list.version));
  }

  @Override
  public void save(ReferenceList list) {
    ReferenceListJpaEntity e = em.find(ReferenceListJpaEntity.class, list.key().name());
    if (e == null) {
      e = new ReferenceListJpaEntity();
      e.listKey = list.key().name();
      e.ordered = list.ordered();
      em.persist(e);
      em.flush();
    } else {
      if (e.version != list.version()) {
        throw new OptimisticLockException("stale reference list " + list.key());
      }
      em.lock(e, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
    }
    String listKey = list.key().name();
    Map<String, ReferenceListItemJpaEntity> existing = new HashMap<>();
    for (ReferenceListItemJpaEntity row :
        em.createQuery(
                "select i from TaxonomyReferenceListItem i where i.listKey = :k",
                ReferenceListItemJpaEntity.class)
            .setParameter("k", listKey)
            .getResultList()) {
      existing.put(row.code, row);
    }
    // Phase 1 (P3-BC02-B1): park every existing row whose order or status changes on a negative,
    // non-colliding order, so no intermediate state trips ux_ref_item_order (Hibernate runs
    // inserts before updates within one flush, and chains/swaps have no safe update order).
    List<String> moved = new ArrayList<>();
    for (ReferenceItem item : list.items()) {
      ReferenceListItemJpaEntity row = existing.get(item.code().value());
      if (row != null
          && (row.sortOrder != item.order() || !row.status.equals(item.status().name()))) {
        moved.add(row.code);
      }
    }
    if (!moved.isEmpty()) {
      em.flush();
      em.createNativeQuery(
              "UPDATE taxonomy.reference_list_item SET sort_order = -sort_order - 1"
                  + " WHERE list_key = :k AND code IN (:codes)")
          .setParameter("k", listKey)
          .setParameter("codes", moved)
          .executeUpdate();
      for (String code : moved) {
        em.refresh(existing.get(code));
      }
    }
    // Phase 2: final values of the existing rows.
    List<ReferenceListItemJpaEntity> added = new ArrayList<>();
    for (ReferenceItem item : list.items()) {
      ReferenceListItemJpaEntity row = existing.get(item.code().value());
      if (row == null) {
        row = new ReferenceListItemJpaEntity();
        row.listKey = listKey;
        row.code = item.code().value();
        added.add(row);
      }
      row.labelAr = item.label().ar();
      row.labelEn = item.label().en();
      row.sortOrder = item.order();
      row.attributes = write(item.attributes());
      row.status = item.status().name();
      row.introducedInVersion = item.introducedInVersion().value();
      row.retiredInVersion =
          item.retiredInVersion() == null ? null : item.retiredInVersion().value();
    }
    em.flush();
    // Phase 3: new rows, once every freed order is free in the database.
    if (!added.isEmpty()) {
      added.forEach(em::persist);
      em.flush();
    }
  }

  private ReferenceItem toDomain(ReferenceListItemJpaEntity i) {
    return ReferenceItem.rehydrate(
        new ReferenceCode(i.code),
        new LocalizedText(i.labelAr, i.labelEn),
        i.sortOrder,
        read(i.attributes),
        TaxonomyItemStatus.valueOf(i.status),
        Rows.version(i.introducedInVersion),
        Rows.version(i.retiredInVersion));
  }

  private Map<String, String> read(String text) {
    try {
      return text == null ? Map.of() : json.readValue(text, ATTRIBUTES);
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("unreadable reference item attributes", e);
    }
  }

  private String write(Map<String, String> attributes) {
    try {
      return json.writeValueAsString(new TreeMap<>(attributes));
    } catch (JsonProcessingException e) {
      throw new IllegalStateException("cannot write reference item attributes", e);
    }
  }
}
