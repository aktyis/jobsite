package org.jobsite.jobdiscovery.domain.model;

import java.util.List;

/** A page of hits and the total hit count. */
public record IndexSearchResult(List<IndexHit> hits, long total) {

  public IndexSearchResult {
    hits = List.copyOf(hits);
  }
}
