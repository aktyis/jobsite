package org.jobsite.archfixture.broken.alpha.domain.model;

import org.jobsite.archfixture.kernel.domain.AggregateRoot;
import org.jobsite.archfixture.kernel.sharedkernel.UserAccountId;

public class AlphaAggregate extends AggregateRoot<UserAccountId> {
  public AlphaAggregate(UserAccountId id) {
    super(id);
  }
}
