package org.jobsite.matching.acceptance.support;

import org.jobsite.matching.domain.model.MatchingPolicy;
import org.jobsite.matching.domain.repository.MatchingPolicyRepository;

/** The singleton policy aggregate (seeded by the harness through {@code MatchingPolicyFactory}). */
public final class InMemoryMatchingPolicyRepository
    implements MatchingPolicyRepository, Snapshottable {

  private MatchingPolicy policy;

  public InMemoryMatchingPolicyRepository(MatchingPolicy seed) {
    this.policy = seed;
  }

  @Override
  public MatchingPolicy load() {
    return policy;
  }

  @Override
  public void save(MatchingPolicy policy) {
    this.policy = policy;
  }

  @Override
  public Object snapshot() {
    return policy;
  }

  @Override
  public void restore(Object snapshot) {
    policy = (MatchingPolicy) snapshot;
  }
}
