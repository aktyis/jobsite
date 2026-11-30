package org.jobsite.archfixture.broken.alpha.domain.policy;

import org.jobsite.archfixture.broken.beta.contracts.events.BetaHappened;

/** R10: the domain never sees another module. */
public final class DomainUsesOtherEvents {
  BetaHappened event;
}
