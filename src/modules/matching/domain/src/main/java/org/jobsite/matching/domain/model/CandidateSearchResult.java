package org.jobsite.matching.domain.model;

import java.util.List;

/** The requested page of hits and the total number of hits (feeds #52 {@code resultCount}). */
public record CandidateSearchResult(List<CandidateHit> hits, long totalHits) {

  public CandidateSearchResult {
    hits = List.copyOf(hits);
  }
}
