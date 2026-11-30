package org.jobsite.archfixture.good.alpha.domain.model;

import java.time.Instant;
import org.jobsite.archfixture.good.alpha.domain.event.AlphaRenamed;
import org.jobsite.archfixture.kernel.domain.AggregateRoot;
import org.jobsite.archfixture.kernel.sharedkernel.UserAccountId;

public class Alpha extends AggregateRoot<AlphaId> {
  private AlphaName name;
  private final UserAccountId owner;

  public Alpha(AlphaId id, AlphaName name, UserAccountId owner) {
    super(id);
    this.name = name;
    this.owner = owner;
  }

  public void rename(AlphaName newName, Instant now) {
    this.name = newName;
    raise(new AlphaRenamed(id().value(), newName.value(), now));
  }

  public AlphaName name() {
    return name;
  }

  public UserAccountId owner() {
    return owner;
  }
}
