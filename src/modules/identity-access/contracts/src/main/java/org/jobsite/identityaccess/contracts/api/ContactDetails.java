package org.jobsite.identityaccess.contracts.api;

import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.buildingblocks.sharedkernel.UserAccountId;

/**
 * Contact details of an account.
 *
 * @param userAccountId the account
 * @param email email address; may be {@code null}
 * @param emailVerified whether the email is verified
 * @param mobile mobile number; may be {@code null}
 * @param mobileVerified whether the mobile is verified
 * @param preferredLanguage preferred language
 */
public record ContactDetails(
    UserAccountId userAccountId,
    String email,
    boolean emailVerified,
    String mobile,
    boolean mobileVerified,
    Language preferredLanguage) {}
