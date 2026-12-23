package org.jobsite.matching.domain.service;

import java.util.ArrayList;
import java.util.List;

/** Splits ids into chunks of at most 200, one transaction each (G-XQ-19, INV-BC11-35). */
public final class MatchChunker {

  public static final int MAX_CHUNK = 200;

  public MatchChunker() {}

  public <T> List<List<T>> chunks(List<T> ids, int chunkSize) {
    if (chunkSize < 1 || chunkSize > MAX_CHUNK) {
      throw new IllegalArgumentException(
          "chunk size must be 1.." + MAX_CHUNK + ", was " + chunkSize);
    }
    List<List<T>> chunks = new ArrayList<>();
    for (int from = 0; from < ids.size(); from += chunkSize) {
      chunks.add(List.copyOf(ids.subList(from, Math.min(ids.size(), from + chunkSize))));
    }
    return chunks;
  }
}
