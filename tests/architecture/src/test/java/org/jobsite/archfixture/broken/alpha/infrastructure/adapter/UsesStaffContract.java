package org.jobsite.archfixture.broken.alpha.infrastructure.adapter;

import org.jobsite.archfixture.broken.beta.contracts.api.BetaStaffCommands;

/** R26 violation: module alpha (not back-office) calls beta's staff-only contract. */
public class UsesStaffContract {
  private final BetaStaffCommands betas;

  public UsesStaffContract(BetaStaffCommands betas) {
    this.betas = betas;
  }

  public void ban(String betaId) {
    betas.ban(betaId);
  }
}
