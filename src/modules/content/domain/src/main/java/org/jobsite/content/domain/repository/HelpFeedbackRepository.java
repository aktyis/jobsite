package org.jobsite.content.domain.repository;

import java.util.Optional;
import org.jobsite.content.domain.model.ContentPage;
import org.jobsite.content.domain.model.ContentRef;
import org.jobsite.content.domain.model.HelpFeedback;
import org.jobsite.content.domain.model.HelpFeedbackId;
import org.jobsite.content.domain.model.HelpFeedbackSort;
import org.jobsite.content.domain.model.HelpFeedbackSummary;

/** {@code content.help_feedback} (package §5.3, §11): append-only, no user id (INV-11). */
public interface HelpFeedbackRepository {

  void save(HelpFeedback feedback);

  Optional<HelpFeedback> findById(HelpFeedbackId id);

  /** Counts and the newest {@code recentComments} commented rows (zeros for an unknown ref). */
  HelpFeedbackSummary summaryFor(ContentRef ref, int recentComments);

  /** Summaries of every ref with at least one row, descending by {@code sort}. */
  ContentPage<HelpFeedbackSummary> summaries(
      HelpFeedbackSort sort, int page, int size, int recentComments);
}
