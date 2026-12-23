package org.jobsite.identityaccess.infrastructure.adapter;

import java.net.URI;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.port.IdentityMessageSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stub {@link IdentityMessageSender} (package §5.1; Foundations §7.3): logs the code or link at
 * INFO instead of sending it. Only for the profiles {@code local}, {@code docker} and {@code it}
 * (the module configuration refuses it elsewhere) - the sole exception to INV-BC01-14.
 */
public class LoggingMessageSender implements IdentityMessageSender {

  private static final Logger LOG = LoggerFactory.getLogger(LoggingMessageSender.class);

  @Override
  public Result<Void> sendActivationCode(MobileNumber to, OtpCode code, Language language) {
    LOG.info(
        "[stub SMS] activation code for {} ({}): {}", mask(to.value()), language, code.value());
    return Result.success();
  }

  @Override
  public Result<Void> sendPasswordResetCode(MobileNumber to, OtpCode code, Language language) {
    LOG.info(
        "[stub SMS] password reset code for {} ({}): {}", mask(to.value()), language, code.value());
    return Result.success();
  }

  @Override
  public Result<Void> sendEmailVerificationLink(EmailAddress to, URI link, Language language) {
    LOG.info("[stub email] verification link for {} ({}): {}", mask(to.value()), language, link);
    return Result.success();
  }

  /** Arch S-1: an email keeps only its domain, a mobile only its last 3 digits. */
  static String mask(String contact) {
    if (contact == null) {
      return "***";
    }
    int at = contact.indexOf('@');
    if (at >= 0) {
      return "***" + contact.substring(at);
    }
    return contact.length() <= 3 ? "***" : "***" + contact.substring(contact.length() - 3);
  }
}
