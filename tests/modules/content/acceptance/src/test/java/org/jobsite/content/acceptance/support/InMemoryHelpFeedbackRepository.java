package org.jobsite.content.acceptance.support;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedback;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.domain.model.HelpFeedbackSort;
import org.jobsite.content.domain.model.HelpFeedbackSummary;
import org.jobsite.content.domain.repository.HelpFeedbackRepository;

/**
 * In-memory {@code content.help_feedback} (package §5.3, §11). Rows are append-only (no state
 * machine) and carry no user id (INV-11). The aggregations mirror what the JPA adapter computes in
 * SQL: counts per article, the newest comments (non-null comment, {@code submittedAt} desc), and
 * the list of articles with at least one row, sorted descending by not-helpful ratio or total.
 */
public final class InMemoryHelpFeedbackRepository implements HelpFeedbackRepository {

  private final List<HelpFeedback> rows = new CopyOnWriteArrayList<>();

  @Override
  public void save(HelpFeedback feedback) {
    if (rows.stream().anyMatch(r -> r.id().equals(feedback.id()))) {
      throw new IllegalStateException("duplicate feedback_id " + feedback.id());
    }
    rows.add(feedback);
  }

  @Override
  public Optional<HelpFeedback> findById(HelpFeedbackId id) {
    return rows.stream().filter(r -> r.id().equals(id)).findFirst();
  }

  @Override
  public HelpFeedbackSummary summaryFor(ContentRef ref, int recentComments) {
    List<HelpFeedback> of = rows.stream().filter(r -> r.helpArticleRef().equals(ref)).toList();
    long helpful = of.stream().filter(HelpFeedback::helpful).count();
    List<HelpFeedback> comments =
        of.stream()
            .filter(r -> r.comment() != null)
            .sorted(Comparator.comparing(HelpFeedback::submittedAt).reversed())
            .limit(Math.max(0, recentComments))
            .toList();
    return new HelpFeedbackSummary(ref, helpful, of.size() - helpful, comments);
  }

  @Override
  public ContentPage<HelpFeedbackSummary> summaries(
      HelpFeedbackSort sort, int page, int size, int recentComments) {
    Map<ContentRef, Boolean> refs = new LinkedHashMap<>();
    rows.forEach(r -> refs.put(r.helpArticleRef(), Boolean.TRUE));
    List<HelpFeedbackSummary> all = new ArrayList<>();
    refs.keySet().forEach(ref -> all.add(summaryFor(ref, recentComments)));
    Comparator<HelpFeedbackSummary> order =
        switch (sort) {
          case NOT_HELPFUL_RATIO ->
              Comparator.comparingDouble((HelpFeedbackSummary s) ->
                  (double) s.notHelpfulCount() / (s.helpfulCount() + s.notHelpfulCount()));
          case TOTAL ->
              Comparator.comparingLong(
                  (HelpFeedbackSummary s) -> s.helpfulCount() + s.notHelpfulCount());
        };
    all.sort(order.reversed());
    int from = (int) Math.min((long) page * size, all.size());
    int to = Math.min(from + size, all.size());
    return new ContentPage<>(all.subList(from, to), page, size, all.size());
  }

  /** Every stored row (test read-back, Foundations §10.3). */
  public List<HelpFeedback> all() {
    return List.copyOf(rows);
  }
}
