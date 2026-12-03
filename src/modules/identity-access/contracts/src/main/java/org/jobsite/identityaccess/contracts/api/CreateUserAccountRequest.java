package org.jobsite.identityaccess.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.Role;
import org.jobsite.identityaccess.contracts.events.AccountType;

/**
 * Input of {@link IdentityProvider#createUserAccount}.
 *
 * @param accountType kind of account
 * @param initialRole the first role
 * @param email email address
 * @param mobile mobile number (E.164, validated by BC-01)
 * @param password raw password; never logged
 * @param preferredLanguage language of SMS and email texts
 */
// char[] as prescribed by BC-01 §9.3, so the caller can clear the secret after the call.
@SuppressWarnings("ArrayRecordComponent")
public record CreateUserAccountRequest(
    AccountType accountType,
    Role initialRole,
    String email,
    String mobile,
    char[] password,
    Language preferredLanguage) {

  /** Masks the password. */
  @Override
  public String toString() {
    return "CreateUserAccountRequest[accountType="
        + accountType
        + ", initialRole="
        + initialRole
        + ", preferredLanguage="
        + preferredLanguage
        + "]";
  }
}
