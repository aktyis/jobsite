package org.jobsite.identityaccess.application.command;

import org.jobsite.buildingblocks.application.Command;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;
import org.jobsite.identityaccess.contracts.events.AccountType;

/** Provisioning of a SEEKER or EMPLOYER account by BC-04 / BC-05 (§9.3 createUserAccount). */
@SuppressWarnings("ArrayRecordComponent") // char[] so the secret can be cleared (§9.3)
public record CreateUserAccountCommand(
    AccountType accountType,
    Role initialRole,
    String email,
    String mobile,
    char[] password,
    Language preferredLanguage)
    implements Command<UserAccountId> {

  @Override
  public String toString() {
    return "CreateUserAccountCommand[" + accountType + ", " + initialRole + "]";
  }
}
