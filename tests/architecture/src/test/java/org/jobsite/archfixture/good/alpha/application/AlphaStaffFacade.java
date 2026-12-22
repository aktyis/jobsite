package org.jobsite.archfixture.good.alpha.application;

import java.util.UUID;
import org.jobsite.archfixture.good.alpha.contracts.api.AlphaStaffCommands;

/** R26: the owning module implements its own staff-only contract. */
public final class AlphaStaffFacade implements AlphaStaffCommands {
  @Override
  public void ban(UUID alphaId) {}
}
