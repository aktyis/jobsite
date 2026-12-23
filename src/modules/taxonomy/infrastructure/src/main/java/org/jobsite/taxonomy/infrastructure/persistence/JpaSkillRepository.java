package org.jobsite.taxonomy.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.LocalizedText;
import org.jobsite.buildingblocks.sharedkernel.SkillCode;
import org.jobsite.taxonomy.domain.model.LocalizedTerm;
import org.jobsite.taxonomy.domain.model.Skill;
import org.jobsite.taxonomy.domain.model.SkillType;
import org.jobsite.taxonomy.domain.model.TaxonomyItemStatus;
import org.jobsite.taxonomy.domain.repository.SkillRepository;

/**
 * {@link SkillRepository} over {@code skill} (JPA) and {@code skill_synonym} (SQL, written at once
 * on save so a synonym freed by one skill can be claimed by the next, {@code ux_synonym_active}).
 * Search: normalized LIKE on the trigram-indexed columns (T-BC02-I07).
 */
public final class JpaSkillRepository implements SkillRepository {

  private static final String ENTITY = "TaxonomySkill";

  private final EntityManager em;

  public JpaSkillRepository(EntityManager em) {
    this.em = Objects.requireNonNull(em, "em");
  }

  @Override
  public Optional<Skill> findByCode(SkillCode code) {
    return Optional.ofNullable(em.find(SkillJpaEntity.class, code.value()))
        .map(e -> toDomain(List.of(e)).get(0));
  }

  @Override
  public List<Skill> findByCodes(Collection<SkillCode> codes) {
    return load(Rows.values(codes, SkillCode::value).stream().distinct().toList());
  }

  @Override
  public List<Skill> findActiveByNormalizedTerm(Language language, String normalizedTerm) {
    String col = Rows.labelColumn(language);
    return load(
        Rows.codes(
            em,
            "SELECT s.skill_code FROM taxonomy.skill s WHERE s.status = 'ACTIVE' AND (s."
                + col
                + " = :t OR EXISTS (SELECT 1 FROM taxonomy.skill_synonym y WHERE y.skill_code ="
                + " s.skill_code AND y.active AND y.language = :lang AND y.normalized_term = :t))"
                + " ORDER BY s.skill_code",
            Map.of("t", normalizedTerm, "lang", language.name())));
  }

  @Override
  public List<Skill> search(
      String normalizedQuery,
      Language language,
      int limit,
      boolean includeRetired,
      SkillType skillType) {
    String col = Rows.labelColumn(language);
    Map<String, Object> params = new HashMap<>();
    params.put("p", Rows.like(normalizedQuery));
    params.put("prefix", Rows.prefix(normalizedQuery));
    params.put("lang", language.name());
    params.put("limit", limit);
    StringBuilder sql =
        new StringBuilder("SELECT s.skill_code FROM taxonomy.skill s WHERE (s.")
            .append(col)
            .append(" LIKE :p OR EXISTS (SELECT 1 FROM taxonomy.skill_synonym y WHERE")
            .append(" y.skill_code = s.skill_code AND y.language = :lang AND y.normalized_term")
            .append(" LIKE :p))");
    if (!includeRetired) {
      sql.append(" AND s.status = 'ACTIVE'");
    }
    if (skillType != null) {
      sql.append(" AND s.skill_type = :type");
      params.put("type", skillType.name());
    }
    sql.append(" ORDER BY (s.")
        .append(col)
        .append(" LIKE :prefix) DESC, s.skill_code LIMIT :limit");
    return load(Rows.codes(em, sql.toString(), params));
  }

  @Override
  public List<Skill> findAll() {
    return load(
        Rows.codes(em, "SELECT skill_code FROM taxonomy.skill ORDER BY skill_code", Map.of()));
  }

  @Override
  public void save(Skill skill) {
    SkillJpaEntity e = em.find(SkillJpaEntity.class, skill.code().value());
    boolean isNew = e == null;
    if (isNew) {
      e = new SkillJpaEntity();
      e.code = skill.code().value();
    }
    Rows.write(e, skill, isNew);
    e.skillType = skill.skillType().name();
    e.externalRef = skill.externalRef() == null ? null : skill.externalRef().toString();
    if (isNew) {
      em.persist(e);
    }
    em.flush();
    em.createNativeQuery("DELETE FROM taxonomy.skill_synonym WHERE skill_code = :c")
        .setParameter("c", e.code)
        .executeUpdate();
    for (LocalizedTerm t : skill.synonyms()) {
      em.createNativeQuery(
              "INSERT INTO taxonomy.skill_synonym (skill_code, language, term, normalized_term,"
                  + " active) VALUES (:c, :l, :t, :n, :a)")
          .setParameter("c", e.code)
          .setParameter("l", t.language().name())
          .setParameter("t", t.term())
          .setParameter("n", t.normalizedTerm())
          .setParameter("a", skill.isActive())
          .executeUpdate();
    }
  }

  private List<Skill> load(List<String> codes) {
    return toDomain(Rows.byIds(em, ENTITY, "code", codes, e -> e.code, SkillJpaEntity.class));
  }

  @SuppressWarnings("unchecked")
  private List<Skill> toDomain(List<SkillJpaEntity> entities) {
    if (entities.isEmpty()) {
      return List.of();
    }
    Map<String, List<LocalizedTerm>> synonyms = new LinkedHashMap<>();
    List<Object[]> rows =
        em.createNativeQuery(
                "SELECT skill_code, language, term FROM taxonomy.skill_synonym WHERE skill_code IN"
                    + " (:codes) ORDER BY skill_code, language, term")
            .setParameter("codes", entities.stream().map(e -> e.code).toList())
            .getResultList();
    for (Object[] r : rows) {
      synonyms
          .computeIfAbsent(r[0].toString(), k -> new ArrayList<>())
          .add(new LocalizedTerm(Language.valueOf(r[1].toString().strip()), r[2].toString()));
    }
    List<Skill> out = new ArrayList<>();
    for (SkillJpaEntity e : entities) {
      out.add(
          Skill.rehydrate(
              new SkillCode(e.code),
              new LocalizedText(e.labelAr, e.labelEn),
              synonyms.getOrDefault(e.code, List.of()),
              SkillType.valueOf(e.skillType),
              TaxonomyItemStatus.valueOf(e.status),
              e.replacedBy == null ? null : new SkillCode(e.replacedBy),
              Rows.uri(e.externalRef),
              Rows.version(e.introducedInVersion),
              Rows.version(e.lastChangedInVersion),
              Rows.version(e.retiredInVersion),
              e.version));
    }
    return out;
  }
}
