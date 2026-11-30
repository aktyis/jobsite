package org.jobsite.archfixture.broken.alpha.contracts.api;

import org.jobsite.archfixture.broken.beta.contracts.api.BetaReader;

/** R03: contracts never depend on another module's contracts. */
public interface ContractsUseOtherContracts {
  BetaReader beta();
}
