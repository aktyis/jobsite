package org.jobsite.identityaccess.domain.port;

import java.net.URI;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.OtpCode;

/**
 * Outbound ACL to the SMS gateway and SMTP (package §5.1): codes by SMS only, the verification link
 * by email only (Q-DOM-04, G-XQ-43).
 */
public interface IdentityMessageSender {

  /** Welcome text plus activation code (US-06 AC1, US-29 AC1). */
  Result<Void> sendActivationCode(MobileNumber to, OtpCode code, Language language);

  /** Password reset code; also the staff set-password code (G-XQ-13). */
  Result<Void> sendPasswordResetCode(MobileNumber to, OtpCode code, Language language);

  Result<Void> sendEmailVerificationLink(EmailAddress to, URI link, Language language);
}
