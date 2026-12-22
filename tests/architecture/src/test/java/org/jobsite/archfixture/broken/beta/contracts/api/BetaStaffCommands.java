package org.jobsite.archfixture.broken.beta.contracts.api;

import org.jobsite.archfixture.kernel.contracts.StaffOnly;

/** R26: staff-only contract of module beta. */
@StaffOnly
public interface BetaStaffCommands {
  void ban(String betaId);
}
