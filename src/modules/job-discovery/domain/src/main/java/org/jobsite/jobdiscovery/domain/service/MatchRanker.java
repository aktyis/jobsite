package org.jobsite.jobdiscovery.domain.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.jobsite.buildingblocks.sharedkernel.JobPostingId;
import org.jobsite.jobdiscovery.domain.model.IndexHit;

/**
 * RELEVANCE_OR_MATCH ordering (package 7, G-XQ-31): hits with a match percentage first, highest
 * first (ties keep the relevance order); hits without one follow in relevance order.
 */
public final class MatchRanker {

  /** Re-orders hits that arrive in relevance order. */
  public List<IndexHit> rank(List<IndexHit> hits, Map<JobPostingId, Integer> percentages) {
    List<IndexHit> scored = new ArrayList<>();
    List<IndexHit> unscored = new ArrayList<>();
    for (IndexHit h : hits) {
      if (percentages.get(h.document().jobPostingId()) != null) {
        scored.add(h);
      } else {
        unscored.add(h);
      }
    }
    scored.sort(
        Comparator.comparingInt((IndexHit h) -> percentages.get(h.document().jobPostingId()))
            .reversed());
    List<IndexHit> out = new ArrayList<>(scored);
    out.addAll(unscored);
    return out;
  }
}
