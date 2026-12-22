package org.jobsite.archfixture.good.alpha.contracts.api;

import java.util.UUID;
import org.jobsite.archfixture.kernel.contracts.StaffOnly;

/** R26: staff-only contract, used by its own module and the back-office module only. */
@StaffOnly
public interface AlphaStaffCommands {
  void ban(UUID alphaId);
}
