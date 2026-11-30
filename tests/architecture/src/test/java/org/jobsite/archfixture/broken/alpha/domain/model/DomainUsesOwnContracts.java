package org.jobsite.archfixture.broken.alpha.domain.model;

import org.jobsite.archfixture.broken.alpha.contracts.events.AlphaCreated;

/** R01: the domain must not see its own contracts. */
public final class DomainUsesOwnContracts {
  AlphaCreated event;
}
