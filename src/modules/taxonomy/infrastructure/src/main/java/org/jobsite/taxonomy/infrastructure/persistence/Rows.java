package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.OptimisticLockException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jobsite.buildingblocks.domain.Identifier;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.OccupationCode;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.buildingblocks.sharedkernel.TaxonomyVersion;
import org.jobsite.buildingblocks.sharedkernel.TrainingProgramCode;
import org.jobsite.taxonomy.domain.model.CatalogItem;
import org.jobsite.taxonomy.domain.model.TermNormalization;

/** Mapping helpers shared by the repository adapters. */
final class Rows {

  private Rows() {}

  static String like(String normalizedQuery) {
    return "%" + escape(normalizedQuery) + "%";
  }

  static String prefix(String normalizedQuery) {
    return escape(normalizedQuery) + "%";
  }

  private static String escape(String s) {
    return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
  }

  static String labelColumn(Language language) {
    return language == Language.AR ? "label_ar_norm" : "label_en_norm";
  }

  static TaxonomyVersion version(Long v) {
    return v == null ? null : new TaxonomyVersion(v);
  }

  static URI uri(String s) {
    return s == null ? null : URI.create(s);
  }

  /** The text of a kernel item code (not {@code toString()}, code review N7). */
  static String codeValue(Identifier code) {
    return switch (code) {
      case SkillCode c -> c.value();
      case OccupationCode c -> c.value();
      case TrainingProgramCode c -> c.value();
      default -> throw new IllegalArgumentException("not a catalog item code: " + code);
    };
  }

  /** Copies the catalog columns from a domain item; checks the optimistic-lock version. */
  static void write(CatalogColumns e, CatalogItem<?> item, boolean isNew) {
    if (!isNew && e.version != item.version()) {
      throw new OptimisticLockException("stale taxonomy item " + item.code());
    }
    LocalizedText label = item.label();
    e.labelAr = label.ar();
    e.labelEn = label.en();
    e.labelArNorm = TermNormalization.normalize(label.ar(), Language.AR);
    e.labelEnNorm = TermNormalization.normalize(label.en(), Language.EN);
    e.status = item.status().name();
    e.replacedBy = item.replacedBy() == null ? null : codeValue(item.replacedBy());
    e.introducedInVersion = item.introducedInVersion().value();
    e.lastChangedInVersion = item.lastChangedInVersion().value();
    e.retiredInVersion = item.retiredInVersion() == null ? null : item.retiredInVersion().value();
  }

  /** Loads entities by id and returns them in the order of {@code ids}. */
  static <E> List<E> byIds(
      EntityManager em,
      String entity,
      String idField,
      List<String> ids,
      Function<E, String> id,
      Class<E> type) {
    if (ids.isEmpty()) {
      return List.of();
    }
    Map<String, E> found =
        em
            .createQuery("select e from " + entity + " e where e." + idField + " in :ids", type)
            .setParameter("ids", ids)
            .getResultList()
            .stream()
            .collect(Collectors.toMap(id, Function.identity()));
    List<E> out = new ArrayList<>();
    for (String i : ids) {
      E e = found.get(i);
      if (e != null) {
        out.add(e);
      }
    }
    return out;
  }

  @SuppressWarnings("unchecked")
  static List<String> codes(EntityManager em, String sql, Map<String, Object> params) {
    var q = em.createNativeQuery(sql);
    params.forEach(q::setParameter);
    return ((List<Object>) q.getResultList()).stream().map(Object::toString).toList();
  }

  static <T> List<String> values(Collection<T> items, Function<T, String> f) {
    return items.stream().map(f).toList();
  }
}
