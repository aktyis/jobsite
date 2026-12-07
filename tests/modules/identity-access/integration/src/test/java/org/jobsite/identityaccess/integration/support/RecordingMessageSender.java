package org.jobsite.identityaccess.integration.support;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.jobsite.buildingblocks.domain.Result;
import org.jobsite.buildingblocks.sharedkernel.Language;
import org.jobsite.identityaccess.domain.model.EmailAddress;
import org.jobsite.identityaccess.domain.model.MobileNumber;
import org.jobsite.identityaccess.domain.model.OtpCode;
import org.jobsite.identityaccess.domain.port.IdentityMessageSender;

/** Records every SMS/email the module sends (integration-test copy of the §13.2 double). */
public final class RecordingMessageSender implements IdentityMessageSender {

  /**
   * One sent message.
   *
   * @param kind {@code ACTIVATION_SMS}, {@code PASSWORD_RESET_SMS} or {@code EMAIL_LINK}
   * @param to recipient
   * @param code plain code (SMS) or {@code null}
   * @param link link (email) or {@code null}
   * @param language language
   */
  public record Sent(String kind, String to, String code, URI link, Language language) {}

  private final List<Sent> sent = new ArrayList<>();

  @Override
  public synchronized Result<Void> sendActivationCode(
      MobileNumber to, OtpCode code, Language language) {
    sent.add(new Sent("ACTIVATION_SMS", to.value(), code.value(), null, language));
    return Result.success();
  }

  @Override
  public synchronized Result<Void> sendPasswordResetCode(
      MobileNumber to, OtpCode code, Language language) {
    sent.add(new Sent("PASSWORD_RESET_SMS", to.value(), code.value(), null, language));
    return Result.success();
  }

  @Override
  public synchronized Result<Void> sendEmailVerificationLink(
      EmailAddress to, URI link, Language language) {
    sent.add(new Sent("EMAIL_LINK", to.value(), null, link, language));
    return Result.success();
  }

  public synchronized List<Sent> to(String recipient) {
    return sent.stream().filter(s -> s.to().equals(recipient)).toList();
  }
}
