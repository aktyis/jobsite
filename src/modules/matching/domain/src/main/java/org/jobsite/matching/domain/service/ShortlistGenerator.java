package org.jobsite.matching.domain.service;

import java.util.List;
import org.jobsite.buildingblocks.sharedkernel.JobSeekerId;
import org.jobsite.matching.domain.model.RankedCandidate;

/**
 * Turns the ranked candidates into the eligible ranking; size and manual rules are the aggregate's.
 */
public final class ShortlistGenerator {

  public ShortlistGenerator() {}

  public List<JobSeekerId> eligibleRanking(List<RankedCandidate> ranked) {
    return ranked.stream().map(RankedCandidate::id).toList();
  }
}
