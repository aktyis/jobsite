package org.jobsite.archfixture.good.backoffice.infrastructure.adapter;

import java.util.UUID;
import org.jobsite.archfixture.good.alpha.contracts.api.AlphaStaffCommands;

/** R26: the back-office module may call another module's staff-only contract. */
public class AlphaStaffAdapter {
  private final AlphaStaffCommands alphas;

  public AlphaStaffAdapter(AlphaStaffCommands alphas) {
    this.alphas = alphas;
  }

  public void ban(UUID alphaId) {
    alphas.ban(alphaId);
  }
}
