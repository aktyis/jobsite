package org.jobsite.employer.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.EmployerId;
import org.jobsite.buildingblocks.sharedkernel.Language;

/** Registration Step 1 by a guest (package §10). The password is zeroed after use. */
@SuppressWarnings("ArrayRecordComponent")
public record RegisterEmployerCommand(
    String companyName,
    String email,
    String mobile,
    String companyId,
    String registrationNumber,
    String vatNumber,
    char[] password,
    Language preferredLanguage)
    implements Command<EmployerId> {

  @Override
  public String toString() {
    return "RegisterEmployerCommand[companyId=" + companyId + "]";
  }
}
