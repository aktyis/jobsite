package org.jobsite.matching.domain.repository;

import org.jobsite.matching.domain.model.MatchingPolicy;

/** The singleton policy aggregate (seeded by the migration). */
public interface MatchingPolicyRepository {

  MatchingPolicy load();

  void save(MatchingPolicy policy);
}
