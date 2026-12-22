package org.jobsite.matching.domain.service;

import java.util.List;
import org.jobsite.matching.domain.model.RankedCandidate;

/** Recommended candidates of a job: the first page of the ranked candidates (FR-86, FR-90). */
public final class CandidateRecommender {

  public CandidateRecommender() {}

  public List<RankedCandidate> recommend(List<RankedCandidate> ranked, int offset, int limit) {
    if (offset < 0 || limit < 0) {
      throw new IllegalArgumentException("offset and limit must not be negative");
    }
    if (offset >= ranked.size()) {
      return List.of();
    }
    return ranked.subList(offset, Math.min(ranked.size(), offset + limit));
  }
}
