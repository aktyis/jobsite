package org.jobsite.content.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedback;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.domain.model.HelpFeedbackSort;
import org.jobsite.content.domain.model.HelpFeedbackSummary;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;
import org.springframework.orm.jpa.SharedEntityManagerCreator;

/**
 * JPA implementation of {@link HelpFeedbackRepository}: append-only rows, aggregation per {@code
 * help_article_ref} in JPQL. Runs in the bus transaction (K-41).
 */
public class JpaHelpFeedbackRepository implements HelpFeedbackRepository {

  private static final String RATIO_ORDER =
      " order by sum(case when f.helpful = false then 1.0 else 0.0 end) / count(f) desc,"
          + " f.helpArticleRef";
  private static final String TOTAL_ORDER = " order by count(f) desc, f.helpArticleRef";

  private final EntityManager em;

  public JpaHelpFeedbackRepository(EntityManagerFactory emf) {
    this.em = SharedEntityManagerCreator.createSharedEntityManager(emf);
  }

  @Override
  public void save(HelpFeedback f) {
    em.persist(
        new HelpFeedbackJpaEntity(
            f.id().value(),
            f.helpArticleRef().value(),
            f.helpful(),
            f.comment(),
            f.commentLanguage() == null
                ? null
                : f.commentLanguage().name().toLowerCase(Locale.ROOT),
            f.submittedAt()));
    em.flush();
  }

  @Override
  public Optional<HelpFeedback> findById(HelpFeedbackId id) {
    return Optional.ofNullable(em.find(HelpFeedbackJpaEntity.class, id.value()))
        .map(JpaHelpFeedbackRepository::toDomain);
  }

  @Override
  public HelpFeedbackSummary summaryFor(ContentRef ref, int recentComments) {
    Object[] counts =
        em.createQuery(
                "select count(f), coalesce(sum(case when f.helpful = true then 1 else 0 end), 0)"
                    + " from ContentHelpFeedback f where f.helpArticleRef = :ref",
                Object[].class)
            .setParameter("ref", ref.value())
            .getSingleResult();
    long total = ((Number) counts[0]).longValue();
    long helpful = ((Number) counts[1]).longValue();
    List<HelpFeedback> comments =
        recentComments <= 0
            ? List.of()
            : em
                .createQuery(
                    "select f from ContentHelpFeedback f where f.helpArticleRef = :ref"
                        + " and f.comment is not null order by f.submittedAt desc",
                    HelpFeedbackJpaEntity.class)
                .setParameter("ref", ref.value())
                .setMaxResults(recentComments)
                .getResultList()
                .stream()
                .map(JpaHelpFeedbackRepository::toDomain)
                .toList();
    return new HelpFeedbackSummary(ref, helpful, total - helpful, comments);
  }

  @Override
  public ContentPage<HelpFeedbackSummary> summaries(
      HelpFeedbackSort sort, int page, int size, int recentComments) {
    long total =
        em.createQuery(
                "select count(distinct f.helpArticleRef) from ContentHelpFeedback f", Long.class)
            .getSingleResult();
    List<String> refs =
        em.createQuery(
                "select f.helpArticleRef from ContentHelpFeedback f group by f.helpArticleRef"
                    + (sort == HelpFeedbackSort.TOTAL ? TOTAL_ORDER : RATIO_ORDER),
                String.class)
            .setFirstResult((int) Math.min((long) page * size, Integer.MAX_VALUE))
            .setMaxResults(size)
            .getResultList();
    return new ContentPage<>(
        refs.stream().map(r -> summaryFor(new ContentRef(r), recentComments)).toList(),
        page,
        size,
        total);
  }

  static HelpFeedback toDomain(HelpFeedbackJpaEntity e) {
    String lang = e.getCommentLanguage();
    return new HelpFeedback(
        new HelpFeedbackId(e.getFeedbackId()),
        new ContentRef(e.getHelpArticleRef()),
        e.isHelpful(),
        e.getComment(),
        lang == null || lang.isBlank() ? null : Language.of(lang.strip()).fold(l -> l, x -> null),
        e.getSubmittedAt());
  }
}
